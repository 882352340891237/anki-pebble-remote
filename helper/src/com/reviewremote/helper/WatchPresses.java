package com.reviewremote.helper;

import android.content.Context;

/** Does what an input on the watch asks for: by ear through {@link ReviewSession}, or else with AnkiDroid's own buttons. */
final class WatchPresses {
    private WatchPresses() {}

    private static volatile int lastStatus = Status.READY;
    private static volatile long lastPressAt, lastTapAt;

    /** How the last press went, a {@link Status}. */
    static int lastStatus() {
        return lastStatus;
    }

    static void forgetProblem() {
        lastStatus = Status.READY;
    }

    /** Milliseconds since the watch last sent a press. */
    static long sinceLastPress() {
        return System.currentTimeMillis() - lastPressAt;
    }

    /** Milliseconds since a press last worked on AnkiDroid's screen, which shows that a review was open. */
    static long sinceLastTap() {
        return System.currentTimeMillis() - lastTapAt;
    }

    /** Returns whether it worked. If not, {@link #lastStatus} says why. */
    static boolean deliver(Context c, String action) {
        lastPressAt = System.currentTimeMillis();
        if (action.equals(Actions.NONE)) return true;
        int status = ReviewSession.press(action);
        if (status == ReviewSession.NOT_IN_CHARGE) status = tap(c, action);
        lastStatus = status;
        return status == Status.READY;
    }

    private static int tap(Context c, String action) {
        AnkiScreen screen = TapService.screen();
        if (screen == null) return Status.NO_ACCESS;
        int status = screen.press(action);
        if (status != Status.READY) return status;
        lastTapAt = System.currentTimeMillis();
        boolean onlyFlipped = screen.onlyFlipped();
        if (!onlyFlipped) ReviewSession.pressedOnScreen(action);
        ReviewSession.clickedOnScreen(onlyFlipped);
        if (!onlyFlipped) WatchUpdates.sendCounts(c, WatchUpdates.SETTLE_MS);
        return status;
    }
}
