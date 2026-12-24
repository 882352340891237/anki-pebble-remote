package com.reviewremote.tests;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * AnkiDroid's collection, and its content provider on top of it. Like the real one it only takes a grade for the
 * card that is due next, and a grade can't be taken back through the provider.
 */
public class FakeAnkiDroid extends ContentProvider {
    static final class Card {
        final long note;
        final int template;
        final String question;
        final String answer;
        /** The note type: 1 is an ordinary one, 2 has an answer to type. */
        final int model;
        final String fields;

        Card(long note, int template, int model, String question, String answer, String fields) {
            this.note = note;
            this.template = template;
            this.model = model;
            this.question = question;
            this.answer = answer;
            this.fields = fields;
        }

        @Override
        public String toString() {
            return "card " + note + (template == 0 ? "" : " reversed");
        }
    }

    static final class Deck {
        final long id;
        final String name;
        final boolean autoplay;
        final List<Card> due = new ArrayList<>();
        int learning;

        Deck(long id, String name, boolean autoplay) {
            this.id = id;
            this.name = name;
            this.autoplay = autoplay;
        }

        Deck card(long note, String question, String answer) {
            return card(new Card(note, 0, 1, question, answer, question + "\u001f" + answer));
        }

        Deck card(Card card) {
            due.add(card);
            return this;
        }
    }

    static final String[] GRADES = {"", "Again", "Hard", "Good", "Easy"};

    private static List<Deck> decks = new ArrayList<>();
    private static long selected;
    private static Transcript transcript;
    private static final Deque<Runnable> undo = new ArrayDeque<>();

    static synchronized void install(Transcript to, Deck... all) {
        transcript = to;
        decks = new ArrayList<>(List.of(all));
        selected = all[0].id;
    }

    // ---- What AnkiDroid's own screens do

    static synchronized Deck open() {
        for (Deck d : decks) if (d.id == selected) return d;
        throw new IllegalStateException("no deck " + selected);
    }

    static synchronized void open(long deck, String by) {
        selected = deck;
        transcript.add("AnkiDroid", "opens " + open().name + " (" + by + ")");
    }

    static synchronized Card top() {
        List<Card> due = open().due;
        return due.isEmpty() ? null : due.get(0);
    }

    static synchronized void grade(int grade, String by) {
        Deck deck = open();
        List<Card> before = new ArrayList<>(deck.due);
        int learning = deck.learning;
        undo.push(() -> {
            deck.due.clear();
            deck.due.addAll(before);
            deck.learning = learning;
        });
        Card card = deck.due.remove(0);
        if (grade == 1) {  // it comes back after two others
            deck.due.add(Math.min(2, deck.due.size()), card);
            deck.learning++;
        }
        transcript.add("AnkiDroid", card + " " + GRADES[grade] + " (" + by + ")");
    }

    static synchronized boolean undo() {
        if (undo.isEmpty()) return false;
        undo.pop().run();
        transcript.add("AnkiDroid", "undone, back to " + top());
        return true;
    }

    static synchronized void drop(String how, String by) {
        transcript.add("AnkiDroid", open().due.remove(0) + " " + how + " (" + by + ")");
    }

    // ---- The provider

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Cursor query(Uri uri, String[] columns, String selection, String[] args, String order) {
        synchronized (FakeAnkiDroid.class) {
            MatrixCursor out = new MatrixCursor(columns);
            for (Map<String, Object> row : rows(uri, selection, args)) {
                Object[] values = new Object[columns.length];
                for (int i = 0; i < columns.length; i++) {
                    if (!row.containsKey(columns[i])) throw new IllegalArgumentException("no " + columns[i] + " in " + uri);
                    values[i] = row.get(columns[i]);
                }
                out.addRow(values);
            }
            return out;
        }
    }

    private static List<Map<String, Object>> rows(Uri uri, String selection, String[] args) {
        List<Map<String, Object>> out = new ArrayList<>();
        List<String> path = uri.getPathSegments();
        switch (path.get(0)) {
            case "decks":
            case "selected_deck":
                boolean one = path.get(0).startsWith("selected");
                for (Deck d : decks) {
                    if (one && d.id != selected) continue;
                    int fresh = d.due.size() - d.learning;
                    // For the open deck AnkiDroid gives new, learning, review; in the list learning, review, new.
                    out.add(row("deck_id", String.valueOf(d.id), "deck_name", d.name,
                            "deck_count", one ? "[" + fresh + "," + d.learning + ",0]" : "[" + d.learning + ",0," + fresh + "]",
                            "options", "{\"autoplay\":" + d.autoplay + "}"));
                }
                return out;
            case "schedule":
                List<Card> due = open().due;
                for (Card c : due.subList(0, Math.min(due.size(), Integer.parseInt(args[0])))) {
                    out.add(row("note_id", c.note, "ord", c.template));
                }
                return out;
            case "models":
                boolean typed = path.get(1).equals("2");
                out.add(path.size() == 2 ? row("field_names", typed ? "Front\u001fBack\u001fTyped" : "Front\u001fBack")
                        : row("question_format", "Say: {{Front}}", "answer_format", "{{FrontSide}}<hr id=answer>{{Back}}"));
                return out;
            case "notes":
                for (Deck d : decks) {
                    if (path.size() == 1 && !selection.contains("\"" + d.name + "\"")) continue;
                    for (Card c : d.due) {
                        if (path.size() > 1 && c.note != Long.parseLong(path.get(1))) continue;
                        if (path.size() > 3 && c.template != Integer.parseInt(path.get(3))) continue;
                        out.add(path.size() < 3 ? row("_id", String.valueOf(c.note), "mid", String.valueOf(c.model), "flds", c.fields)
                                : row("ord", c.template, "question_simple", c.question, "answer_pure", c.answer,
                                        "deck_id", String.valueOf(d.id), "original_deck_id", "0"));
                    }
                }
                return out;
            default:
                throw new IllegalArgumentException("unknown: " + uri);
        }
    }

    private static Map<String, Object> row(Object... pairs) {
        Map<String, Object> out = new HashMap<>();
        for (int i = 0; i < pairs.length; i += 2) out.put((String) pairs[i], pairs[i + 1]);
        return out;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] args) {
        synchronized (FakeAnkiDroid.class) {
            if (uri.getPath().equals("/selected_deck")) {
                open(values.getAsLong("deck_id"), "provider");
                return 1;
            }
            Card top = top();
            if (top == null || top.note != values.getAsLong("note_id") || top.template != values.getAsInteger("ord")) {
                transcript.add("AnkiDroid", "refuses " + values);
                return 0;
            }
            if (values.containsKey("buried")) drop("buried", "provider");
            else if (values.containsKey("suspended")) drop("suspended", "provider");
            else {
                long taken = values.getAsLong("time_taken");
                if (taken < 0 || taken > 60_000) transcript.add("AnkiDroid", "strange time: " + taken);
                grade(values.getAsInteger("answer_ease"), "provider");
            }
            return 1;
        }
    }

    @Override
    public String getType(Uri uri) {
        return null;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] args) {
        return 0;
    }
}
