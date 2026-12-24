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
    private static final int[] BUZZ_BITS = {Inputs.VIBE_CLICK, Inputs.VIBE_HOLD, Inputs.VIBE_TOUCH, Inputs.VIBE_FAIL};
    private static final String[] SCREEN = {"Light up with each press", "Show seconds in the session time", "Always show the card",
            "Hold to keep the card showing", "Show the card after starting on the watch", "Scroll long cards by themselves"};
    private static final int[] SCREEN_BITS = {Inputs.DISP_LIGHT, Inputs.DISP_LIVE, Inputs.DISP_CARDS,
            Inputs.DISP_HOLD_CARD, Inputs.DISP_START_CARD, Inputs.DISP_AUTOSCROLL};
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
        return PastedText.format(Inputs.rules(c), all);
    }

    static String copyRules(Context c) {
        return PastedText.format(Inputs.rules(c), new EnumMap<Section, List<String[]>>(Section.class));
    }

    private static List<String[]> settings(Context c) {
        List<String[]> out = new ArrayList<>();
        for (int i = 0; i < Inputs.COUNT; i++) out.add(new String[] {Inputs.NAMES[i], Inputs.get(c, i).isEmpty() ? "nothing" : Inputs.get(c, i)});
        out.add(new String[] {LANGUAGE, language(Inputs.home(c))});
        for (int i = 0; i < BUZZ.length; i++) out.add(new String[] {BUZZ[i], onOff((Inputs.vibes(c) & BUZZ_BITS[i]) != 0)});
        for (int i = 0; i < SCREEN.length; i++) out.add(new String[] {SCREEN[i], onOff((Inputs.display(c) & SCREEN_BITS[i]) != 0)});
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
        for (Map.Entry<String, String> v : Inputs.voices(c).entrySet()) out.add(new String[] {language(v.getKey()), v.getValue()});
        return out;
    }

    private static List<String[]> decks(Context c) {
        List<String[]> out = new ArrayList<>();
        List<List<String>> sets = Decks.chosen(c);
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
            case 0: return Inputs.vibeLevel(c);
            case 1: return Inputs.textSize(c);
            case 2: return Inputs.scrollMode(c);
            case 3: return Inputs.startWhere(c);
            case 4: return Inputs.openWhen(c);
            case 5: return Inputs.closeAfter(c);
            case 6: return Inputs.idleClose(c);
            case 7: return Inputs.lead(c);
            default: return Inputs.car(c);
        }
    }

    private static void setNumber(Context c, int i, int v) {
        switch (i) {
            case 0: Inputs.setVibeLevel(c, v); break;
            case 1: Inputs.setTextSize(c, v); break;
            case 2: Inputs.setScrollMode(c, v); break;
            case 3: Inputs.setStartWhere(c, v); break;
            case 4: Inputs.setOpenWhen(c, v); break;
            case 5: Inputs.setCloseAfter(c, v); break;
            case 6: Inputs.setIdleClose(c, v); break;
            case 7: Inputs.setLead(c, v); break;
            default: Inputs.setCar(c, v);
        }
    }

    private static boolean isOn(Context c, int i) {
        switch (i) {
            case 0: return Inputs.unlockKeeps(c);
            case 1: return Inputs.undoRereads(c);
            case 2: return Inputs.sayActions(c);
            case 3: return Inputs.ownVoice(c);
            case 4: return Inputs.sayThe(c);
            case 5: return Inputs.carWide(c);
            case 6: return Inputs.pocket(c);
            default: return Inputs.aloud(c);
        }
    }

    private static void setOn(Context c, int i, boolean on) {
        switch (i) {
            case 0: Inputs.setUnlockKeeps(c, on); break;
            case 1: Inputs.setUndoRereads(c, on); break;
            case 2: Inputs.setSayActions(c, on); break;
            case 3: Inputs.setOwnVoice(c, on); break;
            case 4: Inputs.setSayThe(c, on); break;
            case 5: Inputs.setCarWide(c, on); break;
            case 6: Inputs.setPocket(c, on); break;
            default: Inputs.setAloud(c, on);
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
                String from = join(Decks.chosen(c).get(i)), to = join(named(given, DECKS[i]));
                if (!from.equals(to)) out.add(new Change(Section.DECKS, DECKS[i], from, to));
            }
        }
        return out;
    }

    private static final String AUTOMATIC = "automatic";

    private static String voice(Context c, String code) {
        String v = Inputs.voices(c).get(code);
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
        if (Arrays.asList(Inputs.NAMES).contains(name)) {
            for (String a : Inputs.ACTIONS) if (a.equalsIgnoreCase(value)) return a;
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
        String undo = PastedText.format(rules == null ? null : Inputs.rules(c), before);

        for (Change x : changes) set(c, x);
        if (rules != null) Inputs.setRules(c, rules);
        Inputs.setUndo(c, undo);
        Scripts.changed();
        CarDisplay.apply(c);
    }

    private static void set(Context c, Change x) {
        if (x.section == Section.VOICES) {
            Inputs.setVoice(c, code(x.name), x.to.equals(AUTOMATIC) ? null : x.to);
        } else if (x.section == Section.DECKS) {
            Decks.choose(c, Arrays.asList(DECKS).indexOf(x.name), x.to.isEmpty() ? new ArrayList<String>() : Arrays.asList(x.to.split("\n")));
        } else if (x.name.equals(LANGUAGE)) {
            Scripts.home(c, code(x.to));
        } else if (Arrays.asList(Inputs.NAMES).contains(x.name)) {
            Inputs.set(c, Arrays.asList(Inputs.NAMES).indexOf(x.name), x.to.equals("nothing") ? Inputs.NONE : x.to);
        } else {
            boolean on = x.to.equals(ON);
            for (int i = 0; i < BUZZ.length; i++) if (BUZZ[i].equals(x.name)) Inputs.setVibe(c, BUZZ_BITS[i], on);
            for (int i = 0; i < SCREEN.length; i++) if (SCREEN[i].equals(x.name)) Inputs.setDisplay(c, SCREEN_BITS[i], on);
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
        PastedText t = new PastedText(Inputs.undo(c));
        apply(c, t.rules, changes(c, t));
        Inputs.setUndo(c, "");
    }
}
