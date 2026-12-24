package com.reviewremote.helper;

import android.content.Context;
import android.content.SharedPreferences;

import com.reviewremote.helper.wording.CardText;
import com.reviewremote.helper.wording.TextLanguage;
import com.reviewremote.helper.wording.Wording;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * What to say for a card, and its plain text for a screen. Both are made on the phone from the card's own text when the
 * card comes up (see {@link Wording}), so new and edited cards need nothing extra.
 *
 * Only cards in decks that are read aloud (see {@link DeckChoices}) have a spoken version. All other cards are never read,
 * and never graded with the screen off unless their deck is ticked for the watch.
 *
 * Spoken text looks like "en:How do you say|p:300|es:manzana" (see {@link Speaker#say}).
 */
final class SpokenCards {
    private SpokenCards() {}

    /** Longest deck name sent with a card, in bytes. The watch has room for a word more. */
    private static final int DECK_BYTES = 76;
    /** Cards kept in memory, and for how long, so that an edited card is noticed. */
    private static final int KEPT_CARDS = 20;
    private static final long KEEP_MS = 10 * 60 * 1000;
    /** After this many cards of a kind, the old ones count for less. */
    private static final int MANY_CARDS = 400;

    static final class SpokenCard {
        String question, answer;
        /** AnkiDroid plays something when it shows the side: a recording, or its own text-to-speech. */
        boolean hasQuestionSound, hasAnswerSound;
        /** That is only text-to-speech, which this app's voice can replace. */
        boolean isSoundSpeech;
        /** Without its picture the question makes no sense. */
        boolean needsPicture;
        private long madeAt;
    }

    /** A card for a screen. */
    static final class PlainCard {
        final String deck, question, answer;

        PlainCard(String deck, String question, String answer) {
            this.deck = deck;
            this.question = question;
            this.answer = answer;
        }
    }

    private static Wording wording;
    private static Map<CardId, String[]> writtenByHand;
    /** By kind of card: words that its template puts on every card. */
    private static final Map<String, Set<String>> labels = new HashMap<>();
    private static final Map<CardId, SpokenCard> recent = new LinkedHashMap<CardId, SpokenCard>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<CardId, SpokenCard> eldest) {
            return size() > KEPT_CARDS;
        }
    };

    // ------------------------------------------------------------------ settings that change what is said

    /** Forgets the cards in memory, for example after the choice of decks changed. */
    static synchronized void forget() {
        recent.clear();
        labels.clear();
    }

    /** Uses the rules and settings as they are now. */
    static synchronized void settingsChanged() {
        wording = null;
        recent.clear();
    }

    static synchronized void setAddsArticles(Context c, boolean on) {
        Settings.saveAddsArticles(c, on);
        settingsChanged();
    }

    static synchronized void setHomeLanguage(Context c, String code) {
        // What it has learnt about each kind of card is in terms of the old language.
        if (!Settings.homeLanguage(c).equals(code)) languageCounts(c).edit().clear().apply();
        Settings.saveHomeLanguage(c, code);
        settingsChanged();
    }

    /** Puts every setting back, those that aren't about wording too. */
    static synchronized void resetSettings(Context c) {
        setHomeLanguage(c, "en");
        Settings.reset(c);
        Voices.forget();
        settingsChanged();
    }

    // ------------------------------------------------------------------ cards

    /** The card's spoken text, or null if its deck isn't read aloud. */
    static synchronized SpokenCard get(Context c, CardId card) {
        if (DeckNames.mayBeOld()) recent.clear();
        SpokenCard spoken = recent.get(card);
        if (spoken != null && System.currentTimeMillis() - spoken.madeAt < KEEP_MS) return spoken;
        spoken = make(c, card);
        if (spoken == null) recent.remove(card);
        else recent.put(card, spoken);
        return spoken;
    }

    /** Whether a card is gone through on the watch alone: its deck is for the watch, and not read aloud. */
    static boolean isWatchOnly(Context c, CardId card) {
        String[] row = AnkiApi.row(c, path(card), "deck_id", "original_deck_id");
        String deck = row == null ? null : DeckNames.name(c, homeDeck(row[0], row[1]));
        return deck != null && DeckChoices.isForWatch(c, deck) && !DeckChoices.isReadAloud(c, deck);
    }

    /** Any card as plain text, whatever its deck. Null if AnkiDroid doesn't have it. */
    static synchronized PlainCard plain(Context c, CardId card) {
        CardRow row = CardRow.read(c, card);
        if (row == null) return null;
        String deck = DeckNames.name(c, row.deckId);
        String[] sides = CardText.plain(row.question, row.answer, labels(c, row.noteType, card.template));
        return new PlainCard(deck == null ? "" : shortened(deck), sides[0], sides[1]);
    }

    /** The code of the language a deck teaches, going by its name, or null. */
    static synchronized String languageOfDeck(Context c, String deck) {
        return wording(c).languageOfDeck(deck);
    }

    private static String path(CardId card) {
        return "notes/" + card.note + "/cards/" + card.template;
    }

    /** The deck a card belongs to, also while it is lent to a filtered deck. */
    private static String homeDeck(String deck, String original) {
        return original != null && !original.equals("0") ? original : deck;
    }

    /** The deck's full name, without its outer parents if it is too long for the watch. */
    private static String shortened(String deck) {
        while (deck.getBytes(StandardCharsets.UTF_8).length > DECK_BYTES && deck.contains("::")) {
            deck = deck.substring(deck.indexOf("::") + 2);
        }
        return WatchLink.fit(deck, DECK_BYTES);
    }

    /** A card as AnkiDroid gives it. */
    private static final class CardRow {
        String question, answer, deckId;
        /** "0" if the note can't be read. */
        String noteType = "0";
        /** The text of all the note's fields, or null. */
        String fields;

        static CardRow read(Context c, CardId card) {
            String[] row = AnkiApi.row(c, path(card), "question_simple", "answer_pure", "deck_id", "original_deck_id");
            if (row == null) return null;
            CardRow out = new CardRow();
            out.question = row[0];
            out.answer = row[1];
            out.deckId = homeDeck(row[2], row[3]);
            String[] note = AnkiApi.row(c, "notes/" + card.note, "mid", "flds");
            if (note == null) return out;
            out.noteType = note[0];
            out.fields = note[1];
            if (out.answer != null && out.fields != null && out.answer.contains("[[type:")) out.fillInTypedField(c);
            return out;
        }

        /** AnkiDroid leaves out a field that is to be typed: puts its text there. */
        private void fillInTypedField(Context c) {
            String[] type = AnkiApi.row(c, "models/" + noteType, "field_names");
            if (type != null && type[0] != null) answer = CardText.withTypedField(answer, AnkiApi.fields(type[0]), AnkiApi.fields(fields));
        }
    }

    private static SpokenCard make(Context c, CardId card) {
        CardRow row = CardRow.read(c, card);
        String deck = row == null ? null : DeckNames.name(c, row.deckId);
        if (deck == null || !DeckChoices.isReadAloud(c, deck)) return null;
        SpokenCard spoken = word(c, card, row.question, row.answer, deck, row.noteType);
        if (spoken.hasQuestionSound || spoken.hasAnswerSound) {
            if (!DeckNames.autoplays(c, row.deckId)) spoken.hasQuestionSound = spoken.hasAnswerSound = false;
            // The card's text has the same sign for both kinds. A recording is a file named in the note.
            spoken.isSoundSpeech = row.fields != null && !hasRecording(row.fields) && !hasRecording(row.question) && !hasRecording(row.answer);
        }
        return spoken;
    }

    private static boolean hasRecording(String text) {
        return text != null && text.contains("[sound:");
    }

    private static boolean hasSound(String html, String side) {
        return hasRecording(html) || html != null && html.contains("[anki:play:" + side);
    }

    /** Words a card whose text is already known. Also learns which languages its sides are in. */
    static synchronized SpokenCard word(Context c, CardId card, String question, String answer, String deck, String noteType) {
        SpokenCard spoken = new SpokenCard();
        spoken.madeAt = System.currentTimeMillis();
        spoken.hasQuestionSound = hasSound(question, "q");
        spoken.hasAnswerSound = hasSound(answer, "a");
        if (writtenByHand == null) writtenByHand = readWrittenByHand(c);
        String[] written = writtenByHand.get(card);
        if (written != null) {
            spoken.question = written[0];
            spoken.answer = written[1];
            return spoken;
        }
        String kind = noteType + ":" + card.template;
        LanguageCounts counts = new LanguageCounts(languageCounts(c).getString(kind, ""));
        Wording.Spoken worded = wording(c).word(question, answer, deck,
                TextLanguage.usual(counts.question), TextLanguage.usual(counts.answer), labels(c, noteType, card.template));
        counts.question[worded.questionLanguage.ordinal()]++;
        counts.answer[worded.answerLanguage.ordinal()]++;
        languageCounts(c).edit().putString(kind, counts.toString()).apply();
        spoken.needsPicture = worded.question == null;
        spoken.question = worded.question != null ? worded.question
                : worded.hasQuestionPicture ? "en:This card needs its picture." : "en:This card has no text to read.";
        spoken.answer = worded.answer != null ? worded.answer
                : worded.hasAnswerPicture ? "en:The answer is a picture." : "en:This card has no written answer.";
        return spoken;
    }

    private static Wording wording(Context c) {
        try {
            if (wording == null) {
                wording = new Wording(c.getAssets().open("words.bin"), c.getAssets().open("letters.bin"),
                        Settings.homeLanguage(c), Settings.rules(c), Settings.addsArticles(c));
            }
            return wording;
        } catch (IOException e) {
            throw new IllegalStateException("a word list is missing", e);
        }
    }

    // ------------------------------------------------------------------ what a kind of card is like

    private static Set<String> labels(Context c, String noteType, int template) {
        String kind = noteType + ":" + template;
        Set<String> found = labels.get(kind);
        if (found != null) return found;
        String[] formats = formats(c, noteType, template);
        if (formats == null) formats = formats(c, noteType, 0);  // all cards of a cloze note share template 0
        found = new HashSet<>();
        if (formats != null) for (String format : formats) found.addAll(CardText.labels(format));
        labels.put(kind, found);
        return found;
    }

    private static String[] formats(Context c, String noteType, int template) {
        try {
            return AnkiApi.row(c, "models/" + noteType + "/templates/" + template, "question_format", "answer_format");
        } catch (RuntimeException e) {
            return null;  // AnkiDroid throws for one that doesn't exist
        }
    }

    /** By kind of card (note type and template): {@link LanguageCounts}. */
    private static SharedPreferences languageCounts(Context c) {
        return c.getSharedPreferences("languages", Context.MODE_PRIVATE);
    }

    /** How often each side of a kind of card was in each {@link TextLanguage}: "0,3,12,0,0,15,0,0", the question first. */
    private static final class LanguageCounts {
        private static final int LANGUAGES = TextLanguage.values().length;
        final int[] question = new int[LANGUAGES], answer = new int[LANGUAGES];

        LanguageCounts(String saved) {
            String[] counts = saved.split(",");
            if (counts.length != 2 * LANGUAGES) return;
            for (int i = 0; i < LANGUAGES; i++) {
                question[i] = Integer.parseInt(counts[i]);
                answer[i] = Integer.parseInt(counts[LANGUAGES + i]);
            }
        }

        @Override
        public String toString() {
            int cards = 0;
            for (int count : question) cards += count;
            int divisor = cards > MANY_CARDS ? 2 : 1;  // so that recent cards count more
            StringBuilder out = new StringBuilder();
            for (int[] side : new int[][] {question, answer}) {
                for (int count : side) out.append(out.length() == 0 ? "" : ",").append(count / divisor);
            }
            return out.toString();
        }
    }

    // ------------------------------------------------------------------ written by hand

    /**
     * Wording written by hand (assets/scripts.tsv), used instead of the rules. Only the test deck has any. One card per line: note id, template
     * number, question, answer, separated by tabs.
     */
    private static Map<CardId, String[]> readWrittenByHand(Context c) {
        Map<CardId, String[]> cards = new HashMap<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(c.getAssets().open("scripts.tsv"), StandardCharsets.UTF_8))) {
            for (String line = reader.readLine(); line != null; line = reader.readLine()) {
                String[] columns = line.split("\t");
                if (columns.length != 4) continue;
                cards.put(new CardId(Long.parseLong(columns[0]), Integer.parseInt(columns[1])), new String[] {columns[2], columns[3]});
            }
        } catch (IOException e) {
            EventLog.add(c, "Couldn't read the spoken cards: " + e);
        }
        return cards;
    }
}
