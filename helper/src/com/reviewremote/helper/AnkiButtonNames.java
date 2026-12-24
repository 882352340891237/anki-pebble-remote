package com.reviewremote.helper;

import android.content.Context;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.os.LocaleList;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * How to find AnkiDroid's buttons in whatever language AnkiDroid shows them (see {@link AnkiScreen}).
 *
 * A button is found first by its view id, which is the same in every language (AnkiDroid's classic study screen and its
 * top bar have them). Failing that, by its words: AnkiDroid's own translation of them, read from AnkiDroid's resources in
 * each of the phone's languages, then the English words. Menu items without a translation here (Bury, Suspend, Mark, the
 * flag colours) are found by id when they sit on the top bar, and in English in the ⋮ menu.
 */
final class AnkiButtonNames {
    private AnkiButtonNames() {}

    /** The button's English words to the name of AnkiDroid's string for it. */
    private static final Map<String, String> STRINGS = new HashMap<>();
    /** The button's English words to the ids of the views that are that button, without the package. */
    private static final Map<String, String[]> IDS = new HashMap<>();

    private static void add(String words, String string, String... ids) {
        if (string != null) STRINGS.put(words, string);
        IDS.put(words, ids);
    }

    static {
        add(Actions.SHOW_ANSWER, "show_answer", "flashcard_layout_flip", "show_answer");
        add(Actions.AGAIN, "ease_button_again", "flashcard_layout_ease1");
        add(Actions.HARD, "ease_button_hard", "flashcard_layout_ease2");
        add(Actions.GOOD, "ease_button_good", "flashcard_layout_ease3");
        add(Actions.EASY, "ease_button_easy", "flashcard_layout_ease4");
        add(Actions.UNDO, "undo", "action_undo");
        add(Actions.REPLAY, "replay_media", "action_replay");
        add("More options", "abc_action_menu_overflow_description");  // the ⋮ button, from AndroidX
        add("Bury", null, "action_bury");
        add(Actions.BURY_CARD, null, "action_bury_card");
        add(Actions.BURY_NOTE, null, "action_bury_note");
        add("Suspend", null, "action_suspend");
        add(Actions.SUSPEND_CARD, null, "action_suspend_card");
        add(Actions.SUSPEND_NOTE, null, "action_suspend_note");
        add(Actions.MARK_NOTE, null, "action_mark_card");
        add("Flag", null, "action_flag");
    }

    /** What {@link #words} found, for the phone's languages in foundFor. */
    private static final Map<String, List<String>> found = new HashMap<>();
    private static String foundFor = "";

    /** The ids of a button, with the package. Empty if it has none. */
    static List<String> ids(CharSequence packageName, String button) {
        List<String> ids = new ArrayList<>();
        if (IDS.containsKey(button)) for (String id : IDS.get(button)) ids.add(packageName + ":id/" + id);
        return ids;
    }

    /** The words a button may carry, in lower case: AnkiDroid's own in each of the phone's languages, then English. */
    static synchronized List<String> words(Context c, String button) {
        String languages = LocaleList.getDefault().toLanguageTags();
        if (!languages.equals(foundFor)) {
            found.clear();
            foundFor = languages;
        }
        List<String> words = found.get(button);
        if (words != null) return words;
        words = new ArrayList<>();
        if (STRINGS.containsKey(button)) addTranslations(c, STRINGS.get(button), words);
        addWord(words, button);
        found.put(button, words);
        return words;
    }

    private static void addTranslations(Context c, String string, List<String> words) {
        try {
            Context anki = c.createPackageContext(AnkiApi.PACKAGE, 0);
            LocaleList languages = LocaleList.getDefault();
            for (int i = 0; i < languages.size(); i++) {
                Configuration configuration = new Configuration(anki.getResources().getConfiguration());
                configuration.setLocale(languages.get(i));
                Resources resources = anki.createConfigurationContext(configuration).getResources();
                int id = resources.getIdentifier(string, "string", AnkiApi.PACKAGE);
                if (id == 0) return;
                addWord(words, resources.getString(id));
            }
        } catch (PackageManager.NameNotFoundException | RuntimeException e) {
            // AnkiDroid isn't installed, or keeps the words elsewhere: English only.
        }
    }

    private static void addWord(List<String> words, String word) {
        word = word.trim().toLowerCase(Locale.ROOT);
        if (!word.isEmpty() && !words.contains(word)) words.add(word);
    }
}
