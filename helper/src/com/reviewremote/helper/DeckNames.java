package com.reviewremote.helper;

import android.content.Context;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** The names of AnkiDroid's decks by their ids, and which of them play audio. Kept for a while, as every card needs them. */
final class DeckNames {
    private DeckNames() {}

    private static final long KEEP_MS = 10 * 60 * 1000;
    /** In a deck's options, which AnkiDroid gives as JSON. */
    private static final Pattern NO_AUTOPLAY = Pattern.compile("\"autoplay\"\\s*:\\s*false");

    private static final Map<String, String> names = new HashMap<>();
    /** The ids of the decks whose options stop AnkiDroid from playing a card's audio by itself. */
    private static final Set<String> quiet = new HashSet<>();
    private static long loadedAt;
    private static volatile boolean mayBeOld;

    /** AnkiDroid's deck options may have been changed. */
    static void forget() {
        mayBeOld = true;
    }

    static boolean mayBeOld() {
        return mayBeOld;
    }

    /** All deck names in AnkiDroid's order. */
    static synchronized List<String> all(Context c) {
        List<String> all = new ArrayList<>();
        List<String[]> rows = AnkiApi.rows(c, "decks", null, "deck_id", "deck_name", "options");
        if (rows.isEmpty()) return all;  // there is always a deck, so AnkiDroid didn't answer: keep what is known
        names.clear();
        quiet.clear();
        mayBeOld = false;
        for (String[] row : rows) {
            names.put(row[0], row[1]);
            all.add(row[1]);
            if (row[2] != null && NO_AUTOPLAY.matcher(row[2]).find()) quiet.add(row[0]);
        }
        loadedAt = System.currentTimeMillis();
        return all;
    }

    /** The full name of a deck, or null if there is no such deck. */
    static synchronized String name(Context c, String id) {
        if (!names.containsKey(id) || System.currentTimeMillis() - loadedAt > KEEP_MS) all(c);
        return names.get(id);
    }

    /** Whether AnkiDroid plays a card's audio by itself in this deck. */
    static synchronized boolean autoplays(Context c, String id) {
        if (mayBeOld || !names.containsKey(id)) all(c);
        return !quiet.contains(id);
    }

    /** The decks that are read aloud here while AnkiDroid still plays their audio by itself. */
    static synchronized List<String> readAloudWithAutoplay(Context c) {
        List<String> out = new ArrayList<>();
        all(c);
        for (Map.Entry<String, String> deck : names.entrySet()) {
            if (DeckChoices.includes(c, DeckChoices.Use.ALOUD, deck.getValue()) && !quiet.contains(deck.getKey())) out.add(deck.getValue());
        }
        Collections.sort(out);
        return out;
    }
}
