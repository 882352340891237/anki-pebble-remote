package com.reviewremote.helper;

import java.util.Arrays;
import java.util.List;

/**
 * What an input on the watch can do. The names are shown on the phone and on the watch, and they are how the choice is
 * saved, so they can't change. Those of AnkiDroid's own buttons are AnkiDroid's English names.
 */
final class Actions {
    private Actions() {}

    /** Nothing at all. */
    static final String NONE = "";
    static final String SHOW_ANSWER = "Show answer", AGAIN = "Again", HARD = "Hard", GOOD = "Good", EASY = "Easy";
    static final String UNDO = "Undo", REPLAY = "Replay", SCROLL_UP = "Scroll up", SCROLL_DOWN = "Scroll down";
    static final String BURY_CARD = "Bury card", BURY_NOTE = "Bury note", SUSPEND_CARD = "Suspend card", SUSPEND_NOTE = "Suspend note";
    static final String MARK_NOTE = "Mark note";
    static final String RED_FLAG = "Red flag", ORANGE_FLAG = "Orange flag", GREEN_FLAG = "Green flag", BLUE_FLAG = "Blue flag";
    /** Shows the card's text on the watch for a few seconds; presses nothing in AnkiDroid. */
    static final String SHOW_CARD = "Show card";
    /** Turns all reading aloud off or on, the same switch as on the phone's first screen. */
    static final String VOICE = "Voice on/off";

    /** Every action there is, in the order of the list to choose from. */
    static final List<String> ALL = Arrays.asList(SHOW_ANSWER, AGAIN, HARD, GOOD, EASY, UNDO, REPLAY, SCROLL_UP, SCROLL_DOWN,
            BURY_CARD, BURY_NOTE, SUSPEND_CARD, SUSPEND_NOTE, MARK_NOTE, RED_FLAG, ORANGE_FLAG, GREEN_FLAG, BLUE_FLAG, SHOW_CARD, VOICE);

    /** AnkiDroid's number for a grade ("ease"), or 0 if the action isn't one. */
    static int grade(String action) {
        switch (action) {
            case AGAIN: return 1;
            case HARD: return 2;
            case GOOD: return 3;
            case EASY: return 4;
            default: return 0;
        }
    }

    static boolean isScroll(String action) {
        return action.equals(SCROLL_UP) || action.equals(SCROLL_DOWN);
    }
}
