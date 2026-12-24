package com.reviewremote.helper;

import android.content.pm.PackageManager;
import android.os.Bundle;

import com.reviewremote.helper.wording.DeckTree;

import java.util.Set;

/** The helper's first screen: whether everything works, and the way to each group of settings. */
public class MainActivity extends Page {
    private Row status, controls, buzz, watch, opening, aloud, car, voice;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        frame("Hands-free Review", false);
    }

    @Override
    void build() {
        group(null);
        status = link("", null, SettingsActivity.class, SettingsActivity.SETUP);
        // The one switch for all reading aloud. Also a quick settings tile, to reach it from AnkiDroid.
        voice = toggle("Read cards aloud", null, !Inputs.muted(this), new Ticked() {
            @Override
            public void ticked(boolean on) {
                Inputs.setMuted(MainActivity.this, !on);
                refresh();
            }
        });
        group(null);
        controls = link("Controls", null, SettingsActivity.class, SettingsActivity.CONTROLS).badge(R.drawable.ic_controls, R.color.accent, R.color.on_accent);
        buzz = link("Buzz", null, SettingsActivity.class, SettingsActivity.BUZZ).badge(R.drawable.ic_buzz, R.color.accent, R.color.on_accent);
        watch = link("Watch screen", null, SettingsActivity.class, SettingsActivity.WATCH).badge(R.drawable.ic_watch, R.color.accent, R.color.on_accent);
        opening = link("Opening and closing", null, SettingsActivity.class, SettingsActivity.OPENING).badge(R.drawable.ic_open, R.color.accent, R.color.on_accent);
        group(null);
        aloud = link("Reading aloud", null, ReadingActivity.class, ReadingActivity.ALOUD).badge(R.drawable.ic_voice, R.color.third, R.color.on_third);
        car = link("Android Auto", null, SettingsActivity.class, SettingsActivity.CAR).badge(R.drawable.ic_car, R.color.third, R.color.on_third);
        group(null);
        link("How it works", null, SettingsActivity.class, SettingsActivity.HOW).below("The two ways into AnkiDroid, reading aloud, the car")
                .badge(R.drawable.ic_info, R.color.soft, R.color.on_soft);
        link("Setup and help", null, SettingsActivity.class, SettingsActivity.SETUP).below("Checklist, test, messages, reset")
                .badge(R.drawable.ic_setup, R.color.soft, R.color.on_soft);
        link("About and privacy", null, SettingsActivity.class, SettingsActivity.ABOUT).below("Version " + version(this))
                .badge(R.drawable.ic_info, R.color.soft, R.color.on_soft);
    }

    @Override
    void refresh() {
        Setup.Step problem = Setup.problem(this);
        boolean ok = problem == null;
        int ink = ok ? R.color.on_accent : R.color.on_bad;
        status.title.setText(ok ? "Ready" : problem.title);
        status.below(ok ? "Start a review on the phone or watch" : "Tap to fix this");
        status.back.color(getColor(ok ? R.color.accent : R.color.bad));
        status.badge(ok ? R.drawable.ic_ok : R.drawable.ic_problem, ok ? R.color.accent : R.color.bad, ink);
        status.title.setTextColor(getColor(ink));
        status.sub.setTextColor(getColor(ink));

        controls.below("Up: " + action(0) + ", Select: " + action(1) + ", Down: " + action(2));
        buzz.below(buzzes());
        int d = Inputs.display(this);
        watch.below((d & Inputs.DISP_CARDS) != 0 ? "Shows every card" : Inputs.glance(this) ? "Tap it to see the card"
                : (d & Inputs.DISP_HOLD_CARD) != 0 ? "Hold a finger on it to see the card" : "Doesn't show the card");
        opening.below(new String[] {"Opens when a review starts", "Opens with AnkiDroid", "Opens only from the watch", "Opens whenever the review screen shows"}[Inputs.openWhen(this)]);
        aloud.below(reading());
        boolean muted = Inputs.muted(this);
        voice.set(!muted);  // also when the tile changed it
        voice.below(muted ? "Off: nothing is read aloud, and music plays on. Decks ticked for the watch still work."
                : "On for the decks you chose. Also a quick settings tile.");
        car.below(new String[] {"Off", "Shows the card in big text, with labels", "Shows the card as a song title",
                "Shows the card in big text and as a song title", "Shows the card in big text"}[CarDisplay.mode(this)]);
    }

    private String action(int input) {
        String a = Inputs.get(this, input);
        return a.equals(Inputs.NONE) ? "nothing" : a;
    }

    private String buzzes() {
        int v = Inputs.vibes(this);
        String s = ((v & Inputs.VIBE_CLICK) != 0 ? ", presses" : "") + ((v & Inputs.VIBE_HOLD) != 0 ? ", holds" : "")
                + ((v & Inputs.VIBE_TOUCH) != 0 ? ", swipes" : "") + ((v & Inputs.VIBE_FAIL) != 0 ? ", failures" : "");
        if (s.isEmpty()) return "Off";
        return "For " + s.substring(2) + " (" + SettingsActivity.STRENGTHS[Inputs.vibeLevel(this)].toLowerCase(java.util.Locale.ROOT) + ")";
    }

    private String reading() {
        if (Inputs.muted(this) || !Inputs.aloud(this) && !Inputs.pocket(this)) return "Off";
        if (!Pocket.allowed(this)) return "Needs access to your cards";
        Set<String> on = Decks.on(this);
        if (on.isEmpty()) return "No decks chosen yet";
        StringBuilder b = new StringBuilder();
        for (String deck : on) b.append(b.length() == 0 ? "" : ", ").append(DeckTree.shortName(deck));
        return b.toString();
    }

    static String version(android.content.Context c) {
        try {
            return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            return "?";  // can't happen for our own package
        }
    }
}
