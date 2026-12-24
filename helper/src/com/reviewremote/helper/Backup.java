package com.reviewremote.helper;

import android.content.Context;

import com.reviewremote.helper.wording.Languages;
import com.reviewremote.helper.wording.PastedText;
import com.reviewremote.helper.wording.PastedText.Section;
import com.reviewremote.helper.wording.Rule;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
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

    private static final String ON = "on", OFF = "off", NOTHING = "nothing", AUTOMATIC = "automatic";
    private static final String[] DECKS = {"Read aloud", "Read aloud, left out", "On the watch", "On the watch, left out"};

    /** A setting as a line of text: "name = value". Don't change a name or a value: people have copies with it. */
    private abstract static class Setting {
        final String name;

        Setting(String name) {
            this.name = name;
        }

        abstract String get(Context c);

        abstract void set(Context c, String value);

        /** The value as {@link #get} writes it, whatever its capitals. Null if the setting can't have it. */
        abstract String valid(String value);
    }

    private static final class InputSetting extends Setting {
        private final int input;

        InputSetting(int input) {
            super(WatchInputs.NAMES[input]);
            this.input = input;
        }

        @Override
        String get(Context c) {
            String action = WatchInputs.action(c, input);
            return action.equals(Actions.NONE) ? NOTHING : action;
        }

        @Override
        void set(Context c, String value) {
            WatchInputs.setAction(c, input, value.equals(NOTHING) ? Actions.NONE : value);
        }

        @Override
        String valid(String value) {
            for (String action : Actions.ALL) if (action.equalsIgnoreCase(value)) return action;
            return value.equalsIgnoreCase(NOTHING) ? NOTHING : null;
        }
    }

    /** One of a few numbers, with a word for each: "0=light". */
    private abstract static class Choice extends Setting {
        private final Map<Integer, String> words = new LinkedHashMap<>();

        Choice(String name, String... choices) {
            super(name);
            for (String choice : choices) words.put(Integer.valueOf(choice.split("=")[0]), choice.split("=")[1]);
        }

        abstract int number(Context c);

        abstract void setNumber(Context c, int number);

        /** Null for a number that is none of the choices: then the setting is left out of the copy. */
        @Override
        String get(Context c) {
            return words.get(number(c));
        }

        @Override
        void set(Context c, String value) {
            for (Map.Entry<Integer, String> word : words.entrySet()) if (word.getValue().equals(value)) setNumber(c, word.getKey());
        }

        @Override
        String valid(String value) {
            for (String word : words.values()) if (word.equalsIgnoreCase(value)) return word;
            return null;
        }
    }

    private abstract static class Switch extends Setting {
        Switch(String name) {
            super(name);
        }

        abstract boolean isOn(Context c);

        abstract void turn(Context c, boolean on);

        @Override
        String get(Context c) {
            return isOn(c) ? ON : OFF;
        }

        @Override
        void set(Context c, String value) {
            turn(c, value.equals(ON));
        }

        @Override
        String valid(String value) {
            return value.equalsIgnoreCase(ON) ? ON : value.equalsIgnoreCase(OFF) ? OFF : null;
        }
    }

    private static final class BuzzSwitch extends Switch {
        private final int bit;

        BuzzSwitch(String name, int bit) {
            super(name);
            this.bit = bit;
        }

        @Override
        boolean isOn(Context c) {
            return Settings.buzzesFor(c, bit);
        }

        @Override
        void turn(Context c, boolean on) {
            Settings.setBuzzesFor(c, bit, on);
        }
    }

    private static final class DisplaySwitch extends Switch {
        private final int bit;

        DisplaySwitch(String name, int bit) {
            super(name);
            this.bit = bit;
        }

        @Override
        boolean isOn(Context c) {
            return Settings.displays(c, bit);
        }

        @Override
        void turn(Context c, boolean on) {
            Settings.setDisplays(c, bit, on);
        }
    }

    /** In the order of the copy. */
    private static final List<Setting> SETTINGS = new ArrayList<>();

    static {
        for (int input = 0; input < WatchInputs.COUNT; input++) SETTINGS.add(new InputSetting(input));
        SETTINGS.add(new Setting("My language") {
            @Override
            String get(Context c) {
                return language(Settings.homeLanguage(c));
            }

            @Override
            void set(Context c, String value) {
                SpokenCards.setHomeLanguage(c, code(value));
            }

            @Override
            String valid(String value) {
                String code = code(value);
                return code != null && Languages.HOMES.contains(code) ? language(code) : null;
            }
        });
        SETTINGS.add(new BuzzSwitch("Buzz for presses", Settings.BUZZ_PRESS));
        SETTINGS.add(new BuzzSwitch("Buzz for holds", Settings.BUZZ_HOLD));
        SETTINGS.add(new BuzzSwitch("Buzz for taps and swipes", Settings.BUZZ_TOUCH));
        SETTINGS.add(new BuzzSwitch("Buzz when something fails", Settings.BUZZ_FAIL));
        SETTINGS.add(new DisplaySwitch("Light up with each press", Settings.DISPLAY_LIGHT));
        SETTINGS.add(new DisplaySwitch("Show seconds in the session time", Settings.DISPLAY_SECONDS));
        SETTINGS.add(new DisplaySwitch("Always show the card", Settings.DISPLAY_CARDS));
        SETTINGS.add(new DisplaySwitch("Hold to keep the card showing", Settings.DISPLAY_HOLD_FOR_CARD));
        SETTINGS.add(new DisplaySwitch("Show the card after starting on the watch", Settings.DISPLAY_CARD_AFTER_START));
        SETTINGS.add(new DisplaySwitch("Scroll long cards by themselves", Settings.DISPLAY_AUTOSCROLL));
        SETTINGS.add(new Choice("Buzz strength", "0=light", "1=medium", "2=strong") {
            @Override
            int number(Context c) {
                return Settings.buzzStrength(c);
            }

            @Override
            void setNumber(Context c, int number) {
                Settings.setBuzzStrength(c, number);
            }
        });
        SETTINGS.add(new Choice("Smallest card text", "0=small", "1=medium", "2=large") {
            @Override
            int number(Context c) {
                return Settings.textSize(c);
            }

            @Override
            void setNumber(Context c, int number) {
                Settings.setTextSize(c, number);
            }
        });
        SETTINGS.add(new Choice("Scroll long cards", "0=off", "1=hold then slide", "2=swipe") {
            @Override
            int number(Context c) {
                return Settings.scrollMode(c);
            }

            @Override
            void setNumber(Context c, int number) {
                Settings.setScrollMode(c, number);
            }
        });
        SETTINGS.add(new Choice("Start on the watch", "0=opens the phone", "1=stays on the watch") {
            @Override
            int number(Context c) {
                return Settings.startWhere(c);
            }

            @Override
            void setNumber(Context c, int number) {
                Settings.setStartWhere(c, number);
            }
        });
        SETTINGS.add(new Choice("Open on the watch", "0=review starts", "1=AnkiDroid opens", "2=never", "3=review screen shows") {
            @Override
            int number(Context c) {
                return Settings.openWhen(c);
            }

            @Override
            void setNumber(Context c, int number) {
                Settings.setOpenWhen(c, number);
            }
        });
        SETTINGS.add(new Choice("Close after the review", "2=2 s", "30=30 s", "60=60 s", "300=300 s", "-1=never") {
            @Override
            int number(Context c) {
                return Settings.closeAfterSeconds(c);
            }

            @Override
            void setNumber(Context c, int number) {
                Settings.setCloseAfterSeconds(c, number);
            }
        });
        SETTINGS.add(new Choice("Close when nothing happens", "30=30 s", "60=60 s", "120=120 s", "300=300 s", "-1=never") {
            @Override
            int number(Context c) {
                return Settings.idleCloseSeconds(c);
            }

            @Override
            void setNumber(Context c, int number) {
                Settings.setIdleCloseSeconds(c, number);
            }
        });
        SETTINGS.add(new Choice("Quiet moment before speech", "0=none", "1=0.25 s", "2=0.5 s", "3=1 s", "4=2 s") {
            @Override
            int number(Context c) {
                return Settings.leadTime(c);
            }

            @Override
            void setNumber(Context c, int number) {
                Settings.setLeadTime(c, number);
            }
        });
        SETTINGS.add(new Choice("Android Auto card", "0=off", "1=big text with labels", "2=song title", "3=both", "4=big text") {
            @Override
            int number(Context c) {
                return Settings.carMode(c);
            }

            @Override
            void setNumber(Context c, int number) {
                Settings.saveCarMode(c, number);
            }
        });
        SETTINGS.add(new Switch("Unlocking keeps the review on the watch") {
            @Override
            boolean isOn(Context c) {
                return Settings.unlockKeepsWatch(c);
            }

            @Override
            void turn(Context c, boolean on) {
                Settings.setUnlockKeepsWatch(c, on);
            }
        });
        SETTINGS.add(new Switch("Undo reads the card again first") {
            @Override
            boolean isOn(Context c) {
                return Settings.undoRereads(c);
            }

            @Override
            void turn(Context c, boolean on) {
                Settings.setUndoRereads(c, on);
            }
        });
        SETTINGS.add(new Switch("Say what each press did") {
            @Override
            boolean isOn(Context c) {
                return Settings.saysActions(c);
            }

            @Override
            void turn(Context c, boolean on) {
                Settings.setSaysActions(c, on);
            }
        });
        SETTINGS.add(new Switch("Replace AnkiDroid's voice") {
            @Override
            boolean isOn(Context c) {
                return Settings.usesOwnVoice(c);
            }

            @Override
            void turn(Context c, boolean on) {
                Settings.setUsesOwnVoice(c, on);
            }
        });
        SETTINGS.add(new Switch("Add the and to") {
            @Override
            boolean isOn(Context c) {
                return Settings.addsArticles(c);
            }

            @Override
            void turn(Context c, boolean on) {
                Settings.saveAddsArticles(c, on);
            }
        });
        SETTINGS.add(new Switch("Android Auto wide text") {
            @Override
            boolean isOn(Context c) {
                return Settings.isCarWide(c);
            }

            @Override
            void turn(Context c, boolean on) {
                Settings.saveCarWide(c, on);
            }
        });
        SETTINGS.add(new Switch("Read with the screen off") {
            @Override
            boolean isOn(Context c) {
                return Settings.carriesOnLocked(c);
            }

            @Override
            void turn(Context c, boolean on) {
                Settings.setCarriesOnLocked(c, on);
            }
        });
        SETTINGS.add(new Switch("Read with the screen on") {
            @Override
            boolean isOn(Context c) {
                return Settings.readsOnScreen(c);
            }

            @Override
            void turn(Context c, boolean on) {
                Settings.setReadsOnScreen(c, on);
            }
        });
    }

    /** The setting with this name, or null. */
    private static Setting setting(String name) {
        for (Setting setting : SETTINGS) if (setting.name.equalsIgnoreCase(name)) return setting;
        return null;
    }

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
        List<String[]> lines = new ArrayList<>();
        for (Setting setting : SETTINGS) {
            String value = setting.get(c);
            if (value != null) lines.add(new String[] {setting.name, value});
        }
        return lines;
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

    private static String language(String code) {
        return new Locale(code).getDisplayLanguage(Locale.ENGLISH);
    }

    /** The code for a language's English name, or null. */
    private static String code(String name) {
        for (String s : Locale.getISOLanguages()) if (language(s).equalsIgnoreCase(name) || s.equalsIgnoreCase(name)) return s;
        return null;
    }

    // ------------------------------------------------------------------ pasting

    /** What a text would change here, apart from the rules. Lines with an unknown name or value go to its wrong lines. */
    static List<Change> changes(Context c, PastedText t) {
        List<Change> out = new ArrayList<>();
        List<String[]> given = t.values.get(Section.SETTINGS);
        if (given != null) {
            for (String[] v : given) {
                Setting setting = setting(v[0]);
                String from = setting == null ? null : setting.get(c), to = from == null ? null : setting.valid(v[1]);
                if (to == null) t.wrong.add(v[0] + " = " + v[1]);
                else if (!to.equals(from)) out.add(new Change(Section.SETTINGS, setting.name, from, to));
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

    private static String voice(Context c, String code) {
        String v = Settings.voices(c).get(code);
        return v == null ? AUTOMATIC : v;
    }

    private static List<String> named(List<String[]> all, String name) {
        List<String> out = new ArrayList<>();
        for (String[] v : all) if (v[0].equals(name)) out.add(v[1]);
        Collections.sort(out);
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
        } else {
            setting(x.name).set(c, x.to);
        }
    }

    /** Takes back the last change to the rules, or the last paste. */
    static void undo(Context c) {
        PastedText t = new PastedText(Settings.undo(c));
        apply(c, t.rules, changes(c, t));
        Settings.saveUndo(c, "");
    }
}
