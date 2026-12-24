package com.reviewremote.helper;

import android.content.Context;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** What happened lately, newest first, for the troubleshooting screen. It never leaves the phone by itself. */
final class EventLog {
    private EventLog() {}

    private static final int MOST_LINES = 60;
    private static final String KEY = "log";

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("log", Context.MODE_PRIVATE);
    }

    static synchronized void add(Context c, String line) {
        String time = new SimpleDateFormat("HH:mm:ss", Locale.ROOT).format(new Date());
        List<String> lines = Arrays.asList((time + "  " + line + "\n" + prefs(c).getString(KEY, "")).split("\n"));
        String kept = String.join("\n", lines.subList(0, Math.min(lines.size(), MOST_LINES)));
        prefs(c).edit().putString(KEY, kept + "\n").apply();
    }

    static String read(Context c) {
        String log = prefs(c).getString(KEY, "");
        return log.isEmpty() ? "Nothing from the watch yet. Open Hands-free Review on the watch and press a button." : log;
    }
}
