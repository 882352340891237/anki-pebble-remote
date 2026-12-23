package com.reviewremote.helper;

import android.content.Context;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.os.LocaleList;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * AnkiDroid's buttons in whatever language AnkiDroid shows them, for tap mode (see TapService).
 *
 * A button is found first by its view id, which is the same in every language (AnkiDroid's classic
 * study screen and its top bar have them). Failing that, by its words: AnkiDroid's own translation
 * of them, read from AnkiDroid's resources in each of the phone's languages, then the English
 * words as before. Menu items without a translation here (Bury, Suspend, Mark, the flag colours)
 * are found by id when they sit on the top bar, and in English in the ⋮ menu.
 */
final class AnkiWords {
    private AnkiWords() {}

    static final String PACKAGE = "com.ichi2.anki";

    /** English label (as the actions are named) to AnkiDroid's string resource for it. */
    private static final Map<String, String> RESOURCE = new HashMap<>();
    /** English label to the ids of the views that are that button, without the package. */
    private static final Map<String, String[]> IDS = new HashMap<>();

    static {
        RESOURCE.put("Show answer", "show_answer");
        RESOURCE.put("Again", "ease_button_again");
        RESOURCE.put("Hard", "ease_button_hard");
        RESOURCE.put("Good", "ease_button_good");
        RESOURCE.put("Easy", "ease_button_easy");
        RESOURCE.put("Undo", "undo");
        RESOURCE.put("Replay", "replay_media");
        RESOURCE.put("More options", "abc_action_menu_overflow_description");  // the ⋮ button, from AndroidX

        IDS.put("Show answer", new String[] {"flashcard_layout_flip", "show_answer"});
        IDS.put("Again", new String[] {"flashcard_layout_ease1"});
        IDS.put("Hard", new String[] {"flashcard_layout_ease2"});
        IDS.put("Good", new String[] {"flashcard_layout_ease3"});
        IDS.put("Easy", new String[] {"flashcard_layout_ease4"});
        IDS.put("Undo", new String[] {"action_undo"});
        IDS.put("Replay", new String[] {"action_replay"});
        IDS.put("Bury", new String[] {"action_bury"});
        IDS.put("Bury card", new String[] {"action_bury_card"});
        IDS.put("Bury note", new String[] {"action_bury_note"});
        IDS.put("Suspend", new String[] {"action_suspend"});
        IDS.put("Suspend card", new String[] {"action_suspend_card"});
        IDS.put("Suspend note", new String[] {"action_suspend_note"});
        IDS.put("Mark note", new String[] {"action_mark_card"});
        IDS.put("Flag", new String[] {"action_flag"});
    }

    private static final Map<String, List<String>> words = new HashMap<>();
    private static String wordsFor = "";

    /** The ids of a button, with the package, or an empty list. */
    static String[] ids(String pkg, String english) {
        String[] bare = IDS.get(english);
        if (bare == null) return new String[0];
        String[] out = new String[bare.length];
        for (int i = 0; i < bare.length; i++) out[i] = pkg + ":id/" + bare[i];
        return out;
    }

    /** The words a button may carry, lower case: AnkiDroid's own in each of the phone's languages, then English. */
    static synchronized List<String> words(Context c, String english) {
        String locales = LocaleList.getDefault().toLanguageTags();
        if (!locales.equals(wordsFor)) {  // the phone's language was changed
            words.clear();
            wordsFor = locales;
        }
        List<String> out = words.get(english);
        if (out != null) return out;
        out = new ArrayList<>();
        String name = RESOURCE.get(english);
        if (c != null && name != null) {
            try {
                Context anki = c.createPackageContext(PACKAGE, 0);
                LocaleList all = LocaleList.getDefault();
                for (int i = 0; i < all.size(); i++) {
                    Configuration conf = new Configuration(anki.getResources().getConfiguration());
                    conf.setLocale(all.get(i));
                    Resources r = anki.createConfigurationContext(conf).getResources();
                    int id = r.getIdentifier(name, "string", PACKAGE);
                    if (id == 0) break;
                    add(out, r.getString(id));
                }
            } catch (Exception e) {
                // AnkiDroid isn't installed, or keeps the word elsewhere: English only.
            }
        }
        add(out, english);
        words.put(english, out);
        return out;
    }

    private static void add(List<String> out, String word) {
        String w = word.trim().toLowerCase(Locale.ROOT);
        if (!w.isEmpty() && !out.contains(w)) out.add(w);
    }
}
