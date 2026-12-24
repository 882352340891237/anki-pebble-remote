package com.reviewremote.helper;

import com.reviewremote.helper.wording.DeckTree;

/** A deck in AnkiDroid. */
final class Deck {
    final long id;
    /** With the decks it is in: "Languages::French". */
    final String name;
    /** Cards to do now, those of its subdecks included. */
    final int due;
    private String watchName;

    Deck(long id, String name, int due) {
        this.id = id;
        this.name = name;
        this.due = due;
    }

    /** Its own name in letters that the watch has. Kept, because spelling out other alphabets is slow. */
    String watchName() {
        if (watchName == null) watchName = WatchCardText.name(DeckTree.shortName(name)).replaceAll("\\s+", " ");
        return watchName;
    }

    /** How many decks it is in. */
    int depth() {
        return name.split("::").length - 1;
    }

    boolean isAbove(Deck other) {
        return other.name.startsWith(name + "::");
    }
}
