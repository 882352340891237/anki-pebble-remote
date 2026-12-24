package com.reviewremote.helper;

import android.content.Context;

/**
 * Whether what the watch asked for worked. The watch gets the number and shows a text of its own for it
 * (status_wording in watchapp/src/c), so a number never changes its meaning.
 */
final class Status {
    private Status() {}

    static final int READY = 0;
    static final int NOT_ANKIDROID = 4;
    static final int BUTTON_NOT_FOUND = 5;
    /** Tap mode is off, and so is access to AnkiDroid's cards. */
    static final int NO_ACCESS = 6;
    /** The phone is locked or its screen is off, and this can't be done by ear. The phone says why aloud. */
    static final int NOT_BY_EAR = 7;
    static final int NOTHING_TO_UNDO = 8;
    /** The deck can't start while the phone is locked. */
    static final int LOCKED = 9;
    static final int NO_DECK = 10;
    static final int NOTHING_DUE = 11;

    /** For the log on the phone. */
    static String describe(int status) {
        switch (status) {
            case NOT_ANKIDROID: return "AnkiDroid is not on screen";
            case BUTTON_NOT_FOUND: return "button not found on screen";
            case NOT_BY_EAR: return "that can't be done while the phone is locked";
            case NO_ACCESS: return "tap mode is off";
            case NOTHING_TO_UNDO: return "nothing to undo";
            case LOCKED: return "the phone is locked, and this deck can't be read aloud (" + ReviewSession.problem() + ")";
            case NO_DECK: return "AnkiDroid didn't open the deck";
            case NOTHING_DUE: return "no cards due in that deck";
            default: return "ok";
        }
    }

    /** What to tell the watch when it opens: how the last press went, or that nothing can work yet. */
    static int now(Context c) {
        return TapService.isOn() || AnkiApi.isAllowed(c) ? WatchPresses.lastStatus() : NO_ACCESS;
    }
}
