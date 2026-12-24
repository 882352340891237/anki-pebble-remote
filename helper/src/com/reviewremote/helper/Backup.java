package com.reviewremote.helper;

import android.content.Context;

import com.reviewremote.helper.wording.Languages;
import com.reviewremote.helper.wording.PastedText;
import com.reviewremote.helper.wording.PastedText.Section;
import com.reviewremote.helper.wording.Rule;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;


/** All settings as text, to copy to another phone, and back again. What the names stand for is only here. */
final class Backup {
    /** Something that a paste would change. */
    static final class Change {
        final String name, from, to;
        final Section section;

        Change(Section section, String name, String from, String to) {
            this.section = section;
            this.name = name;
            this.from = from;
            this.to = to;
        }
    }

    private static final String ON = "on", OFF = "off";
    private static final String LANGUAGE = "My language";

    // The names in the text. Don't change one: people have copies with it.
    private static final String[] BUZZ = {"Buzz for presses", "Buzz for holds", "Buzz for taps and swipes", "Buzz when something fails"};
    private static final int[] BUZZ_BITS = {Settings.BUZZ_PRESS, Settings.BUZZ_HOLD, Settings.BUZZ_TOUCH, Settings.BUZZ_FAIL};
    private static final String[] SCREEN = {"Light up with each press", "Show seconds in the session time", "Always show the card",
            "Hold to keep the card showing", "Show the card after starting on the watch", "Scroll long cards by themselves"};
    private static final int[] SCREEN_BITS = {Settings.DISPLAY_LIGHT, Settings.DISPLAY_SECONDS, Settings.DISPLAY_CARDS,
            Settings.DISPLAY_HOLD_FOR_CARD, Settings.DISPLAY_CARD_AFTER_START, Settings.DISPLAY_AUTOSCROLL};
    private static final String[] DECKS = {"Read aloud", "Read aloud, left out", "On the watch", "On the watch, left out"};

    /** Settings that are one of a few numbers, with a word for each. */
    private static final String[][] CHOICES = {
        {"Buzz strength", "0=light", "1=medium", "2=strong"},
        {"Smallest card text", "0=small", "1=medium", "2=large"},
        {"Scroll long cards", "0=off", "1=hold then slide", "2=swipe"},
        {"Start on the watch", "0=opens the phone", "1=stays on the watch"},
        {"Open on the watch", "0=review starts", "1=AnkiDroid opens", "2=never", "3=review screen shows"},
        {"Close after the review", "2=2 s", "30=30 s", "60=60 s", "300=300 s", "-1=never"},
        {"Close when nothing happens", "30=30 s", "60=60 s", "120=120 s", "300=300 s", "-1=never"},
        {"Quiet moment before speech", "0=none", "1=0.25 s", "2=0.5 s", "3=1 s", "4=2 s"},
        {"Android Auto card", "0=off", "1=big text with labels", "2=song title", "3=both", "4=big text"},
    };
    private static final String[] SWITCHES = {"Unlocking keeps the review on the watch", "Undo reads the card again first",
            "Say what each press did", "Replace AnkiDroid's voice", "Add the and to", "Android Auto wide text",
            "Read with the screen off", "Read with the screen on"};

    private Backup() {}

    // ------------------------------------------------------------------ copying

    static String copy(Context c) {
        Map<Section, List<String[]>> all = new EnumMap<>(Section.class);
        all.put(Section.SETTINGS, settings(c));
        all.put(Section.VOICES, voices(c));
        all.put(Section.DECKS, decks(c));
        return PastedText.format(Settings.rules(c), all);
    }

    static String copyRules(Context c) {
        return PastedText.format(Settings.rules(c), new EnumMap<Section, List<String[]>>(Section.class));
    }

    private static List<String[]> settings(Context c) {
        List<String[]> out = new ArrayList<>();
        for (int i = 0; i < WatchInputs.COUNT; i++) out.add(new String[] {WatchInputs.NAMES[i], WatchInputs.action(c, i).isEmpty() ? "nothing" : WatchInputs.action(c, i)});
        out.add(new String[] {LANGUAGE, language(Settings.homeLanguage(c))});
        for (int i = 0; i < BUZZ.length; i++) out.add(new String[] {BUZZ[i], onOff(Settings.buzzesFor(c, BUZZ_BITS[i]))});
        for (int i = 0; i < SCREEN.length; i++) out.add(new String[] {SCREEN[i], onOff(Settings.displays(c, SCREEN_BITS[i]))});
        for (int i = 0; i < CHOICES.length; i++) {
            for (int k = 1; k < CHOICES[i].length; k++) {
                String[] choice = CHOICES[i][k].split("=");
                if (Integer.parseInt(choice[0]) == number(c, i)) out.add(new String[] {CHOICES[i][0], choice[1]});
            }
        }
        for (int i = 0; i < SWITCHES.length; i++) out.add(new String[] {SWITCHES[i], onOff(isOn(c, i))});
        return out;
    }

    private static List<String[]> voices(Context c) {
        List<String[]> out = new ArrayList<>();
        for (Map.Entry<String, String> v : Settings.voices(c).entrySet()) out.add(new String[] {language(v.getKey()), v.getValue()});
        return out;
    }

    private static List<String[]> decks(Context c) {
        List<String[]> out = new ArrayList<>();
        List<List<String>> sets = DeckChoices.all(c);
        for (int i = 0; i < DECKS.length; i++) for (String d : sets.get(i)) out.add(new String[] {DECKS[i], d});
        return out;
    }

    private static String onOff(boolean on) {
        return on ? ON : OFF;
    }

    private static String language(String code) {
        return new Locale(code).getDisplayLanguage(Locale.ENGLISH);
    }

    /** The code for a language's English name, or null. */
    private static String code(String name) {
        for (String s : Locale.getISOLanguages()) if (language(s).equalsIgnoreCase(name) || s.equalsIgnoreCase(name)) return s;
        return null;
    }

    private static int number(Context c, int i) {
        switch (i) {
            case 0: return Settings.buzzStrength(c);
            case 1: return Settings.textSize(c);
            case 2: return Settings.scrollMode(c);
            case 3: return Settings.startWhere(c);
            case 4: return Settings.openWhen(c);
            case 5: return Settings.closeAfterSeconds(c);
            case 6: return Settings.idleCloseSeconds(c);
            case 7: return Settings.leadTime(c);
            default: return Settings.carMode(c);
        }
    }

    private static void setNumber(Context c, int i, int v) {
        switch (i) {
            case 0: Settings.setBuzzStrength(c, v); break;
            case 1: Settings.setTextSize(c, v); break;
            case 2: Settings.setScrollMode(c, v); break;
            case 3: Settings.setStartWhere(c, v); break;
            case 4: Settings.setOpenWhen(c, v); break;
            case 5: Settings.setCloseAfterSeconds(c, v); break;
            case 6: Settings.setIdleCloseSeconds(c, v); break;
            case 7: Settings.setLeadTime(c, v); break;
            default: Settings.saveCarMode(c, v);
        }
    }

    private static boolean isOn(Context c, int i) {
        switch (i) {
            case 0: return Settings.unlockKeepsWatch(c);
            case 1: return Settings.undoRereads(c);
            case 2: return Settings.saysActions(c);
            case 3: return Settings.usesOwnVoice(c);
            case 4: return Settings.addsArticles(c);
            case 5: return Settings.isCarWide(c);
            case 6: return Settings.carriesOnLocked(c);
            default: return Settings.readsOnScreen(c);
        }
    }

    private static void setOn(Context c, int i, boolean on) {
        switch (i) {
            case 0: Settings.setUnlockKeepsWatch(c, on); break;
            case 1: Settings.setUndoRereads(c, on); break;
            case 2: Settings.setSaysActions(c, on); break;
            case 3: Settings.setUsesOwnVoice(c, on); break;
            case 4: Settings.saveAddsArticles(c, on); break;
            case 5: Settings.saveCarWide(c, on); break;
            case 6: Settings.setCarriesOnLocked(c, on); break;
            default: Settings.setReadsOnScreen(c, on);
        }
    }

    // ------------------------------------------------------------------ pasting

    /** What a text would change here, apart from the rules. Lines with an unknown name or value go to its wrong lines. */
    static List<Change> changes(Context c, PastedText t) {
        List<Change> out = new ArrayList<>();
        List<String[]> given = t.values.get(Section.SETTINGS);
        if (given != null) {
            for (String[] v : given) {
                String[] now = find(settings(c), v[0]);
                String to = now == null ? null : valid(now[0], v[1]);
                if (to == null) t.wrong.add(v[0] + " = " + v[1]);
                else if (!to.equals(now[1])) out.add(new Change(Section.SETTINGS, now[0], now[1], to));
            }
        }
        given = t.values.get(Section.VOICES);
        if (given != null) {
            for (String[] v : given) {
                String code = code(v[0]);
                if (code == null) t.wrong.add(v[0] + " = " + v[1]);
                else if (!v[1].equals(voice(c, code))) out.add(new Change(Section.VOICES, language(code), voice(c, code), v[1]));
            }
        }
        given = t.values.get(Section.DECKS);
        if (given != null) {
            for (String[] v : given) if (!Arrays.asList(DECKS).contains(v[0])) t.wrong.add(v[0] + " = " + v[1]);
            for (int i = 0; i < DECKS.length; i++) {
                String from = join(DeckChoices.all(c).get(i)), to = join(named(given, DECKS[i]));
                if (!from.equals(to)) out.add(new Change(Section.DECKS, DECKS[i], from, to));
            }
        }
        return out;
    }

    private static final String AUTOMATIC = "automatic";

    private static String voice(Context c, String code) {
        String v = Settings.voices(c).get(code);
        return v == null ? AUTOMATIC : v;
    }

    private static String[] find(List<String[]> all, String name) {
        for (String[] v : all) if (v[0].equalsIgnoreCase(name)) return v;
        return null;
    }

    /** The value as this class writes it, or null if the setting can't have it. */
    private static String valid(String name, String value) {
        if (name.equals(LANGUAGE)) {
            String code = code(value);
            return code != null && Languages.HOMES.contains(code) ? language(code) : null;
        }
        if (Arrays.asList(WatchInputs.NAMES).contains(name)) {
            for (String a : Actions.ALL) if (a.equalsIgnoreCase(value)) return a;
            return value.equalsIgnoreCase("nothing") ? "nothing" : null;
        }
        for (String[] choice : CHOICES) {
            if (!choice[0].equals(name)) continue;
            for (int k = 1; k < choice.length; k++) if (choice[k].split("=")[1].equalsIgnoreCase(value)) return choice[k].split("=")[1];
            return null;
        }
        return value.equalsIgnoreCase(ON) ? ON : value.equalsIgnoreCase(OFF) ? OFF : null;
    }

    private static List<String> named(List<String[]> all, String name) {
        List<String> out = new ArrayList<>();
        for (String[] v : all) if (v[0].equals(name)) out.add(v[1]);
        java.util.Collections.sort(out);
        return out;
    }

    private static String join(List<String> all) {
        StringBuilder b = new StringBuilder();
        for (String s : all) b.append(b.length() == 0 ? "" : "\n").append(s);
        return b.toString();
    }

    /** Makes the changes and keeps how to undo them. rules is null to leave the rules alone. */
    static void apply(Context c, List<Rule> rules, List<Change> changes) {
        Map<Section, List<String[]>> before = new EnumMap<>(Section.class);
        boolean decks = false;
        for (Change x : changes) decks |= x.section == Section.DECKS;
        for (Change x : changes) {
            if (x.section == Section.DECKS) continue;
            if (!before.containsKey(x.section)) before.put(x.section, new ArrayList<String[]>());
            before.get(x.section).add(new String[] {x.name, x.from});
        }
        if (decks) before.put(Section.DECKS, decks(c));
        String undo = PastedText.format(rules == null ? null : Settings.rules(c), before);

        for (Change x : changes) set(c, x);
        if (rules != null) Settings.saveRules(c, rules);
        Settings.saveUndo(c, undo);
        SpokenCards.settingsChanged();
        CarDisplay.apply(c);
    }

    private static void set(Context c, Change x) {
        if (x.section == Section.VOICES) {
            Voices.pick(c, code(x.name), x.to.equals(AUTOMATIC) ? null : x.to);
        } else if (x.section == Section.DECKS) {
            DeckChoices.replace(c, Arrays.asList(DECKS).indexOf(x.name), x.to.isEmpty() ? new ArrayList<String>() : Arrays.asList(x.to.split("\n")));
        } else if (x.name.equals(LANGUAGE)) {
            SpokenCards.setHomeLanguage(c, code(x.to));
        } else if (Arrays.asList(WatchInputs.NAMES).contains(x.name)) {
            WatchInputs.setAction(c, Arrays.asList(WatchInputs.NAMES).indexOf(x.name), x.to.equals("nothing") ? Actions.NONE : x.to);
        } else {
            boolean on = x.to.equals(ON);
            for (int i = 0; i < BUZZ.length; i++) if (BUZZ[i].equals(x.name)) Settings.setBuzzesFor(c, BUZZ_BITS[i], on);
            for (int i = 0; i < SCREEN.length; i++) if (SCREEN[i].equals(x.name)) Settings.setDisplays(c, SCREEN_BITS[i], on);
            for (int i = 0; i < SWITCHES.length; i++) if (SWITCHES[i].equals(x.name)) setOn(c, i, on);
            for (int i = 0; i < CHOICES.length; i++) {
                if (!CHOICES[i][0].equals(x.name)) continue;
                for (int k = 1; k < CHOICES[i].length; k++) {
                    String[] choice = CHOICES[i][k].split("=");
                    if (choice[1].equals(x.to)) setNumber(c, i, Integer.parseInt(choice[0]));
                }
            }
        }
    }

    /** Takes back the last change to the rules, or the last paste. */
    static void undo(Context c) {
        PastedText t = new PastedText(Settings.undo(c));
        apply(c, t.rules, changes(c, t));
        Settings.saveUndo(c, "");
    }
}
