package com.reviewremote.helper;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import com.reviewremote.helper.wording.DeckTree;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Starting a review from the watch. While no review is open the watch shows the decks that have cards to do, with one
 * of them selected.
 *
 * With the phone unlocked, the deck opens in AnkiDroid. A locked phone can't be unlocked from here, so then the review
 * goes by ear (see {@link ReviewSession}), if the deck is one that is read aloud or ticked for the watch.
 */
final class DeckStarter {
    private DeckStarter() {}

    private static final String FIRST_DECK = "deck", LIST = "list", LIST_BEFORE = "list_before";
    /** By now a deck has opened in AnkiDroid, or it never will. */
    private static final long OPENED_MS = 8000;

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("start", Context.MODE_PRIVATE);
    }

    // ---- which deck is selected first

    /** The deck chosen to be selected first on the watch, or 0 for the one last opened in AnkiDroid. */
    static long chosenDeck(Context c) {
        return prefs(c).getLong(FIRST_DECK, 0);
    }

    static void chooseDeck(Context c, long id) {
        prefs(c).edit().putLong(FIRST_DECK, id).apply();
    }

    /** The name of the deck that is selected first on the watch, or "" if AnkiDroid doesn't say. */
    static String firstDeckName(Context c) {
        Deck first = firstDeck(c, allDecks(c));
        return first == null ? "" : DeckTree.shortName(first.name);
    }

    /** All decks, in AnkiDroid's order. */
    static List<Deck> allDecks(Context c) {
        try {
            if (AnkiApi.isAllowed(c)) return AnkiApi.decks(c);
        } catch (RuntimeException e) {
            EventLog.add(c, "Couldn't get the decks from AnkiDroid: " + e);
        }
        return new ArrayList<>();
    }

    private static Deck selectedDeck(Context c) {
        try {
            if (AnkiApi.isAllowed(c)) return AnkiApi.selectedDeck(c);
        } catch (RuntimeException e) {
            EventLog.add(c, "Couldn't get the decks from AnkiDroid: " + e);
        }
        return null;
    }

    private static Deck find(List<Deck> decks, long id) {
        for (Deck deck : decks) if (deck.id == id) return deck;
        return null;
    }

    /**
     * The deck to select first, or null if AnkiDroid doesn't say: during a review the one that is open, else the chosen
     * one, or the one last opened. If that one is finished, a deck above it, or else the first one that can start.
     */
    private static Deck firstDeck(Context c, List<Deck> all) {
        boolean isReviewOpen = TapService.isReviewOpen();
        Deck chosen = find(all, chosenDeck(c));
        if (chosen != null && !isReviewOpen) return chosen;
        Deck selected = selectedDeck(c);
        if (selected == null) return chosen;
        Deck last = find(all, selected.id);
        if (last == null) return selected;
        if (isReviewOpen) return last;
        boolean isLocked = ReviewSession.isPhoneLocked();
        Deck best = null;
        for (Deck deck : all) {
            if (deck.due == 0 || isLocked && !canStartLocked(c, deck)) continue;
            if (deck == last) return deck;
            if (best == null || deck.isAbove(last)) best = deck;  // the closest one above comes last
        }
        return best == null ? last : best;
    }

    private static boolean canStartLocked(Context c, Deck deck) {
        return Settings.carriesOnLocked(c) && DeckChoices.canGoLocked(c, deck.name);
    }

    // ---- asked by the watch

    /** The answer to "send me the deck list". The list is kept, as the watch then names a line of it. */
    static Bundle deckList(Context c) {
        List<Deck> all = allDecks(c), listed = WatchDeckList.choose(all);
        StringBuilder ids = new StringBuilder();
        for (Deck deck : listed) ids.append(ids.length() == 0 ? "" : ",").append(deck.id);
        String last = prefs(c).getString(LIST, "");
        if (!last.equals(ids.toString())) prefs(c).edit().putString(LIST_BEFORE, last).putString(LIST, ids.toString()).apply();

        Set<Deck> locked = new HashSet<>();
        if (ReviewSession.isPhoneLocked()) for (Deck deck : listed) if (!canStartLocked(c, deck)) locked.add(deck);
        Bundle message = new Bundle();
        WatchLink.putText(message, WatchLink.KEY_DECKS,
                WatchDeckList.write(listed, locked, WatchDeckList.closest(firstDeck(c, all), listed)));
        if (listed.isEmpty()) {
            WatchLink.putInt(message, WatchLink.KEY_STATUS, AnkiApi.isAllowed(c) ? Status.NOTHING_DUE : Status.NO_DECK);
        }
        return message;
    }

    /**
     * Starts the deck on this line of the last list, and returns the answer for the watch. If the deck there has another
     * name, the watch still showed the list before that one.
     */
    static Bundle start(Context c, int line, String name) {
        List<Deck> all = allDecks(c);
        Deck deck = onLine(all, prefs(c).getString(LIST, ""), line, name);
        if (deck == null) deck = onLine(all, prefs(c).getString(LIST_BEFORE, ""), line, name);
        return carriesOn(c, deck) ? openAlready(c) : answer(c, start(c, deck));
    }

    /** The deck on a line of a list (ids with commas), or null if there is none with this name ("" = any). */
    static Deck onLine(List<Deck> all, String list, int line, String name) {
        String[] ids = list.split(",");
        Deck deck = line < 0 || line >= ids.length || ids[line].isEmpty() ? null : find(all, Long.parseLong(ids[line]));
        return deck == null || name.isEmpty() || WatchDeckList.canBeCalled(deck, name) ? deck : null;
    }

    private static int start(Context c, Deck deck) {
        if (!TapService.isOn() && !AnkiApi.isAllowed(c)) return Status.NO_ACCESS;
        if (deck == null) return Status.NO_DECK;
        if (deck.due == 0) return Status.NOTHING_DUE;
        boolean isLocked = ReviewSession.isPhoneLocked();
        boolean leavesPhoneFree = !isLocked && TapService.isOn() && leavesPhoneFree(c, deck);
        if (isLocked || !TapService.isOn() || leavesPhoneFree) {  // without tap mode, always through AnkiDroid's API
            if (!canStartLocked(c, deck)) return Status.LOCKED;  // before a review that is going on is touched
            if (leavesPhoneFree) EventLog.add(c, "Start from the watch: on the watch only, the phone stays free");
            return ReviewSession.startDeck(deck.id, leavesPhoneFree) ? Status.READY : Status.LOCKED;
        }
        ReviewSession.handOver("a deck opens on the phone");
        // The same way AnkiDroid's own home screen shortcuts open a deck.
        Intent open = new Intent().setClassName(AnkiApi.PACKAGE, AnkiApi.PACKAGE + ".IntentHandler")
                .putExtra("EXTRA_DECK_ID", deck.id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return TapService.openDeck(open) ? Status.READY : Status.NO_DECK;
    }

    /** With the phone unlocked: whether the deck is reviewed on the watch only (see Settings.startWhere). */
    private static boolean leavesPhoneFree(Context c, Deck deck) {
        return Settings.startWhere(c) != Settings.START_PHONE && canStartLocked(c, deck) && !TapService.isAnkiInFront();
    }

    /** Whether the deck is open already and its review can go on where it is. */
    private static boolean carriesOn(Context c, Deck deck) {
        if (deck == null || deck.due == 0) return false;
        boolean isOpen = TapService.isOn() ? TapService.isReviewOpen() : ReviewSession.isRunning();
        if (!isOpen) return false;
        Deck selected = selectedDeck(c);
        if (selected == null || selected.id != deck.id) return false;
        return !ReviewSession.isPhoneLocked() || ReviewSession.isRunning() || ReviewSession.carryOn();
    }

    private static Bundle openAlready(Context c) {
        EventLog.add(c, "Start from the watch: the deck is open already, carrying on");
        return reviewOpen(WatchUpdates.cardsLeft(c));
    }

    private static Bundle reviewOpen(String counts) {
        Bundle message = new Bundle();
        WatchLink.putInt(message, WatchLink.KEY_STATUS, Status.READY);
        WatchUpdates.putReviewOpen(message, true);
        WatchUpdates.putCounts(message, counts);
        return message;
    }

    private static Bundle answer(final Context c, int status) {
        EventLog.add(c, "Start from the watch: " + (status == Status.READY ? "done" : Status.describe(status)));
        if (status != Status.READY) {
            Bundle message = new Bundle();
            WatchLink.putInt(message, WatchLink.KEY_STATUS, status);
            return message;
        }
        Bundle message = reviewOpen("");  // the counts would still be the last deck's
        WatchUpdates.sendCounts(c, 3 * WatchUpdates.SETTLE_MS);
        // In case AnkiDroid didn't get there after all.
        new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
            @Override
            public void run() {
                WatchUpdates.reviewMayHaveChanged(c);
            }
        }, OPENED_MS);
        return message;
    }
}
