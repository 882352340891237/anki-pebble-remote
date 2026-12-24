package com.reviewremote.helper;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The list of decks for the watch, which has little room for it. */
final class WatchDeckList {
    private WatchDeckList() {}

    /** The room on the watch (DECK_TEXT_SIZE and MAX_DECKS in its app.h). */
    static final int MOST_BYTES = 900, MOST_ROWS = 48;
    /** Longest name in the list. The shorter ones are only used if the list doesn't fit otherwise. */
    private static final int[] NAME_BYTES = {30, 24, 18};

    /** The decks to list: those with cards due, as many levels as there is room for. */
    static List<Deck> choose(List<Deck> all) {
        List<Deck> listed = new ArrayList<>();
        int deepest = 0;
        for (Deck deck : all) {
            if (deck.due == 0) continue;
            listed.add(deck);
            deepest = Math.max(deepest, deck.depth());
        }
        for (; deepest > 0 && !fits(listed); deepest--) {
            List<Deck> fewer = new ArrayList<>();
            for (Deck deck : listed) if (deck.depth() < deepest) fewer.add(deck);
            listed = fewer;
        }
        while (!fits(listed)) listed.remove(listed.size() - 1);
        return listed;
    }

    /**
     * The list as text, one deck a line: "1<tab>Name<tab>23" with the depth and the cards left, a "g" (grey) in front if
     * the deck can't start now, and a "*" before all that for the deck the watch selects.
     */
    static String write(List<Deck> decks, Set<Deck> locked, Deck selected) {
        String list = "";
        for (int nameBytes : NAME_BYTES) {
            StringBuilder out = new StringBuilder();
            for (Deck deck : decks) {
                out.append(deck == selected ? "*" : "").append(locked.contains(deck) ? "g" : "").append(deck.depth()).append('\t')
                        .append(WatchLink.fit(deck.watchName(), nameBytes)).append('\t').append(deck.due).append('\n');
            }
            list = out.toString();
            if (bytes(list) <= MOST_BYTES) break;
        }
        return list;
    }

    private static int bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8).length;
    }

    /** Whether the list fits, even if all of it is grey. */
    private static boolean fits(List<Deck> decks) {
        if (decks.isEmpty()) return true;
        return decks.size() <= MOST_ROWS && bytes(write(decks, new HashSet<>(decks), decks.get(0))) <= MOST_BYTES;
    }

    /** This deck, or the closest one above it that is in the list. Null if there is none. */
    static Deck closest(Deck deck, List<Deck> listed) {
        if (deck == null) return null;
        Deck best = null;
        for (Deck other : listed) {
            if (other.id == deck.id) return other;
            if (other.isAbove(deck)) best = other;  // the closest one comes last
        }
        return best;
    }

    /** Whether a deck can have had this name in a list. */
    static boolean canBeCalled(Deck deck, String name) {
        for (int nameBytes : NAME_BYTES) if (WatchLink.fit(deck.watchName(), nameBytes).equals(name)) return true;
        return false;
    }
}
