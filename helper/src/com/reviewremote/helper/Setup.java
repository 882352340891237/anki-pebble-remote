package com.reviewremote.helper;

import android.content.Context;
import android.content.pm.PackageManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** What has to be in place before the remote works. The first screen sums it up, the setup screen lists it. */
final class Setup {
    static final int NOTHING = 0, ACCESSIBILITY = 1, CARDS = 2;

    static final class Step {
        final boolean ok;
        final String title, below;
        /** What a tap on it opens. */
        final int fix;

        Step(boolean ok, String title, String below, int fix) {
            this.ok = ok;
            this.title = title;
            this.below = below;
            this.fix = fix;
        }
    }

    private Setup() {}

    static List<Step> steps(Context c) {
        List<Step> out = new ArrayList<>();
        out.add(ankiDroid(c) ? new Step(true, "AnkiDroid is installed", null, NOTHING)
                : new Step(false, "AnkiDroid isn't installed", "Install it from the Play Store or F-Droid.", NOTHING));
        out.add(!WatchLink.pebbleApps(c).isEmpty() ? new Step(true, "The Pebble app is installed", null, NOTHING)
                : new Step(false, "The Pebble app isn't installed", "Install it and pair your watch first.", NOTHING));
        out.add(TapService.isOn() ? new Step(true, "Tap mode is on", null, NOTHING)
                : new Step(false, "Tap mode is off", "Tap here, choose Review Remote taps (sometimes under Installed apps or "
                + "Downloaded apps) and turn it on. If Android says it's restricted: Settings > Apps > Review Remote "
                + "> \u22ee > Allow restricted settings.", ACCESSIBILITY));
        long heard = Remote.lastHeard(c);
        out.add(heard != 0 ? new Step(true, "The watch is connected", "Last heard: " + ago(heard), NOTHING)
                : new Step(false, "No word from the watch yet", "Install Review Remote on the watch and open it once.", NOTHING));
        if (!Locale.getDefault().getLanguage().equals("en")) {
            out.add(new Step(true, "AnkiDroid has to be in English", "Your phone isn't. The remote looks for English button "
                    + "names: set AnkiDroid > Settings > General > Language to English.", NOTHING));
        }
        return out;
    }

    /** The first thing to fix, or null if the remote is ready. */
    static Step problem(Context c) {
        for (Step s : steps(c)) if (!s.ok) return s;
        return null;
    }

    private static boolean ankiDroid(Context c) {
        try {
            c.getPackageManager().getPackageInfo("com.ichi2.anki", 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    private static String ago(long then) {
        long min = (System.currentTimeMillis() - then) / 60000;
        return min < 1 ? "just now" : min < 120 ? min + " min ago" : min < 48 * 60 ? min / 60 + " hours ago" : min / 60 / 24 + " days ago";
    }
}
