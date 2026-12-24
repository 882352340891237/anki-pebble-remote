package com.reviewremote.helper;

import android.accessibilityservice.AccessibilityService;
import android.app.KeyguardManager;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import java.util.Locale;

/**
 * "Tap mode": the accessibility service. It notices when a review starts and ends on AnkiDroid's screen, and opens and
 * closes the remote on the watch with it. {@link AnkiScreen} presses the buttons.
 *
 * Android makes this object, when the user switches the service on, so the rest of the app gets to it through the static
 * methods. The class name can't change: Android keeps the user's permission under it.
 */
public class TapService extends AccessibilityService {
    private static volatile TapService instance;

    /** How often to look whether AnkiDroid is still there. */
    private static final long CHECK_MS = 1000, SLOW_CHECK_MS = 10 * 1000;
    /** Away for this long counts as gone: one look can fall just between two of AnkiDroid's screens. */
    private static final long GONE_MS = 2 * 1000;
    private static final long MINUTE_MS = 60 * 1000;
    /** After this long without an event from AnkiDroid, its review screen counts as opened anew. */
    private static final long QUIET_MS = 2 * MINUTE_MS;
    /** A paused review can be gone on with for this long. */
    private static final long PAUSE_MS = 30 * MINUTE_MS;
    /** The remote isn't opened twice within this time. */
    private static final long OPEN_AGAIN_MS = 20 * 1000;
    /** A click this soon after one of ours is ours. */
    private static final long OWN_CLICK_MS = 1500;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final AnkiScreen screen = new AnkiScreen(this);

    // ---- what AnkiDroid's events told, in System.currentTimeMillis

    /** The class name of the AnkiDroid screen that opened last, or "" after AnkiDroid was left. */
    private volatile String lastScreen = "";
    /** Whether AnkiDroid's review screen was showing at the last check. */
    private boolean isReviewShowing;
    /** The side that was showing at the last check while the remote was open. */
    private Side lastSide = Side.NONE;
    private long lastEventAt, lastCheckAt, openedRemoteAt;

    // ---- what looking at the screen told, in SystemClock.elapsedRealtime; 0: not so

    /** Since when another app has been on the screen instead of AnkiDroid. */
    private long awaySince;
    /** When AnkiDroid's review screen was last seen to go, while the remote is open. */
    private long reviewGoneSince;
    /** What the last look found. */
    private boolean wasInFront;
    /** Whether AnkiDroid was on the screen since the remote was opened. */
    private boolean wasInFrontOnce;
    /** Nothing to close, and AnkiDroid is away: looks less often until it sends an event. */
    private boolean isResting;

    // ------------------------------------------------------------------ for the rest of the app

    /** Whether the user has switched the accessibility service on. */
    static boolean isOn() {
        return instance != null;
    }

    /** AnkiDroid's screen, or null if tap mode is off. */
    static AnkiScreen screen() {
        TapService service = instance;
        return service == null ? null : service.screen;
    }

    /** What AnkiDroid is showing right now. NONE too if tap mode is off. */
    static Side side() {
        AnkiScreen screen = screen();
        return screen == null ? Side.NONE : screen.side();
    }

    /** The next press waits this long. */
    static void holdPresses(long milliseconds) {
        AnkiScreen screen = screen();
        if (screen != null) screen.holdPresses(milliseconds);
    }

    /** Opens a deck in AnkiDroid. Android lets accessibility services open other apps at any time. */
    static boolean openDeck(Intent intent) {
        TapService service = instance;
        if (service == null) return false;
        service.screen.deckIsOpening();
        try {
            service.startActivity(intent);
            return true;
        } catch (RuntimeException e) {
            EventLog.add(service, "Couldn't open AnkiDroid: " + e);
            return false;
        }
    }

    /**
     * Whether there is a review for the watch to work on: on the screen, or going on by ear. The screen that opened last
     * isn't enough, as no event tells that AnkiDroid was left.
     */
    static boolean isReviewOpen() {
        if (ReviewSession.isRunning()) return true;
        // On the watch with the phone in use, paused for a while: a press carries on.
        if (ReviewSession.isPhoneFree()) return WatchPresses.sinceLastPress() < PAUSE_MS;
        TapService service = instance;
        if (service == null || !service.isOnReviewScreen()) return false;
        if (ReviewSession.isPhoneLocked()) {
            // Locked during a review, or by ear until it stopped: a press carries on.
            return Math.min(System.currentTimeMillis() - service.lastEventAt, WatchPresses.sinceLastPress()) < PAUSE_MS;
        }
        return !Boolean.FALSE.equals(service.isAnkiOnScreen());
    }

    /** Whether any AnkiDroid screen is in front on the unlocked phone. */
    static boolean isAnkiInFront() {
        TapService service = instance;
        return service != null && Boolean.TRUE.equals(service.isAnkiOnScreen());
    }

    /** Whether AnkiDroid's review screen is in front on the unlocked phone. */
    static boolean isReviewInFront() {
        TapService service = instance;
        return service != null && service.isOnReviewScreen() && Boolean.TRUE.equals(service.isAnkiOnScreen());
    }

    /**
     * Whether AnkiDroid was clearly on another of its own screens, such as the deck list. Menus and dialogs have Android
     * class names, and nothing is known after a restart: neither counts.
     */
    static boolean isOnOtherAnkiScreen() {
        TapService service = instance;
        return service != null && AnkiApi.isAnkiDroid(service.lastScreen) && !service.isOnReviewScreen();
    }

    /**
     * The phone's screen went off: whether AnkiDroid had already gone from it. Then you're done, rather than carrying on
     * by ear, so nothing is read and the remote closes.
     */
    static boolean isClosedBeforeLock() {
        TapService service = instance;
        if (service == null || service.awaySince == 0 || SystemClock.elapsedRealtime() - service.awaySince < CHECK_MS) return false;
        if (service.wasInFrontOnce && service.mayCloseRemote()) service.closeRemote();
        return true;
    }

    // ------------------------------------------------------------------ switched on and off

    @Override
    protected void onServiceConnected() {
        instance = this;
        ReviewSession.attach(this);
        watchForLeaving();
    }

    @Override
    public boolean onUnbind(Intent intent) {
        // The ReviewSession stays: without tap mode it still does reviews on the watch through AnkiDroid's API.
        switchedOff();
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        switchedOff();
        super.onDestroy();
    }

    private void switchedOff() {
        instance = null;
        main.removeCallbacks(checkAway);
    }

    @Override
    public void onInterrupt() {
    }

    // ------------------------------------------------------------------ a review starts

    /**
     * Android only sends this service events from AnkiDroid (packageNames in res/xml/tap_service.xml): screen changes,
     * content changes and button clicks.
     *
     * A review counts as started when the review screen appears after any other AnkiDroid screen, or after AnkiDroid has
     * been quiet for a while (you were in another app or the phone was off).
     */
    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null || !AnkiApi.isAnkiDroid(event.getPackageName())) return;
        long now = System.currentTimeMillis();
        boolean wasQuiet = now - lastEventAt > QUIET_MS;
        lastEventAt = now;
        if (isResting) {
            isResting = false;
            watchForLeaving();
        }
        switch (event.getEventType()) {
            case AccessibilityEvent.TYPE_VIEW_CLICKED:
                // Our own presses are reported by WatchPresses; this is a finger (or a controller).
                if (screen.sinceLastClick() > OWN_CLICK_MS) clicked(event);
                break;
            case AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED:
                if (isReviewShowing) ReviewSession.screenChanged();
                // Content changes come often (every card): look at most once a second.
                if (wasQuiet || now - lastCheckAt >= CHECK_MS) checkReview(null, wasQuiet);
                break;
            case AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED:
                if (isReviewShowing) ReviewSession.screenChanged();
                // Menus, dialogs and the lock screen covering AnkiDroid arrive with Android's own class names
                // (FrameLayout, DrawerLayout). They say nothing about which screen is open.
                checkReview(AnkiApi.isAnkiDroid(event.getClassName()) ? event.getClassName().toString() : null, wasQuiet);
                break;
            default:
        }
    }

    private void clicked(AccessibilityEvent event) {
        WatchUpdates.sendCounts(this, WatchUpdates.SETTLE_MS);
        String label = String.valueOf(event.getText()).toLowerCase(Locale.ROOT);
        boolean isShowAnswer = false;
        for (String word : AnkiButtonNames.words(this, Actions.SHOW_ANSWER)) isShowAnswer |= label.contains(word);
        ReviewSession.clickedOnScreen(isShowAnswer);
    }

    /** Looks whether a review is showing, and tells everyone else. opened: the AnkiDroid screen that opened just now, or null. */
    private void checkReview(String opened, boolean wasQuiet) {
        long now = System.currentTimeMillis();
        lastCheckAt = now;
        // The intent handler has no screen of its own: it opens the deck's.
        if (opened != null && !opened.contains("IntentHandler")) screen.screenOpened();
        // AnkiDroid came to the screen, rather than moving between its own screens.
        boolean isAnkiOpened = opened != null && (wasQuiet || lastScreen.isEmpty());
        if (opened != null && !opened.equals(lastScreen)) {
            EventLog.add(this, "AnkiDroid screen: " + opened.replaceAll(".*\\.", ""));
            lastScreen = opened;
            ReviewSession.screenOpened();
        }
        // AnkiDroid's newer study screens don't have the name, but they have the buttons.
        boolean isShowing = isReviewScreen(lastScreen) || screen.side() != Side.NONE;
        if (isShowing) ReviewSession.reviewScreenShown();
        boolean isStarted = isShowing && (!isReviewShowing || wasQuiet);
        if ((isShowing || opened != null) && isReviewShowing != isShowing) {
            isReviewShowing = isShowing;
            WatchUpdates.reviewMayHaveChanged(this);
        }
        if (isShowing && RemoteState.isOpen()) {
            // Grades given by a gesture on the phone send no click.
            Side side = screen.side();
            if (side == Side.QUESTION && side != lastSide) WatchUpdates.sendCounts(this, WatchUpdates.SETTLE_MS);
            lastSide = side;
        }
        if (shouldOpenRemote(isStarted, isAnkiOpened) && now - openedRemoteAt > OPEN_AGAIN_MS) {
            openedRemoteAt = now;
            EventLog.add(this, (isStarted ? "Review started" : "AnkiDroid opened") + ": opening the remote on the watch");
            RemoteState.forgetDismissal();
            WatchLink.openRemote(this);
        }
    }

    /**
     * Closed with Back on the watch, the remote stays closed until AnkiDroid has been left, unless the user wants it to
     * open always: then it opens each time the review screen appears.
     */
    private boolean shouldOpenRemote(boolean isReviewStarted, boolean isAnkiOpened) {
        switch (Settings.openWhen(this)) {
            case Settings.OPEN_ALWAYS: return isReviewStarted && !RemoteState.isOpen();
            case Settings.OPEN_REVIEW: return isReviewStarted && !RemoteState.isDismissed();
            case Settings.OPEN_ANKI: return isAnkiOpened && !RemoteState.isOpen() && !RemoteState.isDismissed();
            default: return false;
        }
    }

    /** AnkiDroid's review screen: the classic Reviewer activity or the newer reviewer screens. */
    private static boolean isReviewScreen(String className) {
        return className.contains("Reviewer") || className.contains("reviewer");
    }

    private boolean isOnReviewScreen() {
        return isReviewShowing || isReviewScreen(lastScreen);
    }

    // ------------------------------------------------------------------ AnkiDroid is left

    /** Starts looking whether AnkiDroid is left: the remote opened on the watch, or the phone's screen came on. */
    static void watchForLeaving() {
        TapService service = instance;
        if (service == null) return;
        service.main.removeCallbacks(service.checkAway);
        service.main.postDelayed(service.checkAway, CHECK_MS);
    }

    /**
     * Android tells no other app when AnkiDroid is swiped away, so this looks whether any AnkiDroid window is on the
     * unlocked screen. To save battery it only runs while the phone's screen is on and the remote is open on the watch,
     * or was closed there until AnkiDroid is left; {@link #watchForLeaving} starts it again.
     */
    private final Runnable checkAway = new Runnable() {
        @Override
        public void run() {
            if (RemoteState.isOpen()) RemoteState.forgetDismissal();
            boolean isDismissed = RemoteState.isDismissed() && Settings.openWhen(TapService.this) != Settings.OPEN_NEVER;
            if (!RemoteState.isOpen() && !isDismissed) {
                awaySince = 0;
                wasInFrontOnce = false;
                return;
            }
            if (!((PowerManager) getSystemService(POWER_SERVICE)).isInteractive()) return;
            long next = check(isDismissed);
            if (next > 0) main.postDelayed(this, next);
        }
    };

    /** One look. Returns when to look again, in milliseconds, or 0 if there is nothing left to look for. */
    private long check(boolean isDismissed) {
        long usual = isDismissed ? 2 * CHECK_MS : CHECK_MS;
        Boolean onScreen = isAnkiOnScreen();
        if (onScreen == null) {  // locked, or only the notifications are showing
            reviewGoneSince = 0;
            return usual;
        }
        // Reviewing on the watch with the phone in use isn't leaving.
        boolean isInFront = onScreen || ReviewSession.isPhoneFree();
        if (isInFront != wasInFront) {
            wasInFront = isInFront;
            WatchUpdates.reviewMayHaveChanged(this);
        }
        long now = SystemClock.elapsedRealtime();
        // Closing after the review screen has gone: AnkiDroid left, or on another of its screens.
        if (isDismissed || isInFront && (isReviewShowing || ReviewSession.isPhoneFree())) {
            reviewGoneSince = 0;
        } else if (reviewGoneSince == 0) {
            reviewGoneSince = now;
        } else if (mayCloseRemote() && now - reviewGoneSince >= Settings.closeAfterSeconds(this) * 1000L) {
            closeRemote();
            return 0;
        }
        if (isInFront) {
            awaySince = 0;
            wasInFrontOnce = true;
        } else if (awaySince == 0) {
            awaySince = now;
        } else if (isDismissed) {
            if (now - awaySince >= GONE_MS) forgetReview();
        } else if (!mayCloseRemote() && now - awaySince >= MINUTE_MS) {
            isResting = true;
            return SLOW_CHECK_MS;
        }
        return usual;
    }

    /** Whether AnkiDroid is anywhere on the screen; null while no app can be seen. */
    private Boolean isAnkiOnScreen() {
        PowerManager power = (PowerManager) getSystemService(POWER_SERVICE);
        KeyguardManager keyguard = (KeyguardManager) getSystemService(KEYGUARD_SERVICE);
        if (!power.isInteractive() || keyguard != null && keyguard.isKeyguardLocked()) return null;
        boolean isAnyApp = false;
        try {
            for (AccessibilityWindowInfo window : getWindows()) {
                if (window.getType() != AccessibilityWindowInfo.TYPE_APPLICATION) continue;
                isAnyApp = true;
                AccessibilityNodeInfo root = window.getRoot();
                if (root != null && AnkiApi.isAnkiDroid(root.getPackageName())) return true;
            }
        } catch (RuntimeException e) {
            return null;
        }
        return isAnyApp ? false : null;
    }

    /**
     * Whether the remote closes by itself once the review screen has gone: only if the phone opened it. A review started
     * on the watch, or one going on with the screen off, stays open.
     */
    private boolean mayCloseRemote() {
        return RemoteState.isOpen() && RemoteState.isOpenedByPhone() && Settings.closeAfterSeconds(this) != Settings.NEVER
                && !ReviewSession.isPhoneFree();
    }

    private void closeRemote() {
        EventLog.add(this, "AnkiDroid has gone from the screen: closing the remote on the watch");
        WatchLink.closeRemote(this);
        reviewGoneSince = 0;
        forgetReview();
    }

    /** AnkiDroid was left: coming back to it counts as a new start, and opens the remote again. */
    private void forgetReview() {
        RemoteState.forgetDismissal();
        awaySince = 0;
        wasInFrontOnce = false;
        isReviewShowing = false;
        lastScreen = "";
        openedRemoteAt = 0;
    }
}
