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
        voice = toggle("Read cards aloud", null, !Settings.isMuted(this), new Ticked() {
            @Override
            public void ticked(boolean on) {
                VoiceSwitch.setMuted(MainActivity.this, !on);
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

        controls.below("Up: " + action(WatchInputs.UP) + ", Select: " + action(WatchInputs.SELECT) + ", Down: " + action(WatchInputs.DOWN));
        buzz.below(buzzes());
        watch.below(Settings.displays(this, Settings.DISPLAY_CARDS) ? "Shows every card" : WatchInputs.tapShowsCard(this) ? "Tap it to see the card"
                : Settings.displays(this, Settings.DISPLAY_HOLD_FOR_CARD) ? "Hold a finger on it to see the card" : "Doesn't show the card");
        opening.below(new String[] {"Opens when a review starts", "Opens with AnkiDroid", "Opens only from the watch", "Opens whenever the review screen shows"}[Settings.openWhen(this)]);
        aloud.below(reading());
        boolean muted = Settings.isMuted(this);
        voice.set(!muted);  // also when the tile changed it
        voice.below(muted ? "Off: nothing is read aloud, and music plays on. Decks ticked for the watch still work."
                : "On for the decks you chose. Also a quick settings tile.");
        car.below(new String[] {"Off", "Shows the card in big text, with labels", "Shows the card as a song title",
                "Shows the card in big text and as a song title", "Shows the card in big text"}[Settings.carMode(this)]);
    }

    private String action(int input) {
        String a = WatchInputs.action(this, input);
        return a.equals(Actions.NONE) ? "nothing" : a;
    }

    private String buzzes() {
        String s = (Settings.buzzesFor(this, Settings.BUZZ_PRESS) ? ", presses" : "") + (Settings.buzzesFor(this, Settings.BUZZ_HOLD) ? ", holds" : "")
                + (Settings.buzzesFor(this, Settings.BUZZ_TOUCH) ? ", swipes" : "") + (Settings.buzzesFor(this, Settings.BUZZ_FAIL) ? ", failures" : "");
        if (s.isEmpty()) return "Off";
        return "For " + s.substring(2) + " (" + SettingsActivity.STRENGTHS[Settings.buzzStrength(this)].toLowerCase(java.util.Locale.ROOT) + ")";
    }

    private String reading() {
        if (Settings.isMuted(this) || !Settings.readsOnScreen(this) && !Settings.carriesOnLocked(this)) return "Off";
        if (!AnkiApi.isAllowed(this)) return "Needs access to your cards";
        Set<String> on = DeckChoices.ticked(this, DeckChoices.Use.ALOUD);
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
