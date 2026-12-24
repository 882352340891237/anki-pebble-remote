package com.reviewremote.helper;

import android.content.Context;

import com.reviewremote.helper.wording.CardText;
import com.reviewremote.helper.wording.DeckTree;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Looks through the cards of whole decks. */
final class DeckCards {
    private DeckCards() {}

    /** About how many notes of a deck are looked at in {@link #sample}. */
    private static final int SAMPLE_SIZE = 80;

    /** What a sample of a deck's cards is like. */
    static final class Sample {
        final int cards, needPicture;

        Sample(int cards, int needPicture) {
            this.cards = cards;
            this.needPicture = needPicture;
        }

        int percentNeedingPicture() {
            return Math.round(100f * needPicture / cards);
        }
    }

    /** The words of AnkiDroid's card browser for a deck and what is inside it. */
    private static String search(String deck) {
        return "deck:\"" + deck.replace("\"", "\\\"") + "\"";
    }

    /** The text of each note in the ticked decks: one list per note, one string per field. */
    static List<List<String>> notes(Context c, DeckTree tree) {
        List<List<String>> notes = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (String deck : tree.on) {
            StringBuilder search = new StringBuilder(search(deck));
            for (String other : tree.off) if (other.startsWith(deck + "::")) search.append(" -").append(search(other));
            for (String[] row : AnkiApi.rows(c, "notes", search.toString(), "_id", "flds")) {
                if (!seen.add(row[0])) continue;
                List<String> fields = new ArrayList<>();
                for (String field : AnkiApi.fields(row[1])) fields.add(CardText.plainField(field));
                notes.add(fields);
            }
        }
        return notes;
    }

    /**
     * Words some of a deck's cards, to tell how many make no sense without their picture. This also teaches
     * {@link SpokenCards} which side is in which language, before the first review.
     */
    static Sample sample(Context c, String deck) {
        List<String[]> notes = AnkiApi.rows(c, "notes", search(deck) + " -is:suspended", "_id", "mid");
        int cards = 0, needPicture = 0, step = Math.max(1, notes.size() / SAMPLE_SIZE);
        for (int i = 0; i < notes.size(); i += step) {
            String note = notes.get(i)[0], noteType = notes.get(i)[1];
            for (String[] row : AnkiApi.rows(c, "notes/" + note + "/cards", null, "ord", "question_simple", "answer_pure", "deck_id")) {
                String in = DeckNames.name(c, row[3]);
                if (in == null || !in.equals(deck) && !in.startsWith(deck + "::")) continue;
                CardId card = new CardId(Long.parseLong(note), Integer.parseInt(row[0]));
                cards++;
                if (SpokenCards.word(c, card, row[1], row[2], deck, noteType).needsPicture) needPicture++;
            }
        }
        SpokenCards.forget();
        return new Sample(cards, needPicture);
    }
}
