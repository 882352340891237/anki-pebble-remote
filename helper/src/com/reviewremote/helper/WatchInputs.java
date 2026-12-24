package com.reviewremote.helper;

import android.content.Context;

/**
 * The inputs of the watch and the action each one does.
 *
 * The watch only sends the number of an input (INPUT_* in watchapp/src/c/app.h), and this turns it into one of the
 * {@link Actions}. So a choice made on the phone counts at once, whatever the watch knows about it.
 */
final class WatchInputs {
    private WatchInputs() {}

    static final int UP = 0, SELECT = 1, DOWN = 2, HOLD_UP = 3, HOLD_SELECT = 4, HOLD_DOWN = 5;
    static final int TAP = 6, SWIPE_LEFT = 7, SWIPE_RIGHT = 8, SWIPE_UP = 9, SWIPE_DOWN = 10, WRIST_FLICK = 11, DOUBLE_TAP = 12;
    /** How many inputs there are to choose an action for. */
    static final int COUNT = 13;

    // What the watch also sends, with nothing to choose. 15 is no longer used.
    /** The steps of the scroll gesture. */
    static final int SCROLL_UP = 13, SCROLL_DOWN = 14;
    static final int DECK_LIST = 16;
    /** The watch keeps the card showing from now on, or no longer. */
    static final int KEEP_CARD = 17, DROP_CARD = 18;
    /** Hold Select on the watch's deck list: reading aloud off or on. */
    static final int VOICE_SWITCH = 19;

    static final String[] NAMES = {
        "Up button", "Select button", "Down button",
        "Hold Up", "Hold Select", "Hold Down",
        "Tap screen", "Swipe left", "Swipe right", "Swipe up", "Swipe down",
        "Wrist flick", "Double tap",
    };

    /** What each input does until it's changed. The watch has the same list for its labels (default_labels in main.c). */
    private static final String[] DEFAULTS = {
        Actions.GOOD, Actions.AGAIN, Actions.UNDO,
        Actions.EASY, Actions.HARD, Actions.VOICE,
        Actions.NONE, Actions.HARD, Actions.EASY, Actions.GOOD, Actions.AGAIN,
        Actions.NONE, Actions.UNDO,
    };

    private static String key(int input) {
        return "in" + input;
    }

    static String action(Context c, int input) {
        if (input == SCROLL_UP) return Actions.SCROLL_UP;
        if (input == SCROLL_DOWN) return Actions.SCROLL_DOWN;
        if (input < 0 || input >= COUNT) return Actions.NONE;
        String saved = Settings.prefs(c).getString(key(input), DEFAULTS[input]);
        saved = saved.substring(saved.lastIndexOf(':') + 1);  // up to 0.20.0 a key code came first: "10:0:Good"
        return saved.equals(Actions.NONE) || Actions.ALL.contains(saved) ? saved : DEFAULTS[input];
    }

    static void setAction(Context c, int input, String action) {
        Settings.prefs(c).edit().putString(key(input), action).apply();
    }

    /** For the log. */
    static String name(int input) {
        return input < COUNT ? NAMES[input] : input == SCROLL_UP || input == SCROLL_DOWN ? "Scroll gesture" : "input " + input;
    }

    /** Whether a single tap on the watch shows the card. */
    static boolean tapShowsCard(Context c) {
        return action(c, TAP).equals(Actions.SHOW_CARD);
    }

    static void setTapShowsCard(Context c, boolean on) {
        if (on != tapShowsCard(c)) setAction(c, TAP, on ? Actions.SHOW_CARD : Actions.NONE);
    }
}
