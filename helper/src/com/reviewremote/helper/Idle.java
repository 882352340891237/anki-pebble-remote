package com.reviewremote.helper;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

/**
 * Closes the remote on the watch once nothing has happened for a while, however it was opened:
 * no press, tap or scroll from the watch, AnkiDroid's review screen not in front, and nothing
 * being read aloud. A grade held back for Undo is sent first, so none is lost, and the review
 * carries on at the same card when the remote opens again.
 */
final class Idle {
    private Idle() {}

    private static final long CHECK_MS = 5 * 1000;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static Context app;
    /** When the remote opened, or was last seen busy. */
    private static volatile long busyAt;

    private static final Runnable CHECK = new Runnable() {
        @Override
        public void run() {
            if (!ListenerService.remoteOpen || app == null) return;
            long now = SystemClock.elapsedRealtime();
            if (TapService.reviewInFront() || Pocket.speaking()) busyAt = now;
            int after = Inputs.idleClose(app);
            long last = busyAt;
            if (after != Inputs.NEVER && now - last >= after * 1000L) {
                Remote.log(app, "Nothing happened for " + after + " s: closing the remote on the watch");
                Pocket.sendHeldNow();
                ListenerService.remoteOpen = false;  // so that the watch's "closed" doesn't count as Back
                ListenerService.openedByPhone = false;
                ListenerService.keepCard = false;
                WatchLink.stopApp(app);
                return;
            }
            MAIN.postDelayed(this, CHECK_MS);
        }
    };

    /** Something came from the watch: a press, tap, scroll or deck pick. */
    static void used() {
        busyAt = SystemClock.elapsedRealtime();
    }

    /** The remote opened on the watch: the clock starts. c can be null once it has been given. */
    static void opened(Context c) {
        if (c != null) app = c.getApplicationContext();
        if (app == null) return;
        busyAt = SystemClock.elapsedRealtime();
        MAIN.removeCallbacks(CHECK);
        MAIN.postDelayed(CHECK, CHECK_MS);
    }
}
