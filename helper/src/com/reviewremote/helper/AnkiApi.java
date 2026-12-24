package com.reviewremote.helper;

import android.content.ContentValues;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * AnkiDroid's API for other apps: a content provider with the decks, the notes, and the cards that are due in the deck
 * that is selected. Nothing else in this app knows its addresses and columns (FlashCardsContract in AnkiDroid's code).
 *
 * It can grade, bury and suspend the card on top, and it can select a deck. It can't undo, and it can't show anything
 * on AnkiDroid's screen. Calls can take a moment, as AnkiDroid may have to start first: never on the main thread.
 */
final class AnkiApi {
    private AnkiApi() {}

    static final String PACKAGE = "com.ichi2.anki";
    /** The user has to allow this once. */
    static final String PERMISSION = "com.ichi2.anki.permission.READ_WRITE_DATABASE";
    private static final String ROOT = "content://com.ichi2.anki.flashcards/";
    private static final Uri SCHEDULE = Uri.parse(ROOT + "schedule"), SELECTED_DECK = Uri.parse(ROOT + "selected_deck");
    private static final Pattern NUMBER = Pattern.compile("\\d+");
    /** Between the fields of a note, and between the field names of a note type. */
    private static final String FIELD_SEPARATOR = "\u001f";

    static boolean isAllowed(Context c) {
        return c.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED;
    }

    /** Whether something on the screen belongs to AnkiDroid. The test version's package only starts with this name. */
    static boolean isAnkiDroid(CharSequence packageName) {
        return packageName != null && packageName.toString().startsWith(PACKAGE);
    }

    // ---- cards

    /** The next cards due in the selected deck, the one on top first. */
    static List<CardId> topCards(Context c, int limit) {
        List<CardId> cards = new ArrayList<>();
        for (String[] row : query(c, SCHEDULE, "limit=?", new String[] {String.valueOf(limit)}, "note_id", "ord")) {
            cards.add(new CardId(Long.parseLong(row[0]), Integer.parseInt(row[1])));
        }
        return cards;
    }

    /** Grades the card on top. Returns whether AnkiDroid took it: it takes no grade for any other card. */
    static boolean grade(Context c, CardId card, int grade, long milliseconds) {
        ContentValues values = values(card);
        values.put("answer_ease", grade);
        values.put("time_taken", milliseconds);
        return c.getContentResolver().update(SCHEDULE, values, null, null) == 1;
    }

    static void bury(Context c, CardId card) {
        ContentValues values = values(card);
        values.put("buried", 1);
        c.getContentResolver().update(SCHEDULE, values, null, null);
    }

    static void suspend(Context c, CardId card) {
        ContentValues values = values(card);
        values.put("suspended", 1);
        c.getContentResolver().update(SCHEDULE, values, null, null);
    }

    private static ContentValues values(CardId card) {
        ContentValues values = new ContentValues();
        values.put("note_id", card.note);
        values.put("ord", card.template);
        return values;
    }

    // ---- decks

    /** All decks, in AnkiDroid's order. */
    static List<Deck> decks(Context c) {
        return decks(c, Uri.parse(ROOT + "decks"));
    }

    /** The deck that was opened last, on the phone or by this app. Null if AnkiDroid doesn't say. */
    static Deck selectedDeck(Context c) {
        List<Deck> selected = decks(c, SELECTED_DECK);
        return selected.isEmpty() ? null : selected.get(0);
    }

    private static List<Deck> decks(Context c, Uri uri) {
        List<Deck> decks = new ArrayList<>();
        for (String[] row : query(c, uri, null, null, "deck_id", "deck_name", "deck_count")) {
            int due = 0;
            for (String count : numbers(row[2])) due += Integer.parseInt(count);
            decks.add(new Deck(Long.parseLong(row[0]), row[1], due));
        }
        return decks;
    }

    static boolean selectDeck(Context c, long id) {
        ContentValues values = new ContentValues();
        values.put("deck_id", id);
        return c.getContentResolver().update(SELECTED_DECK, values, null, null) == 1;
    }

    /**
     * New, learning and review cards left in the selected deck, "5,2,30", or "" if AnkiDroid doesn't say. They come in
     * this order here, but in the list of all decks new cards come last.
     */
    static String cardsLeft(Context c) {
        String[] row = first(query(c, SELECTED_DECK, null, null, "deck_count"));
        List<String> counts = row == null ? new ArrayList<String>() : numbers(row[0]);
        return counts.size() == 3 ? String.join(",", counts) : "";
    }

    private static List<String> numbers(String text) {
        List<String> numbers = new ArrayList<>();
        Matcher m = NUMBER.matcher(String.valueOf(text));
        while (m.find()) numbers.add(m.group());
        return numbers;
    }

    // ---- anything else

    /** The rows at an address below the API's root as text. search is in the words of AnkiDroid's card browser, or null for all. */
    static List<String[]> rows(Context c, String path, String search, String... columns) {
        return query(c, Uri.parse(ROOT + path), search, null, columns);
    }

    /** The first row at an address, or null if there is none. */
    static String[] row(Context c, String path, String... columns) {
        return first(rows(c, path, null, columns));
    }

    static String[] fields(String joined) {
        return joined.split(FIELD_SEPARATOR, -1);
    }

    private static String[] first(List<String[]> rows) {
        return rows.isEmpty() ? null : rows.get(0);
    }

    private static List<String[]> query(Context c, Uri uri, String selection, String[] arguments, String... columns) {
        List<String[]> rows = new ArrayList<>();
        try (Cursor cursor = c.getContentResolver().query(uri, columns, selection, arguments, null)) {
            while (cursor != null && cursor.moveToNext()) {
                String[] row = new String[columns.length];
                for (int i = 0; i < row.length; i++) row[i] = cursor.getString(i);
                rows.add(row);
            }
        }
        return rows;
    }
}
