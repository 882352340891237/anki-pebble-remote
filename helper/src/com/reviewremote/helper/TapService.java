package com.reviewremote.helper;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.app.KeyguardManager;
import android.content.Intent;
import android.graphics.Path;
import android.graphics.Rect;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicLong;

/**
 * "Tap mode": an accessibility service that presses AnkiDroid's own on-screen buttons ("Show answer",
 * "Again", "Good", "Undo"...), scrolls the card, and notices when a review starts and ends.
 *
 * As with AnkiDroid's own grade keys, a grade pressed while the question is showing first shows the
 * answer. Button texts are matched in English, so AnkiDroid must use English.
 */
public class TapService extends AccessibilityService {
    private static volatile TapService instance;

    public static boolean isOn() {
        return instance != null;
    }

    @Override
    protected void onServiceConnected() {
        instance = this;
        Pocket.attach(this);
        checkAway();
    }

    // ---- closing the remote when AnkiDroid is closed

    /** How often to look whether AnkiDroid is still there. */
    private static final long AWAY_CHECK_MS = 1000;
    /** Away for this long counts as gone: one look can fall just between two of AnkiDroid's screens. */
    private static final long GONE_MS = 2 * 1000, MINUTE_MS = 60 * 1000;
    private final Handler main = new Handler(Looper.getMainLooper());
    /** Since when another app has been on the screen instead of AnkiDroid, or 0. */
    private long awaySince;
    /** What the last look found. */
    private boolean lastThere;
    /** Whether AnkiDroid was on the screen since the remote was opened. */
    private boolean wasThere;
    /** Nothing to close, and AnkiDroid is away: looks less often until it sends an event. */
    private boolean resting;
    private static final long REST_CHECK_MS = 10 * 1000;

    /**
     * Android tells no other app when AnkiDroid is swiped away, so this looks whether any AnkiDroid
     * window is on the unlocked screen. To save battery it only runs while the phone's screen is on
     * and the remote is open on the watch, or was closed there until AnkiDroid is left;
     * {@link #checkAway} starts it again.
     */
    private final Runnable watchAnki = new Runnable() {
        @Override
        public void run() {
            if (ListenerService.remoteOpen) ListenerService.dismissed = false;
            boolean dismissed = ListenerService.dismissed && Inputs.openWhen(TapService.this) != Inputs.OPEN_NEVER;
            if (!ListenerService.remoteOpen && !dismissed) {
                awaySince = 0;
                wasThere = false;
                return;
            }
            if (!((PowerManager) getSystemService(POWER_SERVICE)).isInteractive()) return;
            main.postDelayed(this, dismissed ? 2 * AWAY_CHECK_MS : AWAY_CHECK_MS);
            Boolean there = ankiOnScreen();
            if (there == null) {  // locked, or only the notifications are showing
                reviewGoneSince = 0;
                return;
            }
            if (Pocket.watchOnly()) there = true;  // reviewing on the watch with the phone in use: not left
            long now = SystemClock.elapsedRealtime();
            if (there != lastThere) {
                lastThere = there;
                Start.changed(TapService.this);
            }
            // Closing after the review screen has gone: AnkiDroid left, or on another of its screens.
            if (dismissed || there && (reviewShowing || Pocket.watchOnly())) reviewGoneSince = 0;
            else if (reviewGoneSince == 0) reviewGoneSince = now;
            else if (closing() && now - reviewGoneSince >= Inputs.closeAfter(TapService.this) * 1000L) {
                closeRemote();
                return;
            }
            if (there) {
                awaySince = 0;
                wasThere = true;
            } else if (awaySince == 0) {
                awaySince = now;
            } else if (dismissed) {
                if (now - awaySince >= GONE_MS) forgetReview();
            } else if (!closing() && now - awaySince >= MINUTE_MS) {
                resting = true;
                main.removeCallbacks(this);
                main.postDelayed(this, REST_CHECK_MS);
            }
        }
    };

    /** When AnkiDroid's review screen was last seen to go, while the remote is open; 0 while it shows. */
    private long reviewGoneSince;

    /**
     * Whether the remote closes by itself once the review screen has gone: only if the phone opened it.
     * A review started on the watch, or one going on with the screen off, stays open.
     */
    private boolean closing() {
        return ListenerService.remoteOpen && ListenerService.openedByPhone && Inputs.closeAfter(this) != Inputs.NEVER
                && !Pocket.watchOnly();
    }

    /** The remote opened on the watch, or the phone's screen came on. */
    static void checkAway() {
        TapService s = instance;
        if (s == null) return;
        s.main.removeCallbacks(s.watchAnki);
        s.main.postDelayed(s.watchAnki, AWAY_CHECK_MS);
    }

    private void closeRemote() {
        Remote.log(this, "AnkiDroid has gone from the screen: closing the remote on the watch");
        WatchLink.stopApp(this);
        ListenerService.remoteOpen = false;
        ListenerService.openedByPhone = false;
        ListenerService.keepCard = false;
        reviewGoneSince = 0;
        forgetReview();
    }

    /** AnkiDroid was left: coming back to it counts as a new start, and opens the remote again. */
    private void forgetReview() {
        ListenerService.dismissed = false;
        awaySince = 0;
        wasThere = false;
        reviewShowing = false;
        lastClass = "";
        lastStart = 0;
    }

    /** Whether AnkiDroid is anywhere on the screen; null while no app can be seen. */
    private Boolean ankiOnScreen() {
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        KeyguardManager k = (KeyguardManager) getSystemService(KEYGUARD_SERVICE);
        if (!pm.isInteractive() || k != null && k.isKeyguardLocked()) return null;
        boolean app = false;
        try {
            for (AccessibilityWindowInfo w : getWindows()) {
                if (w.getType() != AccessibilityWindowInfo.TYPE_APPLICATION) continue;
                app = true;
                AccessibilityNodeInfo root = w.getRoot();
                if (root != null && root.getPackageName() != null
                        && root.getPackageName().toString().startsWith("com.ichi2.anki")) return true;
            }
        } catch (RuntimeException e) {
            return null;
        }
        return app ? false : null;
    }

    /**
     * The screen went off: whether AnkiDroid had already gone from it. Then you're done, rather than
     * carrying on by ear, so nothing is read and the remote closes.
     */
    static boolean closedBeforeLock() {
        TapService s = instance;
        if (s == null || s.awaySince == 0 || SystemClock.elapsedRealtime() - s.awaySince < AWAY_CHECK_MS) return false;
        if (s.wasThere && s.closing()) s.closeRemote();
        return true;
    }

    @Override
    public boolean onUnbind(Intent intent) {
        instance = null;
        main.removeCallbacks(watchAnki);
        // Pocket stays: without tap mode it still does reviews on the watch through AnkiDroid's API.
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        instance = null;
        main.removeCallbacks(watchAnki);
        super.onDestroy();
    }

    private long lastStart;
    private volatile String lastClass = "";
    /** When this service last pressed a button, so its own clicks aren't taken for phone use. */
    static volatile long lastOwnClick;

    /** Whether AnkiDroid's review screen was showing at the last check. */
    private boolean reviewShowing;
    /** The side that was showing at the last check while the remote was open. */
    private int lastSide;
    /** When AnkiDroid last sent any event, and when the review screen was last checked. */
    private long lastAnkiEvent, lastCheck;

    /**
     * Android only sends this service events from AnkiDroid (packageNames in
     * res/xml/tap_service.xml): screen changes, content changes and button clicks. Used to open
     * the remote on the watch when a review starts. {@link #watchAnki} closes it again.
     *
     * A review counts as started when the review screen appears after any other AnkiDroid
     * screen, or after AnkiDroid has been quiet for 2 minutes (you were in another app or the
     * phone was off). The review screen is recognised by its class name (Reviewer) or, for
     * AnkiDroid's newer study screens, by a "Show answer" or grade button being on screen.
     */
    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null) return;
        CharSequence pkg = event.getPackageName();
        if (pkg == null || !pkg.toString().startsWith("com.ichi2.anki")) return;
        long now = System.currentTimeMillis();
        boolean wasQuiet = now - lastAnkiEvent > 2 * 60 * 1000;
        lastAnkiEvent = now;
        if (resting) {
            resting = false;
            checkAway();
        }
        int type = event.getEventType();

        if (type == AccessibilityEvent.TYPE_VIEW_CLICKED) {
            // Our own presses are reported by Remote; this is a finger (or a controller).
            if (now - lastOwnClick > 1500) {
                Start.count(this, Start.SETTLE_MS);
                String said = String.valueOf(event.getText()).toLowerCase(Locale.ROOT);
                boolean flip = false;
                for (String w : AnkiWords.words(this, "Show answer")) flip |= said.contains(w);
                Pocket.clicked(flip);
            }
            return;
        }
        boolean stateChange = type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED;
        if (!stateChange && type != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) return;
        if (reviewShowing) Pocket.look();
        // Content changes come often (every card): look at most once a second.
        if (!stateChange && !wasQuiet && now - lastCheck < 1000) return;
        lastCheck = now;

        String cls = event.getClassName() == null ? "" : event.getClassName().toString();
        // Menus, dialogs and the lock screen covering AnkiDroid arrive with Android's own class
        // names (FrameLayout, DrawerLayout). They say nothing about which screen is open.
        boolean newScreen = stateChange && cls.startsWith("com.ichi2.anki");
        if (newScreen && openingDeck != 0 && !cls.contains("IntentHandler")) {  // the deck's own screen is up
            openingDeck = 0;
            settling(500);
        }
        // AnkiDroid came to the screen, rather than moving between its own screens.
        boolean opened = newScreen && (wasQuiet || lastClass.isEmpty());
        if (newScreen && !cls.equals(lastClass)) {
            Remote.log(this, "AnkiDroid screen: " + cls.replaceAll(".*\\.", ""));
            lastClass = cls;
            Pocket.newScreen();
        }
        boolean showing = isReviewScreen(lastClass) || hasReviewButtons();
        if (showing) Pocket.ankiReviewShown();  // takes over from a review on the watch
        boolean started = showing && (!reviewShowing || wasQuiet);
        if (showing || newScreen) {
            boolean change = reviewShowing != showing;
            reviewShowing = showing;
            if (change) Start.changed(this);
        }
        if (showing && ListenerService.remoteOpen) {
            // Grades given by a gesture on the phone send no click.
            int side = side();
            if (side == QUESTION && side != lastSide) Start.count(this, Start.SETTLE_MS);
            lastSide = side;
        }

        int when = Inputs.openWhen(this);
        // Another review while the remote is already open needs nothing.
        // Closed with Back on the watch: it stays closed until AnkiDroid has been left.
        // Always: each time the review screen appears, also after Back on the watch (but not again
        // while the same review screen stays up).
        boolean open = when == Inputs.OPEN_ALWAYS && started && !ListenerService.remoteOpen
                || !ListenerService.dismissed && (when == Inputs.OPEN_REVIEW && started
                || when == Inputs.OPEN_ANKI && opened && !ListenerService.remoteOpen);
        if (open && now - lastStart > 20 * 1000) {
            lastStart = now;
            Remote.log(this, (started ? "Review started" : "AnkiDroid opened") + ": opening the remote on the watch");
            ListenerService.dismissed = false;
            WatchLink.startApp(this);
        }
    }

    /** True if AnkiDroid's screen shows "Show answer" or the Again/Good grade buttons. */
    private boolean hasReviewButtons() {
        return side() != NO_CARD;
    }

    /** What AnkiDroid is showing right now, going by its buttons. */
    static final int NO_CARD = 0, QUESTION = 1, ANSWER = 2;

    static int side() {
        TapService s = instance;
        AccessibilityNodeInfo root = s == null ? null : s.getRootInActiveWindow();
        if (root == null || root.getPackageName() == null
                || !root.getPackageName().toString().startsWith("com.ichi2.anki")) return NO_CARD;
        if (hasButton(root, "Show answer")) return QUESTION;
        return hasButton(root, "Again") && hasButton(root, "Good") ? ANSWER : NO_CARD;
    }

    /** Whether a button shows, by its id or its words in any of AnkiDroid's languages (see AnkiWords). */
    private static boolean hasButton(AccessibilityNodeInfo root, String text) {
        for (String id : AnkiWords.ids(String.valueOf(root.getPackageName()), text)) {
            if (visible(byId(root, id))) return true;
        }
        for (String w : AnkiWords.words(instance, text)) {
            if (visible(root.findAccessibilityNodeInfosByText(w))) return true;
        }
        return false;
    }

    private static List<AccessibilityNodeInfo> byId(AccessibilityNodeInfo root, String id) {
        try {
            return root.findAccessibilityNodeInfosByViewId(id);
        } catch (RuntimeException e) {
            return null;  // a node that isn't from the screen (tests); words still work
        }
    }

    private static boolean visible(List<AccessibilityNodeInfo> found) {
        if (found == null) return false;
        for (AccessibilityNodeInfo n : found) {
            if (n != null && n.isVisibleToUser()) return true;
        }
        return false;
    }

    /** Presses a button by its id, else by its words in AnkiDroid's language or English (see AnkiWords). */
    private static boolean press(AccessibilityNodeInfo root, String english, boolean allowCard) {
        for (String id : AnkiWords.ids(String.valueOf(root.getPackageName()), english)) {
            List<AccessibilityNodeInfo> found = byId(root, id);
            if (found == null) continue;
            for (AccessibilityNodeInfo n : found) {
                AccessibilityNodeInfo c = n;
                for (int up = 0; c != null && !c.isClickable() && up < 3; up++) c = c.getParent();
                if (c == null || !c.isVisibleToUser() || !c.isClickable() || !c.isEnabled()) continue;
                lastOwnClick = System.currentTimeMillis();
                if (c.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true;
            }
        }
        for (String w : AnkiWords.words(instance, english)) {
            if (click(root, w, allowCard)) return true;
        }
        return false;
    }

    /** AnkiDroid's review screen: the classic Reviewer activity or the newer reviewer screens. */
    static boolean isReviewScreen(String cls) {
        return cls.contains("Reviewer") || cls.contains("reviewer");
    }

    /** Whether AnkiDroid's review screen was showing at the last check (classic or newer screen). */
    static boolean inReview() {
        TapService s = instance;
        return s != null && (s.reviewShowing || isReviewScreen(s.lastClass));
    }

    /**
     * Whether there is a review for the watch to work on: on the screen, or going on by ear. The
     * class seen last isn't enough, as no event tells that AnkiDroid was left.
     */
    static boolean reviewOpen() {
        if (Pocket.running()) return true;
        // On the watch with the phone in use, paused for a while: a press carries on.
        if (Pocket.watchOnly()) return System.currentTimeMillis() - Remote.lastWatchPress < 30 * 60 * 1000;
        TapService s = instance;
        if (s == null || !inReview()) return false;
        if (Pocket.phoneLocked()) {
            // Locked during a review, or by ear until it stopped: a press carries on.
            long last = Math.max(s.lastAnkiEvent, Remote.lastWatchPress);
            return System.currentTimeMillis() - last < 30 * 60 * 1000;
        }
        Boolean there = s.ankiOnScreen();
        return there == null || there;
    }

    /** Whether any AnkiDroid screen is in front on the unlocked phone. */
    static boolean ankiInFront() {
        TapService s = instance;
        return s != null && Boolean.TRUE.equals(s.ankiOnScreen());
    }

    /** Whether AnkiDroid's review screen is in front on the unlocked phone. */
    static boolean reviewInFront() {
        TapService s = instance;
        return s != null && inReview() && Boolean.TRUE.equals(s.ankiOnScreen());
    }

    /** Opens a screen of another app. Android lets accessibility services do that at any time. */
    static boolean open(Intent i) {
        TapService s = instance;
        if (s == null) return false;
        try {
            s.startActivity(i);
            return true;
        } catch (RuntimeException e) {
            Remote.log(s, "Couldn't open AnkiDroid: " + e);
            return false;
        }
    }

    /** The same for a deck. Until it is up, the last deck's card can still be on the screen. */
    static boolean openDeck(Intent i) {
        settling(2000);
        openingDeck = SystemClock.elapsedRealtime();
        return open(i);
    }

    /**
     * Whether AnkiDroid was clearly on another of its own screens, such as the deck list. Menus and
     * dialogs have Android class names, and nothing is known after a restart: neither counts.
     */
    static boolean notReviewing() {
        TapService s = instance;
        return s != null && s.lastClass.startsWith("com.ichi2.anki") && !inReview();
    }

    @Override
    public void onInterrupt() {
    }

    /** Results of {@link #press}; the failures are also status codes for the watch. */
    public static final int OK = 0;
    public static final int NOT_ANKIDROID = 4;
    public static final int NOT_FOUND = 5;
    public static final int OFF = 6;
    /** Undo is there but greyed out: AnkiDroid has nothing to undo. */
    public static final int NOTHING_TO_UNDO = 8;

    /** Whether the last press only showed the answer (a grade on the question side does that). */
    static volatile boolean flipped;

    // ---- AnkiDroid needs a moment after each press. A press before that would hit the last card's buttons.

    /** AnkiDroid takes this long at most to show the next side. */
    private static final long NEXT_SIDE_MS = 1000;
    private static final AtomicLong settledAt = new AtomicLong();
    /** The side that shows that it is ready, or NO_CARD to wait for the time only. */
    private static volatile int nextSide;
    /** Since when a picked deck has been opening, or 0 once AnkiDroid showed a new screen. */
    private static volatile long openingDeck;

    /** The next press waits this long. */
    static void settling(long ms) {
        nextSide = NO_CARD;
        settledAt.set(SystemClock.elapsedRealtime() + ms);
    }

    /** False if the picked deck still isn't up, so that a press could only hit the last one. */
    private static boolean settle() {
        while (SystemClock.elapsedRealtime() < settledAt.get() && (nextSide == NO_CARD || side() != nextSide)) pause(40);
        settledAt.set(0);
        long since = openingDeck;
        openingDeck = 0;
        return since == 0 || SystemClock.elapsedRealtime() - since > 5000;
    }

    /** Presses the AnkiDroid button for one of {@link Inputs#ACTIONS}, once the last press is done. */
    public static int press(String action) {
        if (instance == null) return OFF;
        if (!settle()) return NOT_FOUND;
        int r = pressNow(action);
        if (r != OK || action.startsWith("Scroll")) return r;
        settling(action.equals("Undo") ? 300 : NEXT_SIDE_MS);
        if (flipped) nextSide = ANSWER;
        else if (menuPath(action) == null && !action.equals("Undo") || action.startsWith("Bury") || action.startsWith("Suspend")) nextSide = QUESTION;
        else if (!action.equals("Undo")) settledAt.set(0);  // a flag, mark or replay leaves the card as it is
        return r;
    }

    private static int pressNow(String action) {
        flipped = false;
        TapService s = instance;
        if (s == null) return OFF;
        if (action.equals(Inputs.SHOW_CARD)) return NOT_FOUND;  // no button in AnkiDroid (see ListenerService)
        AccessibilityNodeInfo root = s.getRootInActiveWindow();
        if (root == null) return NOT_ANKIDROID;
        CharSequence pkg = root.getPackageName();
        if (pkg == null || !pkg.toString().startsWith("com.ichi2.anki")) return NOT_ANKIDROID;

        if (action.equals(Inputs.SCROLL_UP_STEP)) return s.scroll(root, false);
        if (action.equals(Inputs.SCROLL_DOWN_STEP)) return s.scroll(root, true);
        String[] menu = menuPath(action);
        if (menu != null) return pressMenu(s, root, menu[0], menu[1]);

        boolean grade = !action.equals("Undo") && !action.equals("Show answer");
        if (grade || action.equals("Show answer")) {
            // Question side: any grade first shows the answer, like AnkiDroid's grade keys.
            if (press(root, "Show answer", true)) {
                flipped = true;
                return OK;
            }
            if (action.equals("Show answer")) return NOT_FOUND;
        }
        if (press(root, action, true)) return OK;
        // Toolbar icons (Undo) often have no text: look at their id, description and tooltip.
        AccessibilityNodeInfo icon = findIcon(root, action.toLowerCase(Locale.ROOT));
        lastOwnClick = System.currentTimeMillis();
        if (icon != null && icon.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return OK;
        if (action.equals("Undo")) {
            // Greyed out on the top bar: nothing to undo. Hidden: it may be in the ⋮ menu.
            if (hasDisabled(root, "undo")) return NOTHING_TO_UNDO;
            lastMiss = describeTopBar(root);
            return pressMenu(s, root, "Undo", null);
        }
        lastMiss = describeTopBar(root);
        return NOT_FOUND;
    }

    /** True if a visible, greyed-out button is named by the word (text, id, description or tooltip). */
    private static boolean hasDisabled(AccessibilityNodeInfo n, String word) {
        if (n == null || cls(n).contains("WebView")) return false;
        if ((names(n, word) || startsWith(n.getText(), word)) && n.isVisibleToUser() && !n.isEnabled()) return true;
        for (int i = 0; i < n.getChildCount(); i++) {
            if (hasDisabled(n.getChild(i), word)) return true;
        }
        return false;
    }

    /**
     * Actions that live in AnkiDroid's toolbar or its ⋮ menu: {menu item, submenu it may be in}.
     * Matching is by the start of the item's text, e.g. "Replay" also matches "Replay audio".
     */
    static String[] menuPath(String action) {
        switch (action) {
            case "Replay": return new String[] {"Replay", null};
            case "Bury card": return new String[] {"Bury card", "Bury"};
            case "Bury note": return new String[] {"Bury note", "Bury"};
            case "Suspend card": return new String[] {"Suspend card", "Suspend"};
            case "Suspend note": return new String[] {"Suspend note", "Suspend"};
            case "Mark note": return new String[] {"Mark note", null};
            case "Red flag": return new String[] {"Red", "Flag"};
            case "Orange flag": return new String[] {"Orange", "Flag"};
            case "Green flag": return new String[] {"Green", "Flag"};
            case "Blue flag": return new String[] {"Blue", "Flag"};
            default: return null;
        }
    }

    /** Presses a toolbar button, or opens the ⋮ menu (and a submenu) to reach the item. */
    private static int pressMenu(TapService s, AccessibilityNodeInfo root, String item, String parent) {
        if (clickAnywhere(s, item)) return OK;              // already on screen (toolbar icon)
        if (parent != null && clickAnywhere(s, parent)) {   // e.g. a "Flag" toolbar button
            pause();
            if (clickAnywhere(s, item)) return OK;
        }
        if (!clickAnywhere(s, "More options")) {             // the ⋮ overflow button
            lastMiss = describeTopBar(root);
            return NOT_FOUND;
        }
        pause();
        if (clickAnywhere(s, item)) return OK;
        if (parent != null && clickAnywhere(s, parent)) {
            pause();
            if (clickAnywhere(s, item)) return OK;
        }
        s.performGlobalAction(GLOBAL_ACTION_BACK);           // close the menu we opened
        return NOT_FOUND;
    }

    private static void pause() {
        pause(400);
    }

    private static void pause(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
    }

    /** Looks in every AnkiDroid window (menus are separate windows), never inside the card. */
    private static boolean clickAnywhere(TapService s, String word) {
        List<AccessibilityWindowInfo> windows = s.getWindows();
        for (int i = windows.size() - 1; i >= 0; i--) {  // topmost (menus) last in the list
            AccessibilityNodeInfo r = windows.get(i).getRoot();
            if (r == null || r.getPackageName() == null
                    || !r.getPackageName().toString().startsWith("com.ichi2.anki")) continue;
            if (press(r, word, false)) return true;
            AccessibilityNodeInfo icon = findIcon(r, word.toLowerCase(Locale.ROOT));
            lastOwnClick = System.currentTimeMillis();
            if (icon != null && icon.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true;
        }
        return false;
    }

    /**
     * Scrolls a long card a step. Uses the card's own accessibility scroll first; if the card
     * won't take it, drags a finger a third of the screen up or down over the middle of the screen.
     */
    int scroll(AccessibilityNodeInfo root, boolean down) {
        AccessibilityNodeInfo n = findScrollable(root);
        int act = down ? AccessibilityNodeInfo.ACTION_SCROLL_FORWARD : AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD;
        lastOwnClick = System.currentTimeMillis();
        if (n != null && n.performAction(act)) return OK;
        DisplayMetrics m = getResources().getDisplayMetrics();
        // A slow, short drag scrolls; a fast one could count as one of AnkiDroid's swipe gestures.
        float x = m.widthPixels / 2f, mid = m.heightPixels * 0.45f, d = m.heightPixels / 8f;
        Path path = new Path();
        path.moveTo(x, down ? mid + d : mid - d);   // finger moves up to scroll down
        path.lineTo(x, down ? mid - d : mid + d);
        GestureDescription g = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(path, 0, 700))
                .build();
        return dispatchGesture(g, null, null) ? OK : NOT_FOUND;
    }

    /** The card's scrollable view, inside the WebView, or the WebView itself. Null if there is none. */
    private static AccessibilityNodeInfo findScrollable(AccessibilityNodeInfo n) {
        if (n == null) return null;
        if (cls(n).contains("WebView")) {
            AccessibilityNodeInfo inner = firstScrollable(n);
            return inner != null ? inner : n;
        }
        for (int i = 0; i < n.getChildCount(); i++) {
            AccessibilityNodeInfo r = findScrollable(n.getChild(i));
            if (r != null) return r;
        }
        return null;
    }

    private static AccessibilityNodeInfo firstScrollable(AccessibilityNodeInfo n) {
        if (n == null) return null;
        if (n.isScrollable()) return n;
        for (int i = 0; i < n.getChildCount(); i++) {
            AccessibilityNodeInfo r = firstScrollable(n.getChild(i));
            if (r != null) return r;
        }
        return null;
    }

    /** What the top bar held when a button wasn't found, for the helper's log. */
    public static volatile String lastMiss = "";

    /** Walks the whole screen for a clickable node whose id, description or tooltip names the word. */
    private static AccessibilityNodeInfo findIcon(AccessibilityNodeInfo n, String word) {
        if (n == null) return null;
        if (n.isVisibleToUser() && !cls(n).contains("WebView") && names(n, word)) {
            AccessibilityNodeInfo c = n;
            for (int up = 0; c != null && !c.isClickable() && up < 3; up++) c = c.getParent();
            if (c != null && c.isClickable() && c.isEnabled()) return c;
        }
        if (cls(n).contains("WebView")) return null;  // never press words on the card
        for (int i = 0; i < n.getChildCount(); i++) {
            AccessibilityNodeInfo hit = findIcon(n.getChild(i), word);
            if (hit != null) return hit;
        }
        return null;
    }

    private static String cls(AccessibilityNodeInfo n) {
        CharSequence c = n.getClassName();
        return c == null ? "" : c.toString();
    }

    private static boolean names(AccessibilityNodeInfo n, String word) {
        String id = n.getViewIdResourceName();
        if (id != null && idHas(id, word)) return true;
        return startsWith(n.getContentDescription(), word)
                || Build.VERSION.SDK_INT >= 28 && startsWith(n.getTooltipText(), word);
    }

    /** Whether a label begins with these words (in lower case). Whole words: "red" isn't "Redo". */
    static boolean startsWith(CharSequence label, String words) {
        if (label == null) return false;
        String l = label.toString().trim().toLowerCase(Locale.ROOT);
        if (!l.startsWith(words)) return false;
        String rest = l.substring(words.length());
        return rest.isEmpty() || !Character.isLetter(rest.charAt(0)) || rest.equals("s");
    }

    /** Whether the word is one of those in a view's id, such as "undo" in "id/action_undo" or "id/undoButton". */
    static boolean idHas(String id, String word) {
        String words = id.substring(id.lastIndexOf('/') + 1).replaceAll("(?<=[a-z])(?=[A-Z])", "_").toLowerCase(Locale.ROOT);
        return Arrays.asList(words.split("[^a-z]+")).contains(word);
    }

    /** Lists clickable things near the top of the screen (id / description / tooltip). */
    private static String describeTopBar(AccessibilityNodeInfo root) {
        StringBuilder sb = new StringBuilder();
        collectTop(root, sb, 0);
        return sb.length() == 0 ? "nothing clickable at the top" : sb.toString();
    }

    private static void collectTop(AccessibilityNodeInfo n, StringBuilder sb, int depth) {
        if (n == null || depth > 25 || sb.length() > 300 || cls(n).contains("WebView")) return;
        Rect r = new Rect();
        n.getBoundsInScreen(r);
        if (n.isClickable() && n.isVisibleToUser() && r.top < 400) {
            String id = n.getViewIdResourceName();
            CharSequence d = n.getContentDescription();
            CharSequence t = Build.VERSION.SDK_INT >= 28 ? n.getTooltipText() : null;
            sb.append('[').append(id == null ? "-" : id.replaceAll(".*/", ""))
              .append(' ').append(d == null ? "-" : d).append(' ').append(t == null ? "-" : t).append("] ");
        }
        for (int i = 0; i < n.getChildCount(); i++) collectTop(n.getChild(i), sb, depth + 1);
    }

    /**
     * Finds a visible button whose text or description starts with the word (the grade buttons also
     * show the next interval, e.g. "Good 10m") and clicks it. Native buttons are tried first, so a
     * word on the card itself is not pressed; if AnkiDroid draws its buttons inside the card view
     * (WebView), the lowest match on screen is used, because the buttons sit below the card.
     */
    private static boolean click(AccessibilityNodeInfo root, String word, boolean allowCard) {
        List<AccessibilityNodeInfo> found = root.findAccessibilityNodeInfosByText(word);
        String w = word.toLowerCase(Locale.ROOT);
        AccessibilityNodeInfo lowestWeb = null;
        int lowestY = -1;
        Rect r = new Rect();
        for (AccessibilityNodeInfo n : found) {
            if (!n.isVisibleToUser()) continue;
            if (!startsWith(n.getText() != null ? n.getText() : n.getContentDescription(), w)) continue;
            AccessibilityNodeInfo c = n;
            for (int up = 0; c != null && !c.isClickable() && up < 4; up++) c = c.getParent();
            if (c == null || !c.isClickable() || !c.isEnabled()) continue;
            if (insideWebView(n)) {
                c.getBoundsInScreen(r);
                if (r.top > lowestY) { lowestY = r.top; lowestWeb = c; }
                continue;
            }
            lastOwnClick = System.currentTimeMillis();
            if (c.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true;
        }
        if (!allowCard || lowestWeb == null) return false;
        lastOwnClick = System.currentTimeMillis();
        return lowestWeb.performAction(AccessibilityNodeInfo.ACTION_CLICK);
    }

    private static boolean insideWebView(AccessibilityNodeInfo n) {
        for (AccessibilityNodeInfo p = n; p != null; p = p.getParent()) {
            if (cls(p).contains("WebView")) return true;
        }
        return false;
    }
}
