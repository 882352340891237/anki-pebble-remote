package com.reviewremote.helper;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;

import com.reviewremote.helper.wording.CardText;
import com.reviewremote.helper.wording.DeckTree;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * Which decks are read aloud. A deck is either wholly on or wholly off, and a deck that is on
 * includes its subdecks. Kept by name, so a deck that is deleted and imported again stays on.
 */
final class Decks {
    private Decks() {}

    static final String TEST_DECK = "Pocket Test";
    private static final Uri ALL = Uri.parse("content://com.ichi2.anki.flashcards/decks");
    private static final long KEEP_MS = 10 * 60 * 1000;
    /** Notes looked at in {@link #check}. */
    private static final int SAMPLE = 80;

    private static final Map<String, String> names = new HashMap<>();
    private static long loaded;

    static Set<String> on(Context c) {
        return new TreeSet<>(c.getSharedPreferences("decks", Context.MODE_PRIVATE)
                .getStringSet("decks", Collections.singleton(TEST_DECK)));
    }

    /** Decks unticked below a ticked one. */
    static Set<String> off(Context c) {
        return new TreeSet<>(c.getSharedPreferences("decks", Context.MODE_PRIVATE)
                .getStringSet("off", Collections.<String>emptySet()));
    }

    static void save(Context c, DeckTree t) {
        c.getSharedPreferences("decks", Context.MODE_PRIVATE).edit()
                .putStringSet("decks", new HashSet<>(t.on)).putStringSet("off", new HashSet<>(t.off)).apply();
        Scripts.forget();
    }

    static boolean isOn(Context c, String deck) {
        return DeckTree.isOn(deck, on(c), off(c));
    }

    // ---- Decks reviewed on the watch with the phone locked, silently unless they are also read aloud.
    // Kept the same way, apart; none at first.

    static Set<String> onWatch(Context c) {
        return new TreeSet<>(c.getSharedPreferences("decks", Context.MODE_PRIVATE)
                .getStringSet("watch", Collections.<String>emptySet()));
    }

    static Set<String> offWatch(Context c) {
        return new TreeSet<>(c.getSharedPreferences("decks", Context.MODE_PRIVATE)
                .getStringSet("watch_off", Collections.<String>emptySet()));
    }

    static void saveWatch(Context c, DeckTree t) {
        c.getSharedPreferences("decks", Context.MODE_PRIVATE).edit()
                .putStringSet("watch", new HashSet<>(t.on)).putStringSet("watch_off", new HashSet<>(t.off)).apply();
    }

    private static final String[] SETS = {"decks", "off", "watch", "watch_off"};

    /** The four sets above, in that order, for a copy of the settings. */
    static List<List<String>> chosen(Context c) {
        List<List<String>> out = new ArrayList<>();
        out.add(new ArrayList<>(on(c)));
        out.add(new ArrayList<>(off(c)));
        out.add(new ArrayList<>(onWatch(c)));
        out.add(new ArrayList<>(offWatch(c)));
        return out;
    }

    static void choose(Context c, int set, List<String> decks) {
        c.getSharedPreferences("decks", Context.MODE_PRIVATE).edit().putStringSet(SETS[set], new HashSet<>(decks)).apply();
        Scripts.forget();
    }

    /** The text of each note in the ticked decks: one list per note, one string per field. */
    static List<List<String>> notes(Context c, DeckTree tree) {
        List<List<String>> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (String deck : tree.on) {
            StringBuilder search = new StringBuilder(named(deck));
            for (String d : tree.off) if (d.startsWith(deck + "::")) search.append(" -").append(named(d));
            Cursor q = c.getContentResolver().query(Uri.parse("content://com.ichi2.anki.flashcards/notes"),
                    new String[] {"_id", "flds"}, search.toString(), null, null);
            if (q == null) continue;
            try {
                while (q.moveToNext()) {
                    if (!seen.add(q.getString(0))) continue;
                    List<String> note = new ArrayList<>();
                    for (String field : q.getString(1).split("\u001f")) note.add(CardText.plainField(field));
                    out.add(note);
                }
            } finally {
                q.close();
            }
        }
        return out;
    }

    private static String named(String deck) {
        return "deck:\"" + deck.replace("\"", "\\\"") + "\"";
    }

    static boolean isWatch(Context c, String deck) {
        return DeckTree.isOn(deck, onWatch(c), offWatch(c));
    }

    /** Whether the deck's cards can be gone through with the phone locked: read aloud or on the watch. */
    static boolean locked(Context c, String deck) {
        return isWatch(c, deck) || !TapService.isOn() || (isOn(c, deck) && !Inputs.muted(c));
    }

    private static final Set<String> quiet = new HashSet<>();
    private static final Pattern NO_AUTOPLAY = Pattern.compile("\"autoplay\"\\s*:\\s*false");
    /** Set when AnkiDroid's deck options may have been changed. */
    static volatile boolean stale;

    /** Whether AnkiDroid plays a card's audio by itself in this deck (one of its deck options). */
    static synchronized boolean autoplay(Context c, String id) {
        if (stale || !names.containsKey(id)) load(c);
        return !quiet.contains(id);
    }

    /** The decks that are read aloud here while AnkiDroid still plays their audio by itself. */
    static synchronized List<String> playing(Context c) {
        List<String> out = new ArrayList<>();
        load(c);
        for (Map.Entry<String, String> d : names.entrySet()) {
            if (isOn(c, d.getValue()) && !quiet.contains(d.getKey())) out.add(d.getValue());
        }
        Collections.sort(out);
        return out;
    }

    /** The full name of a deck, or null if there is no such deck. */
    static synchronized String name(Context c, String id) {
        if (!names.containsKey(id) || System.currentTimeMillis() - loaded > KEEP_MS) load(c);
        return names.get(id);
    }

    /** All deck names in AnkiDroid's order. */
    static synchronized List<String> all(Context c) {
        return load(c);
    }

    private static List<String> load(Context c) {
        List<String> out = new ArrayList<>();
        Cursor q = c.getContentResolver().query(ALL, new String[] {"deck_id", "deck_name", "options"}, null, null, null);
        if (q == null) return out;
        try {
            names.clear();
            quiet.clear();
            stale = false;
            while (q.moveToNext()) {
                names.put(q.getString(0), q.getString(1));
                out.add(q.getString(1));
                String options = q.getString(2);
                if (options != null && NO_AUTOPLAY.matcher(options).find()) quiet.add(q.getString(0));
            }
            loaded = System.currentTimeMillis();
        } finally {
            q.close();
        }
        return out;
    }

    /**
     * Words a sample of a deck's cards, and returns what is wrong with them, or null. That tells how
     * many need their picture, and teaches {@link Scripts} which side is in which language before the
     * first review.
     */
    static String check(Context c, String deck) {
        int[] n = pictures(c, deck);
        if (n[0] == 0 || n[1] == 0) return null;
        return "✗ " + deck + ": " + Math.round(100f * n[1] / n[0])
                + "% of the cards can't be read without their picture. Better left off.";
    }

    /**
     * Of a sample of a deck's cards, {how many, how many need their picture}. A guide only: the
     * user decides which decks go on the watch.
     */
    static int[] pictures(Context c, String deck) {
        List<String> notes = new ArrayList<>(), kinds = new ArrayList<>();
        Cursor q = c.getContentResolver().query(Uri.parse("content://com.ichi2.anki.flashcards/notes"),
                new String[] {"_id", "mid"}, named(deck) + " -is:suspended", null, null);
        if (q != null) {
            try {
                while (q.moveToNext()) {
                    notes.add(q.getString(0));
                    kinds.add(q.getString(1));
                }
            } finally {
                q.close();
            }
        }
        int cards = 0, pictures = 0, step = Math.max(1, notes.size() / SAMPLE);
        for (int i = 0; i < notes.size(); i += step) {
            Cursor r = c.getContentResolver().query(
                    Uri.parse("content://com.ichi2.anki.flashcards/notes/" + notes.get(i) + "/cards"),
                    new String[] {"ord", "question_simple", "answer_pure", "deck_id"}, null, null, null);
            if (r == null) continue;
            try {
                while (r.moveToNext()) {
                    String in = name(c, r.getString(3));
                    if (in == null || !(in.equals(deck) || in.startsWith(deck + "::"))) continue;
                    Pocket.Card card = new Pocket.Card(Long.parseLong(notes.get(i)), r.getInt(0));
                    cards++;
                    if (Scripts.word(c, card, r.getString(1), r.getString(2), deck, kinds.get(i)).needsPicture) pictures++;
                }
            } finally {
                r.close();
            }
        }
        Scripts.forget();
        return new int[] {cards, pictures};
    }
}
