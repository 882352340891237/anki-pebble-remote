package com.reviewremote.helper;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

/**
 * Closes the remote on the watch once nothing has happened for a while, however it was opened: no press, tap or scroll
 * from the watch, AnkiDroid's review screen not in front, and nothing being read aloud. A grade held back for Undo is
 * sent first, so none is lost, and the review carries on at the same card when the remote opens again.
 */
final class IdleCloser {
    private IdleCloser() {}

    private static final long CHECK_MS = 5 * 1000;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static volatile Context app;
    /** When the remote opened, or was last seen busy. */
    private static volatile long busyAt;

    private static final Runnable CHECK = new Runnable() {
        @Override
        public void run() {
            if (!RemoteState.isOpen()) return;
            long now = SystemClock.elapsedRealtime();
            if (TapService.isReviewInFront() || ReviewSession.isSpeaking()) busyAt = now;
            int limit = Settings.idleCloseSeconds(app);
            if (limit == Settings.NEVER || now - busyAt < limit * 1000L) {
                MAIN.postDelayed(this, CHECK_MS);
                return;
            }
            EventLog.add(app, "Nothing happened for " + limit + " s: closing the remote on the watch");
            new Thread(CLOSE).start();
        }
    };

    /** Not on the main thread: AnkiDroid can be slow to take a grade, and Android ends apps that keep that thread waiting. */
    private static final Runnable CLOSE = new Runnable() {
        @Override
        public void run() {
            ReviewSession.sendHeldGradeNow();
            WatchLink.closeRemote(app);
        }
    };

    /** Something came from the watch: a press, tap, scroll or deck pick. */
    static void used() {
        busyAt = SystemClock.elapsedRealtime();
    }

    /** The remote opened on the watch: the clock starts. */
    static void opened(Context c) {
        app = c.getApplicationContext();
        used();
        MAIN.removeCallbacks(CHECK);
        MAIN.postDelayed(CHECK, CHECK_MS);
    }
}
