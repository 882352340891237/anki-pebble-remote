package com.reviewremote.helper;

import android.content.Context;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Turns a watch input into a press on AnkiDroid's own button (tap mode, see TapService).
 * Key mode through Shizuku (real key presses) lives on the GitHub branch "shizuku-key-mode".
 * Also keeps a short log of what the watch sent, shown on the helper screen for troubleshooting.
 */
public final class Remote {
    private Remote() {}

    public static final int READY = 0;
    /** Pocket mode refused the press (it says why aloud). The watch shows "Check pocket mode". */
    public static final int POCKET = 7;

    /** Last failure reason, sent to the watch as its status (TapService codes). */
    private static volatile int lastProblem = READY;

    /** When the watch last sent a press (see TapService's "you used the phone" check). */
    static volatile long lastWatchPress;

    /** When a watch press last worked on AnkiDroid's screen, which shows that a review was open. */
    static volatile long lastTap;

    public static boolean deliver(Context c, Inputs.Key key) {
        lastWatchPress = System.currentTimeMillis();
        if (key.isNone()) return true;
        Boolean pocket = Pocket.press(key.label);  // screen off: read aloud instead of tapping
        if (pocket != null) {
            lastProblem = pocket ? READY : POCKET;
            return pocket;
        }
        int r = TapService.press(key.label);
        if (r == TapService.OK) {
            lastTap = System.currentTimeMillis();
            Pocket.pressed(key.label);
            Pocket.clicked(TapService.flipped);
            if (!TapService.flipped) Start.count(c, Start.SETTLE_MS);
        }
        lastProblem = r;
        return r == TapService.OK;
    }

    /** Status code for the watch: READY, or why the last press failed, or tap mode off. */
    public static int status(Context c) {
        if (!TapService.isOn()) return TapService.OFF;
        return lastProblem;
    }

    /** Remembers that the watch talked to the helper, for the setup checklist. */
    static void heard(Context c) {
        c.getSharedPreferences("log", Context.MODE_PRIVATE).edit()
                .putLong("heard", System.currentTimeMillis()).apply();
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

    public static void log(Context c, String line) {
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
        return s.isEmpty() ? "Nothing from the watch yet. Open Review Remote on the watch and press a button." : s;
    }

    public static String describe(int code) {
        switch (code) {
            case TapService.NOT_ANKIDROID: return "AnkiDroid is not on screen";
            case TapService.NOT_FOUND: return "button not found on screen";
            case POCKET: return "pocket mode couldn't do that";
            case TapService.OFF: return "tap mode is off";
            case TapService.NOTHING_TO_UNDO: return "nothing to undo";
            case Start.LOCKED: return "the phone is locked, and this deck can't be read aloud (" + Pocket.problem() + ")";
            case Start.NO_DECK: return "AnkiDroid didn't open the deck";
            case Start.NOTHING_DUE: return "no cards due in that deck";
            default: return "ok";
        }
    }
}
