package com.reviewremote.helper;

import android.content.Context;
import android.content.SharedPreferences;

import com.reviewremote.helper.wording.DeckTree;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * Which decks the user has ticked. A ticked deck includes its subdecks, apart from those that were unticked again.
 * Decks are kept by name, so that one that is deleted and imported again stays ticked.
 */
final class DeckChoices {
    private DeckChoices() {}

    /** What decks are ticked for. */
    enum Use {
        ALOUD("decks", "off"),
        /** Reviewed on the watch with the phone locked, silently unless they are also read aloud. */
        WATCH("watch", "watch_off");

        private final String tickedKey, leftOutKey;

        Use(String tickedKey, String leftOutKey) {
            this.tickedKey = tickedKey;
            this.leftOutKey = leftOutKey;
        }
    }

    /** The deck in testdeck/, so that it works without ticking anything. */
    private static final String TEST_DECK = "Pocket Test";
    private static final Set<String> NO_DECKS = Collections.emptySet();
    /** The order of the sets in a copy of the settings (see {@link Backup}). */
    private static final String[] KEYS = {Use.ALOUD.tickedKey, Use.ALOUD.leftOutKey, Use.WATCH.tickedKey, Use.WATCH.leftOutKey};

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("decks", Context.MODE_PRIVATE);
    }

    private static Set<String> read(Context c, String key) {
        Set<String> atFirst = key.equals(Use.ALOUD.tickedKey) ? Collections.singleton(TEST_DECK) : NO_DECKS;
        return new TreeSet<>(prefs(c).getStringSet(key, atFirst));
    }

    static Set<String> ticked(Context c, Use use) {
        return read(c, use.tickedKey);
    }

    /** Decks unticked below a ticked one. */
    static Set<String> leftOut(Context c, Use use) {
        return read(c, use.leftOutKey);
    }

    static boolean includes(Context c, Use use, String deck) {
        return DeckTree.isOn(deck, ticked(c, use), leftOut(c, use));
    }

    static void save(Context c, Use use, DeckTree tree) {
        save(c, use.tickedKey, tree.on);
        save(c, use.leftOutKey, tree.off);
    }

    private static void save(Context c, String key, Collection<String> decks) {
        prefs(c).edit().putStringSet(key, new HashSet<>(decks)).apply();
        SpokenCards.forget();
    }

    /** Whether the deck's cards are read aloud, also going by the switch for all reading aloud. */
    static boolean isReadAloud(Context c, String deck) {
        return includes(c, Use.ALOUD, deck) && !Settings.isMuted(c);
    }

    /** Whether the deck can be reviewed on the watch alone. Without tap mode there is no other way, so every deck can. */
    static boolean isForWatch(Context c, String deck) {
        return includes(c, Use.WATCH, deck) || !TapService.isOn();
    }

    /** Whether the deck's cards can be gone through with the phone locked. */
    static boolean canGoLocked(Context c, String deck) {
        return isForWatch(c, deck) || isReadAloud(c, deck);
    }

    // ---- for a copy of the settings

    /** The four sets: read aloud, left out of that, on the watch, left out of that. */
    static List<List<String>> all(Context c) {
        List<List<String>> all = new ArrayList<>();
        for (String key : KEYS) all.add(new ArrayList<>(read(c, key)));
        return all;
    }

    /** Replaces one of the sets that {@link #all} gives. */
    static void replace(Context c, int set, List<String> decks) {
        save(c, KEYS[set], decks);
    }
}
