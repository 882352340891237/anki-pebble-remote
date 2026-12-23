package com.reviewremote.helper;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

/**
 * Which decks are ticked, following AnkiDroid's deck tree ("Languages::French::Verbs").
 *
 * A ticked deck covers everything below it, also decks added later. Decks below it can be unticked
 * by themselves. No Android classes in here, so it can be tested on a computer (see tools/).
 */
final class DeckTree {
    /** Decks ticked, and decks unticked below a ticked one. */
    final Set<String> on, off;
    private final List<String> all;

    DeckTree(List<String> all, Set<String> on, Set<String> off) {
        this.all = all;
        this.on = new HashSet<>(on);
        this.off = new HashSet<>(off);
    }

    /** The nearest deck going up that was ticked or unticked decides. */
    static boolean isOn(String deck, Set<String> on, Set<String> off) {
        for (String d = deck; d != null; d = parent(d)) {
            if (off.contains(d)) return false;
            if (on.contains(d)) return true;
        }
        return false;
    }

    boolean isOn(String deck) {
        return isOn(deck, on, off);
    }

    /** Ticks or unticks a deck and everything below it. */
    void set(String deck, boolean want) {
        clear(on, deck);
        clear(off, deck);
        if (isOn(deck) != want) (want ? on : off).add(deck);
        // Once all the decks below one are ticked, it is ticked itself.
        for (String up = parent(deck); want && up != null && !isOn(up); up = parent(up)) {
            if (count(up, true) < count(up, false)) break;
            set(up, true);
        }
    }

    private static void clear(Set<String> set, String deck) {
        for (Iterator<String> i = set.iterator(); i.hasNext(); ) {
            String d = i.next();
            if (d.equals(deck) || d.startsWith(deck + "::")) i.remove();
        }
    }

    /** How many decks are below this one, all of them or only the ticked ones. */
    int count(String deck, boolean ticked) {
        int n = 0;
        for (String d : all) if (d.startsWith(deck + "::") && (!ticked || isOn(d))) n++;
        return n;
    }

    /** The decks one level below this one (the top level for null), in AnkiDroid's order. */
    List<String> below(String deck) {
        List<String> out = new ArrayList<>();
        for (String d : all) if (deck == null ? parent(d) == null : deck.equals(parent(d))) out.add(d);
        return out;
    }

    static String parent(String deck) {
        int i = deck.lastIndexOf("::");
        return i < 0 ? null : deck.substring(0, i);
    }

    static String shortName(String deck) {
        int i = deck.lastIndexOf("::");
        return i < 0 ? deck : deck.substring(i + 2);
    }
}
