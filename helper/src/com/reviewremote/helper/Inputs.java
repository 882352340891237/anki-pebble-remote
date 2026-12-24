package com.reviewremote.helper;

import android.content.Context;
import android.content.SharedPreferences;

import com.reviewremote.helper.wording.Rule;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The watch inputs, the action each one does, and all the other settings.
 *
 * The watchapp sends only an input number (same numbers as watchapp/src/c/app.h). This class turns
 * that into an action (Again, Good, Undo...) using the choices made in MainActivity.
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

    /** Shows the card's text on the watch for a few seconds; presses nothing in AnkiDroid. */
    public static final String SHOW_CARD = "Show card";
    private static final int TAP = 6;

    /** Whether a single tap on the watch shows the card. Default off. */
    public static boolean glance(Context c) {
        return SHOW_CARD.equals(get(c, TAP));
    }

    public static void setGlance(Context c, boolean on) {
        if (on == glance(c)) return;
        set(c, TAP, on ? SHOW_CARD : NONE);
    }

    /** Turns all reading aloud off or on, the same switch as on the phone's first screen. */
    public static final String VOICE = "Voice on/off";

    /** Nothing at all. */
    public static final String NONE = "";
    public static final String SCROLL_UP_STEP = "Scroll up", SCROLL_DOWN_STEP = "Scroll down";

    /** Every action there is. The watch shows them as they are; all but the last two press something in AnkiDroid. */
    public static final List<String> ACTIONS = Arrays.asList("Show answer", "Again", "Hard", "Good", "Easy", "Undo",
            "Replay", SCROLL_UP_STEP, SCROLL_DOWN_STEP, "Bury card", "Bury note", "Suspend card", "Suspend note",
            "Mark note", "Red flag", "Orange flag", "Green flag", "Blue flag", SHOW_CARD, VOICE);

    /** What each input does until it's changed. The same list is in watchapp/src/c/main.c. */
    private static final String[] DEFAULTS = {
        "Good", "Again", "Undo", "Easy", "Hard", "Voice on/off",
        NONE, "Hard", "Easy", "Good", "Again", NONE, "Undo",
    };

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("mapping", Context.MODE_PRIVATE);
    }

    /** Extra watch inputs that aren't settings: the scroll steps of the scroll gesture. */
    public static final int SCROLL_UP = 13, SCROLL_DOWN = 14;
    /** The watch asks for the deck list. */
    public static final int DECK_LIST = 16;
    /** The watch keeps the card showing from now on, or no longer. */
    public static final int KEEP_CARD = 17, DROP_CARD = 18;
    /** Hold Select on the watch's deck list: reading aloud off or on. */
    public static final int VOICE_SWITCH = 19;

    public static String get(Context c, int input) {
        if (input == SCROLL_UP) return SCROLL_UP_STEP;
        if (input == SCROLL_DOWN) return SCROLL_DOWN_STEP;
        if (input < 0 || input >= COUNT) return NONE;
        String s = prefs(c).getString("in" + input, DEFAULTS[input]);
        s = s.substring(s.lastIndexOf(':') + 1);  // up to 0.20.0 a key code came first: "10:0:Good"
        return s.equals(NONE) || ACTIONS.contains(s) ? s : DEFAULTS[input];
    }

    public static void set(Context c, int input, String action) {
        prefs(c).edit().putString("in" + input, action).apply();
    }

    public static void resetAll(Context c) {
        String mine = Rule.format(rules(c));  // made by hand, so they stay
        prefs(c).edit().clear().putString("rules", mine).apply();
    }

    // Watch buzz settings, a bit mask the watch understands (VIBE_* in its app.h).
    public static final int VIBE_CLICK = 1;
    public static final int VIBE_HOLD = 2;
    public static final int VIBE_TOUCH = 4;
    public static final int VIBE_FAIL = 8;
    /** Default: no buzz for button presses; buzz for holds, taps and swipes, and failures. */
    public static final int VIBES_DEFAULT = VIBE_HOLD | VIBE_TOUCH | VIBE_FAIL;

    public static int vibes(Context c) {
        return prefs(c).getInt("vibes", VIBES_DEFAULT);
    }

    // Watch screen settings, a bit mask (DISP_* in its app.h). Default 0 saves battery.
    public static final int DISP_LIGHT = 1;
    public static final int DISP_LIVE = 2;
    // 4 was the quiet screen, up to 0.17.0. Saved settings can still have it.
    public static final int DISP_CARDS = 8;
    public static final int DISP_HOLD_CARD = 16;
    public static final int DISP_START_CARD = 32;
    public static final int DISP_AUTOSCROLL = 64;
    /** Not a setting: sent to the watch so that it shows whether reading aloud is off (see muted). */
    public static final int DISP_MUTED = 512;
    /** Bits 7 and 8: the smallest card text, 0 small (Gothic 18), 1 medium (24), 2 large (28). */
    private static final int DISP_TEXT_SHIFT = 7, DISP_TEXT = 3 << DISP_TEXT_SHIFT;

    public static int textSize(Context c) {
        return (display(c) & DISP_TEXT) >> DISP_TEXT_SHIFT;
    }

    public static void setTextSize(Context c, int size) {
        int v = display(c) & ~DISP_TEXT | (size << DISP_TEXT_SHIFT);
        prefs(c).edit().putInt("display", v ^ DISP_ON).apply();
    }
    /** These are on by default. They are kept the other way round, so that settings saved before they existed fit. */
    private static final int DISP_ON = DISP_HOLD_CARD | DISP_START_CARD;

    public static int display(Context c) {
        return prefs(c).getInt("display", 0) & ~4 & ~DISP_MUTED ^ DISP_ON;
    }

    /** What the watch is sent: the settings, and whether reading aloud is off. */
    static int displayForWatch(Context c) {
        return display(c) | (muted(c) ? DISP_MUTED : 0);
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

    /**
     * Starting a deck from the watch while the phone is unlocked: open it in AnkiDroid on the phone, or
     * (default) review it on the watch and leave the phone free for other things, unless AnkiDroid is
     * on the screen already. Decks that need the phone (neither read aloud nor ticked for the watch)
     * always open on the phone.
     */
    public static final int START_PHONE = 0, START_IF_ANKI = 1;

    public static int startWhere(Context c) {
        return prefs(c).getInt("start_where", START_IF_ANKI);
    }

    public static void setStartWhere(Context c, int where) {
        prefs(c).edit().putInt("start_where", where).apply();
    }

    /**
     * Unlocking the phone during a review on the watch: carry on on the watch until AnkiDroid's review
     * screen is opened (default), or hand the review over to AnkiDroid's screen at once.
     */
    public static boolean unlockKeeps(Context c) {
        return prefs(c).getBoolean("unlock_keeps", true);
    }

    public static void setUnlockKeeps(Context c, boolean on) {
        prefs(c).edit().putBoolean("unlock_keeps", on).apply();
    }

    /**
     * Reviewing by ear: the first Undo reads the card again, and a second one soon after goes back to
     * the card before. Default on. Off: every Undo goes back.
     */
    public static boolean undoRereads(Context c) {
        return prefs(c).getBoolean("undo_rereads", true);
    }

    public static void setUndoRereads(Context c, boolean on) {
        prefs(c).edit().putBoolean("undo_rereads", on).apply();
    }

    /** When the remote opens on the watch by itself. */
    public static final int OPEN_REVIEW = 0, OPEN_ANKI = 1, OPEN_NEVER = 2, OPEN_ALWAYS = 3;

    public static int openWhen(Context c) {
        // Up to 0.9 this was a yes or no.
        return prefs(c).getInt("open_when", prefs(c).getBoolean("auto_open", true) ? OPEN_REVIEW : OPEN_NEVER);
    }

    public static void setOpenWhen(Context c, int when) {
        prefs(c).edit().putInt("open_when", when).apply();
    }

    /**
     * How many seconds after AnkiDroid's review screen has gone the remote goes back to the
     * watchface, if the phone opened it; NEVER for never. Up to 0.27 this was a choice of
     * "when you leave AnkiDroid" (about 2 s), "a minute after" or "never".
     */
    public static final int NEVER = -1;
    public static final int[] CLOSE_TIMES = {2, 30, 60, 300, NEVER};

    public static int closeAfter(Context c) {
        SharedPreferences p = prefs(c);
        if (p.contains("close_after")) return p.getInt("close_after", 30);
        if (!p.contains("close_when") && !p.contains("close_with_anki")) return 30;
        int was = p.getInt("close_when", p.getBoolean("close_with_anki", true) ? 0 : 2);
        return was == 0 ? 2 : was == 1 ? 60 : NEVER;
    }

    /** Seconds with nothing happening before the remote closes, however it was opened; NEVER for never. */
    public static final int[] IDLE_TIMES = {30, 60, 120, 300, NEVER};

    public static int idleClose(Context c) {
        return prefs(c).getInt("idle_close", 60);
    }

    public static void setIdleClose(Context c, int seconds) {
        prefs(c).edit().putInt("idle_close", seconds).apply();
    }

    public static void setCloseAfter(Context c, int seconds) {
        prefs(c).edit().putInt("close_after", seconds).apply();
    }

    /**
     * The voice picked for each language that has one, by language code. The names are the speech
     * engine's own. Languages without one here have the voice that Voices.automatic picks.
     */
    public static Map<String, String> voices(Context c) {
        Map<String, String> out = new TreeMap<>();
        for (Map.Entry<String, ?> e : prefs(c).getAll().entrySet()) {
            if (e.getKey().startsWith(PICKED_VOICE)) out.put(e.getKey().substring(PICKED_VOICE.length()), String.valueOf(e.getValue()));
        }
        return out;
    }

    private static final String PICKED_VOICE = "voice_";

    /** Picks a voice, or null to leave it to the app. */
    public static void setVoice(Context c, String language, String voice) {
        prefs(c).edit().putString(PICKED_VOICE + language, voice).apply();  // null removes it
        Voices.changed();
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
    public static final int[] LEADS = {0, 250, 500, 1000, 2000};

    public static int lead(Context c) {
        int ms = prefs(c).getInt("lead_ms", -1);
        for (int i = 0; i < LEADS.length; i++) if (LEADS[i] == ms) return i;
        // Helper 0.12.0 kept the number of the choice: none, 1 or 2 seconds.
        int old = prefs(c).getInt("lead", -1);
        return old < 0 ? 2 : old == 0 ? 0 : old + 2;
    }

    public static void setLead(Context c, int which) {
        prefs(c).edit().putInt("lead_ms", LEADS[which]).apply();
    }

    /** Whether "the" and "to" are added to English meanings that leave them out (see wording/Articles.java). */
    public static boolean sayThe(Context c) {
        return prefs(c).getBoolean("say_the", true);
    }

    public static void setSayThe(Context c, boolean on) {
        prefs(c).edit().putBoolean("say_the", on).apply();
    }

    /** Whether and how the card is shown in Android Auto (CarDisplay.OFF and so on). */
    public static int car(Context c) {
        SharedPreferences p = prefs(c);
        // 0.26.0 made big text without the title lines the first choice: switch to it once.
        if (!p.getBoolean("car_v26", false)) {
            int was = p.getInt("car", CarDisplay.OFF);
            p.edit().putBoolean("car_v26", true).putInt("car", was == CarDisplay.OFF ? was : CarDisplay.BIG_ONLY).apply();
        }
        return p.getInt("car", CarDisplay.OFF);
    }

    /** Android Auto's picture for the full screen player (whole picture) instead of the card beside the map. */
    public static boolean carWide(Context c) {
        return prefs(c).getBoolean("car_wide", false);
    }

    public static void setCarWide(Context c, boolean wide) {
        prefs(c).edit().putBoolean("car_wide", wide).apply();
    }

    public static void setCar(Context c, int mode) {
        prefs(c).edit().putInt("car", mode).apply();
    }

    /** The code of the language the user knows, which their decks explain things in. */
    public static String home(Context c) {
        return prefs(c).getString("home", "en");
    }

    public static void setHome(Context c, String code) {
        prefs(c).edit().putString("home", code).apply();
    }

    /** The signs on the user's cards and what to do with them ("My rules"). */
    public static List<Rule> rules(Context c) {
        SharedPreferences p = prefs(c);
        if (p.contains("rules")) return Rule.parseAll(p.getString("rules", ""), null);
        // Up to 0.28 there were My shorthand and two settings about brackets. The third choice for
        // these, leaving a meaning out, has no rule: it is read like the others.
        return Rule.fromOldSettings(home(c).equals("en"), p.getString("shorthand", ""),
                p.getBoolean("empty_brackets", true), p.getInt("brackets", 0) == 0);
    }

    public static void setRules(Context c, List<Rule> rules) {
        prefs(c).edit().putString("rules", Rule.format(rules)).apply();
    }

    /** What the last change to the rules or the last paste replaced (see Backup), or "". */
    public static String undo(Context c) {
        return prefs(c).getString("undo", "");
    }

    public static void setUndo(Context c, String settings) {
        prefs(c).edit().putString("undo", settings).apply();
    }

    /** Carry on by ear when the screen goes off during a review (decks with spoken cards only). Default on. */
    public static boolean pocket(Context c) {
        return prefs(c).getBoolean("pocket", true);
    }

    public static void setPocket(Context c, boolean on) {
        prefs(c).edit().putBoolean("pocket", on).apply();
    }

    /** Whether cards are also read aloud while AnkiDroid is on screen. */
    /**
     * The one switch for all reading aloud, on the first screen and in quick settings. Off: nothing is
     * said and the music is left alone, whatever the decks and the other settings say.
     */
    public static boolean muted(Context c) {
        return prefs(c).getBoolean("muted", false);
    }

    public static void setMuted(Context c, boolean on) {
        prefs(c).edit().putBoolean("muted", on).apply();
        Scripts.forget();
        if (on) Pocket.hush();  // a card being read stops at once
        AloudTile.refresh(c);
        WatchLink.sendDisplay(c);
    }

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
