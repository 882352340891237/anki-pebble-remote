package com.reviewremote.helper;

import android.content.Context;
import android.content.SharedPreferences;
import android.view.KeyEvent;

/**
 * The watch inputs and the key each one sends.
 *
 * The watchapp sends only an input number (see INPUT_* below, same numbers as
 * watchapp/src/c/main.c). This class turns that number into a key press, using the mapping the
 * user picked in MainActivity. AnkiDroid then decides what the key does (Settings > Controls), just
 * as it does for a Bluetooth keyboard or game controller.
 */
public final class Inputs {
    private Inputs() {}

    public static final int COUNT = 13;

    public static final String[] NAMES = {
        "Up button", "Select button", "Down button",
        "Hold Up", "Hold Select", "Hold Down",
        "Tap screen", "Swipe left", "Swipe right", "Swipe up", "Swipe down",
        "Wrist flick", "Double tap",
    };

    /** A key to send: a key code, its modifier keys and a short label shown on the watch. */
    public static final class Key {
        public final int code;
        public final int meta;
        public final String label;

        public Key(int code, int meta, String label) {
            this.code = code;
            this.meta = meta;
            this.label = label;
        }

        public boolean isNone() {
            return code == KeyEvent.KEYCODE_UNKNOWN;
        }

        /** Human-readable name of the key itself, such as "Ctrl+Z" or "BUTTON_A". */
        public String keyName() {
            if (isNone()) return "nothing";
            String name = KeyEvent.keyCodeToString(code).replace("KEYCODE_", "");
            if ((meta & KeyEvent.META_CTRL_ON) != 0) name = "Ctrl+" + name;
            if ((meta & KeyEvent.META_SHIFT_ON) != 0) name = "Shift+" + name;
            if ((meta & KeyEvent.META_ALT_ON) != 0) name = "Alt+" + name;
            return name;
        }

        String encode() {
            return code + ":" + meta + ":" + label.replace(":", " ");
        }

        static Key decode(String s) {
            String[] p = s.split(":", 3);
            return new Key(Integer.parseInt(p[0]), Integer.parseInt(p[1]), p.length > 2 ? p[2] : "");
        }
    }

    public static final Key NONE = new Key(KeyEvent.KEYCODE_UNKNOWN, 0, "");

    /**
     * Keys offered in the picker. The first group matches AnkiDroid's default keyboard shortcuts,
     * so the remote works without changing anything in AnkiDroid. The gamepad buttons are for
     * people who already set AnkiDroid up for a game controller such as an 8BitDo Zero 2.
     */
    public static final Key[] PRESETS = {
        new Key(KeyEvent.KEYCODE_SPACE, 0, "Show/Good"),
        new Key(KeyEvent.KEYCODE_ENTER, 0, "Show"),
        new Key(KeyEvent.KEYCODE_1, 0, "Again"),
        new Key(KeyEvent.KEYCODE_2, 0, "Hard"),
        new Key(KeyEvent.KEYCODE_3, 0, "Good"),
        new Key(KeyEvent.KEYCODE_4, 0, "Easy"),
        new Key(KeyEvent.KEYCODE_Z, 0, "Undo"),
        new Key(KeyEvent.KEYCODE_Z, KeyEvent.META_CTRL_ON | KeyEvent.META_CTRL_LEFT_ON, "Undo"),
        new Key(KeyEvent.KEYCODE_BUTTON_A, 0, "A"),
        new Key(KeyEvent.KEYCODE_BUTTON_B, 0, "B"),
        new Key(KeyEvent.KEYCODE_BUTTON_X, 0, "X"),
        new Key(KeyEvent.KEYCODE_BUTTON_Y, 0, "Y"),
        new Key(KeyEvent.KEYCODE_BUTTON_L1, 0, "L"),
        new Key(KeyEvent.KEYCODE_BUTTON_R1, 0, "R"),
        new Key(KeyEvent.KEYCODE_BUTTON_START, 0, "Start"),
        new Key(KeyEvent.KEYCODE_BUTTON_SELECT, 0, "Select"),
        new Key(KeyEvent.KEYCODE_DPAD_UP, 0, "D-pad up"),
        new Key(KeyEvent.KEYCODE_DPAD_DOWN, 0, "D-pad down"),
        new Key(KeyEvent.KEYCODE_DPAD_LEFT, 0, "D-pad left"),
        new Key(KeyEvent.KEYCODE_DPAD_RIGHT, 0, "D-pad right"),
    };

    /**
     * Default mapping (user's choice, 22 Dec 2026). AnkiDroid's grade keys first flip the card when
     * the question is showing, then grade it, so no separate "show answer" input is needed.
     */
    private static Key defaultFor(int input) {
        switch (input) {
            case 0: return PRESETS[4];   // Up: Good (3)
            case 1: return PRESETS[2];   // Select: Again (1)
            case 2: return PRESETS[6];   // Down: Undo (Z)
            case 3: return PRESETS[5];   // Hold Up: Easy (4)
            case 4: return PRESETS[3];   // Hold Select: Hard (2)
            case 7: return PRESETS[3];   // Swipe left: Hard
            case 8: return PRESETS[5];   // Swipe right: Easy
            case 9: return PRESETS[4];   // Swipe up: Good
            case 10: return PRESETS[2];  // Swipe down: Again
            case 12: return PRESETS[6];  // Double tap: Undo
            default: return NONE;        // Hold Down, single tap, wrist flick: off
        }
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("mapping", Context.MODE_PRIVATE);
    }

    public static Key get(Context c, int input) {
        if (input < 0 || input >= COUNT) return NONE;
        String s = prefs(c).getString("in" + input, null);
        if (s == null) return defaultFor(input);
        try {
            return Key.decode(s);
        } catch (RuntimeException e) {
            return defaultFor(input);
        }
    }

    public static void set(Context c, int input, Key key) {
        prefs(c).edit().putString("in" + input, key.encode()).apply();
    }

    public static void resetAll(Context c) {
        prefs(c).edit().clear().apply();
    }
}
