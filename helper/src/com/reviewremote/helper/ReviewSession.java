package com.reviewremote.helper;

import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.speech.tts.TextToSpeech;

import java.util.ArrayList;
import java.util.List;

/**
 * The review that is going on: which card is up, who shows it, and what is read aloud. There are two ways:
 *
 * - On AnkiDroid's screen ("tap mode"). AnkiDroid is in charge: presses go to its buttons through {@link AnkiScreen},
 *   because the API can't show an answer, and this only follows along and reads out what it shows.
 * - By ear, with the phone's screen off or the phone in use for something else ("isActive" here). AnkiDroid's buttons
 *   can't be pressed then, so this goes through the cards with {@link AnkiApi}: it asks for the card on top, reads it,
 *   and sends the grade back. AnkiDroid keeps the same deck and card, and refreshes its open review screen after each
 *   grade, so it is up to date when the phone is unlocked. Without Accessibility this is the only way.
 *
 * Presses must never grade the wrong card. AnkiDroid only takes a grade for the card on top, so a grade is never sent
 * for a card that was read a while ago without looking again.
 *
 * The API has no undo, so the last grade is held back until the next card is flipped, or the review ends. Undo simply
 * drops the held grade.
 *
 * Only cards in decks that are switched on (see {@link DeckChoices}) are read or graded by ear. What is said comes from
 * the card's own text (see {@link SpokenCards}).
 *
 * There is one of these for the whole app, as Android starts the app's services by itself, in any order. The static
 * methods are for those; the state is under the object's lock, and the volatile parts of it are also read without.
 */
final class ReviewSession {
    /** An answer of {@link #press}: AnkiDroid's screen should take the press. Not a {@link Status}. */
    static final int NOT_IN_CHARGE = -1;
    static final String LOG_NAME = "Reading aloud: ";

    /** Stop by itself after this long without a press, so a forgotten review doesn't drain the battery. */
    private static final long IDLE_MS = 3 * 60 * 1000;
    /** A watch press that worked this recently shows that a review is going on. */
    private static final long RECENT_TAP_MS = 10 * 60 * 1000;
    /** Longest time recorded for one card. */
    private static final long MOST_TIME_MS = 60 * 1000;
    /** How long after an Undo that read the card again a second one goes back a card. */
    private static final long UNDO_AGAIN_MS = 10 * 1000;
    /** For AnkiDroid's screen to catch up with a grade that came through the API. */
    private static final long CATCH_UP_MS = 1000;
    /** Heard this recently, a side isn't read again when the screen goes off, or on. */
    private static final long HEARD_BEFORE_LOCK_MS = 5 * 60 * 1000, HEARD_BEFORE_UNLOCK_MS = 60 * 1000;

    private static ReviewSession instance;

    /** What happened the last time the screen went off, and with the last press: for the troubleshooting screen. */
    private static volatile String lastStart = "The screen hasn't gone off since this app started.";
    private static volatile String lastPress = "No watch press since this app started.";

    private final Context context;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final CardFeed feed;
    private final Speaker speaker;
    /** Only says why a review by ear can't start. */
    private TextToSpeech explainer;
    private volatile String problem = "";
    private PowerManager.WakeLock wakeLock;

    // ---- by ear

    private volatile boolean isActive;
    /**
     * The review is on the watch while the phone is in use for something else (started from the watch, or the phone was
     * unlocked during it). It stays so, even after a pause, until AnkiDroid's review screen is opened: then that screen
     * takes over, so a card is never graded from both sides.
     */
    private volatile boolean leavesPhoneFree;
    private CardId card;
    private boolean isAnswerUp;
    private long questionUpAt;

    private CardId heldCard;
    private int heldGrade;
    private long heldTime;

    /** When Undo last read the card again, or 0. See Settings.undoRereads. */
    private long undoReadAt;

    // ---- on AnkiDroid's screen

    /** The card and side last seen on AnkiDroid's screen. Also where a review by ear stopped, to go on from there. */
    private volatile CardId seenCard;
    private volatile Side seenSide = Side.NONE;
    /** Something other than "Show answer" was pressed since then, so the card may have changed. */
    private volatile boolean mayHaveMoved;
    /** Show answer was pressed after a grade whose next question hasn't been read yet. */
    private volatile boolean isFlippedAlready;
    private int looksForNextCard;
    private volatile long lookDueAt;
    /** Reviewing by ear has just ended, and AnkiDroid's screen may show what was heard a moment ago. */
    private boolean isJustBack;
    /** The action the watch just did on AnkiDroid's screen, to say before the next card. */
    private volatile String actionOnScreen;
    private volatile long actionOnScreenAt;

    // ---- both

    /** The side last read aloud, so that turning the screen off or on doesn't repeat it. */
    private CardId heardCard;
    private Side heardSide = Side.NONE;
    private long heardAt;
    /** To say once the card's own recording is over. */
    private String afterRecording;
    private int waitsForRecording;

    private ReviewSession(Context context) {
        this.context = context;
        feed = new CardFeed(context);
        speaker = new Speaker(context, this, new Speaker.Listener() {
            @Override
            public void onLastSaid() {
                stop("nothing more to read");
            }

            @Override
            public void onNoVoice() {
                cannotStart("the phone's text-to-speech voice didn't start");
            }

            @Override
            public void onCall() {
                synchronized (ReviewSession.this) {
                    afterRecording = null;
                }
            }
        });
    }

    /**
     * Starts listening for the screen going off. Called when tap mode is switched on, and when the watch first talks to
     * this app, so that it works without tap mode too. It goes on when tap mode is switched off.
     */
    static synchronized void attach(Context c) {
        if (instance != null) return;
        Context app = c.getApplicationContext();
        instance = new ReviewSession(app);
        IntentFilter filter = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_USER_PRESENT);
        filter.addAction(AudioManager.ACTION_AUDIO_BECOMING_NOISY);
        app.registerReceiver(instance.phoneEvents, filter);
    }

    private static synchronized ReviewSession get() {
        return instance;
    }

    private void log(String line) {
        EventLog.add(context, LOG_NAME + line);
    }

    /** AnkiDroid's API can take a moment, so stay off the main thread. */
    private void inBackground(final Runnable task) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    task.run();
                } catch (RuntimeException e) {
                    log("AnkiDroid didn't answer: " + e);
                }
            }
        }).start();
    }

    // ------------------------------------------------------------------ for the rest of the app

    /**
     * Offers a watch press to the review by ear. Returns NOT_IN_CHARGE if the phone is in use, so that AnkiDroid's own
     * button should be pressed; else a {@link Status}.
     */
    static int press(String action) {
        ReviewSession session = get();
        return session == null ? NOT_IN_CHARGE : session.pressed(action);
    }

    /** Whether a review by ear is going on. */
    static boolean isRunning() {
        ReviewSession session = get();
        return session != null && session.isActive;
    }

    /** Whether the review is on the watch with the phone in use for something else. */
    static boolean isPhoneFree() {
        ReviewSession session = get();
        return session != null && session.leavesPhoneFree;
    }

    static boolean isPhoneLocked() {
        ReviewSession session = get();
        return session != null && session.isScreenOff();
    }

    static boolean isSpeaking() {
        ReviewSession session = get();
        return session != null && session.speaker.isSpeaking();
    }

    /** Why a review by ear last didn't start. */
    static String problem() {
        ReviewSession session = get();
        return session == null ? "tap mode is off" : session.problem;
    }

    /** What happened with the screen off and with the last press, for the troubleshooting screen. */
    static String history() {
        return lastStart + "\n" + lastPress;
    }

    /** Opens the deck in AnkiDroid's API and reads its first card, without AnkiDroid's screen. */
    static boolean startDeck(long deck, boolean leavesPhoneFree) {
        ReviewSession session = get();
        return session != null && session.startOther(deck, leavesPhoneFree);
    }

    /** A deck is about to open on the phone: whatever went on on the watch stops first. */
    static void handOver(String reason) {
        ReviewSession session = get();
        if (session != null && (session.isActive || session.leavesPhoneFree)) session.backToScreen(reason);
    }

    /** Sends the grade held back for Undo, if any, so that it isn't lost. */
    static void sendHeldGradeNow() {
        ReviewSession session = get();
        if (session == null) return;
        synchronized (session) {
            session.sendHeldGrade();
        }
    }

    /** Pause in the car, or the voice was switched off: stops reading. The next watch press, or play, reads on. */
    static void hush() {
        ReviewSession session = get();
        if (session == null) return;
        synchronized (session) {
            session.afterRecording = null;
            session.speaker.hush();
        }
    }

    /** Play in the car: reads the side that is up once more. False if there is no review to go on with. */
    static boolean carryOn() {
        ReviewSession session = get();
        if (session == null) return false;
        synchronized (session) {
            if (session.isActive) {
                if (session.card == null) return false;
                session.stayAwake();
                session.readCard("");
                return true;
            }
            if (!session.isScreenOff()) return session.readSeenAgain();
            // Android Auto may press play by itself when the car starts: only go on with a review.
            return (RemoteState.isOpen() || TapService.isReviewOpen()) && session.start(true);
        }
    }

    // ------------------------------------------------------------------ the phone's screen goes off and on

    private final BroadcastReceiver phoneEvents = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent intent) {
            final String event = intent.getAction();
            inBackground(new Runnable() {
                @Override
                public void run() {
                    phoneEvent(event);
                }
            });
        }
    };

    private void phoneEvent(String event) {
        switch (event) {
            case AudioManager.ACTION_AUDIO_BECOMING_NOISY:
                // Headphones came out: don't finish the card through the phone's speaker.
                synchronized (this) {
                    afterRecording = null;
                    speaker.hush();
                }
                break;
            case Intent.ACTION_SCREEN_OFF:
                // Only when the remote is open on the watch: otherwise nobody could grade the card.
                if (TapService.isClosedBeforeLock()) cannotStart("AnkiDroid had been closed");
                else if (!RemoteState.isOpen()) cannotStart("the remote wasn't open on the watch");
                else start(false);
                break;
            case Intent.ACTION_USER_PRESENT:
                unlocked("phone unlocked");
                break;
            case Intent.ACTION_SCREEN_ON:
                // The lock screen lighting up (a notification, a bump in the pocket) doesn't count.
                if (isKeyguardUp()) TapService.watchForLeaving();
                else unlocked("screen turned on");
                break;
            default:
        }
    }

    private boolean isKeyguardUp() {
        KeyguardManager keyguard = (KeyguardManager) context.getSystemService(Context.KEYGUARD_SERVICE);
        return keyguard != null && keyguard.isKeyguardLocked();
    }

    private boolean isScreenOff() {
        PowerManager power = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
        return !power.isInteractive() || isKeyguardUp();
    }

    /** The phone is in use again during a review on the watch: carry on there, or hand over (a setting). */
    private void unlocked(String reason) {
        if (!TapService.isOn()) return;  // without tap mode there's no other way to go on: carry on by ear
        TapService.watchForLeaving();
        synchronized (this) {
            if ((isActive || leavesPhoneFree) && Settings.unlockKeepsWatch(context)) {
                leavesPhoneFree = true;
                log(reason + ": carrying on on the watch until AnkiDroid's review screen is opened");
                // If AnkiDroid's review was what came up, it takes over.
                main.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        reviewScreenShown();
                    }
                }, 1000);
                return;
            }
        }
        backToScreen(reason);
        lookIn(CATCH_UP_MS - 200);
    }

    /** AnkiDroid's review screen is on the unlocked phone: it takes over from a review on the watch. */
    static void reviewScreenShown() {
        final ReviewSession session = get();
        if (session == null || !session.leavesPhoneFree || !TapService.isReviewInFront()) return;
        session.inBackground(new Runnable() {
            @Override
            public void run() {
                session.backToScreen("AnkiDroid's review screen was opened");
                session.lookIn(CATCH_UP_MS - 200);
            }
        });
    }

    /** The phone is in use again, so AnkiDroid's screen decides what is read from here on. */
    private synchronized void backToScreen(String reason) {
        boolean wasActive = isActive;
        leavesPhoneFree = false;
        stop(reason);
        if (wasActive) {
            isJustBack = true;
            TapService.holdPresses(CATCH_UP_MS);
        }
        forgetSeen();
    }

    private void forgetSeen() {
        seenCard = null;
        seenSide = Side.NONE;
    }

    // ------------------------------------------------------------------ by ear: starting and stopping

    private boolean cannotStart(String reason) {
        problem = reason;
        lastStart = "It stayed quiet: " + reason + ".";
        log("stayed quiet, " + reason);
        return false;
    }

    /** Why the deck that is open in AnkiDroid can't be read aloud, or null if it can. */
    static String deckProblem(Context c) {
        try {
            List<CardId> top = AnkiApi.topCards(c, 1);
            if (top.isEmpty()) return "the last deck opened in AnkiDroid has no cards due";
            if (!isForEar(c, top.get(0))) return "the last deck opened in AnkiDroid is neither read aloud nor ticked for the watch";
        } catch (RuntimeException e) {
            return "AnkiDroid didn't give its cards (" + e + ")";
        }
        return null;
    }

    /** Whether a card may be gone through without AnkiDroid's screen: it is read aloud, or its deck is ticked for the watch. */
    private static boolean isForEar(Context c, CardId card) {
        return SpokenCards.get(c, card) != null || SpokenCards.isWatchOnly(c, card);
    }

    private synchronized boolean startOther(long deck, boolean leavesPhoneFree) {
        stop("another deck was chosen on the watch");
        this.leavesPhoneFree = leavesPhoneFree;
        if (!AnkiApi.isAllowed(context)) return cannotStart("this app isn't allowed to use AnkiDroid's cards yet");
        if (!AnkiApi.selectDeck(context, deck)) return cannotStart("AnkiDroid didn't open the deck");
        forgetSeen();
        return start(true);
    }

    /** Starts reading, unless something is missing. isAskedFor: a watch button was pressed. */
    private synchronized boolean start(boolean isAskedFor) {
        if (isActive) return true;
        if (!isScreenOff() && TapService.isOn() && !leavesPhoneFree) return cannotStart("the phone was in use again");  // off and straight on again
        if (!Settings.carriesOnLocked(context)) return cannotStart("it is switched off in this app");
        if (!isAskedFor && WatchPresses.sinceLastTap() >= RECENT_TAP_MS && TapService.isOnOtherAnkiScreen()) {
            return cannotStart("AnkiDroid wasn't on its review screen");
        }
        if (!AnkiApi.isAllowed(context)) return cannotStart("this app isn't allowed to use AnkiDroid's cards yet");
        String problem = deckProblem(context);
        if (problem != null) return cannotStart(problem);
        List<CardId> top = topCards(1);
        if (top.isEmpty()) return cannotStart("AnkiDroid had no card to read");

        isActive = true;
        if (explainer != null) explainer.shutdown();
        explainer = null;
        heldCard = null;
        PowerManager power = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
        wakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ReviewRemote:pocket");
        wakeLock.setReferenceCounted(false);
        main.removeCallbacks(releaseVoice);
        speaker.start();
        lastStart = "It started and read a card.";
        WatchUpdates.reviewMayHaveChanged(context);
        WatchUpdates.sendCounts(context, 0);
        log("screen off, carrying on by ear");

        // If the answer was already showing, carry on from there.
        CardId first = top.get(0);
        boolean isAnswer = seenSide == Side.ANSWER && !mayHaveMoved && first.equals(seenCard);
        String rest = afterRecording;
        afterRecording = null;
        boolean wasJustHeard = first.equals(heardCard) && heardSide == Side.of(isAnswer)
                && SystemClock.elapsedRealtime() - heardAt < HEARD_BEFORE_LOCK_MS;
        putUp(first, isAnswer);
        if (isAskedFor || !wasJustHeard) readCard("");
        else if (rest != null) speaker.say(rest, false);  // still waiting for the card's own recording
        return true;
    }

    private synchronized void stop(String reason) {
        if (!isActive) return;
        sendHeldGrade();
        isActive = false;
        // Remembered, so that a press after a pause carries on from the same side.
        seenCard = card;
        seenSide = card == null ? Side.NONE : Side.of(isAnswerUp);
        mayHaveMoved = false;
        card = null;
        main.removeCallbacks(stopIfIdle);
        speaker.release();
        if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        log("stopped, " + reason);
        WatchUpdates.reviewMayHaveChanged(context);
        CarDisplay.reading(context, false);
    }

    private final Runnable stopIfIdle = new Runnable() {
        @Override
        public void run() {
            inBackground(new Runnable() {
                @Override
                public void run() {
                    synchronized (ReviewSession.this) {
                        if (isActive && speaker.isSpeaking()) {
                            stayAwake();  // a long card
                            return;
                        }
                    }
                    stop("no presses for a while; press a button to carry on");
                }
            });
        }
    };

    /** Keeps the phone awake (screen still off) until the idle time runs out. */
    private void stayAwake() {
        wakeLock.acquire(IDLE_MS + 30 * 1000);
        main.removeCallbacks(stopIfIdle);
        main.postDelayed(stopIfIdle, IDLE_MS);
    }

    /** One spoken line saying why a review by ear can't start. */
    private void explain() {
        if (Settings.isMuted(context)) return;
        final String text = "Reading aloud can't start, because " + problem + ".";
        PowerManager power = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
        power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ReviewRemote:explain").acquire(15 * 1000);
        if (explainer != null) explainer.shutdown();
        explainer = new TextToSpeech(context, new TextToSpeech.OnInitListener() {
            @Override
            public void onInit(int status) {
                synchronized (ReviewSession.this) {
                    if (status != TextToSpeech.SUCCESS || explainer == null || isActive) return;
                    Voices.use(context, explainer, "en");
                    explainer.speak(text, TextToSpeech.QUEUE_ADD, new Bundle(), "explain");
                }
            }
        });
    }

    // ------------------------------------------------------------------ by ear: presses

    private synchronized int pressed(String action) {
        if (!isActive) return pressedWhileStopped(action);
        if (leavesPhoneFree && !isScreenOff() && TapService.isReviewInFront()) {
            // AnkiDroid's review screen is up after all: it takes this press, and the rest.
            backToScreen("AnkiDroid's review screen was open");
            return NOT_IN_CHARGE;
        }
        stayAwake();
        try {
            int status = act(action);
            WatchUpdates.sendCounts(context, 0);
            return status;
        } catch (RuntimeException e) {
            log("AnkiDroid didn't answer: " + e);
            return Status.NOT_BY_EAR;
        }
    }

    private int pressedWhileStopped(String action) {
        boolean isOnWatch = leavesPhoneFree && !TapService.isReviewInFront();
        if (!isScreenOff() && TapService.isOn() && !isOnWatch) {
            if (action.equals(Actions.REPLAY) && readSeenAgain()) return Status.READY;
            lastPress = "The last watch press came while the phone was unlocked, so it went to AnkiDroid's screen.";
            return NOT_IN_CHARGE;
        }
        if (!Settings.carriesOnLocked(context)) return NOT_IN_CHARGE;
        lastPress = "The last watch press came with the screen off or locked.";
        // Stopped after being idle, or didn't start by itself: a press with the screen off is a clear request to carry on.
        if (start(true)) return Status.READY;
        // Tapping the screen can't work now either, so say what is missing.
        explain();
        return Status.NOT_BY_EAR;
    }

    private int act(String action) {
        if (Actions.isScroll(action)) return Status.READY;
        boolean isUndo = action.equals(Actions.UNDO);
        if (card == null && !(isUndo && heldCard != null)) {
            // The cards had run out, but a learning card may have come due since.
            goOn(topCards(1), "");
            return Status.READY;
        }
        if (action.equals(Actions.REPLAY)) {
            readCard("");
            return Status.READY;
        }
        if (isUndo) return undo();
        undoReadAt = 0;
        if (action.equals(Actions.BURY_CARD) || action.equals(Actions.SUSPEND_CARD)) {
            sendHeldGrade();
            if (action.equals(Actions.BURY_CARD)) AnkiApi.bury(context, card);
            else AnkiApi.suspend(context, card);
            goOn(topCards(1), saidDone(action));
            return Status.READY;
        }
        int grade = Actions.grade(action);
        if (grade == 0 && !action.equals(Actions.SHOW_ANSWER)) {
            speaker.say("en:That needs the screen on.", false);
            return Status.NOT_BY_EAR;
        }
        if (!isAnswerUp) {  // as with AnkiDroid's own grade keys, a grade first shows the answer
            flip();
            return Status.READY;
        }
        if (grade == 0) return Status.NOT_BY_EAR;  // "Show answer" when it's already showing
        grade(grade, saidDone(action));
        return Status.READY;
    }

    /** Holds this grade, and moves on to the card after it. */
    private void grade(int grade, String intro) {
        heldCard = card;
        heldGrade = grade;
        heldTime = Math.min(SystemClock.elapsedRealtime() - questionUpAt, MOST_TIME_MS);
        List<CardId> after = new ArrayList<>();
        for (CardId next : topCards(2)) if (!next.equals(heldCard)) after.add(next);
        if (after.isEmpty()) {
            // Last card for now: the grade decides whether it comes back, so send it straight away.
            sendHeldGrade();
            after = topCards(1);
        }
        goOn(after, intro);
    }

    private int undo() {
        long now = SystemClock.elapsedRealtime();
        if (Settings.undoRereads(context) && card != null) {
            boolean isSoonAfterFirst = undoReadAt != 0 && (now - undoReadAt < UNDO_AGAIN_MS || speaker.isSpeaking());
            if (!isSoonAfterFirst) {
                undoReadAt = now;
                readCard("");
                return Status.READY;
            }
        }
        boolean isSecond = undoReadAt != 0;
        undoReadAt = 0;
        if (heldCard == null) {
            speaker.say("en:Nothing to undo.", false);
            return Status.NOTHING_TO_UNDO;
        }
        // Back to that card's question, as AnkiDroid's own Undo does: the next press shows the answer.
        CardId last = heldCard;
        heldCard = null;
        putUp(last, false);
        // After a first Undo that read the card again, say clearly that this one went back.
        readCard(isSecond ? "en:Back one card.|p:200|" : saidDone(Actions.UNDO));
        return Status.READY;
    }

    /** What was just done, to say before the next card, if that setting is on. */
    private String saidDone(String action) {
        if (!Settings.saysActions(context)) return "";
        String done = action.equals(Actions.UNDO) ? "Undone" : action.equals(Actions.BURY_CARD) ? "Buried"
                : action.equals(Actions.SUSPEND_CARD) ? "Suspended" : action;
        return "en:" + done + ".|p:200|";
    }

    private void flip() {
        if (heldCard != null) {
            sendHeldGrade();
            // Grading can change what's on top (it can bury the reverse of the same card), and AnkiDroid only accepts a
            // grade for the top card.
            List<CardId> top = topCards(1);
            if (top.isEmpty() || !top.get(0).equals(card)) {
                goOn(top, "en:Different card.|");
                return;
            }
        }
        isAnswerUp = true;
        show(card, true);
        readCard("");
    }

    /** Goes on to the first of these cards, or says why it can't. */
    private void goOn(List<CardId> cards, String intro) {
        card = null;  // the last card is done: another press must not grade it again
        if (cards.isEmpty()) {
            show(null, false);
            speaker.say(intro + "en:That's all the cards for now.", true);
        } else if (!isForEar(context, cards.get(0))) {
            sendHeldGrade();
            speaker.say(intro + "en:The next card's deck isn't read aloud or ticked for the watch. Turn the screen on to carry on.", true);
        } else {
            putUp(cards.get(0), false);
            readCard(intro);
        }
    }

    private void putUp(CardId next, boolean isAnswer) {
        card = next;
        isAnswerUp = isAnswer;
        questionUpAt = SystemClock.elapsedRealtime();
        stayAwake();
        show(next, isAnswer);
    }

    private void readCard(String intro) {
        SpokenCards.SpokenCard spoken = SpokenCards.get(context, card);
        if (spoken == null) return;  // its deck was just switched off
        speaker.setReplacesAnkiDroid(false);
        heard(card, Side.of(isAnswerUp));
        speaker.say(intro + (isAnswerUp ? spoken.answer : spoken.question), false);
    }

    private void heard(CardId card, Side side) {
        heardCard = card;
        heardSide = side;
        heardAt = SystemClock.elapsedRealtime();
    }

    /** The next cards due in the deck that is open in AnkiDroid. None if AnkiDroid doesn't answer. */
    private List<CardId> topCards(int limit) {
        try {
            return AnkiApi.topCards(context, limit);
        } catch (RuntimeException e) {
            log("couldn't get cards from AnkiDroid: " + e);
            return new ArrayList<>();
        }
    }

    private void sendHeldGrade() {
        if (heldCard == null) return;
        CardId graded = heldCard;
        heldCard = null;
        try {
            if (!AnkiApi.grade(context, graded, heldGrade, heldTime)) log("AnkiDroid didn't take the grade");
        } catch (RuntimeException e) {
            log("couldn't send the grade to AnkiDroid: " + e);
        }
    }

    // ------------------------------------------------------------------ following AnkiDroid's screen

    /** A watch press worked on AnkiDroid's screen, and did more than show the answer. */
    static void pressedOnScreen(String action) {
        ReviewSession session = get();
        boolean isSaid = Actions.grade(action) != 0 || action.equals(Actions.UNDO) || action.equals(Actions.BURY_CARD)
                || action.equals(Actions.SUSPEND_CARD);
        if (session == null || !isSaid) return;
        session.actionOnScreen = action;
        session.actionOnScreenAt = SystemClock.elapsedRealtime();
    }

    /** A button was pressed on AnkiDroid's screen, by the watch or by a finger. */
    static void clickedOnScreen(boolean onlyFlipped) {
        ReviewSession session = get();
        if (session == null) return;
        if (onlyFlipped) session.isFlippedAlready = session.mayHaveMoved;
        else session.mayHaveMoved = true;
        session.lookIn(250);
    }

    /** AnkiDroid's screen changed: check soon whether there is something new to read. */
    static void screenChanged() {
        ReviewSession session = get();
        if (session != null) session.lookIn(250);
    }

    /** AnkiDroid went to another of its screens, so the next card is a fresh start. */
    static void screenOpened() {
        ReviewSession session = get();
        if (session == null) return;
        session.forgetSeen();
        session.isFlippedAlready = false;
        session.feed.forgetWatch();
        DeckNames.forget();  // they may have been changed
        session.lookIn(400);
    }

    /** Looks at AnkiDroid's screen once it has settled, if anything here needs to know. */
    private void lookIn(long milliseconds) {
        boolean showsCards = RemoteState.isOpen() && Settings.showsCardsOnWatch(context) || Settings.carMode(context) != CarDisplay.OFF;
        if (!Settings.readsOnScreen(context) && !showsCards || !AnkiApi.isAllowed(context)) return;
        long now = SystemClock.elapsedRealtime();
        // Wait for the screen to settle, but not for ever if it keeps changing.
        if (lookDueAt > now && lookDueAt <= now + milliseconds) return;
        lookDueAt = now + milliseconds;
        main.removeCallbacks(look);
        main.postDelayed(look, milliseconds);
    }

    private final Runnable look = new Runnable() {
        @Override
        public void run() {
            lookDueAt = 0;
            inBackground(new Runnable() {
                @Override
                public void run() {
                    followScreen();
                }
            });
        }
    };

    /** Shows and reads the side AnkiDroid is showing, if it is new. When unsure it stays quiet. */
    private synchronized void followScreen() {
        if (isActive || isScreenOff()) return;
        Side side = TapService.side();
        if (side == Side.NONE || side == seenSide && !mayHaveMoved) return;
        CardId card = seenCard;
        // The API only tells which card is due next, and that can change while a card is on screen (a learning card
        // comes due), so an answer is only read for the card whose question was seen.
        boolean isAnswerToSeen = side == Side.ANSWER && seenSide == Side.QUESTION && !mayHaveMoved;
        if (!isAnswerToSeen) {
            List<CardId> top = AnkiApi.topCards(context, 1);
            card = top.isEmpty() ? null : top.get(0);
            boolean isSame = card != null && card.equals(seenCard);
            if (side == Side.ANSWER && seenSide != Side.NONE && !isSame && (!isFlippedAlready || card == null)) {
                // The grade is in, but the next question isn't on screen yet: look again, as reading now would give its
                // answer away. (Unless the next card was flipped already.)
                if (looksForNextCard++ < 4) lookIn(500);
                return;
            }
            if (side == seenSide && isSame) return;  // a slow grade or undo still shows up as a screen change
        }
        looksForNextCard = 0;
        mayHaveMoved = false;
        isFlippedAlready = false;
        seenCard = card;
        seenSide = side;
        show(card, side == Side.ANSWER);
        boolean wasJustBack = isJustBack;
        isJustBack = false;
        if (!Settings.readsOnScreen(context)) return;
        if (card == null || SpokenCards.get(context, card) == null) {
            speaker.hush();
            return;
        }
        // After unlocking, the phone may show what was heard a moment ago.
        boolean isRepeat = wasJustBack && card.equals(heardCard) && side.compareTo(heardSide) <= 0
                && SystemClock.elapsedRealtime() - heardAt < HEARD_BEFORE_UNLOCK_MS;
        if (!isRepeat) readSeen();
    }

    private void readSeen() {
        SpokenCards.SpokenCard spoken = SpokenCards.get(context, seenCard);
        boolean isAnswer = seenSide == Side.ANSWER;
        String text = isAnswer ? spoken.answer : spoken.question;
        heard(seenCard, seenSide);
        String action = actionOnScreen;
        actionOnScreen = null;
        main.removeCallbacks(readAfterRecording);
        main.removeCallbacks(releaseVoice);
        main.postDelayed(releaseVoice, IDLE_MS);
        speaker.start();
        boolean hasSound = isAnswer ? spoken.hasAnswerSound : spoken.hasQuestionSound;
        boolean replacesSound = hasSound && spoken.isSoundSpeech && Settings.usesOwnVoice(context);
        speaker.setReplacesAnkiDroid(replacesSound);
        afterRecording = null;
        if (hasSound && !replacesSound) {
            // AnkiDroid is playing the card's own recording: say only what isn't in it, afterwards.
            speaker.hush();  // also our own silence, which would look like a recording that never ends
            afterRecording = withoutRecorded(text, Settings.homeLanguage(context));
            waitsForRecording = 0;
            if (afterRecording != null) main.postDelayed(readAfterRecording, 700);
            return;
        }
        boolean isFresh = action != null && SystemClock.elapsedRealtime() - actionOnScreenAt < 4000;
        speaker.say((isFresh ? saidDone(action) : "") + text, false);
    }

    private boolean readSeenAgain() {
        if (!Settings.readsOnScreen(context) || seenCard == null || SpokenCards.get(context, seenCard) == null) return false;
        readSeen();
        return true;
    }

    private final Runnable readAfterRecording = new Runnable() {
        @Override
        public void run() {
            synchronized (ReviewSession.this) {
                if (isActive || afterRecording == null) return;
                AudioManager audio = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
                // Your own music counts too, so don't wait for ever.
                if (audio.isMusicActive() && waitsForRecording++ < 8) {
                    main.postDelayed(this, 400);
                    return;
                }
                speaker.heardOther();
                speaker.say(afterRecording, false);
                afterRecording = null;
            }
        }
    };

    /**
     * A recording on a card is nearly always the foreign text, so what is left is the user's own language. Returns null
     * if that is nothing, or if there is no foreign text.
     */
    static String withoutRecorded(String text, String home) {
        List<String> own = new ArrayList<>();
        boolean hasForeign = false;
        for (String part : text.split("\\|")) {
            if (part.startsWith(home + ":") || part.startsWith(home + "+:")) own.add(part);
            else if (!part.startsWith("p:")) hasForeign = true;
        }
        return hasForeign && !own.isEmpty() ? String.join("|p:300|", own) : null;
    }

    /** Lets go of the voice when nothing has been read for a while. */
    private final Runnable releaseVoice = new Runnable() {
        @Override
        public void run() {
            synchronized (ReviewSession.this) {
                if (!isActive) speaker.release();
            }
        }
    };

    // ------------------------------------------------------------------ the card on the watch and in the car

    private void show(CardId card, boolean isAnswer) {
        // A deck ticked for the watch only has no other way to be seen with the phone locked.
        boolean isOnlyWay = isActive && card != null && SpokenCards.isWatchOnly(context, card);
        feed.show(card, isAnswer, Settings.showsCardsOnWatch(context) || isOnlyWay);
    }

    /** The remote was opened, so it doesn't have the card yet. */
    static void showOnWatchAgain() {
        ReviewSession session = get();
        if (session == null || !Settings.showsCardsOnWatch(session.context)) return;
        session.feed.forgetWatch();
        session.showUpCard();
    }

    /** Android Auto has just connected, or its setting was changed. */
    static void showInCarAgain() {
        final ReviewSession session = get();
        if (session == null) return;
        session.feed.forgetCar();
        session.feed.run(new Runnable() {
            @Override
            public void run() {
                session.showUpCard();
            }
        });
    }

    /** Shows the card of the review that is going on, if there is one. */
    private synchronized void showUpCard() {
        if (!AnkiApi.isAllowed(context) || !TapService.isReviewOpen()) return;
        if (isActive) {
            show(card, isAnswerUp);
            return;
        }
        Side side = sideUp();
        CardId card = side == Side.NONE ? null : cardOnScreen(side);
        if (card != null) show(card, side == Side.ANSWER);
    }

    private Side sideUp() {
        return isScreenOff() ? seenSide : TapService.side();
    }

    /** The card that AnkiDroid is showing this side of, or null. */
    private CardId cardOnScreen(Side side) {
        if (seenCard != null && seenSide == side && !mayHaveMoved) return seenCard;
        List<CardId> top = topCards(1);
        return top.isEmpty() ? null : top.get(0);
    }

    /**
     * The card under review in plain text, for a glance on the watch. Works for every deck. The answer is "" while it
     * isn't showing, and the deck has the side behind it. Null if there is no card.
     */
    static SpokenCards.PlainCard glance() {
        ReviewSession session = get();
        if (session == null || !AnkiApi.isAllowed(session.context)) return null;
        CardId card;
        boolean isAnswer;
        synchronized (session) {
            if (session.isActive) {
                session.stayAwake();
                card = session.card;
                isAnswer = session.isAnswerUp;
            } else {
                Side side = session.sideUp();
                if (side == Side.NONE) return null;
                isAnswer = side == Side.ANSWER;
                card = session.cardOnScreen(side);
            }
        }
        SpokenCards.PlainCard text = card == null ? null : SpokenCards.plain(session.context, card);
        if (text == null) return null;
        return new SpokenCards.PlainCard(text.deck + " \u00b7 " + (isAnswer ? "answer" : "question"), text.question, isAnswer ? text.answer : "");
    }
}
