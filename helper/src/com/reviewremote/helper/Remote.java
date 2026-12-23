package com.reviewremote.helper;

import android.content.Context;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Does what a watch input asks for: with the screen off through Pocket, otherwise by pressing
 * AnkiDroid's own button through TapService. Also keeps a short log of what the watch sent, shown on
 * the helper's screen for troubleshooting.
 */
public final class Remote {
    private Remote() {}

    public static final int READY = 0;
    /** The phone is locked or its screen is off, and this can't be done by ear. The phone says why aloud. */
    public static final int NOT_BY_EAR = 7;

    /** Last failure reason, sent to the watch as its status (TapService codes). */
    private static volatile int lastProblem = READY;

    /** When the watch last sent a press (see TapService's "you used the phone" check). */
    static volatile long lastWatchPress;

    /** When a watch press last worked on AnkiDroid's screen, which shows that a review was open. */
    static volatile long lastTap;

    public static boolean deliver(Context c, String action) {
        lastWatchPress = System.currentTimeMillis();
        if (action.equals(Inputs.NONE)) return true;
        Integer byEar = Pocket.press(action);
        if (byEar != null) {
            lastProblem = byEar;
            return byEar == READY;
        }
        int r = TapService.press(action);
        if (r == TapService.OK) {
            lastTap = System.currentTimeMillis();
            Pocket.pressed(action);
            Pocket.clicked(TapService.flipped);
            if (!TapService.flipped) Start.count(c, Start.SETTLE_MS);
        }
        lastProblem = r;
        return r == TapService.OK;
    }

    /** Status code for the watch: READY, or why the last press failed, or tap mode off. */
    public static int status(Context c) {
        if (!TapService.isOn() && !Pocket.allowed(c)) return TapService.OFF;
        return lastProblem;
    }

    /** Remembers that the watch talked to the helper, for the setup checklist. */
    static void heard(Context c) {
        c.getSharedPreferences("log", Context.MODE_PRIVATE).edit()
                .putLong("heard", System.currentTimeMillis()).apply();
    }

    /** Remembers how much room the watch has for a card: width x 1000 + height, in dots. */
    static void setCardRoom(Context c, int room) {
        c.getSharedPreferences("log", Context.MODE_PRIVATE).edit().putInt("room", Math.max(0, room)).apply();
    }

    /** The same, or 0 if the watch app is too old to show pictures. */
    static int cardRoom(Context c) {
        return c.getSharedPreferences("log", Context.MODE_PRIVATE).getInt("room", 0);
    }

    /** When the watch last talked to the helper, 0 if never. */
    static long lastHeard(Context c) {
        return c.getSharedPreferences("log", Context.MODE_PRIVATE).getLong("heard", 0);
    }

    public static void clearProblem() {
        lastProblem = READY;
    }

    // ---------------------------------------------------------------- troubleshooting log

    private static final int LOG_LINES = 60;

    public static synchronized void log(Context c, String line) {
        SharedPreferences p = c.getSharedPreferences("log", Context.MODE_PRIVATE);
        String time = new SimpleDateFormat("HH:mm:ss", Locale.ROOT).format(new Date());
        String all = time + "  " + line + "\n" + p.getString("log", "");
        String[] lines = all.split("\n");
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < Math.min(lines.length, LOG_LINES); i++) out.append(lines[i]).append('\n');
        p.edit().putString("log", out.toString()).apply();
    }

    public static String readLog(Context c) {
        String s = c.getSharedPreferences("log", Context.MODE_PRIVATE).getString("log", "");
        return s.isEmpty() ? "Nothing from the watch yet. Open Hands-free Review on the watch and press a button." : s;
    }

    public static String describe(int code) {
        switch (code) {
            case TapService.NOT_ANKIDROID: return "AnkiDroid is not on screen";
            case TapService.NOT_FOUND: return "button not found on screen";
            case NOT_BY_EAR: return "that can't be done while the phone is locked";
            case TapService.OFF: return "tap mode is off";
            case TapService.NOTHING_TO_UNDO: return "nothing to undo";
            case Start.LOCKED: return "the phone is locked, and this deck can't be read aloud (" + Pocket.problem() + ")";
            case Start.NO_DECK: return "AnkiDroid didn't open the deck";
            case Start.NOTHING_DUE: return "no cards due in that deck";
            default: return "ok";
        }
    }
}
