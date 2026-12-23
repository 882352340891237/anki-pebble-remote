package com.reviewremote.helper;

import android.content.Context;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Picks how a watch input reaches AnkiDroid:
 * 1. Tap mode (preferred, no Shizuku): TapService presses AnkiDroid's own button named by the label.
 * 2. Key mode (Shizuku): a real key press, like a keyboard or game controller. Used when tap mode is
 *    off, or when the label is not one of AnkiDroid's buttons (e.g. a key copied from a controller).
 * Also keeps a short log of what the watch sent, shown on the helper screen for troubleshooting.
 */
public final class Remote {
    private Remote() {}

    /** Last failure reason, sent to the watch as its status (see TapService / Injector codes). */
    private static volatile int lastProblem = Injector.READY;

    public static boolean deliver(Context c, Inputs.Key key) {
        if (key.isNone()) return true;
        int tap = TapService.OFF;
        if (TapService.isOn() && TapService.actionFor(key.label) != null) {
            tap = TapService.press(key.label);
            if (tap == TapService.OK) { lastProblem = Injector.READY; return true; }
        }
        int st = Injector.get(c).status();
        if (st != Injector.NO_SHIZUKU && Injector.get(c).sendKey(key)) {
            lastProblem = Injector.READY;
            return true;
        }
        // Report the most useful reason: tap mode's if it was tried, else Shizuku's.
        lastProblem = tap != TapService.OFF ? tap : (st == Injector.READY ? TapService.NOT_ANKIDROID : st);
        return false;
    }

    /** Status code for the watch: READY when either way works, else the last problem. */
    public static int status(Context c) {
        if (lastProblem != Injector.READY) return lastProblem;
        if (TapService.isOn()) return Injector.READY;
        return Injector.get(c).status();
    }

    public static void clearProblem() {
        lastProblem = Injector.READY;
    }

    // ---------------------------------------------------------------- troubleshooting log

    private static final int LOG_LINES = 20;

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
            case Injector.NO_SHIZUKU: return "tap mode off and Shizuku not running";
            case Injector.NO_PERMISSION: return "Shizuku not allowed";
            case Injector.CONNECTING: return "Shizuku starting";
            default: return "ok";
        }
    }
}
