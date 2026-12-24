package com.reviewremote.helper;

import android.content.Context;
import android.content.SharedPreferences;

import com.reviewremote.helper.wording.Rule;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The settings, except what each input on the watch does ({@link WatchInputs}) and which decks are used
 * ({@link DeckChoices}).
 *
 * The keys and the numbers behind the choices are on people's phones, so they never change their meaning. Where one was
 * replaced by a better one, the getter still understands the old one.
 */
final class Settings {
    private Settings() {}

    /** Among the choices of a number of seconds. */
    static final int NEVER = -1;

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("mapping", Context.MODE_PRIVATE);
    }

    private static void save(Context c, String key, boolean value) {
        prefs(c).edit().putBoolean(key, value).apply();
    }

    private static void save(Context c, String key, int value) {
        prefs(c).edit().putInt(key, value).apply();
    }

    /** Puts everything back to how it started, what the inputs do included. The rules were made by hand, so they stay. */
    static void reset(Context c) {
        String rules = Rule.format(rules(c));
        prefs(c).edit().clear().putString(RULES, rules).apply();
    }

    // ------------------------------------------------------------------ buzz

    private static final String BUZZES = "vibes", BUZZ_STRENGTH = "vibe_level";
    /** When the watch buzzes: bits of a number that the watch understands (BUZZ_* in its app.h). */
    static final int BUZZ_PRESS = 1, BUZZ_HOLD = 2, BUZZ_TOUCH = 4, BUZZ_FAIL = 8;
    /** A button press can be felt by itself. */
    private static final int BUZZ_DEFAULT = BUZZ_HOLD | BUZZ_TOUCH | BUZZ_FAIL;

    static int buzzes(Context c) {
        return prefs(c).getInt(BUZZES, BUZZ_DEFAULT);
    }

    static boolean buzzesFor(Context c, int bit) {
        return (buzzes(c) & bit) != 0;
    }

    static void setBuzzesFor(Context c, int bit, boolean on) {
        save(c, BUZZES, on ? buzzes(c) | bit : buzzes(c) & ~bit);
    }

    /** 0 light, 1 medium, 2 strong. */
    static int buzzStrength(Context c) {
        return prefs(c).getInt(BUZZ_STRENGTH, 1);
    }

    static void setBuzzStrength(Context c, int strength) {
        save(c, BUZZ_STRENGTH, strength);
    }

    // ------------------------------------------------------------------ the watch's screen

    private static final String DISPLAY = "display", SCROLL_MODE = "scroll_mode";
    /** What the watch's screen does: bits of a number that the watch understands (DISPLAY_* in its app.h). */
    static final int DISPLAY_LIGHT = 1, DISPLAY_SECONDS = 2, DISPLAY_CARDS = 8, DISPLAY_HOLD_FOR_CARD = 16,
            DISPLAY_CARD_AFTER_START = 32, DISPLAY_AUTOSCROLL = 64;
    /** The quiet screen, up to 0.17.0. Saved settings can still have it. */
    private static final int DISPLAY_RETIRED = 4;
    /** Two bits: the smallest text of a card, 0 small (Gothic 18), 1 medium (24), 2 large (28). */
    private static final int TEXT_SIZE_SHIFT = 7, DISPLAY_TEXT_SIZE = 3 << TEXT_SIZE_SHIFT;
    /** Not a setting: sent to the watch so that it shows whether reading aloud is off (see isMuted). */
    private static final int DISPLAY_MUTED = 512;
    /** These are on by default. They are kept the other way round, so that settings saved before they existed fit. */
    private static final int DISPLAY_KEPT_INVERTED = DISPLAY_HOLD_FOR_CARD | DISPLAY_CARD_AFTER_START;

    private static int display(Context c) {
        return prefs(c).getInt(DISPLAY, 0) & ~DISPLAY_RETIRED & ~DISPLAY_MUTED ^ DISPLAY_KEPT_INVERTED;
    }

    private static void saveDisplay(Context c, int display) {
        save(c, DISPLAY, display ^ DISPLAY_KEPT_INVERTED);
    }

    static boolean displays(Context c, int bit) {
        return (display(c) & bit) != 0;
    }

    static void setDisplays(Context c, int bit, boolean on) {
        saveDisplay(c, on ? display(c) | bit : display(c) & ~bit);
    }

    static int textSize(Context c) {
        return (display(c) & DISPLAY_TEXT_SIZE) >> TEXT_SIZE_SHIFT;
    }

    static void setTextSize(Context c, int size) {
        saveDisplay(c, display(c) & ~DISPLAY_TEXT_SIZE | size << TEXT_SIZE_SHIFT);
    }

    /** All of it in one number for the watch. */
    static int displayForWatch(Context c) {
        return display(c) | (isMuted(c) ? DISPLAY_MUTED : 0);
    }

    /** Whether the watch gets every card: always (a setting), or since a finger was held on it. */
    static boolean showsCardsOnWatch(Context c) {
        return RemoteState.keepsCard() || displays(c, DISPLAY_CARDS);
    }

    /** Scrolling long cards by touch. */
    static final int SCROLL_OFF = 0, SCROLL_HOLD_AND_SLIDE = 1, SCROLL_SWIPE = 2;

    static int scrollMode(Context c) {
        return prefs(c).getInt(SCROLL_MODE, SCROLL_HOLD_AND_SLIDE);
    }

    static void setScrollMode(Context c, int mode) {
        save(c, SCROLL_MODE, mode);
    }

    // ------------------------------------------------------------------ opening and closing the remote

    private static final String OPEN_WHEN = "open_when", CLOSE_AFTER = "close_after", IDLE_CLOSE = "idle_close";
    /** Replaced by OPEN_WHEN after 0.9: a yes or no. */
    private static final String OLD_OPEN = "auto_open";
    /** Replaced by CLOSE_AFTER after 0.27: when you leave AnkiDroid (0), a minute after (1) or never (2), and before that a yes or no. */
    private static final String OLD_CLOSE_WHEN = "close_when", OLD_CLOSE = "close_with_anki";

    /** When the remote opens on the watch by itself. */
    static final int OPEN_REVIEW = 0, OPEN_ANKI = 1, OPEN_NEVER = 2, OPEN_ALWAYS = 3;

    static int openWhen(Context c) {
        return prefs(c).getInt(OPEN_WHEN, prefs(c).getBoolean(OLD_OPEN, true) ? OPEN_REVIEW : OPEN_NEVER);
    }

    static void setOpenWhen(Context c, int when) {
        save(c, OPEN_WHEN, when);
    }

    /** The choices for {@link #closeAfterSeconds} and for {@link #idleCloseSeconds}. */
    static final int[] CLOSE_TIMES = {2, 30, 60, 300, NEVER}, IDLE_CLOSE_TIMES = {30, 60, 120, 300, NEVER};

    /** How long after AnkiDroid's review screen has gone the remote closes, if the phone opened it. */
    static int closeAfterSeconds(Context c) {
        SharedPreferences prefs = prefs(c);
        if (prefs.contains(CLOSE_AFTER) || !prefs.contains(OLD_CLOSE_WHEN) && !prefs.contains(OLD_CLOSE)) {
            return prefs.getInt(CLOSE_AFTER, 30);
        }
        int old = prefs.getInt(OLD_CLOSE_WHEN, prefs.getBoolean(OLD_CLOSE, true) ? 0 : 2);
        return old == 0 ? 2 : old == 1 ? 60 : NEVER;
    }

    static void setCloseAfterSeconds(Context c, int seconds) {
        save(c, CLOSE_AFTER, seconds);
    }

    /** How long nothing has to happen before the remote closes, however it was opened. */
    static int idleCloseSeconds(Context c) {
        return prefs(c).getInt(IDLE_CLOSE, 60);
    }

    static void setIdleCloseSeconds(Context c, int seconds) {
        save(c, IDLE_CLOSE, seconds);
    }

    // ------------------------------------------------------------------ on the phone's screen or on the watch

    private static final String START_WHERE = "start_where", UNLOCK_KEEPS = "unlock_keeps", CARRIES_ON = "pocket", UNDO_REREADS = "undo_rereads";

    /**
     * Starting a deck from the watch while the phone is unlocked: open it in AnkiDroid on the phone, or review it on the
     * watch and leave the phone free for other things, unless AnkiDroid is on the screen already. Decks that need the
     * phone (neither read aloud nor ticked for the watch) always open on the phone.
     */
    static final int START_PHONE = 0, START_WATCH = 1;

    static int startWhere(Context c) {
        return prefs(c).getInt(START_WHERE, START_WATCH);
    }

    static void setStartWhere(Context c, int where) {
        save(c, START_WHERE, where);
    }

    /**
     * Unlocking the phone during a review on the watch: carry on on the watch until AnkiDroid's review screen is opened,
     * or else hand the review over to AnkiDroid's screen at once.
     */
    static boolean unlockKeepsWatch(Context c) {
        return prefs(c).getBoolean(UNLOCK_KEEPS, true);
    }

    static void setUnlockKeepsWatch(Context c, boolean keeps) {
        save(c, UNLOCK_KEEPS, keeps);
    }

    /** Whether a review carries on by ear when the phone's screen goes off. Only for decks that are read aloud or on the watch. */
    static boolean carriesOnLocked(Context c) {
        return prefs(c).getBoolean(CARRIES_ON, true);
    }

    static void setCarriesOnLocked(Context c, boolean on) {
        save(c, CARRIES_ON, on);
    }

    /**
     * Reviewing by ear: the first Undo reads the card again, and a second one soon after goes back to the card before.
     * Off: every Undo goes back.
     */
    static boolean undoRereads(Context c) {
        return prefs(c).getBoolean(UNDO_REREADS, true);
    }

    static void setUndoRereads(Context c, boolean on) {
        save(c, UNDO_REREADS, on);
    }

    // ------------------------------------------------------------------ reading aloud

    private static final String MUTED = "muted", READS_ON_SCREEN = "aloud", SAYS_ACTIONS = "say_actions", OWN_VOICE = "own_voice";
    private static final String LEAD_TIME = "lead_ms", VOICE = "voice_";
    /** Replaced by LEAD_TIME after 0.12.0: the number of the choice: none, 1 or 2 seconds. */
    private static final String OLD_LEAD = "lead";

    /**
     * The one switch for all reading aloud, on the first screen and in quick settings (see {@link VoiceSwitch}). Off:
     * nothing is said and the music is left alone, whatever the decks and the other settings say.
     */
    static boolean isMuted(Context c) {
        return prefs(c).getBoolean(MUTED, false);
    }

    /** Only for {@link VoiceSwitch}, which also tells everything that shows it. */
    static void saveMuted(Context c, boolean isMuted) {
        save(c, MUTED, isMuted);
    }

    /** Whether cards are also read aloud while AnkiDroid is on the screen. */
    static boolean readsOnScreen(Context c) {
        return prefs(c).getBoolean(READS_ON_SCREEN, true);
    }

    static void setReadsOnScreen(Context c, boolean on) {
        save(c, READS_ON_SCREEN, on);
    }

    /** Whether to say what a press did ("Good", "Undone") before the next card. */
    static boolean saysActions(Context c) {
        return prefs(c).getBoolean(SAYS_ACTIONS, true);
    }

    static void setSaysActions(Context c, boolean on) {
        save(c, SAYS_ACTIONS, on);
    }

    /** Whether to use this app's voice where AnkiDroid would read a card with its own. */
    static boolean usesOwnVoice(Context c) {
        return prefs(c).getBoolean(OWN_VOICE, true);
    }

    static void setUsesOwnVoice(Context c, boolean on) {
        save(c, OWN_VOICE, on);
    }

    /** The choices of silence before the first words, in milliseconds, while a car or Bluetooth speaker wakes up. */
    static final int[] LEAD_TIMES = {0, 250, 500, 1000, 2000};

    /** Which of the LEAD_TIMES is chosen. */
    static int leadTime(Context c) {
        int milliseconds = prefs(c).getInt(LEAD_TIME, -1);
        for (int i = 0; i < LEAD_TIMES.length; i++) if (LEAD_TIMES[i] == milliseconds) return i;
        int old = prefs(c).getInt(OLD_LEAD, -1);
        return old < 0 ? 2 : old == 0 ? 0 : old + 2;
    }

    static void setLeadTime(Context c, int which) {
        save(c, LEAD_TIME, LEAD_TIMES[which]);
    }

    /** The voice picked for each language that has one, by language code. The names are the speech engine's own. */
    static Map<String, String> voices(Context c) {
        Map<String, String> voices = new TreeMap<>();
        for (Map.Entry<String, ?> saved : prefs(c).getAll().entrySet()) {
            if (saved.getKey().startsWith(VOICE)) voices.put(saved.getKey().substring(VOICE.length()), String.valueOf(saved.getValue()));
        }
        return voices;
    }

    /** Only for {@link Voices}. null leaves the voice to the app. */
    static void saveVoice(Context c, String language, String voice) {
        prefs(c).edit().putString(VOICE + language, voice).apply();
    }

    // ------------------------------------------------------------------ wording (to change these, see SpokenCards)

    private static final String HOME_LANGUAGE = "home", ADDS_ARTICLES = "say_the", RULES = "rules", UNDO = "undo";
    /** Replaced by RULES after 0.28: My shorthand and two settings about brackets. */
    private static final String OLD_SHORTHAND = "shorthand", OLD_EMPTY_BRACKETS = "empty_brackets", OLD_BRACKETS = "brackets";

    /** The code of the language the user knows, which their decks explain things in. */
    static String homeLanguage(Context c) {
        return prefs(c).getString(HOME_LANGUAGE, "en");
    }

    static void saveHomeLanguage(Context c, String code) {
        prefs(c).edit().putString(HOME_LANGUAGE, code).apply();
    }

    /** Whether "the" and "to" are added to English meanings that leave them out (see wording/Articles). */
    static boolean addsArticles(Context c) {
        return prefs(c).getBoolean(ADDS_ARTICLES, true);
    }

    static void saveAddsArticles(Context c, boolean on) {
        save(c, ADDS_ARTICLES, on);
    }

    /** The signs on the user's cards and what to do with them ("My rules"). */
    static List<Rule> rules(Context c) {
        SharedPreferences prefs = prefs(c);
        if (prefs.contains(RULES)) return Rule.parseAll(prefs.getString(RULES, ""), null);
        // The third choice there was for brackets, leaving a meaning out, has no rule: it is read like the others.
        return Rule.fromOldSettings(homeLanguage(c).equals("en"), prefs.getString(OLD_SHORTHAND, ""),
                prefs.getBoolean(OLD_EMPTY_BRACKETS, true), prefs.getInt(OLD_BRACKETS, 0) == 0);
    }

    static void saveRules(Context c, List<Rule> rules) {
        prefs(c).edit().putString(RULES, Rule.format(rules)).apply();
    }

    /** What the last change to the rules or the last paste replaced (see {@link Backup}), or "". */
    static String undo(Context c) {
        return prefs(c).getString(UNDO, "");
    }

    static void saveUndo(Context c, String settings) {
        prefs(c).edit().putString(UNDO, settings).apply();
    }

    // ------------------------------------------------------------------ Android Auto (to change these, see CarDisplay)

    private static final String CAR_MODE = "car", CAR_WIDE = "car_wide", CAR_MOVED = "car_v26";

    /** Whether and how the card is shown in the car: CarDisplay.OFF and so on. */
    static int carMode(Context c) {
        SharedPreferences prefs = prefs(c);
        // 0.26.0 made big text without the title lines the first choice: switch to it once.
        if (!prefs.getBoolean(CAR_MOVED, false)) {
            int old = prefs.getInt(CAR_MODE, CarDisplay.OFF);
            prefs.edit().putBoolean(CAR_MOVED, true).putInt(CAR_MODE, old == CarDisplay.OFF ? old : CarDisplay.BIG_ONLY).apply();
        }
        return prefs.getInt(CAR_MODE, CarDisplay.OFF);
    }

    static void saveCarMode(Context c, int mode) {
        save(c, CAR_MODE, mode);
    }

    /** Whether the picture is for the full screen player, which shows all of it, instead of the card beside the map. */
    static boolean isCarWide(Context c) {
        return prefs(c).getBoolean(CAR_WIDE, false);
    }

    static void saveCarWide(Context c, boolean isWide) {
        save(c, CAR_WIDE, isWide);
    }
}
