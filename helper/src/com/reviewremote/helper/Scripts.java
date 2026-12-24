package com.reviewremote.helper;

import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;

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
 * What to say for a card. The wording is made on the phone from the card's own text when the card
 * comes up (see {@link Wording}), so new and edited cards need nothing extra.
 *
 * Only cards in decks that are switched on (see {@link Decks}) have a spoken version. All other
 * cards are never read aloud, and never graded with the screen off.
 *
 * Spoken text looks like "en:How do you say|p:300|es:manzana" (see Pocket.say).
 */
final class Scripts {
    private Scripts() {}

    private static final String ROOT = "content://com.ichi2.anki.flashcards/";
    /** Longest deck name sent with a card. The watch has room for a word more. */
    private static final int PATH_BYTES = 76;
    /** Cards kept in memory, and for how long, so that an edited card is noticed. */
    private static final int KEEP = 20;
    private static final long KEEP_MS = 10 * 60 * 1000;

    /** One card's spoken text. */
    static final class Said {
        String question, answer;
        /** AnkiDroid plays something when it shows the side: a recording or its own text-to-speech. */
        boolean questionSound, answerSound;
        /** That is only text-to-speech, which this app's voice can replace. */
        boolean speech;
        /** Without its picture the question makes no sense. */
        boolean needsPicture;
        private long made;
    }

    private static Wording wording;
    private static Map<String, String[]> prepared;
    private static final Map<String, Set<String>> labels = new HashMap<>();
    private static final Map<String, Said> recent = new LinkedHashMap<String, Said>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Said> e) {
            return size() > KEEP;
        }
    };

    /** The card's spoken text, or null if its deck isn't switched on. */
    static synchronized Said get(Context c, Pocket.Card card) {
        String key = card.note + ":" + card.ord;
        if (Decks.stale) recent.clear();
        Said s = recent.get(key);
        if (s != null && System.currentTimeMillis() - s.made < KEEP_MS) return s;
        s = make(c, card);
        if (s == null) recent.remove(key);
        else recent.put(key, s);
        return s;
    }

    /** Forgets the cards in memory, for example after the choice of decks changed. */
    static synchronized void forget() {
        recent.clear();
        labels.clear();
    }

    /** Uses and keeps the user's shorthand. Returns the first line that isn't a rule, or null. */
    static synchronized String shorthand(Context c, String rules) {
        Inputs.setShorthand(c, rules);
        String wrong = wording(c).shorthand(rules);
        recent.clear();
        return wrong;
    }

    /** Uses and keeps what to do with a meaning in brackets (Wording.STRESS and so on). */
    static synchronized void brackets(Context c, int how) {
        Inputs.setBrackets(c, how);
        wording(c).brackets = how;
        recent.clear();
    }

    /** Uses and keeps whether "the" and "to" are added. */
    static synchronized void sayThe(Context c, boolean on) {
        Inputs.setSayThe(c, on);
        wording = null;
        recent.clear();
    }

    /** Uses and keeps whether empty brackets are put in words. */
    static synchronized void emptyBrackets(Context c, boolean on) {
        Inputs.setEmptyBrackets(c, on);
        wording = null;
        recent.clear();
    }

    /** Puts every setting back, those that the wording uses included. */
    static synchronized void reset(Context c) {
        if (!Inputs.home(c).equals("en")) prefs(c).edit().clear().apply();
        Inputs.resetAll(c);
        wording = null;
        recent.clear();
    }

    /** Uses and keeps the language the user knows. */
    static synchronized void home(Context c, String code) {
        // What it has learnt about each kind of card is in terms of the old language.
        if (!Inputs.home(c).equals(code)) prefs(c).edit().clear().apply();
        Inputs.setHome(c, code);
        wording = null;
        recent.clear();
    }

    /** The code of the language a deck teaches, going by its name, or null. */
    static synchronized String language(Context c, String deck) {
        return wording(c).named(deck);
    }

    private static Said make(Context c, Pocket.Card card) {
        Uri uri = Uri.parse(ROOT + "notes/" + card.note + "/cards/" + card.ord);
        String[] f = row(c, uri, "question_simple", "answer_pure", "deck_id", "original_deck_id");
        if (f == null) return null;
        String home = home(f[2], f[3]), deck = Decks.name(c, home);
        if (deck == null || !Decks.isOn(c, deck) || Inputs.muted(c)) return null;
        String[] note = row(c, Uri.parse(ROOT + "notes/" + card.note), "mid", "flds");
        f[1] = typed(c, f[1], note);
        Said s = word(c, card, f[0], f[1], deck, note == null ? "0" : note[0]);
        if (s.questionSound || s.answerSound) {
            if (!Decks.autoplay(c, home)) s.questionSound = s.answerSound = false;
            // The card's text has the same sign for both kinds. A recording is a file named in the note.
            s.speech = note != null && note[1] != null && !note[1].contains("[sound:")
                    && !f[0].contains("[sound:") && !f[1].contains("[sound:");
        }
        return s;
    }

    /** The answer with a field to be typed filled in. note is {note type, fields}, or null. */
    private static String typed(Context c, String answer, String[] note) {
        if (answer == null || note == null || note[1] == null || !answer.contains("[[type:")) return answer;
        String[] names = row(c, Uri.parse(ROOT + "models/" + note[0]), "field_names");
        if (names == null || names[0] == null) return answer;
        return Wording.typed(answer, names[0].split("\u001f", -1), note[1].split("\u001f", -1));
    }

    /** Whether a card is gone through on the watch alone: its deck is ticked for that and not read aloud. */
    static synchronized boolean silent(Context c, Pocket.Card card) {
        String[] f = row(c, Uri.parse(ROOT + "notes/" + card.note + "/cards/" + card.ord), "deck_id", "original_deck_id");
        if (f == null) return false;
        String deck = Decks.name(c, home(f[0], f[1]));
        // Without tap mode every deck is for the watch (see Pocket.apiOnly).
        return deck != null && (Decks.isWatch(c, deck) || !TapService.isOn()) && (!Decks.isOn(c, deck) || Inputs.muted(c));
    }

    /** Any card as plain text: {its deck (see path), question, answer}, or null. */
    static synchronized String[] plain(Context c, Pocket.Card card) {
        String[] f = row(c, Uri.parse(ROOT + "notes/" + card.note + "/cards/" + card.ord),
                "question_simple", "answer_pure", "deck_id", "original_deck_id");
        if (f == null) return null;
        String deck = Decks.name(c, home(f[2], f[3]));
        String[] note = row(c, Uri.parse(ROOT + "notes/" + card.note), "mid", "flds");
        f[1] = typed(c, f[1], note);
        String[] t = Wording.plain(f[0], f[1], labels(c, note == null ? "0" : note[0], card.ord));
        return new String[] {path(deck == null ? "" : deck), t[0], t[1]};
    }

    /** The deck a card belongs to, also while it is lent to a filtered deck. */
    private static String home(String deck, String original) {
        return original != null && !original.equals("0") ? original : deck;
    }

    /** The deck's full name, without its outer parents if it is too long for the watch. */
    static String path(String deck) {
        while (deck.getBytes(StandardCharsets.UTF_8).length > PATH_BYTES && deck.contains("::")) {
            deck = deck.substring(deck.indexOf("::") + 2);
        }
        return WatchLink.fit(deck, PATH_BYTES);
    }

    /** Words a card whose text is already known. Also learns which languages its sides are in. */
    static synchronized Said word(Context c, Pocket.Card card, String question, String answer, String deck, String mid) {
        Said s = new Said();
        s.made = System.currentTimeMillis();
        s.questionSound = hasSound(question, "q");
        s.answerSound = hasSound(answer, "a");
        if (prepared == null) prepared = load(c);
        String[] ready = prepared.get(card.note + ":" + card.ord);
        if (ready != null) {
            s.question = ready[0];
            s.answer = ready[1];
            return s;
        }
        String kind = mid + ":" + card.ord;
        int[][] usual = usual(c, kind);
        Wording.Spoken w = wording(c).word(question, answer, deck,
                Wording.usual(usual[0]), Wording.usual(usual[1]), labels(c, mid, card.ord));
        usual[0][w.questionLang]++;
        usual[1][w.answerLang]++;
        remember(c, kind, usual);
        s.needsPicture = w.question == null;
        s.question = w.question != null ? w.question : w.questionPicture ? "en:This card needs its picture."
                : "en:This card has no text to read.";
        s.answer = w.answer != null ? w.answer : w.answerPicture ? "en:The answer is a picture."
                : "en:This card has no written answer.";
        return s;
    }

    private static boolean hasSound(String html, String side) {
        return html != null && (html.contains("[sound:") || html.contains("[anki:play:" + side));
    }

    private static Wording wording(Context c) {
        try {
            if (wording == null) {
                Wording w = new Wording(c.getAssets().open("words.bin"));
                String home = Inputs.home(c);
                w.setHome(home, c.getAssets().open("letters.bin"));
                w.shorthand(Inputs.shorthand(c));
                w.brackets = Inputs.brackets(c);
                w.sayThe = Inputs.sayThe(c);
                w.emptyBrackets = Inputs.emptyBrackets(c) && home.equals("en") ? Wording.DISSIMILAR : "";
                wording = w;
            }
            return wording;
        } catch (IOException e) {
            throw new IllegalStateException("a word list is missing", e);
        }
    }

    // ------------------------------------------------------------------ what a kind of card is like

    private static Set<String> labels(Context c, String mid, int ord) {
        String key = mid + ":" + ord;
        Set<String> out = labels.get(key);
        if (out != null) return out;
        String[] f = null;
        // All cards of a cloze note share template 0.
        for (int t : new int[] {ord, 0}) {
            try {
                if (f == null) f = row(c, Uri.parse(ROOT + "models/" + mid + "/templates/" + t), "question_format", "answer_format");
            } catch (RuntimeException e) {
                f = null;
            }
        }
        out = new HashSet<>();
        if (f != null) {
            out.addAll(Wording.labels(f[0]));
            out.addAll(Wording.labels(f[1]));
        }
        labels.put(key, out);
        return out;
    }

    /** How often each side of this kind of card was in each language, {question, answer}. */
    private static int[][] usual(Context c, String kind) {
        int[][] n = new int[2][4];
        String[] f = prefs(c).getString(kind, "").split(",");
        if (f.length == 8) for (int i = 0; i < 8; i++) n[i / 4][i % 4] = Integer.parseInt(f[i]);
        return n;
    }

    private static void remember(Context c, String kind, int[][] n) {
        int sum = 0;
        for (int v : n[0]) sum += v;
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 8; i++) {
            int v = n[i / 4][i % 4];
            b.append(i == 0 ? "" : ",").append(sum > 400 ? v / 2 : v);  // recent cards count more
        }
        prefs(c).edit().putString(kind, b.toString()).apply();
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("languages", Context.MODE_PRIVATE);
    }

    // ------------------------------------------------------------------ reading

    /** The first row of a query to AnkiDroid as text, or null if there is none. */
    static String[] row(Context c, Uri uri, String... columns) {
        Cursor q = c.getContentResolver().query(uri, columns, null, null, null);
        if (q == null) return null;
        try {
            if (!q.moveToNext()) return null;
            String[] out = new String[columns.length];
            for (int i = 0; i < out.length; i++) out[i] = q.getString(i);
            return out;
        } finally {
            q.close();
        }
    }

    /**
     * Wording written by hand (assets/scripts.tsv), used instead of the rules. One card per line:
     * note id, template number, question, answer, separated by tabs.
     */
    private static Map<String, String[]> load(Context c) {
        Map<String, String[]> m = new HashMap<>();
        BufferedReader r = null;
        try {
            r = new BufferedReader(new InputStreamReader(c.getAssets().open("scripts.tsv"), "UTF-8"));
            String line;
            while ((line = r.readLine()) != null) {
                String[] f = line.split("\t");
                if (f.length == 4) m.put(f[0] + ":" + f[1], new String[] {f[2], f[3]});
            }
        } catch (IOException e) {
            Remote.log(c, "Couldn't read the spoken cards: " + e);
        } finally {
            try {
                if (r != null) r.close();
            } catch (IOException ignored) {
                // nothing to do
            }
        }
        return m;
    }
}
