package com.reviewremote.helper;

import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import com.reviewremote.helper.wording.DeckTree;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Starting a review from the watch. While no review is open the watch shows the decks that have cards
 * to do, with one of them selected.
 *
 * With the phone unlocked, the deck opens in AnkiDroid. A locked phone can't be unlocked from here,
 * so then the review goes by ear (see {@link Pocket}), if the deck is one that is read aloud.
 */
final class Start {
    private Start() {}

    private static final Uri DECKS = Uri.parse("content://com.ichi2.anki.flashcards/decks");
    private static final Uri SELECTED = Uri.parse("content://com.ichi2.anki.flashcards/selected_deck");

    /** Status codes for the watch, next to those in TapService and Remote. */
    static final int LOCKED = 9, NO_DECK = 10, NOTHING_DUE = 11;

    /** Space for the deck list on the watch. */
    static final int LIST_BYTES = 900, LIST_ROWS = 48;
    /** Longest name in the list. The shorter ones are only used if the list doesn't fit otherwise. */
    private static final int[] ROW_BYTES = {30, 24, 18};

    static final class Deck {
        final long id;
        final String name;
        final int due;

        Deck(long id, String name, int due) {
            this.id = id;
            this.name = name;
            this.due = due;
        }

        private String onWatch;

        /** Its name in the watch's list. Kept, because spelling out other alphabets is slow. */
        String onWatch() {
            if (onWatch == null) onWatch = WatchText.name(DeckTree.shortName(name)).replaceAll("\\s+", " ");
            return onWatch;
        }
    }

    // ------------------------------------------------------------------ settings

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("start", Context.MODE_PRIVATE);
    }

    /** The deck chosen to be selected first on the watch, or 0 for the one last opened in AnkiDroid. */
    static long chosen(Context c) {
        return prefs(c).getLong("deck", 0);
    }

    static void choose(Context c, long id) {
        prefs(c).edit().putLong("deck", id).apply();
    }

    // ------------------------------------------------------------------ what the watch is told

    private static int told = -1;

    /** Adds whether a review is open. */
    static synchronized void describe(Context c, Bundle dict) {
        told = TapService.reviewOpen() ? 1 : 0;
        WatchLink.putInt(dict, WatchLink.KEY_REVIEW_OPEN, told);
    }

    /** A review may have started or ended: tells the watch if so. Works on a thread of its own. */
    static void changed(final Context c) {
        if (!ListenerService.remoteOpen) return;
        new Thread(new Runnable() {
            @Override
            public void run() {
                Bundle dict = new Bundle();
                synchronized (Start.class) {
                    int now = TapService.reviewOpen() ? 1 : 0;
                    if (now == told) return;
                    told = now;
                    WatchLink.putInt(dict, WatchLink.KEY_REVIEW_OPEN, now);
                }
                if (told == 1) {
                    String left = counts(c);
                    lastCounts = left;
                    WatchLink.putText(dict, WatchLink.KEY_COUNTS, left);
                }
                sendAll(c, dict);
            }
        }).start();
    }

    // ---- cards left in the open deck

    /** Time for AnkiDroid to work through a press on its screen. */
    static final long SETTLE_MS = 500;

    private static final ScheduledExecutorService counter = Executors.newSingleThreadScheduledExecutor();
    private static ScheduledFuture<?> counting;
    /** What the watch shows, so that nothing is sent twice. Null: not known. */
    private static volatile String lastCounts;

    /** The remote was opened, so it doesn't have the numbers yet. */
    static void countAgain(Context c) {
        lastCounts = null;
        count(c, 0);
    }

    /** A card may have been graded: sends the watch the cards left, after a while. */
    static synchronized void count(final Context c, final long wait) {
        if (!ListenerService.remoteOpen) return;
        if (counting != null) counting.cancel(false);
        counting = counter.schedule(new Runnable() {
            @Override
            public void run() {
                // A slow grade: look once more.
                if (!sendCounts(c) && wait > 0) again(c);
            }
        }, wait, TimeUnit.MILLISECONDS);
    }

    private static synchronized void again(final Context c) {
        counting = counter.schedule(new Runnable() {
            @Override
            public void run() {
                sendCounts(c);
            }
        }, 3 * SETTLE_MS, TimeUnit.MILLISECONDS);
    }

    /** False if the numbers are still the same. */
    private static boolean sendCounts(Context c) {
        try {
            if (!ListenerService.remoteOpen || !TapService.reviewOpen()) return true;
            String now = counts(c);
            if (now.equals(lastCounts)) return false;
            lastCounts = now;
            Bundle dict = new Bundle();
            WatchLink.putText(dict, WatchLink.KEY_COUNTS, now);
            sendAll(c, dict);
        } catch (RuntimeException e) {
            Remote.log(c, "Couldn't send the cards left: " + e);
        }
        return true;
    }

    /**
     * New, learning and review cards left in the deck that is open, as AnkiDroid shows them, or "".
     * For the open deck they come in this order; in the list of all decks new cards come last.
     */
    static String counts(Context c) {
        if (!Pocket.allowed(c)) return "";
        Cursor q = null;
        try {
            q = c.getContentResolver().query(SELECTED, new String[] {"deck_count"}, null, null, null);
            if (q == null || !q.moveToNext()) return "";
            List<String> n = new ArrayList<>();
            Matcher m = NUMBER.matcher(String.valueOf(q.getString(0)));
            while (m.find()) n.add(m.group());
            return n.size() == 3 ? n.get(0) + "," + n.get(1) + "," + n.get(2) : "";
        } catch (RuntimeException e) {
            return "";
        } finally {
            if (q != null) q.close();
        }
    }

    /** The name of the deck that is selected first on the watch, or "" if AnkiDroid doesn't say. */
    static String firstName(Context c) {
        Deck d = deck(c, all(c));
        return d == null ? "" : DeckTree.shortName(d.name);
    }

    private static void sendAll(Context c, Bundle dict) {
        for (String p : WatchLink.pebbleApps(c)) WatchLink.send(c, p, null, dict);
    }

    // ------------------------------------------------------------------ decks

    private static final Pattern NUMBER = Pattern.compile("\\d+");

    private static List<Deck> query(Context c, Uri uri) {
        List<Deck> out = new ArrayList<>();
        if (!Pocket.allowed(c)) return out;
        Cursor q = null;
        try {
            q = c.getContentResolver().query(uri, new String[] {"deck_id", "deck_name", "deck_count"}, null, null, null);
            while (q != null && q.moveToNext()) {
                int due = 0;
                Matcher m = NUMBER.matcher(String.valueOf(q.getString(2)));  // the order differs, see counts()
                while (m.find()) due += Integer.parseInt(m.group());
                out.add(new Deck(Long.parseLong(q.getString(0)), q.getString(1), due));
            }
        } catch (RuntimeException e) {
            Remote.log(c, "Couldn't get the decks from AnkiDroid: " + e);
        } finally {
            if (q != null) q.close();
        }
        return out;
    }

    /** All decks, in AnkiDroid's order. */
    static List<Deck> all(Context c) {
        return query(c, DECKS);
    }

    private static Deck find(List<Deck> decks, long id) {
        for (Deck d : decks) if (d.id == id) return d;
        return null;
    }

    /**
     * The deck to select first, or null if AnkiDroid doesn't say: during a review the one that is
     * open, else the chosen one, or the one last opened. If that one is finished, a deck above it, or
     * else the first one that can start.
     */
    private static Deck deck(Context c, List<Deck> all) {
        boolean open = TapService.reviewOpen();
        Deck d = find(all, chosen(c));
        if (d != null && !open) return d;
        List<Deck> selected = query(c, SELECTED);
        if (selected.isEmpty()) return d;
        Deck last = find(all, selected.get(0).id);
        if (open && last != null) return last;
        if (last == null) return selected.get(0);
        boolean locked = Pocket.phoneLocked();
        Deck best = null;
        for (Deck o : all) {
            if (o.due == 0 || locked && !byEar(c, o)) continue;
            if (o == last) return o;
            boolean above = last.name.startsWith(o.name + "::");
            if (best == null || above) best = o;  // the closest one above comes last
        }
        return best == null ? last : best;
    }

    /** Whether the deck can start with the phone locked. */
    private static boolean byEar(Context c, Deck d) {
        return Inputs.pocket(c) && Decks.locked(c, d.name);
    }

    /** The decks for the watch's list: those with cards due, as many levels as there is room for. */
    static List<Deck> forWatch(List<Deck> all) {
        List<Deck> out = new ArrayList<>();
        int deepest = 0;
        for (Deck d : all) {
            if (d.due == 0) continue;
            out.add(d);
            deepest = Math.max(deepest, depth(d.name));
        }
        for (; deepest > 0 && !fits(out); deepest--) {
            List<Deck> fewer = new ArrayList<>();
            for (Deck d : out) if (depth(d.name) < deepest) fewer.add(d);
            out = fewer;
        }
        while (!fits(out)) out.remove(out.size() - 1);
        return out;
    }

    /**
     * The list as text: "1<tab>Name<tab>23" with the depth and the cards left, a "g" in front if the
     * deck can't start now, and a "*" before all that for the deck the watch selects.
     */
    static String lines(List<Deck> decks, Set<Deck> grey, Deck first) {
        String all = "";
        for (int most : ROW_BYTES) {
            StringBuilder b = new StringBuilder();
            for (Deck d : decks) {
                b.append(d == first ? "*" : "").append(grey.contains(d) ? "g" : "").append(depth(d.name)).append('\t')
                        .append(WatchLink.fit(d.onWatch(), most))
                        .append('\t').append(d.due).append('\n');
            }
            all = b.toString();
            if (all.getBytes(StandardCharsets.UTF_8).length <= LIST_BYTES) break;
        }
        return all;
    }

    /** Whether the list fits, even if all of it is grey. */
    private static boolean fits(List<Deck> decks) {
        if (decks.isEmpty()) return true;
        String all = lines(decks, new HashSet<>(decks), decks.get(0));
        return decks.size() <= LIST_ROWS && all.getBytes(StandardCharsets.UTF_8).length <= LIST_BYTES;
    }

    /** The line for this deck, or for the closest one above it that is in the list. Null if there is none. */
    private static Deck lineFor(Deck deck, List<Deck> decks) {
        if (deck == null) return null;
        Deck best = null;
        for (Deck d : decks) {
            if (d.id == deck.id) return d;
            if (deck.name.startsWith(d.name + "::")) best = d;  // the closest one comes last
        }
        return best;
    }

    private static int depth(String deck) {
        int n = 0;
        for (int i = deck.indexOf("::"); i >= 0; i = deck.indexOf("::", i + 2)) n++;
        return n;
    }

    // ------------------------------------------------------------------ asked by the watch

    /** The answer to "send me the deck list". The list is kept, as the watch then names a line of it. */
    static Bundle list(Context c) {
        List<Deck> all = all(c), decks = forWatch(all);
        StringBuilder ids = new StringBuilder();
        for (Deck d : decks) ids.append(ids.length() == 0 ? "" : ",").append(d.id);
        String last = prefs(c).getString("list", "");
        if (!last.equals(ids.toString())) {
            prefs(c).edit().putString("list_before", last).putString("list", ids.toString()).apply();
        }
        Bundle dict = new Bundle();
        Set<Deck> grey = new HashSet<>();
        if (Pocket.phoneLocked()) for (Deck d : decks) if (!byEar(c, d)) grey.add(d);
        WatchLink.putText(dict, WatchLink.KEY_DECKS, lines(decks, grey, lineFor(deck(c, all), decks)));
        if (decks.isEmpty()) WatchLink.putInt(dict, WatchLink.KEY_STATUS, Pocket.allowed(c) ? NOTHING_DUE : NO_DECK);
        return dict;
    }

    /**
     * Starts the deck on this line of the last list. If it has another name there, the watch still showed
     * the list before that one.
     */
    static Bundle start(Context c, int line, String name) {
        List<Deck> all = all(c);
        Deck d = onLine(all, prefs(c).getString("list", ""), line, name);
        if (d == null) d = onLine(all, prefs(c).getString("list_before", ""), line, name);
        return carriesOn(c, d) ? goOn(c) : result(c, start(c, d));
    }

    /** The deck on a line of a list, or null if there is none with this name ("" = any). */
    static Deck onLine(List<Deck> all, String list, int line, String name) {
        String[] ids = list.split(",");
        Deck d = line < 0 || line >= ids.length || ids[line].isEmpty() ? null : find(all, Long.parseLong(ids[line]));
        if (d == null || name.isEmpty()) return d;
        for (int most : ROW_BYTES) if (WatchLink.fit(d.onWatch(), most).equals(name)) return d;
        return null;
    }

    private static int start(Context c, Deck d) {
        if (!TapService.isOn() && !Pocket.allowed(c)) return TapService.OFF;
        if (d == null) return NO_DECK;
        if (d.due == 0) return NOTHING_DUE;
        boolean locked = Pocket.phoneLocked();
        boolean watch = !locked && TapService.isOn() && onWatch(c, d);
        if (locked || !TapService.isOn() || watch) {  // without tap mode, always through AnkiDroid's API
            if (!byEar(c, d)) return LOCKED;  // before a review that is going on is touched
            ContentValues v = new ContentValues();
            v.put("deck_id", d.id);
            if (watch) Remote.log(c, "Start from the watch: on the watch only, the phone stays free");
            return Pocket.startDeck(v, SELECTED, watch) ? TapService.OK : LOCKED;
        }
        Pocket.handOver("a deck opens on the phone");
        // The same way AnkiDroid's own home screen shortcuts open a deck.
        Intent i = new Intent().setClassName("com.ichi2.anki", "com.ichi2.anki.IntentHandler")
                .putExtra("EXTRA_DECK_ID", d.id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return TapService.openDeck(i) ? TapService.OK : NO_DECK;
    }

    /** With the phone unlocked: whether the deck is reviewed on the watch only (see Inputs.startWhere). */
    private static boolean onWatch(Context c, Deck d) {
        if (Inputs.startWhere(c) == Inputs.START_PHONE || !byEar(c, d)) return false;
        return !TapService.ankiInFront();
    }

    /** Picked the deck that is open already: goes on where the review is, if it can. */
    private static boolean carriesOn(Context c, Deck d) {
        if (d == null || d.due == 0) return false;
        if (TapService.isOn() ? !TapService.reviewOpen() : !Pocket.running()) return false;
        List<Deck> selected = query(c, SELECTED);
        if (selected.isEmpty() || selected.get(0).id != d.id) return false;
        return !Pocket.phoneLocked() || Pocket.running() || Pocket.carryOn();
    }

    private static Bundle goOn(Context c) {
        Remote.log(c, "Start from the watch: the deck is open already, carrying on");
        Bundle dict = new Bundle();
        WatchLink.putInt(dict, WatchLink.KEY_STATUS, TapService.OK);
        WatchLink.putInt(dict, WatchLink.KEY_REVIEW_OPEN, 1);
        WatchLink.putText(dict, WatchLink.KEY_COUNTS, lastCounts = counts(c));
        return dict;
    }

    private static Bundle result(final Context c, int status) {
        Remote.log(c, "Start from the watch: " + (status == TapService.OK ? "done" : Remote.describe(status)));
        Bundle dict = new Bundle();
        WatchLink.putInt(dict, WatchLink.KEY_STATUS, status);
        if (status == TapService.OK) {
            synchronized (Start.class) {
                told = 1;
            }
            WatchLink.putInt(dict, WatchLink.KEY_REVIEW_OPEN, 1);
            WatchLink.putText(dict, WatchLink.KEY_COUNTS, "");  // not the last deck's
            lastCounts = "";
            count(c, 3 * SETTLE_MS);
            // In case AnkiDroid didn't get there after all.
            new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
                @Override
                public void run() {
                    changed(c);
                }
            }, 8000);
        }
        return dict;
    }
}
