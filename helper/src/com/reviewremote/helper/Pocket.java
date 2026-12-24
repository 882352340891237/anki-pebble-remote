package com.reviewremote.helper;

import android.content.BroadcastReceiver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.net.Uri;
import android.app.KeyguardManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * "Pocket mode": carry on an AnkiDroid review by ear with the phone's screen off.
 *
 * Tap mode can't press AnkiDroid's buttons while the screen is off, so this uses AnkiDroid's API (its
 * content provider) instead. AnkiDroid keeps the same deck selected and the same card on top, so
 * when the screen goes off during a review we ask for the card on top, speak it, and send the grade
 * back through the API. AnkiDroid refreshes its open review screen after each grade, so it is up
 * to date when the phone is unlocked.
 *
 * Only cards in decks that are switched on (see {@link Decks}) are read or graded here. What is said
 * comes from the card's own text (see {@link Scripts}).
 *
 * With the screen on, AnkiDroid stays in charge: presses go to its buttons (the API can't show an
 * answer), and this only reads out what it shows (see "screen on" below).
 *
 * The API has no undo, so the last grade is held back until the next card is flipped (or pocket
 * mode ends). Undo simply drops the held grade.
 */
final class Pocket {
    static final String PERMISSION = "com.ichi2.anki.permission.READ_WRITE_DATABASE";
    static final Uri SCHEDULE = Uri.parse("content://com.ichi2.anki.flashcards/schedule");

    /** Stop by itself after this long without a press, so a forgotten review doesn't drain the battery. */
    static final long IDLE_MS = 3 * 60 * 1000;
    /** Longest time recorded for one card. */
    private static final long MAX_TAKEN_MS = 60 * 1000;

    /** A watch press that worked this recently shows that a review is going on. */
    private static final long RECENT_MS = 10 * 60 * 1000;

    /** What happened the last time the screen went off, for the helper's screen. */
    static volatile String lastStart = "The screen hasn't gone off since this app started.";

    /** Whether the last watch press found the phone locked, for the helper's screen. */
    static volatile String lastPress = "No watch press since this app started.";

    private static Pocket instance;

    /** One card, named the way AnkiDroid's API names it: note id plus template number. */
    static final class Card {
        final long note;
        final int ord;

        Card(long note, int ord) {
            this.note = note;
            this.ord = ord;
        }

        boolean same(Card o) {
            return o != null && o.note == note && o.ord == ord;
        }
    }

    private final Context context;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final BroadcastReceiver screen = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            final String a = i.getAction();
            // AnkiDroid's API can take a moment, so stay off the main thread.
            new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        onScreen(a);
                    } catch (RuntimeException e) {
                        log("AnkiDroid didn't answer: " + e);
                    }
                }
            }).start();
        }
    };

    private volatile boolean active;
    /**
     * The review is on the watch while the phone is in use for something else (started from the
     * watch, or the phone was unlocked during it). It stays so, even after a pause, until AnkiDroid's
     * review screen is opened: then that screen takes over, so a card is never graded from both sides.
     */
    private volatile boolean free;
    private Card card;
    private boolean answerShown;
    private long shownAt;

    // The grade that is held back so that it can be undone.
    private Card heldCard;
    private int heldEase;
    private long heldTaken;

    /** When Undo last read the card again: a second Undo soon after goes back a card (see Inputs.undoRereads). */
    private long rereadAt;
    /** How long after that first Undo (or while it is still being read) a second one counts. */
    static final long UNDO_AGAIN_MS = 10 * 1000;

    private TextToSpeech tts;
    private TextToSpeech explainer;  // only says why pocket mode can't start
    private volatile String problem = "";
    private boolean ttsReady;
    private String waiting;          // speech asked for before the voice was ready
    private boolean waitingStop;
    private PowerManager.WakeLock wake;
    private AudioFocusRequest focus;
    private volatile boolean focusLost;

    private Pocket(Context c) {
        context = c;
    }

    // ------------------------------------------------------------------ called by TapService

    /**
     * Starts listening for the screen going off. Called when tap mode is switched on, and when the
     * watch first talks to this app (so that it works without tap mode too).
     */
    static synchronized void attach(Context c) {
        if (instance != null) return;
        c = c.getApplicationContext();  // outlives tap mode, which may be switched off
        spain = Inputs.spain(c);
        instance = new Pocket(c);
        IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        f.addAction(Intent.ACTION_SCREEN_ON);
        f.addAction(Intent.ACTION_USER_PRESENT);
        f.addAction(AudioManager.ACTION_AUDIO_BECOMING_NOISY);
        c.registerReceiver(instance.screen, f);
    }

    static synchronized void detach() {
        if (instance == null) return;
        instance.stop("tap mode was switched off");
        instance.main.removeCallbacks(instance.lookNow);
        instance.main.removeCallbacks(instance.voiceOff);
        instance.main.removeCallbacks(instance.afterSound);
        instance.main.removeCallbacks(instance.hushForCall);
        instance.stopVoice();
        if (instance.explainer != null) instance.explainer.shutdown();
        try {
            instance.context.unregisterReceiver(instance.screen);
        } catch (IllegalArgumentException ignored) {
            // already gone
        }
        instance = null;
    }

    // ------------------------------------------------------------------ called by Remote

    /**
     * Offers a watch press to pocket mode. Returns null if pocket mode isn't in charge (the phone is
     * in use), so tap mode should handle the press; else a status code for the watch.
     */
    static Integer press(String action) {
        Pocket p;
        synchronized (Pocket.class) {
            p = instance;
        }
        return p == null ? null : p.handle(action);
    }

    static boolean allowed(Context c) {
        return c.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED;
    }

    /**
     * Without tap mode (no Accessibility), reviews go through AnkiDroid's API alone, phone locked or
     * not, like the screen-off reviews: on the watch, read aloud where that is on. Any deck works.
     */
    static boolean apiOnly(Context c) {
        return !TapService.isOn() && allowed(c);
    }

    // ------------------------------------------------------------------ screen on and off

    private void onScreen(String action) {
        if (AudioManager.ACTION_AUDIO_BECOMING_NOISY.equals(action)) {
            // Headphones came out: don't finish the card through the speaker.
            synchronized (this) {
                if (tts != null) tts.stop();
                letCool();
            }
            return;
        }
        if (Intent.ACTION_SCREEN_OFF.equals(action)) {
            if (TapService.closedBeforeLock()) {
                why("AnkiDroid had been closed");
                return;
            }
            // Only when the remote is open on the watch: otherwise nobody could grade the card.
            if (ListenerService.remoteOpen) start(false);
            else why("the remote wasn't open on the watch");
        } else if (!TapService.isOn()) {
            // Without tap mode there's no other way to go on with the phone in use: carry on.
        } else if (Intent.ACTION_USER_PRESENT.equals(action)) {
            TapService.checkAway();
            unlocked("phone unlocked");
        } else if (Intent.ACTION_SCREEN_ON.equals(action)) {
            TapService.checkAway();
            // The lock screen lighting up (a notification, a bump in the pocket) doesn't count.
            KeyguardManager k = (KeyguardManager) context.getSystemService(Context.KEYGUARD_SERVICE);
            if (k == null || !k.isKeyguardLocked()) unlocked("screen turned on");
        }
    }

    /** The phone is in use again during a review on the watch: carry on there, or hand over (a setting). */
    private void unlocked(String why) {
        synchronized (this) {
            if ((active || free) && Inputs.unlockKeeps(context)) {
                free = true;
                log(why + ": carrying on on the watch until AnkiDroid's review screen is opened");
                // If AnkiDroid's review was what came up, it takes over.
                main.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        ankiReviewShown();
                    }
                }, 1000);
                return;
            }
        }
        back(why);
        lookIn(800);  // AnkiDroid needs a moment to catch up with the last grade
    }

    /** AnkiDroid's review screen is on the unlocked phone: it takes over from a review on the watch. */
    static void ankiReviewShown() {
        final Pocket p = instance;
        if (p == null || !p.free || !TapService.reviewInFront()) return;
        new Thread(new Runnable() {
            @Override
            public void run() {
                p.back("AnkiDroid's review screen was opened");
                p.lookIn(800);
            }
        }).start();
    }

    /** Whether the review is on the watch with the phone in use (see free). */
    static boolean watchOnly() {
        Pocket p = instance;
        return p != null && p.free;
    }

    /** A deck is about to open on the phone: whatever went on on the watch stops first. */
    static void handOver(String why) {
        Pocket p = instance;
        if (p != null && (p.active || p.free)) p.back(why);
    }

    // ------------------------------------------------------------------ started from the watch

    static boolean running() {
        Pocket p = instance;
        return p != null && p.active;
    }

    /** Why reading by ear last didn't start. */
    static String problem() {
        Pocket p = instance;
        return p == null ? "tap mode is off" : p.problem;
    }

    static boolean phoneLocked() {
        Pocket p = instance;
        return p != null && p.screenOff();
    }

    /** Opens the deck in AnkiDroid's API and reads its first card, with the phone still locked. */
    static boolean startDeck(ContentValues deck, Uri selected, boolean free) {
        Pocket p = instance;
        return p != null && p.startOther(deck, selected, free);
    }

    private synchronized boolean startOther(ContentValues deck, Uri selected, boolean free) {
        stop("another deck was chosen on the watch");
        this.free = free;
        if (!allowed(context)) return why("this app isn't allowed to use AnkiDroid's cards yet");
        if (context.getContentResolver().update(selected, deck, null, null) != 1) return why("AnkiDroid didn't open the deck");
        seen = null;
        seenSide = TapService.NO_CARD;
        return start(true);
    }

    /** The phone is in use again, so AnkiDroid's screen decides what is read from here on. */
    private synchronized void back(String why) {
        boolean was = active;
        free = false;
        stop(why);
        if (was) {
            justBack = true;
            TapService.settling(1000);  // until AnkiDroid's screen has caught up with the last grade
        }
        seen = null;
        seenSide = TapService.NO_CARD;
    }

    /** One spoken line saying why pocket mode can't start. */
    private void explain() {
        if (Inputs.muted(context)) return;
        final String text = "Reading aloud can't start, because " + problem + ".";
        PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
        pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ReviewRemote:explain").acquire(15 * 1000);
        if (explainer != null) explainer.shutdown();
        explainer = new TextToSpeech(context, new TextToSpeech.OnInitListener() {
            @Override
            public void onInit(int status) {
                synchronized (Pocket.this) {
                    if (status != TextToSpeech.SUCCESS || explainer == null || active) return;
                    language(explainer, "en");
                    explainer.speak(text, TextToSpeech.QUEUE_ADD, new Bundle(), "explain");
                }
            }
        });
    }

    private boolean why(String reason) {
        problem = reason;
        lastStart = "It stayed quiet: " + reason + ".";
        log("stayed quiet, " + reason);
        return false;
    }

    /** Why the deck that is open in AnkiDroid can't be read aloud, or null if it can. */
    static String deckProblem(Context c) {
        try {
            List<Card> top = query(c, 1);
            if (top.isEmpty()) return "the last deck opened in AnkiDroid has no cards due";
            if (Scripts.get(c, top.get(0)) == null && !Scripts.silent(c, top.get(0))) {
                return "the last deck opened in AnkiDroid is neither read aloud nor ticked for the watch";
            }
        } catch (RuntimeException e) {
            return "AnkiDroid didn't give its cards (" + e + ")";
        }
        return null;
    }

    private boolean screenOff() {
        PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
        KeyguardManager k = (KeyguardManager) context.getSystemService(Context.KEYGUARD_SERVICE);
        return !pm.isInteractive() || (k != null && k.isKeyguardLocked());
    }

    /** Starts reading, unless something is missing. "asked" means a watch button was pressed. */
    private synchronized boolean start(boolean asked) {
        if (active) return true;
        if (!screenOff() && TapService.isOn() && !free) return why("the phone was in use again");  // off and straight on again
        if (!Inputs.pocket(context)) return why("it is switched off in this app");
        boolean justUsed = System.currentTimeMillis() - Remote.lastTap < RECENT_MS;
        if (!asked && !justUsed && TapService.notReviewing()) {
            return why("AnkiDroid wasn't on its review screen");
        }
        if (!allowed(context)) return why("this app isn't allowed to use AnkiDroid's cards yet");
        String problem = deckProblem(context);
        if (problem != null) return why(problem);
        List<Card> top = due(1);
        if (top.isEmpty()) return why("AnkiDroid had no card to read");
        active = true;
        if (explainer != null) explainer.shutdown();
        explainer = null;
        heldCard = null;
        PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
        wake = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ReviewRemote:pocket");
        wake.setReferenceCounted(false);
        main.removeCallbacks(voiceOff);
        if (tts == null) startVoice();
        lastStart = "It started and read a card.";
        Start.changed(context);
        Start.count(context, 0);
        log("screen off, carrying on by ear");
        // If the answer was already showing, carry on from there.
        boolean answered = seenSide == TapService.ANSWER && !moved && top.get(0).same(seen);
        String rest = later;
        later = null;
        boolean lately = SystemClock.elapsedRealtime() - heardAt < 5 * 60 * 1000;
        if (!asked && lately && top.get(0).same(heardCard) && heardSide == (answered ? TapService.ANSWER : TapService.QUESTION)) {
            // This side was just read, for example while the screen was on: don't say it again.
            card = top.get(0);
            answerShown = answered;
            shownAt = SystemClock.elapsedRealtime();
            stayAwake();
            show(card, answered);
            if (rest != null) say(rest, false);  // still waiting for the card's own recording
            return true;
        }
        ask(top.get(0), "", answered);
        return true;
    }

    private synchronized void stop(String why) {
        if (!active) return;
        sendHeld();
        active = false;
        // Remembered, so that a press after a pause carries on from the same side.
        seen = card;
        seenSide = card == null ? TapService.NO_CARD : answerShown ? TapService.ANSWER : TapService.QUESTION;
        moved = false;
        card = null;
        main.removeCallbacks(idle);
        stopVoice();
        if (wake != null && wake.isHeld()) wake.release();
        log("stopped, " + why);
        Start.changed(context);
        CarDisplay.reading(context, false);
    }

    private final Runnable idle = new Runnable() {
        @Override
        public void run() {
            new Thread(new Runnable() {
                @Override
                public void run() {
                    synchronized (Pocket.this) {
                        if (active && tts != null && tts.isSpeaking()) {
                            stayAwake();  // a long card
                            return;
                        }
                    }
                    stop("no presses for a while; press a button to carry on");
                }
            }).start();
        }
    };

    /** Keeps the phone awake (screen still off) until the idle time runs out. */
    private void stayAwake() {
        wake.acquire(IDLE_MS + 30 * 1000);
        main.removeCallbacks(idle);
        main.postDelayed(idle, IDLE_MS);
    }

    // ------------------------------------------------------------------ the review itself

    private synchronized Integer handle(String action) {
        if (!active) {
            // Stopped after being idle, or didn't start by itself: a press with the screen off
            // is a clear request to carry on.
            if (!screenOff() && TapService.isOn() && !(free && !TapService.reviewInFront())) {
                if (action.equals("Replay") && replaySeen()) return Remote.READY;
                lastPress = "The last watch press came while the phone was unlocked, so it went to AnkiDroid's screen.";
                return null;
            }
            if (!Inputs.pocket(context)) return null;
            lastPress = "The last watch press came with the screen off or locked.";
            if (start(true)) return Remote.READY;
            // Tapping the screen can't work now either, so say what is missing.
            explain();
            return Remote.NOT_BY_EAR;
        }
        if (free && !screenOff() && TapService.reviewInFront()) {
            // AnkiDroid's review screen is up after all: it takes this press, and the rest.
            back("AnkiDroid's review screen was open");
            return null;
        }
        stayAwake();
        try {
            boolean nothingToUndo = action.equals("Undo") && heldCard == null && !rereadFirst();
            boolean done = act(action);
            Start.count(context, 0);
            return done ? Remote.READY : nothingToUndo ? TapService.NOTHING_TO_UNDO : Remote.NOT_BY_EAR;
        } catch (RuntimeException e) {
            log("AnkiDroid didn't answer: " + e);
            return Remote.NOT_BY_EAR;
        }
    }

    private boolean act(String action) {
        if (action.startsWith("Scroll")) return true;
        if (card == null && !(action.equals("Undo") && heldCard != null)) {
            // The cards had run out, but a learning card may have come due since.
            next(due(1), "");
            return true;
        }
        if (action.equals("Replay")) {
            speakSide("");
            return true;
        }
        if (action.equals("Undo") && rereadFirst()) {
            rereadAt = SystemClock.elapsedRealtime();
            speakSide("");
            return true;
        }
        if (action.equals("Undo")) {
            boolean second = rereadAt != 0;
            rereadAt = 0;
            if (heldCard == null) {
                say("en:Nothing to undo.", false);
                return false;
            }
            // Back to that card's question, as AnkiDroid's own Undo does: the next press shows the answer.
            card = heldCard;
            heldCard = null;
            answerShown = false;
            shownAt = SystemClock.elapsedRealtime();
            show(card, false);
            // After a first Undo that read the card again, say clearly that this one went back.
            speakSide(second ? "en:Back one card.|p:200|" : did("Undone"));
            return true;
        }
        rereadAt = 0;
        if (action.equals("Bury card") || action.equals("Suspend card")) {
            sendHeld();
            ContentValues v = values(card);
            v.put(action.equals("Bury card") ? "buried" : "suspended", 1);
            context.getContentResolver().update(SCHEDULE, v, null, null);
            next(due(1), did(action.equals("Bury card") ? "Buried" : "Suspended"));
            return true;
        }
        int ease = ease(action);
        if (ease == 0 && !action.equals("Show answer")) {
            say("en:That needs the screen on.", false);
            return false;
        }
        if (!answerShown) {
            flip();
            return true;
        }
        if (ease == 0) return false;  // "Show answer" when it's already showing

        // Hold this grade, and move on to the card after it.
        heldCard = card;
        heldEase = ease;
        heldTaken = Math.min(SystemClock.elapsedRealtime() - shownAt, MAX_TAKEN_MS);
        List<Card> after = new ArrayList<>();
        for (Card c : due(2)) if (!c.same(heldCard)) after.add(c);
        if (after.isEmpty()) {
            // Last card for now: the grade decides whether it comes back, so send it straight away.
            sendHeld();
            after = due(1);
        }
        next(after, did(action));
        return true;
    }

    /** Whether an Undo now only reads the card again, the first of two. */
    private boolean rereadFirst() {
        if (!Inputs.undoRereads(context) || card == null) return false;
        boolean soon = SystemClock.elapsedRealtime() - rereadAt < UNDO_AGAIN_MS || tts != null && tts.isSpeaking();
        return rereadAt == 0 || !soon;
    }

    /** What was just done, to say before the next card, if that setting is on. */
    private String did(String what) {
        return Inputs.sayActions(context) ? "en:" + what + ".|p:200|" : "";
    }

    private void flip() {
        boolean sent = heldCard != null;
        sendHeld();
        if (sent) {
            // Grading can change what's on top (it can bury the reverse of the same card), and
            // AnkiDroid only accepts a grade for the top card.
            List<Card> top = due(1);
            if (top.isEmpty() || !top.get(0).same(card)) {
                next(top, "en:Different card.|");
                return;
            }
        }
        answerShown = true;
        show(card, true);
        speakSide("");
    }

    private void next(List<Card> cards, String intro) {
        card = null;  // the last card is done: another press must not grade it again
        if (cards.isEmpty()) {
            show(null, false);
            say(intro + "en:That's all the cards for now.", true);
        } else if (Scripts.get(context, cards.get(0)) == null && !Scripts.silent(context, cards.get(0))) {
            sendHeld();
            say(intro + "en:The next card's deck isn't read aloud or ticked for the watch. Turn the screen on to carry on.", true);
        } else {
            ask(cards.get(0), intro, false);
        }
    }

    private void ask(Card c, String intro, boolean answered) {
        card = c;
        answerShown = answered;
        shownAt = SystemClock.elapsedRealtime();
        stayAwake();
        show(c, answered);
        speakSide(intro);
    }

    private static int ease(String action) {
        switch (action) {
            case "Again": return 1;
            case "Hard": return 2;
            case "Good": return 3;
            case "Easy": return 4;
            default: return 0;
        }
    }

    // ------------------------------------------------------------------ screen on

    /** The card and side last seen on AnkiDroid's screen. */
    private volatile Card seen;
    private volatile int seenSide = TapService.NO_CARD;
    /** Something other than "Show answer" was pressed since then, so the card may have changed. */
    private volatile boolean moved;
    private int tries;
    /** The side last read aloud, so that turning the screen off or on doesn't repeat it. */
    private Card heardCard;
    private int heardSide;
    private long heardAt;
    private boolean justBack;
    /** The action the watch just did on AnkiDroid's screen, to say before the next card. */
    private volatile String doneOnScreen;
    private volatile long doneAt;
    private volatile long lookDue;
    /** Show answer was pressed after a grade whose next question hasn't been read yet. */
    private volatile boolean flippedNext;

    /** A watch press worked on AnkiDroid's screen. */
    static void pressed(String action) {
        Pocket p = instance;
        if (p == null || TapService.flipped) return;
        if (action.equals("Undo")) action = "Undone";
        else if (action.equals("Bury card")) action = "Buried";
        else if (action.equals("Suspend card")) action = "Suspended";
        else if (ease(action) == 0) return;
        p.doneOnScreen = action;
        p.doneAt = SystemClock.elapsedRealtime();
    }

    /** AnkiDroid's screen changed: check soon whether there is something new to read. */
    static void look() {
        Pocket p = instance;
        if (p != null) p.lookIn(250);
    }

    /** A button was pressed on AnkiDroid's screen, by the watch or by a finger. */
    static void clicked(boolean showAnswer) {
        Pocket p = instance;
        if (p == null) return;
        if (showAnswer) p.flippedNext = p.moved;
        else p.moved = true;
        p.lookIn(250);
    }

    /** AnkiDroid went to another of its screens, so the next card is a fresh start. */
    static void newScreen() {
        Pocket p = instance;
        if (p == null) return;
        p.seen = null;
        p.seenSide = TapService.NO_CARD;
        p.flippedNext = false;
        p.shown = "";
        Decks.stale = true;  // its options may have been changed
        p.lookIn(400);
    }

    private void lookIn(long ms) {
        boolean cards = ListenerService.remoteOpen && Inputs.cardsOnWatch(context);
        if (Inputs.car(context) != CarDisplay.OFF) cards = true;
        if (!Inputs.aloud(context) && !cards || !allowed(context)) return;
        long now = SystemClock.elapsedRealtime();
        // Wait for the screen to settle, but not for ever if it keeps changing.
        if (lookDue > now && lookDue <= now + ms) return;
        lookDue = now + ms;
        main.removeCallbacks(lookNow);
        main.postDelayed(lookNow, ms);
    }

    private final Runnable lookNow = new Runnable() {
        @Override
        public void run() {
            lookDue = 0;
            new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        readScreen();
                    } catch (RuntimeException e) {
                        log("couldn't read the card on screen: " + e);
                    }
                }
            }).start();
        }
    };

    /**
     * Reads the side AnkiDroid is showing, if it is new. The API only tells which card is due next,
     * and that can change while a card is on screen (a learning card comes due), so an answer is
     * only read for the card whose question was seen. When unsure it stays quiet.
     */
    private synchronized void readScreen() {
        if (active || screenOff()) return;
        int side = TapService.side();
        if (side == TapService.NO_CARD || (side == seenSide && !moved)) return;
        Card c;
        if (side == TapService.ANSWER && seenSide == TapService.QUESTION && !moved) {
            c = seen;
        } else {
            List<Card> top = query(context, 1);
            c = top.isEmpty() ? null : top.get(0);
            if (side == TapService.ANSWER && seenSide != TapService.NO_CARD && (c == null || !c.same(seen))) {
                // The grade is in. Unless the next card was flipped already, its question isn't on
                // screen yet: look again, as reading now would give its answer away.
                if (!flippedNext || c == null) {
                    if (tries++ < 4) lookIn(500);
                    return;
                }
            }
            if (side == seenSide && c != null && c.same(seen)) {
                // Nothing new yet. A slow grade or undo still shows up as a screen change.
                return;
            }
        }
        tries = 0;
        moved = false;
        flippedNext = false;
        seen = c;
        seenSide = side;
        show(c, side == TapService.ANSWER);
        if (!Inputs.aloud(context)) {
            justBack = false;
            return;
        }
        if (c == null || Scripts.get(context, c) == null) {
            justBack = false;
            if (tts != null) tts.stop();
            letCool();
            return;
        }
        // After unlocking, the phone may show what was heard a moment ago.
        boolean repeat = justBack && c.same(heardCard) && side <= heardSide
                && SystemClock.elapsedRealtime() - heardAt < 60 * 1000;
        justBack = false;
        if (!repeat) speakSeen();
    }

    private void speakSeen() {
        Scripts.Said s = Scripts.get(context, seen);
        boolean answer = seenSide == TapService.ANSWER;
        String script = answer ? s.answer : s.question;
        heard(seen, seenSide);
        String done = doneOnScreen;
        doneOnScreen = null;
        main.removeCallbacks(afterSound);
        main.removeCallbacks(voiceOff);
        main.postDelayed(voiceOff, IDLE_MS);
        if (tts == null) startVoice();
        boolean sound = answer ? s.answerSound : s.questionSound;
        replacing = sound && s.speech && Inputs.ownVoice(context);
        if (sound && !replacing) {
            // AnkiDroid is playing the card's own recording: say only what isn't in it, afterwards.
            if (tts != null) tts.stop();
            letCool();  // our own silence would look like a recording that never ends
            later = withoutRecorded(script, Inputs.home(context));
            laterTries = 0;
            if (later != null) main.postDelayed(afterSound, 700);
            return;
        }
        later = null;
        boolean fresh = done != null && SystemClock.elapsedRealtime() - doneAt < 4000;
        say((fresh ? did(done) : "") + script, false);
    }

    /**
     * The card under review in plain text, for a glance on the watch: heading, question, and answer
     * ("" while it isn't showing). Works for every deck. Null if there is no card.
     */
    static String[] glance(Context c) {
        Pocket p;
        synchronized (Pocket.class) {
            p = instance;
        }
        if (p == null || !allowed(c)) return null;
        Card now;
        boolean answer;
        synchronized (p) {
            if (p.active) {
                p.stayAwake();
                now = p.card;
                answer = p.answerShown;
            } else {
                boolean off = p.screenOff();
                int side = off ? p.seenSide : TapService.side();
                if (side == TapService.NO_CARD) return null;
                answer = side == TapService.ANSWER;
                now = p.seen != null && p.seenSide == side && !p.moved ? p.seen : null;
                if (now == null) {
                    List<Card> top = query(c, 1);
                    now = top.isEmpty() ? null : top.get(0);
                }
            }
        }
        if (now == null) return null;
        String[] t = Scripts.plain(c, now);
        if (t == null) return null;
        return new String[] {t[0] + " \u00b7 " + (answer ? "answer" : "question"), t[1], answer ? t[2] : ""};
    }

    // ---- the card on other screens: the watch itself, and Android Auto

    private static final ExecutorService sender = Executors.newSingleThreadExecutor();
    /** The card and side the watch shows, so that nothing is sent twice. */
    private volatile String shown = "";

    /** What Android Auto shows, likewise. */
    private volatile String shownInCar = "";

    /** Sends a card to the watch and to Android Auto, where every card is shown there. */
    private synchronized void show(final Card c, final boolean answer) {
        final String key = c == null ? "none" : c.note + ":" + c.ord + ":" + answer;
        // A deck ticked for the watch only has no other way to be seen with the phone locked.
        boolean wanted = Inputs.cardsOnWatch(context) || (active && c != null && Scripts.silent(context, c));
        final boolean watch = ListenerService.remoteOpen && wanted && !key.equals(shown);
        final boolean car = Inputs.car(context) != CarDisplay.OFF && !key.equals(shownInCar);
        if (!watch && !car) return;
        if (watch) shown = key;
        if (car) shownInCar = key;
        sender.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    String[] t = c == null ? new String[] {"", "No more cards for now.", ""} : Scripts.plain(context, c);
                    if (t == null) return;
                    if (car) CarDisplay.show(context, DeckTree.shortName(t[0]), t[1], answer ? t[2] : "");
                    if (!watch || !key.equals(shown)) return;  // the next card is up already
                    for (String p : WatchLink.pebbleApps(context)) {
                        WatchLink.sendCard(context, p, null, t[0], t[1], answer ? t[2] : "");
                    }
                } catch (RuntimeException e) {
                    log("couldn't show the card: " + e);
                }
            }
        });
    }

    /** The remote was opened, so it doesn't have the card yet. */
    static void showAgain() {
        Pocket p = instance;
        if (p == null || !Inputs.cardsOnWatch(p.context)) return;
        p.shown = "";
        p.showNow();
    }

    /** Android Auto has just connected, or its setting was changed. */
    static void showInCar() {
        final Pocket p = instance;
        if (p == null) return;
        p.shownInCar = "";
        sender.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    p.showNow();
                } catch (RuntimeException e) {
                    p.log("couldn't show the card: " + e);
                }
            }
        });
    }

    /** Shows the card of the review that is going on, if there is one. */
    private void showNow() {
        final Pocket p = this;
        if (!allowed(context) || !TapService.reviewOpen()) return;
        synchronized (p) {
            if (p.active) {
                p.show(p.card, p.answerShown);
                return;
            }
            boolean off = p.screenOff();
            int side = off ? p.seenSide : TapService.side();
            if (side == TapService.NO_CARD) return;
            Card now = p.seen != null && p.seenSide == side && !p.moved ? p.seen : null;
            if (now == null) {
                List<Card> top = p.due(1);
                now = top.isEmpty() ? null : top.get(0);
            }
            if (now != null) p.show(now, side == TapService.ANSWER);
        }
    }

    /** Whether something is being read aloud now. */
    static boolean speaking() {
        Pocket p = instance;
        return p != null && p.tts != null && p.tts.isSpeaking();
    }

    /** Sends the grade held back for Undo, if any, so that it isn't lost. */
    static void sendHeldNow() {
        Pocket p = instance;
        if (p == null) return;
        synchronized (p) {
            p.sendHeld();
        }
    }

    /** Pause in the car: stops reading. The next watch press, or play, reads on. */
    static void hush() {
        Pocket p = instance;
        if (p == null) return;
        synchronized (p) {
            p.later = null;
            p.waiting = null;
            if (p.tts != null) p.tts.stop();
            p.letCool();
        }
    }

    /** Play in the car: reads the side that is up once more. False if there is no review to go on with. */
    static boolean carryOn() {
        Pocket p = instance;
        if (p == null) return false;
        synchronized (p) {
            if (p.active) {
                if (p.card == null) return false;
                p.stayAwake();
                p.speakSide("");
                return true;
            }
            if (!p.screenOff()) return p.replaySeen();
            // Android Auto may press play by itself when the car starts: only go on with a review.
            return (ListenerService.remoteOpen || TapService.reviewOpen()) && p.start(true);
        }
    }

    private void heard(Card c, int side) {
        heardCard = c;
        heardSide = side;
        heardAt = SystemClock.elapsedRealtime();
    }

    private String later;
    private int laterTries;

    private final Runnable afterSound = new Runnable() {
        @Override
        public void run() {
            synchronized (Pocket.this) {
                if (active || later == null) return;
                AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
                // Your own music counts too, so don't wait for ever.
                if (am.isMusicActive() && laterTries++ < 8) {
                    main.postDelayed(this, 400);
                    return;
                }
                spokeAt = SystemClock.elapsedRealtime();  // the recording has woken the speaker
                say(later, false);
                later = null;
            }
        }
    };

    /**
     * A recording on a card is nearly always the foreign text, so what is left is the user's own language.
     * Returns null if that is nothing, or only a word kind such as "verb".
     */
    static String withoutRecorded(String script, String home) {
        StringBuilder b = new StringBuilder();
        boolean foreign = false;
        for (String p : script.split("\\|")) {
            boolean own = p.startsWith(home + ":") || p.startsWith(home + "+:");
            if (!own && !p.startsWith("p:")) foreign = true;
            else if (own) b.append(b.length() == 0 ? "" : "|p:300|").append(p);
        }
        return foreign && b.length() > 0 ? b.toString() : null;
    }

    private boolean replaySeen() {
        if (!Inputs.aloud(context) || seen == null || Scripts.get(context, seen) == null) return false;
        speakSeen();
        return true;
    }

    /** Lets go of the voice when nothing has been read for a while. */
    private final Runnable voiceOff = new Runnable() {
        @Override
        public void run() {
            synchronized (Pocket.this) {
                if (!active) stopVoice();
            }
        }
    };

    // ------------------------------------------------------------------ AnkiDroid's API

    /** The next cards due in the deck that is open in AnkiDroid, top card first. */
    private List<Card> due(int limit) {
        try {
            return query(context, limit);
        } catch (RuntimeException e) {
            log("couldn't get cards from AnkiDroid: " + e);
            return new ArrayList<>();
        }
    }

    private static List<Card> query(Context context, int limit) {
        List<Card> out = new ArrayList<>();
        Cursor c = null;
        try {
            c = context.getContentResolver().query(SCHEDULE, new String[] {"note_id", "ord"},
                    "limit=?", new String[] {String.valueOf(limit)}, null);
            while (c != null && c.moveToNext()) out.add(new Card(c.getLong(0), c.getInt(1)));
        } finally {
            if (c != null) c.close();
        }
        return out;
    }

    private static ContentValues values(Card c) {
        ContentValues v = new ContentValues();
        v.put("note_id", c.note);
        v.put("ord", c.ord);
        return v;
    }

    private void sendHeld() {
        if (heldCard == null) return;
        ContentValues v = values(heldCard);
        v.put("answer_ease", heldEase);
        v.put("time_taken", heldTaken);
        heldCard = null;
        try {
            int n = context.getContentResolver().update(SCHEDULE, v, null, null);
            if (n != 1) log("AnkiDroid didn't take the grade");
        } catch (RuntimeException e) {
            log("couldn't send the grade to AnkiDroid: " + e);
        }
    }

    // ------------------------------------------------------------------ voice

    private void startVoice() {
        ttsReady = false;
        stressed = false;
        tts = new TextToSpeech(context, new TextToSpeech.OnInitListener() {
            @Override
            public void onInit(int status) {
                voiceReady(status);
            }
        });
        tts.setAudioAttributes(attributes());
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override
            public void onStart(String id) {
            }

            @Override
            public void onDone(String id) {
                finished(id);
            }

            @Override
            public void onError(String id) {
                finished(id);
            }
        });
    }

    private void stopVoice() {
        if (tts != null) {
            tts.stop();
            tts.shutdown();
        }
        tts = null;
        ttsReady = false;
        waiting = null;
        main.removeCallbacks(cutAgain);
        letCool();
    }

    private synchronized void voiceReady(int status) {
        if (status != TextToSpeech.SUCCESS) {
            why("the phone's text-to-speech voice didn't start");
            return;
        }
        if (tts == null) return;
        ttsReady = true;
        if (waiting != null) {
            String s = waiting;
            waiting = null;
            say(s, waitingStop);
        }
    }

    private void finished(final String id) {
        if (!id.startsWith("last")) return;
        new Thread(new Runnable() {
            @Override
            public void run() {
                synchronized (Pocket.this) {
                    if (tts != null && id.endsWith("#" + round)) {
                        spokeAt = SystemClock.elapsedRealtime();
                        if (replacing) {
                            cut();
                            main.removeCallbacks(cutAgain);
                            main.postDelayed(cutAgain, 400);
                        }
                        // Music comes straight back. Otherwise the speaker stays awake for the next side.
                        main.removeCallbacks(cool);
                        if (overMusic) letCool();
                        else main.postDelayed(cool, WARM_MS);
                    }
                }
                if (id.startsWith("last-stop")) stop("nothing more to read");
            }
        }).start();
    }

    private void speakSide(String intro) {
        Scripts.Said s = Scripts.get(context, card);
        if (s == null) return;  // its deck was just switched off
        replacing = false;
        heard(card, answerShown ? TapService.ANSWER : TapService.QUESTION);
        say(intro + (answerShown ? s.answer : s.question), false);
    }

    /**
     * Speaks "en:Hello|es+:Hola|p:300": parts in a language (its code; "+" is stressed), and pauses
     * in milliseconds. Replaces whatever is being said.
     */
    private void say(String script, boolean thenStop) {
        main.removeCallbacks(cutAgain);
        round++;
        if (ttsReady) tts.stop();
        if (Inputs.muted(context)) return;  // not a sound, and the music is left alone
        if (!takeFocus()) {
            log("quiet during a call");  // Replay reads the card afterwards
            return;
        }
        warmUp();
        CarDisplay.reading(context, true);
        if (!ttsReady) {
            waiting = script;
            waitingStop = thenStop;
            return;
        }
        if (replacing) cut();
        long lead = readyAt - SystemClock.elapsedRealtime();
        if (lead > 0) tts.playSilentUtterance(lead, TextToSpeech.QUEUE_ADD, "part");
        String[] parts = script.split("\\|");
        for (int i = 0; i < parts.length; i++) {
            String id = i < parts.length - 1 ? "part" : (thenStop ? "last-stop#" : "last#") + round;
            int colon = parts[i].indexOf(':');
            String kind = parts[i].substring(0, colon), text = parts[i].substring(colon + 1);
            if (kind.equals("p")) {
                tts.playSilentUtterance(Long.parseLong(text), TextToSpeech.QUEUE_ADD, id);
                continue;
            }
            boolean stress = kind.endsWith("+");
            if (stress) kind = kind.substring(0, kind.length() - 1);
            stress(stress);
            // Android refuses longer texts altogether.
            text = text.substring(0, Math.min(text.length(), TextToSpeech.getMaxSpeechInputLength()));
            if (kind.equals("mi") && !language(tts, kind)) {
                // No voice for it: a Spanish one has nearly the same vowels.
                kind = "es";
                text = likeSpanish(text);
            }
            if (!language(tts, kind)) {
                log("no " + new Locale(kind).getDisplayLanguage(Locale.ENGLISH) + " voice on this phone, so the one for your own language is used");
                if (!language(tts, Inputs.home(context))) language(tts, "en");
            }
            if (tts.speak(text, TextToSpeech.QUEUE_ADD, new Bundle(), id) == TextToSpeech.ERROR && !restarted) {
                // Android sometimes stops the speech engine in a long session: start it again, once.
                log("the voice had stopped, starting it again");
                restarted = true;
                tts.shutdown();
                startVoice();
                waiting = script;
                waitingStop = thenStop;
                return;
            }
        }
        restarted = false;
    }

    private boolean restarted;
    private boolean stressed;
    /** Counts what was said, to tell the end of the latest from that of one it replaced. */
    private int round;

    /** A stressed word is a little slower and higher. This works with every speech engine. */
    private void stress(boolean on) {
        if (on == stressed) return;
        stressed = on;
        // There is no way back to "the phone's own settings", so look those up.
        tts.setSpeechRate(own(Settings.Secure.TTS_DEFAULT_RATE) * (on ? 0.8f : 1));
        tts.setPitch(own(Settings.Secure.TTS_DEFAULT_PITCH) * (on ? 1.25f : 1));
    }

    private float own(String setting) {
        return Settings.Secure.getInt(context.getContentResolver(), setting, 100) / 100f;
    }

    // ---- AnkiDroid's own text-to-speech

    /** AnkiDroid is reading this side too, and this voice should replace that. */
    private boolean replacing;
    /**
     * TextToSpeech.QUEUE_DESTROY, which isn't in Android's documentation: like QUEUE_FLUSH, but also
     * drops what other apps have asked the speech engine to say. If a phone doesn't know it,
     * AnkiDroid's voice is heard as well. It doesn't stop recordings.
     */
    private static final int QUEUE_DESTROY = 2;

    private void cut() {
        if (tts != null && ttsReady) tts.playSilentUtterance(1, QUEUE_DESTROY, "cut");
    }

    /** AnkiDroid goes on to the next text-to-speech on the card when one is cut. */
    private final Runnable cutAgain = new Runnable() {
        @Override
        public void run() {
            synchronized (Pocket.this) {
                if (replacing) cut();
            }
        }
    };

    // ---- cars and Bluetooth speakers

    /**
     * Android Auto and Bluetooth speakers need a moment to wake up, and would swallow the first word.
     * So near-silence is played before speech, and on for a while so that the next side can start at
     * once. (Pauses made by the speech engine don't count: it plays nothing during those.)
     */
    private static final long WARM_MS = 30 * 1000;
    private static final int RATE = 44100;
    private AudioTrack silence;
    private boolean overMusic;
    private long readyAt, spokeAt;

    private void warmUp() {
        main.removeCallbacks(cool);
        int lead = Inputs.LEADS[Inputs.lead(context)];
        if (silence != null || lead == 0) return;
        long now = SystemClock.elapsedRealtime();
        readyAt = now - spokeAt < 3000 ? now : now + lead;
        try {
            short[] quiet = new short[RATE];  // one second, repeated
            // Not quite silent, as some speakers switch off when they get nothing at all.
            for (int i = 0; i < quiet.length; i++) quiet[i] = (short) (i / 50 % 2);
            silence = new AudioTrack.Builder().setAudioAttributes(attributes())
                    .setAudioFormat(new AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                    .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(quiet.length * 2).build();
            silence.write(quiet, 0, quiet.length);
            silence.setLoopPoints(0, quiet.length, -1);
            silence.play();
        } catch (RuntimeException e) {
            log("couldn't play silence before the voice: " + e);
        }
    }

    /** Ends the silence and gives the sound back to other apps. */
    private void letCool() {
        main.removeCallbacks(cool);
        if (silence != null) {
            try {
                silence.release();
            } catch (RuntimeException ignored) {
                // nothing to do
            }
        }
        silence = null;
        dropFocus();
    }

    private final Runnable cool = new Runnable() {
        @Override
        public void run() {
            synchronized (Pocket.this) {
                letCool();
            }
        }
    };

    /** Text in "mi" spelled so that a Spanish voice says it about right. */
    static String likeSpanish(String s) {
        return s.toLowerCase(Locale.ROOT).replace("wh", "f").replace("h", "j").replace("w", "u")
                .replace('ā', 'a').replace('ē', 'e').replace('ī', 'i').replace('ō', 'o').replace('ū', 'u');
    }

    /** Whether Spanish is read with Spain's accent (gracias with a "th") or Latin America's. */
    static volatile boolean spain = true;

    /**
     * Picks a voice for "en", "es", "mi" or another language code. English is the phone's own if it
     * is set to English. For Spanish, a voice from the right side of the ocean comes first, even if
     * the phone would rather use another.
     */
    static boolean language(TextToSpeech tts, String kind) {
        if (kind.equals("es")) {
            String[] lands = spain ? new String[] {"ES"} : new String[] {"US", "MX", "419"};
            for (String land : lands) {
                if (tts.setLanguage(new Locale("es", land)) >= TextToSpeech.LANG_COUNTRY_AVAILABLE) return true;
            }
            for (String land : lands) if (voiceFrom(tts, land)) return true;
            return tts.setLanguage(new Locale("es")) >= TextToSpeech.LANG_AVAILABLE;
        }
        Locale[] tries;
        if (kind.equals("mi")) {
            tries = new Locale[] {new Locale("mi")};
        } else if (kind.equals("en")) {
            Locale own = Locale.getDefault();
            tries = own.getLanguage().equals("en") ? new Locale[] {own, Locale.UK, Locale.US}
                    : new Locale[] {Locale.UK, Locale.US};
        } else {
            Locale own = Locale.getDefault();  // Austrian German before German, on an Austrian phone
            tries = new Locale[] {own.getLanguage().equals(new Locale(kind).getLanguage()) ? own : new Locale(kind), new Locale(kind)};
        }
        for (Locale l : tries) if (tts.setLanguage(l) >= TextToSpeech.LANG_AVAILABLE) return true;
        return false;
    }

    private static boolean voiceFrom(TextToSpeech tts, String land) {
        try {
            Set<Voice> all = tts.getVoices();
            if (all == null) return false;
            for (Voice v : all) {
                boolean here = v.getFeatures() == null || !v.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED);
                if (here && v.getLocale().getLanguage().equals("es") && v.getLocale().getCountry().equals(land)
                        && tts.setVoice(v) == TextToSpeech.SUCCESS) return true;
            }
        } catch (RuntimeException ignored) {
            // some speech engines have no list of voices
        }
        return false;
    }

    /** The country of the Spanish voice in use, such as "ES", or "" if the engine doesn't say. */
    static String accent(TextToSpeech tts) {
        try {
            Voice v = tts.getVoice();
            return v == null ? "" : v.getLocale().getCountry();
        } catch (RuntimeException e) {
            return "";
        }
    }

    private static AudioAttributes attributes() {
        return new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build();
    }

    /** Turns music down while a card is read. */
    private boolean takeFocus() {
        if (focus != null && !focusLost) return true;
        AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        overMusic = silence == null && am.isMusicActive();
        focusLost = false;
        // Asking for quieter music when there is none can leave Android Auto silent, so ask for all of it.
        focus = new AudioFocusRequest.Builder(overMusic ? AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
                : AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(attributes())
                .setOnAudioFocusChangeListener(new AudioManager.OnAudioFocusChangeListener() {
                    @Override
                    public void onAudioFocusChange(int change) {
                        // Another app started playing for good, so ask again next time.
                        if (change == AudioManager.AUDIOFOCUS_LOSS) focusLost = true;
                        if (change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) main.postDelayed(hushForCall, 300);
                    }
                }).build();
        if (am.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_FAILED) return true;
        focus = null;
        return false;
    }

    /** The phone rings while a card is read: stops. Other short sounds don't stop it. */
    private final Runnable hushForCall = new Runnable() {
        @Override
        public void run() {
            synchronized (Pocket.this) {
                AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
                if (am.getMode() == AudioManager.MODE_NORMAL) return;
                log("quiet during a call");
                later = null;
                waiting = null;
                if (tts != null) tts.stop();
                letCool();
            }
        }
    };

    private void dropFocus() {
        if (focus == null) return;
        ((AudioManager) context.getSystemService(Context.AUDIO_SERVICE)).abandonAudioFocusRequest(focus);
        focus = null;
    }

    private void log(String s) {
        Remote.log(context, "Reading aloud: " + s);
    }
}
