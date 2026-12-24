package com.reviewremote.helper;

import android.content.Context;
import android.os.Bundle;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/** Keeps the open remote up to date without being asked: whether a review is open, and how many cards are left in it. */
final class WatchUpdates {
    private WatchUpdates() {}

    /** Time for AnkiDroid to work through a press on its screen. */
    static final long SETTLE_MS = 500;
    /** Whether the watch was told that a review is open; null: nothing yet. */
    private static Boolean toldOpen;
    /** The counts that the watch shows, so that nothing is sent twice. Null: not known. */
    private static volatile String toldCounts;

    private static final ScheduledExecutorService counter = Executors.newSingleThreadScheduledExecutor();
    private static ScheduledFuture<?> counting;

    // ---- whether a review is open

    /** Adds whether a review is open to a message for the watch. */
    static synchronized void putReviewOpen(Bundle message, boolean isOpen) {
        toldOpen = isOpen;
        WatchLink.putInt(message, WatchLink.KEY_REVIEW_OPEN, isOpen ? 1 : 0);
    }

    /** A review may have started or ended: tells the watch if so. */
    static void reviewMayHaveChanged(final Context c) {
        if (!RemoteState.isOpen()) return;
        new Thread(new Runnable() {
            @Override
            public void run() {
                boolean isOpen = TapService.isReviewOpen();
                Bundle message = new Bundle();
                synchronized (WatchUpdates.class) {
                    if (toldOpen != null && toldOpen == isOpen) return;
                    putReviewOpen(message, isOpen);
                }
                if (isOpen) putCounts(message, cardsLeft(c));
                WatchLink.sendToAll(c, message);
            }
        }).start();
    }

    // ---- cards left

    /** Adds the cards left ("" if not known) to a message for the watch. */
    static void putCounts(Bundle message, String counts) {
        toldCounts = counts;
        WatchLink.putText(message, WatchLink.KEY_COUNTS, counts);
    }

    /** The remote was opened, so it doesn't have the numbers yet. */
    static void sendCountsAgain(Context c) {
        toldCounts = null;
        sendCounts(c, 0);
    }

    /** A card may have been graded: sends the watch the cards left, after a while. */
    static synchronized void sendCounts(final Context c, final long wait) {
        if (!RemoteState.isOpen()) return;
        if (counting != null) counting.cancel(false);
        counting = counter.schedule(new Runnable() {
            @Override
            public void run() {
                boolean isSame = !sendCountsNow(c);
                if (isSame && wait > 0) lookOnceMore(c);  // a slow grade
            }
        }, wait, TimeUnit.MILLISECONDS);
    }

    private static synchronized void lookOnceMore(final Context c) {
        counting = counter.schedule(new Runnable() {
            @Override
            public void run() {
                sendCountsNow(c);
            }
        }, 3 * SETTLE_MS, TimeUnit.MILLISECONDS);
    }

    /** False if the numbers are still the same. */
    private static boolean sendCountsNow(Context c) {
        try {
            if (!RemoteState.isOpen() || !TapService.isReviewOpen()) return true;
            String counts = cardsLeft(c);
            if (counts.equals(toldCounts)) return false;
            Bundle message = new Bundle();
            putCounts(message, counts);
            WatchLink.sendToAll(c, message);
        } catch (RuntimeException e) {
            EventLog.add(c, "Couldn't send the cards left: " + e);
        }
        return true;
    }

    /** As in {@link AnkiApi#cardsLeft}, and "" too when AnkiDroid can't be asked. */
    static String cardsLeft(Context c) {
        try {
            return AnkiApi.isAllowed(c) ? AnkiApi.cardsLeft(c) : "";
        } catch (RuntimeException e) {
            return "";
        }
    }
}
