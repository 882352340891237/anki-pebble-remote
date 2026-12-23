package com.reviewremote.helper;

import android.content.Context;
import android.content.SharedPreferences;
import android.view.KeyEvent;

/**
 * The watch inputs and the action each one does.
 *
 * The watchapp sends only an input number (same numbers as watchapp/src/c/main.c). This class
 * turns that number into an action (Again, Good, Undo...) using the mapping the user picked in
 * MainActivity; TapService then presses that AnkiDroid button.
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

    /** An action: its label (shown on the watch, names the AnkiDroid button) and a shortcut key. */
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

    /** Shows the card's text on the watch for a few seconds; presses nothing in AnkiDroid. */
    public static final String SHOW_CARD = "Show card";
    private static final int TAP = 6;

    /** Whether a single tap on the watch shows the card. Default off. */
    public static boolean glance(Context c) {
        return SHOW_CARD.equals(get(c, TAP).label);
    }

    public static void setGlance(Context c, boolean on) {
        if (on == glance(c)) return;
        set(c, TAP, on ? new Key(KeyEvent.KEYCODE_INFO, 0, SHOW_CARD) : NONE);
    }

    public static final Key NONE = new Key(KeyEvent.KEYCODE_UNKNOWN, 0, "");

    /**
     * Actions offered in the picker: AnkiDroid's own buttons, pressed by tap mode. Each also keeps
     * AnkiDroid's default shortcut key, used by key mode on the "shizuku-key-mode" branch.
     */
    public static final Key[] PRESETS = {
        new Key(KeyEvent.KEYCODE_SPACE, 0, "Show answer"),
        new Key(KeyEvent.KEYCODE_1, 0, "Again"),
        new Key(KeyEvent.KEYCODE_2, 0, "Hard"),
        new Key(KeyEvent.KEYCODE_3, 0, "Good"),
        new Key(KeyEvent.KEYCODE_4, 0, "Easy"),
        new Key(KeyEvent.KEYCODE_Z, 0, "Undo"),
        new Key(KeyEvent.KEYCODE_R, 0, "Replay"),
        new Key(KeyEvent.KEYCODE_DPAD_UP, 0, "Scroll up"),
        new Key(KeyEvent.KEYCODE_DPAD_DOWN, 0, "Scroll down"),
        new Key(KeyEvent.KEYCODE_MINUS, 0, "Bury card"),
        new Key(KeyEvent.KEYCODE_EQUALS, 0, "Bury note"),
        new Key(KeyEvent.KEYCODE_AT, 0, "Suspend card"),
        new Key(KeyEvent.KEYCODE_1, KeyEvent.META_SHIFT_ON | KeyEvent.META_SHIFT_LEFT_ON, "Suspend note"),
        new Key(KeyEvent.KEYCODE_STAR, 0, "Mark note"),
        new Key(KeyEvent.KEYCODE_1, KeyEvent.META_CTRL_ON | KeyEvent.META_CTRL_LEFT_ON, "Red flag"),
        new Key(KeyEvent.KEYCODE_2, KeyEvent.META_CTRL_ON | KeyEvent.META_CTRL_LEFT_ON, "Orange flag"),
        new Key(KeyEvent.KEYCODE_3, KeyEvent.META_CTRL_ON | KeyEvent.META_CTRL_LEFT_ON, "Green flag"),
        new Key(KeyEvent.KEYCODE_4, KeyEvent.META_CTRL_ON | KeyEvent.META_CTRL_LEFT_ON, "Blue flag"),
        new Key(KeyEvent.KEYCODE_INFO, 0, SHOW_CARD),
    };

    /**
     * Default mapping (user's choice, 22 Dec 2026). AnkiDroid's grade keys first flip the card when
     * the question is showing, then grade it, so no separate "show answer" input is needed.
     */
    private static Key defaultFor(int input) {
        switch (input) {
            case 0: return PRESETS[3];   // Up: Good (3)
            case 1: return PRESETS[1];   // Select: Again (1)
            case 2: return PRESETS[5];   // Down: Undo (Z)
            case 3: return PRESETS[4];   // Hold Up: Easy (4)
            case 4: return PRESETS[2];   // Hold Select: Hard (2)
            case 7: return PRESETS[2];   // Swipe left: Hard
            case 8: return PRESETS[4];   // Swipe right: Easy
            case 9: return PRESETS[3];   // Swipe up: Good
            case 10: return PRESETS[1];  // Swipe down: Again
            case 12: return PRESETS[5];  // Double tap: Undo
            default: return NONE;        // Hold Down, single tap, wrist flick: off
        }
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("mapping", Context.MODE_PRIVATE);
    }

    /** Extra watch inputs that aren't settings: the scroll steps of the scroll gesture. */
    public static final int SCROLL_UP = 13, SCROLL_DOWN = 14;
    /** Start the deck given by name (watch apps before 0.19), and ask for the deck list. */
    public static final int START = 15, DECK_LIST = 16;
    /** The watch keeps the card showing from now on, or no longer. */
    public static final int KEEP_CARD = 17, DROP_CARD = 18;
    static final Key SCROLL_UP_KEY = new Key(KeyEvent.KEYCODE_DPAD_UP, 0, "Scroll up");
    static final Key SCROLL_DOWN_KEY = new Key(KeyEvent.KEYCODE_DPAD_DOWN, 0, "Scroll down");

    public static Key get(Context c, int input) {
        if (input == SCROLL_UP) return SCROLL_UP_KEY;
        if (input == SCROLL_DOWN) return SCROLL_DOWN_KEY;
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
        String mine = shorthand(c);  // typed by hand, so it stays
        prefs(c).edit().clear().putString("shorthand", mine).apply();
    }

    // Watch buzz settings, a bit mask the watch understands (watchapp main.c VIBE_*).
    public static final int VIBE_CLICK = 1;
    public static final int VIBE_HOLD = 2;
    public static final int VIBE_TOUCH = 4;
    public static final int VIBE_FAIL = 8;
    /** Default: no buzz for button presses; buzz for holds, taps and swipes, and failures. */
    public static final int VIBES_DEFAULT = VIBE_HOLD | VIBE_TOUCH | VIBE_FAIL;

    public static int vibes(Context c) {
        return prefs(c).getInt("vibes", VIBES_DEFAULT);
    }

    // Watch screen settings, a bit mask (watchapp main.c DISP_*). Default 0 saves battery.
    public static final int DISP_LIGHT = 1;
    public static final int DISP_LIVE = 2;
    // 4 was the quiet screen, up to 0.17.0. Saved settings can still have it.
    public static final int DISP_CARDS = 8;
    public static final int DISP_HOLD_CARD = 16;
    public static final int DISP_START_CARD = 32;
    /** These are on by default. They are kept the other way round, so that settings saved before they existed fit. */
    private static final int DISP_ON = DISP_HOLD_CARD | DISP_START_CARD;

    public static int display(Context c) {
        return prefs(c).getInt("display", 0) & ~4 ^ DISP_ON;
    }

    /** Whether the watch shows every card: always (a setting, default off), or since it asked for that. */
    static boolean cardsOnWatch(Context c) {
        return ListenerService.keepCard || (display(c) & DISP_CARDS) != 0;
    }

    public static void setDisplay(Context c, int bit, boolean on) {
        int v = display(c);
        prefs(c).edit().putInt("display", (on ? (v | bit) : (v & ~bit)) ^ DISP_ON).apply();
    }

    /** Scrolling long cards by touch: 0 off (use buttons), 1 hold then swipe (default), 2 up/down swipes. */
    public static int scrollMode(Context c) {
        return prefs(c).getInt("scroll_mode", 1);
    }

    public static void setScrollMode(Context c, int mode) {
        prefs(c).edit().putInt("scroll_mode", mode).apply();
    }

    /** Buzz strength: 0 light, 1 medium (default), 2 strong. */
    public static int vibeLevel(Context c) {
        return prefs(c).getInt("vibe_level", 1);
    }

    public static void setVibeLevel(Context c, int level) {
        prefs(c).edit().putInt("vibe_level", level).apply();
    }

    /** When the remote opens on the watch by itself. */
    public static final int OPEN_REVIEW = 0, OPEN_ANKI = 1, OPEN_NEVER = 2;

    public static int openWhen(Context c) {
        // Up to 0.9 this was a yes or no.
        return prefs(c).getInt("open_when", prefs(c).getBoolean("auto_open", true) ? OPEN_REVIEW : OPEN_NEVER);
    }

    public static void setOpenWhen(Context c, int when) {
        prefs(c).edit().putInt("open_when", when).apply();
    }

    /** When it goes back to the watchface by itself, once AnkiDroid is no longer on the screen. */
    public static final int CLOSE_NOW = 0, CLOSE_MINUTE = 1, CLOSE_NEVER = 2;

    public static int closeWhen(Context c) {
        return prefs(c).getInt("close_when", prefs(c).getBoolean("close_with_anki", true) ? CLOSE_NOW : CLOSE_NEVER);
    }

    public static void setCloseWhen(Context c, int when) {
        prefs(c).edit().putInt("close_when", when).apply();
    }

    /** Spanish with Spain's accent; otherwise Latin America's. Default on. */
    public static boolean spain(Context c) {
        return prefs(c).getBoolean("spain", true);
    }

    public static void setSpain(Context c, boolean on) {
        prefs(c).edit().putBoolean("spain", on).apply();
        Pocket.spain = on;
    }

    /** Say what a press did ("Good", "Undone") before the next card. Default on. */
    public static boolean sayActions(Context c) {
        return prefs(c).getBoolean("say_actions", true);
    }

    public static void setSayActions(Context c, boolean on) {
        prefs(c).edit().putBoolean("say_actions", on).apply();
    }

    /** Use this app's voice where AnkiDroid has audio of its own for a card. Default on. */
    public static boolean ownVoice(Context c) {
        return prefs(c).getBoolean("own_voice", true);
    }

    public static void setOwnVoice(Context c, boolean on) {
        prefs(c).edit().putBoolean("own_voice", on).apply();
    }

    /** Silence before the first words, in ms, while a car or Bluetooth speaker wakes up. */
    public static final int[] LEADS = {0, 500, 1000, 2000};

    public static int lead(Context c) {
        int ms = prefs(c).getInt("lead_ms", -1);
        for (int i = 0; i < LEADS.length; i++) if (LEADS[i] == ms) return i;
        // Helper 0.12.0 kept the number of the choice: none, 1 or 2 seconds.
        int old = prefs(c).getInt("lead", 1);
        return old == 0 ? 0 : old + 1;
    }

    public static void setLead(Context c, int which) {
        prefs(c).edit().putInt("lead_ms", LEADS[which]).apply();
    }

    /** What to do with one meaning of several that is in brackets (see Wording.STRESS). */
    public static int brackets(Context c) {
        return prefs(c).getInt("brackets", Wording.STRESS);
    }

    public static void setBrackets(Context c, int how) {
        prefs(c).edit().putInt("brackets", how).apply();
    }

    /** Whether empty brackets on a vocabulary card are said as Wording.DISSIMILAR. */
    public static boolean emptyBrackets(Context c) {
        return prefs(c).getBoolean("empty_brackets", true);
    }

    public static void setEmptyBrackets(Context c, boolean on) {
        prefs(c).edit().putBoolean("empty_brackets", on).apply();
    }

    /** Whether and how the card is shown in Android Auto (CarDisplay.OFF and so on). */
    public static int car(Context c) {
        return prefs(c).getInt("car", CarDisplay.OFF);
    }

    public static void setCar(Context c, int mode) {
        prefs(c).edit().putInt("car", mode).apply();
    }

    /** The user's own shorthand on cards (see Wording.shorthand). */
    public static String shorthand(Context c) {
        return prefs(c).getString("shorthand", "");
    }

    public static void setShorthand(Context c, String rules) {
        prefs(c).edit().putString("shorthand", rules).apply();
    }

    /** Carry on by ear when the screen goes off during a review (decks with spoken cards only). Default on. */
    public static boolean pocket(Context c) {
        return prefs(c).getBoolean("pocket", true);
    }

    public static void setPocket(Context c, boolean on) {
        prefs(c).edit().putBoolean("pocket", on).apply();
    }

    /** Whether cards are also read aloud while AnkiDroid is on screen. */
    public static boolean aloud(Context c) {
        return prefs(c).getBoolean("aloud", true);
    }

    public static void setAloud(Context c, boolean on) {
        prefs(c).edit().putBoolean("aloud", on).apply();
    }

    public static void setVibe(Context c, int bit, boolean on) {
        int v = vibes(c);
        prefs(c).edit().putInt("vibes", on ? (v | bit) : (v & ~bit)).apply();
    }
}
