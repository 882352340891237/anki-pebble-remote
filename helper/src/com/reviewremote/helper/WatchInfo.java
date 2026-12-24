package com.reviewremote.helper;

import android.content.Context;
import android.content.SharedPreferences;

/** What this app knows about the watch, kept for the next time. */
final class WatchInfo {
    private WatchInfo() {}

    private static final String LAST_HEARD = "heard", CARD_ROOM = "room";

    /** In the file of the log, where these have always been. */
    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("log", Context.MODE_PRIVATE);
    }

    /** The watch talked to this app, which the setup checklist shows. */
    static void heardNow(Context c) {
        prefs(c).edit().putLong(LAST_HEARD, System.currentTimeMillis()).apply();
    }

    /** When the watch last talked to this app, 0 if never. */
    static long lastHeard(Context c) {
        return prefs(c).getLong(LAST_HEARD, 0);
    }

    /** Remembers how much room the watch has for a card: width x 1000 + height, in dots. */
    static void setCardRoom(Context c, int room) {
        prefs(c).edit().putInt(CARD_ROOM, Math.max(0, room)).apply();
    }

    static int cardWidth(Context c) {
        return prefs(c).getInt(CARD_ROOM, 0) / 1000;
    }

    static int cardHeight(Context c) {
        return prefs(c).getInt(CARD_ROOM, 0) % 1000;
    }

    /** Whether the watch app is new enough to show a card as a picture. */
    static boolean showsPictures(Context c) {
        return prefs(c).getInt(CARD_ROOM, 0) > 0;
    }
}
