package com.reviewremote.helper;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.media.AudioManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.speech.tts.TextToSpeech;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * The helper's only screen: setup checklist, all settings, a test button and a log of recent presses.
 * Built in code (no layout XML), one method per section.
 */
public class MainActivity extends Activity {
    private final Handler main = new Handler(Looper.getMainLooper());
    private LinearLayout root;
    private TextView setupText;
    private Button tapButton;
    private TextView aloudText;
    private Button cardsButton;
    private TextView checkText;
    private TextView decksText;
    private TextView deckNote;
    private TextView audioText;
    private Button startButton;
    private TextToSpeech testVoice;
    private TextView logText;
    private CheckBox glanceBox;
    private final Button[] mapButtons = new Button[Inputs.COUNT];

    private static final String CARRY_ON = "Carry on by ear when the screen turns off";

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        ScrollView scroll = new ScrollView(this);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        root.setPadding(pad, pad, pad, pad);
        scroll.addView(root);
        setContentView(scroll);

        heading("Review Remote helper");
        text("Grade AnkiDroid reviews from your Pebble. The helper presses AnkiDroid's own buttons for "
                + "you, so AnkiDroid needs to be in English.");
        addSetup();
        addReadAloud();
        addWording();
        addAndroidAuto();
        addInputs();
        addBuzz();
        addScrolling();
        addWatchScreen();
        addOpenAndClose();
        addStart();
        addTest();
        addLog();
        addAbout();
    }

    private void addSetup() {
        heading("Setup");
        setupText = text("");
        tapButton = button("Open Accessibility settings", new Runnable() {
            @Override
            public void run() {
                try {
                    startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
                } catch (RuntimeException e) {
                    toast("Open Settings > Accessibility.");
                }
            }
        });
    }

    private void addReadAloud() {
        heading("Read cards aloud");
        text("Reads your cards aloud during a review, with the screen on or off. Turn the screen off "
                + "while the remote is open on the watch, and carry on with the watch buttons. If it stays "
                + "quiet, press any watch button. Unlock the phone to go back to AnkiDroid.");
        check("Read cards aloud while the screen is on", Inputs.aloud(this), new Ticked() {
            @Override
            public void ticked(boolean on) {
                Inputs.setAloud(MainActivity.this, on);
            }
        });
        check(CARRY_ON, Inputs.pocket(this), new Ticked() {
            @Override
            public void ticked(boolean on) {
                Inputs.setPocket(MainActivity.this, on);
            }
        });
        check("Say what each press did, such as \"Good\" or \"Undone\"", Inputs.sayActions(this), new Ticked() {
            @Override
            public void ticked(boolean on) {
                Inputs.setSayActions(MainActivity.this, on);
            }
        });
        aloudText = text("");
        cardsButton = button("Allow access to AnkiDroid's cards", new Runnable() {
            @Override
            public void run() {
                requestPermissions(new String[] {Pocket.PERMISSION}, 1);
            }
        });
        button("Test voice and check setup", new Runnable() {
            @Override
            public void run() {
                checkReadAloud();
            }
        });
        checkText = text("");

        text("Which decks to read aloud. The phone's own voices read the card's text, in your language or in the "
                + "language of the deck's name (such as French or Spanish). Nothing is added to your cards.");
        decksText = text("");
        button("Choose decks", new Runnable() {
            @Override
            public void run() {
                loadDecks();
            }
        });
        deckNote = text("");

        check("Use this app's voice where AnkiDroid has its own", Inputs.ownVoice(this), new Ticked() {
            @Override
            public void ticked(boolean on) {
                Inputs.setOwnVoice(MainActivity.this, on);
                checkAudio();
            }
        });
        audioText = text("");

        text("Quiet moment before the first words, so that a car (Android Auto) or Bluetooth speaker "
                + "doesn't cut them off. It is only used after 30 seconds without speech:");
        radios(new String[] {"None", "Half a second", "1 second", "2 seconds"}, Inputs.lead(this), new Picked() {
            @Override
            public void picked(int index) {
                Inputs.setLead(MainActivity.this, index);
            }
        });
    }

    /** How the text of a card is put in words. */
    private void addWording() {
        final String home = Inputs.home(this);
        text("The language you know, which your decks explain things in. The language a deck teaches comes from "
                + "the deck's name, such as \"Swedish\".");
        button("My language:  " + new Locale(home).getDisplayLanguage(Locale.ENGLISH), new Runnable() {
            @Override
            public void run() {
                pickHome();
            }
        });
        text("When a card lists several meanings and one is in brackets, such as \"(regular), usual\":");
        radios(new String[] {"Stress the one in brackets", "Read them all the same", "Leave out the one in brackets"},
                Inputs.brackets(this), new Picked() {
            @Override
            public void picked(int index) {
                Scripts.brackets(MainActivity.this, index);
            }
        });
        text("A meaning in bold or underlined among others that aren't is always stressed.");
        if (home.equals("en")) check("Say \"" + Wording.DISSIMILAR + "\" for empty brackets () on vocabulary cards. For other words, "
                + "add () to My shorthand", Inputs.emptyBrackets(this), new Ticked() {
            @Override
            public void ticked(boolean on) {
                Scripts.emptyBrackets(MainActivity.this, on);
            }
        });
        check("Spanish with Spain's accent (off: Latin America's)", Inputs.spain(this), new Ticked() {
            @Override
            public void ticked(boolean on) {
                Inputs.setSpain(MainActivity.this, on);
            }
        });
        text("Notes in brackets, such as (noun) or (no D), are read after the question. If your cards "
                + "have signs or short forms of your own, say here what they mean.");
        button("My shorthand", new Runnable() {
            @Override
            public void run() {
                editShorthand(Inputs.shorthand(MainActivity.this));
            }
        });
    }

    private void addAndroidAuto() {
        heading("Android Auto (test)");
        text("Shows the card you're on beside the map, the way a music app shows its song. You still "
                + "grade with the watch. Pause stops the reading, and play carries on.");
        radios(new String[] {"Off", "Text as big as fits (drawn as the cover picture)", "Text as the song title"},
                CarDisplay.mode(this), new Picked() {
            @Override
            public void picked(int index) {
                CarDisplay.setMode(MainActivity.this, index);
            }
        });
        text("Once, on the phone: open Android Auto's settings, tap Version, then tap \"Version and permission "
                + "info\" ten times and choose OK. In the menu at the top, open Developer settings and tick "
                + "Unknown sources. Connect the car again and open Review Remote on its screen. If it isn't "
                + "there, look under Customize launcher in Android Auto's settings.");
    }

    private void addInputs() {
        heading("What each watch input does");
        text("Tap a row to change it. A grade pressed while the question shows first shows the "
                + "answer; the next press grades the card.");
        for (int i = 0; i < Inputs.COUNT; i++) {
            final int input = i;
            mapButtons[i] = button("", new Runnable() {
                @Override
                public void run() {
                    pickAction(input);
                }
            });
            mapButtons[i].setAllCaps(false);
            mapButtons[i].setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        }
        // Another name for the single tap's row above, so each follows the other.
        glanceBox = check("Glance at the card on the watch with a single tap", Inputs.glance(this), new Ticked() {
            @Override
            public void ticked(boolean on) {
                if (on == Inputs.glance(MainActivity.this)) return;
                Inputs.setGlance(MainActivity.this, on);
                refresh();
                pushToWatch();
            }
        });
        button("Reset all to defaults", new Runnable() {
            @Override
            public void run() {
                confirmReset();
            }
        });
    }

    private void addBuzz() {
        heading("Watch buzz");
        text("A short buzz confirms that AnkiDroid got the press, handy when you can't see the "
                + "phone. Changes reach the watch straight away if the remote is open.");
        vibe("Buzz when a button press works", Inputs.VIBE_CLICK);
        vibe("Buzz when a hold works", Inputs.VIBE_HOLD);
        vibe("Buzz when a tap or swipe works", Inputs.VIBE_TOUCH);
        vibe("Double buzz when a press fails", Inputs.VIBE_FAIL);
        text("Buzz strength:");
        radios(new String[] {"Light", "Medium", "Strong"}, Inputs.vibeLevel(this), new Picked() {
            @Override
            public void picked(int i) {
                Inputs.setVibeLevel(MainActivity.this, i);
                pushToWatch();
            }
        });
    }

    private void vibe(String name, final int bit) {
        check(name, (Inputs.vibes(this) & bit) != 0, new Ticked() {
            @Override
            public void ticked(boolean on) {
                Inputs.setVibe(MainActivity.this, bit, on);
                pushToWatch();
            }
        });
    }

    private void addScrolling() {
        heading("Scroll long cards");
        final int[] modes = {1, 2, 0};  // the order here, in Inputs.scrollMode's numbers
        int now = Inputs.scrollMode(this);
        radios(new String[] {
                "Hold a finger on the watch until it buzzes, then slide up or down",
                "Swipe up or down (replaces the up and down swipe actions)",
                "Off: use buttons (set any input above to Scroll up or Scroll down)"},
                now == modes[0] ? 0 : now == modes[1] ? 1 : 2,
                new Picked() {
                    @Override
                    public void picked(int index) {
                        Inputs.setScrollMode(MainActivity.this, modes[index]);
                        pushToWatch();
                    }
                });
    }

    private void addWatchScreen() {
        heading("Watch screen and battery");
        text("Leaving the first two off saves battery. The watch lights up with every button press by "
                + "itself; the remote switches that off again straight away, unless a card is showing or the "
                + "first setting is on.");
        display("Backlight on with each press, tap and swipe, and when a card arrives", Inputs.DISP_LIGHT);
        display("Show seconds in the session time", Inputs.DISP_LIVE);
        display("Review on the watch: always show each card on the watch screen", Inputs.DISP_CARDS);
        display("Hold a finger on the watch (without sliding) to keep the card showing, or to stop", Inputs.DISP_HOLD_CARD);
        display("Keep the card showing when the review was started from the watch", Inputs.DISP_START_CARD);
    }

    private void display(String name, final int bit) {
        check(name, (Inputs.display(this) & bit) != 0, new Ticked() {
            @Override
            public void ticked(boolean on) {
                Inputs.setDisplay(MainActivity.this, bit, on);
                pushToWatch();
            }
        });
    }

    private void addOpenAndClose() {
        heading("Open and close the remote by itself");
        text("Open it on the watch, with a buzz:");
        radios(new String[] {"When a review starts", "When AnkiDroid opens", "Never"},
                Inputs.openWhen(this), new Picked() {
            @Override
            public void picked(int i) {
                Inputs.setOpenWhen(MainActivity.this, i);
            }
        });
        text("Go back to the watchface:");
        radios(new String[] {"As soon as AnkiDroid is closed or off the screen (about 2 seconds)",
                "After a minute away from AnkiDroid", "Never (press Back on the watch)"},
                Inputs.closeWhen(this), new Picked() {
            @Override
            public void picked(int i) {
                Inputs.setCloseWhen(MainActivity.this, i);
            }
        });
        text("Turning the screen off during a review keeps the remote open.");
    }

    private void addStart() {
        heading("Start a review from the watch");
        text("Open the remote on the watch while no review is open, and it lists the decks that have "
                + "cards to do, with this one selected. With the phone locked, only decks that are read aloud can "
                + "start, as nothing can unlock the phone for you.");
        startButton = button("Select first", new Runnable() {
            @Override
            public void run() {
                pickStart();
            }
        });
        startButton.setAllCaps(false);
    }

    private void addTest() {
        heading("Test");
        text("Press the button, then switch to AnkiDroid's review screen within 5 seconds. The "
                + "watch's Up button action is done once.");
        button("Do the Up action in 5 seconds", new Runnable() {
            @Override
            public void run() {
                testAction();
            }
        });
    }

    private void addLog() {
        heading("Recent messages from the watch");
        text("Shows whether the watch's presses arrive here and what happened to them (newest first).");
        button("Copy messages", new Runnable() {
            @Override
            public void run() {
                copyLog();
            }
        });
        logText = text("");
        logText.setTextIsSelectable(true);
        logText.setTypeface(Typeface.MONOSPACE);
        logText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        button("Refresh", new Runnable() {
            @Override
            public void run() {
                refresh();
            }
        });
    }

    private void addAbout() {
        heading("How it works");
        text("A Pebble can't act as a Bluetooth keyboard or game controller, so it needs this helper on the "
                + "phone. The watch sends each press through the Pebble app. The helper looks up what it means "
                + "(Up = Good), presses that button in AnkiDroid as your finger would, and tells the watch "
                + "whether it worked.");

        heading("Privacy and security");
        text("Android warns that accessibility apps get \"full control\", because in general they can "
                + "read and press anything on screen. This helper is limited:\n"
                + "- Android only shows it AnkiDroid's screen. It looks there for buttons, when the watch sends "
                + "a press and when the screen changes, to see whether a review is open and which side shows. Of "
                + "other apps it only sees the name, to notice that AnkiDroid is closed.\n"
                + "- If you allow it, it gets your cards from AnkiDroid itself, to read them aloud or show them "
                + "on the watch or in the car. With the screen off it also sends back your grades, only for the "
                + "decks you switched on.\n"
                + "- It has no internet permission. Card text only goes to your watch, through the Pebble app, "
                + "to the phone's own voice, and to Android Auto if you switch that on.\n"
                + "- Only the Pebble app can send it messages.\n"
                + "- It stores your settings, a short log of recent presses (above), and which language each "
                + "kind of card is usually in. No cards.\n"
                + "- The code is open source on GitHub (anki-pebble-remote).");

        heading("Tips");
        text("- Turn on AnkiDroid > Settings > Reviewing > Keep screen on.\n"
                + "- Undo is quickest when AnkiDroid shows it on its top bar. Otherwise the helper looks in the "
                + "⋮ menu.");
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
        checkAudio();
        showStart();
    }

    private void refresh() {
        boolean tap = TapService.isOn();
        setupText.setText(setupChecklist(tap));
        tapButton.setVisibility(tap ? View.GONE : View.VISIBLE);
        boolean cards = Pocket.allowed(this);
        aloudText.setText((cards ? "✓ Can use AnkiDroid's cards." : "✗ Needs your permission to use AnkiDroid's cards.")
                + "\nLast time: " + Pocket.lastStart + "\n" + Pocket.lastPress);
        cardsButton.setVisibility(cards ? View.GONE : View.VISIBLE);
        StringBuilder names = new StringBuilder();
        for (String d : Decks.on(this)) names.append(names.length() == 0 ? "On: " : "\n").append(arrows(d));
        for (String d : Decks.off(this)) names.append("\nExcept: ").append(arrows(d));
        decksText.setText(names.length() == 0 ? "No decks are on." : names);
        for (int i = 0; i < Inputs.COUNT; i++) {
            String action = Inputs.get(this, i);
            mapButtons[i].setText(Inputs.NAMES[i] + ":  " + (action.equals(Inputs.NONE) ? "nothing" : action));
        }
        glanceBox.setChecked(Inputs.glance(this));
        logText.setText(Remote.readLog(this));
    }

    /** A deck's full name the way it's shown here: "Languages > French". */
    private static String arrows(String deck) {
        return deck.replace("::", " > ");
    }

    /** The setup checklist at the top: each line says what's fine or what to do next. */
    private String setupChecklist(boolean tap) {
        StringBuilder b = new StringBuilder();
        boolean anki;
        try {
            getPackageManager().getPackageInfo("com.ichi2.anki", 0);
            anki = true;
        } catch (PackageManager.NameNotFoundException e) {
            anki = false;
        }
        b.append(anki ? "✓ AnkiDroid is installed.\n" : "✗ AnkiDroid isn't installed. Install it from the Play Store or F-Droid.\n");
        b.append(WatchLink.pebbleApps(this).isEmpty()
                ? "✗ Pebble app not found. Install the Pebble app and pair your watch first.\n"
                : "✓ Pebble app found.\n");
        b.append(tap ? "✓ Tap mode is on.\n" : "✗ Tap mode is off. Tap the button below, choose Review "
                + "Remote taps (sometimes under Installed apps or Downloaded apps) and turn it on. If "
                + "Android says it's restricted: Settings > Apps > Review Remote > ⋮ > Allow restricted settings.\n");
        long heard = Remote.lastHeard(this);
        if (heard == 0) {
            b.append("✗ No word from the watch yet. Install Review Remote on the watch and open it once.\n");
        } else {
            long min = (System.currentTimeMillis() - heard) / 60000;
            b.append("✓ The watch last talked to this helper ")
             .append(min < 1 ? "just now" : min < 120 ? min + " min ago" : (min / 60) + " hours ago").append(".\n");
        }
        if (!Locale.getDefault().getLanguage().equals("en")) {
            b.append("! Your phone isn't in English. Tap mode looks for English button names, so set "
                    + "AnkiDroid > Settings > General > Language to English.\n");
        }
        boolean ready = anki && tap && !WatchLink.pebbleApps(this).isEmpty() && heard != 0;
        b.append(ready ? "Ready: start a review in AnkiDroid." : "Fix the ✗ lines above, then come back here.");
        return b.toString();
    }

    /** Gets the deck names (off the main thread, as AnkiDroid may be asleep), then asks. */
    private void loadDecks() {
        if (!Pocket.allowed(this)) {
            deckNote.setText("✗ First tap \"Allow access to AnkiDroid's cards\" above.");
            return;
        }
        deckNote.setText("Getting your decks…");
        new Thread(new Runnable() {
            @Override
            public void run() {
                List<String> found = null;
                try {
                    found = Decks.all(MainActivity.this);
                } catch (RuntimeException e) {
                    Remote.log(MainActivity.this, "Couldn't get the deck names: " + e);
                }
                final List<String> decks = found;
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing()) return;
                        deckNote.setText(decks == null || decks.isEmpty()
                                ? "✗ AnkiDroid didn't give its decks. Open AnkiDroid once, then try again." : "");
                        if (decks != null && !decks.isEmpty()) pickDecks(decks);
                    }
                });
            }
        }).start();
    }

    /** Chooses the deck that is selected first in the watch's deck list. */
    private void pickStart() {
        startButton.setText("Getting your decks\u2026");
        new Thread(new Runnable() {
            @Override
            public void run() {
                final List<Start.Deck> decks = Start.all(MainActivity.this);
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing()) return;
                        showStart();
                        if (decks.isEmpty()) {
                            Toast.makeText(MainActivity.this, Pocket.allowed(MainActivity.this)
                                    ? "AnkiDroid didn't give its decks. Open AnkiDroid once, then try again."
                                    : "First tap \"Allow access to AnkiDroid's cards\" above.", Toast.LENGTH_LONG).show();
                            return;
                        }
                        String[] items = new String[decks.size() + 1];
                        items[0] = "The deck last opened in AnkiDroid";
                        for (int i = 1; i < items.length; i++) items[i] = arrows(decks.get(i - 1).name);
                        new AlertDialog.Builder(MainActivity.this).setTitle("Select first")
                                .setItems(items, new DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(DialogInterface d, int which) {
                                        Start.choose(MainActivity.this, which == 0 ? 0 : decks.get(which - 1).id);
                                        showStart();
                                    }
                                }).show();
                    }
                });
            }
        }).start();
    }

    /** Shows on the button which deck is selected first. */
    private void showStart() {
        new Thread(new Runnable() {
            @Override
            public void run() {
                final String name = Start.firstName(MainActivity.this);
                final boolean last = Start.chosen(MainActivity.this) == 0;
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        startButton.setText("Select first:  " + (last ? "the deck last opened"
                                + (name.isEmpty() ? "" : " (now " + name + ")") : name));
                    }
                });
            }
        }).start();
    }

    /** The deck tree: ticking a deck ticks everything below it. Arrows open and close a deck. */
    private void pickDecks(final List<String> decks) {
        final Set<String> onBefore = Decks.on(this), offBefore = Decks.off(this);
        final DeckTree tree = new DeckTree(decks, onBefore, offBefore);
        final Set<String> open = new HashSet<>();
        for (String d : decks) {
            int some = tree.count(d, true);
            if (some > 0 && some < tree.count(d, false)) open.add(d);
        }
        LinearLayout rows = new LinearLayout(this);
        rows.setOrientation(LinearLayout.VERTICAL);
        rows.setPadding(dp(12), dp(8), dp(12), dp(8));
        showDecks(rows, tree, open);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(rows);
        new AlertDialog.Builder(this)
                .setTitle("Read aloud")
                .setView(scroll)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        List<String> added = new ArrayList<>();
                        for (String deck : decks) {
                            if (tree.isOn(deck) && !DeckTree.isOn(deck, onBefore, offBefore)
                                    && tree.count(deck, false) == 0) added.add(deck);
                        }
                        Decks.save(MainActivity.this, tree);
                        refresh();
                        checkDecks(added);
                        checkAudio();
                    }
                })
                .show();
    }

    private void showDecks(LinearLayout rows, DeckTree tree, Set<String> open) {
        rows.removeAllViews();
        showDecks(rows, tree, open, null, 0);
    }

    private void showDecks(final LinearLayout rows, final DeckTree tree, final Set<String> open, String above, int depth) {
        for (final String deck : tree.below(above)) {
            int all = tree.count(deck, false), some = tree.count(deck, true);
            final boolean isOpen = open.contains(deck);
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(20) * depth, 0, 0, 0);
            TextView arrow = new TextView(this);
            arrow.setText(all == 0 ? "" : isOpen ? "\u25be" : "\u25b8");
            arrow.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
            arrow.setGravity(Gravity.CENTER);
            if (all > 0) {
                arrow.setContentDescription((isOpen ? "Close " : "Open ") + DeckTree.shortName(deck));
                arrow.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (isOpen) open.remove(deck);
                        else open.add(deck);
                        showDecks(rows, tree, open);
                    }
                });
            }
            row.addView(arrow, new LinearLayout.LayoutParams(dp(44), dp(48)));
            CheckBox box = new CheckBox(this);
            String note = all == 0 ? "" : some == all && tree.isOn(deck) ? "  (all " + all + ")"
                    : some > 0 ? "  (" + some + " of " + all + ")" : "  (" + all + ")";
            box.setText(DeckTree.shortName(deck) + note);
            box.setChecked(tree.isOn(deck));
            box.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    tree.set(deck, !tree.isOn(deck));
                    showDecks(rows, tree, open);
                }
            });
            row.addView(box, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
            rows.addView(row);
            if (isOpen) showDecks(rows, tree, open, deck, depth + 1);
        }
    }

    /** Says for which decks AnkiDroid still plays recordings by itself, which only AnkiDroid can stop. */
    private void checkAudio() {
        if (!Inputs.ownVoice(this)) {
            audioText.setText("AnkiDroid plays its own audio first, and this app reads the rest.");
            return;
        }
        final String about = "This stops AnkiDroid's text-to-speech. Audio files on cards can only be stopped in "
                + "AnkiDroid: open the deck's options (long-press the deck) and turn on \"Don't play audio automatically\".";
        audioText.setText(about);
        if (!Pocket.allowed(this)) return;
        new Thread(new Runnable() {
            @Override
            public void run() {
                final StringBuilder b = new StringBuilder(about);
                try {
                    List<String> playing = Decks.playing(MainActivity.this);
                    if (playing.isEmpty()) b.append("\n\u2713 That is done for all the decks read aloud.");
                    else b.append("\nNot turned on yet for:");
                    for (int i = 0; i < playing.size() && i < 8; i++) b.append("\n").append(arrows(playing.get(i)));
                    if (playing.size() > 8) b.append("\nand ").append(playing.size() - 8).append(" more");
                } catch (RuntimeException e) {
                    Remote.log(MainActivity.this, "Couldn't get the deck options: " + e);
                }
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        if (!isFinishing() && Inputs.ownVoice(MainActivity.this)) audioText.setText(b);
                    }
                });
            }
        }).start();
    }

    /** Looks through some cards of each newly chosen deck and says whether it can be read aloud. */
    private void checkDecks(final List<String> added) {
        if (added.isEmpty()) return;
        deckNote.setText("Checking " + (added.size() == 1 ? "the deck" : added.size() + " decks") + "…");
        new Thread(new Runnable() {
            @Override
            public void run() {
                final StringBuilder b = new StringBuilder();
                int done = 0, ready = 0;
                for (String deck : added) {
                    String line;
                    try {
                        line = Decks.check(MainActivity.this, deck);
                    } catch (RuntimeException e) {
                        line = "✗ " + deck + ": couldn't be checked (" + e + ").";
                    }
                    if (line == null) ready++;
                    else b.append(arrows(line)).append("\n");
                    final String soFar = b + (++done < added.size() ? "Checked " + done + " of " + added.size() + "\u2026"
                            : ready == 0 ? "" : "\u2713 " + ready + (ready == 1 ? " deck is" : " decks are") + " ready.");
                    main.post(new Runnable() {
                        @Override
                        public void run() {
                            deckNote.setText(soFar);
                        }
                    });
                }
            }
        }).start();
    }

    /** Lists what reading aloud needs, and says a line in English and Spanish. */
    private void checkReadAloud() {
        StringBuilder b = new StringBuilder();
        b.append(TapService.isOn() ? "✓ Tap mode is on.\n" : "✗ Tap mode is off (see Setup above).\n");
        b.append(Inputs.pocket(this) ? "" : "✗ \"" + CARRY_ON + "\" isn't ticked.\n");
        b.append(ListenerService.remoteOpen ? "✓ The remote is open on the watch.\n"
                : "✗ The remote isn't open on the watch. Open it before you turn the screen off.\n");
        String deck = Pocket.allowed(this) ? Pocket.deckProblem(this)
                : "this app isn't allowed to use AnkiDroid's cards yet";
        b.append(deck == null ? "✓ The deck open in AnkiDroid can be read aloud.\n" : "✗ Problem: " + deck + ".\n");
        AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
        b.append(am.getStreamVolume(AudioManager.STREAM_MUSIC) > 0 ? "✓ Media volume is up.\n"
                : "✗ Media volume is at zero. Turn it up.\n");
        final String checks = b.toString();
        checkText.setText(checks + "Starting the voice…");
        if (testVoice != null) testVoice.shutdown();
        testVoice = new TextToSpeech(this, new TextToSpeech.OnInitListener() {
            @Override
            public void onInit(final int status) {
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        checkText.setText(checks + sayTest(status));
                    }
                });
            }
        });
    }

    private String sayTest(int status) {
        if (testVoice == null) return "";
        if (status != TextToSpeech.SUCCESS) {
            return "✗ This phone's text-to-speech didn't start. Look for Text-to-speech in the phone's settings.";
        }
        StringBuilder out = new StringBuilder();
        for (String code : deckLanguages()) {
            Locale l = new Locale(code);
            String name = l.getDisplayLanguage(Locale.ENGLISH);
            if (!Pocket.language(testVoice, code)) {
                out.append("✗ No ").append(name).append(" voice. Install one in the phone's Text-to-speech settings.\n");
                continue;
            }
            // Each voice says the name of its own language.
            testVoice.speak(l.getDisplayLanguage(l), TextToSpeech.QUEUE_ADD, null, code);
            String from = code.equals("es") ? Pocket.accent(testVoice) : "";
            if (from.isEmpty() || from.equals("ES") == Inputs.spain(this)) {
                out.append("✓ ").append(name).append(" voice found.\n");
            } else {
                out.append("✗ The Spanish voice on this phone has the other accent (").append(from).append("). Install Spanish (")
                        .append(Inputs.spain(this) ? "Spain" : "United States").append(") in the phone's Text-to-speech settings.\n");
            }
        }
        return out.append("Other languages are tested once a deck named after them is on.").toString();
    }

    /** The user's own language, and those of the decks that are read aloud, going by their names. */
    private Set<String> deckLanguages() {
        List<String> decks = new ArrayList<>(Decks.on(this));
        try {
            if (Pocket.allowed(this)) for (String d : Decks.all(this)) if (Decks.isOn(this, d)) decks.add(d);
        } catch (RuntimeException e) {
            Remote.log(this, "Couldn't get the deck names: " + e);
        }
        Set<String> out = new LinkedHashSet<>();
        out.add(Inputs.home(this));
        for (String d : decks) {
            String code = Scripts.language(this, d);
            if (code != null) out.add(code);
        }
        return out;
    }

    private void pickHome() {
        final List<String> codes = new ArrayList<>(Wording.HOMES);
        Collections.sort(codes, new Comparator<String>() {
            @Override
            public int compare(String a, String b) {
                return new Locale(a).getDisplayLanguage(Locale.ENGLISH).compareTo(new Locale(b).getDisplayLanguage(Locale.ENGLISH));
            }
        });
        String[] items = new String[codes.size()];
        for (int i = 0; i < items.length; i++) {
            Locale l = new Locale(codes.get(i));
            items[i] = l.getDisplayLanguage(Locale.ENGLISH) + (codes.get(i).equals("en") ? "" : " (" + l.getDisplayLanguage(l) + ")");
        }
        new AlertDialog.Builder(this).setTitle("My language").setItems(items, new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface d, int which) {
                Scripts.home(MainActivity.this, codes.get(which));
                recreate();
            }
        }).show();
    }

    /** The list of the user's own signs and what to say for them. */
    private void editShorthand(String now) {
        final EditText rules = new EditText(this);
        rules.setText(now);
        rules.setMinLines(5);
        rules.setHint("() = nothing similar\n)*( = *, not quite similar\nWOTD = word of the day");
        rules.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        new AlertDialog.Builder(this)
                .setTitle("My shorthand")
                .setMessage("One per line: what is on the card = what to say. A * stands for any text. "
                        + "It is said with the question and left out of the answer.")
                .setView(rules)
                .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        String wrong = Scripts.shorthand(MainActivity.this, rules.getText().toString());
                        if (wrong == null) {
                            toast("Saved.");
                        } else {
                            toast("This line needs \" = \" and something to look for: " + wrong);
                            editShorthand(rules.getText().toString());
                        }
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    /** Copies the log, with the version and setup that make sense of it. */
    private void copyLog() {
        String version = "?";
        try {
            version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException ignored) {
            // can't happen for our own package
        }
        String all = "Review Remote helper " + version + ", Android " + Build.VERSION.RELEASE + "\n"
                + "Tap mode " + (TapService.isOn() ? "on" : "off")
                + ", card access " + (Pocket.allowed(this) ? "allowed" : "not allowed")
                + ", read aloud: screen on " + (Inputs.aloud(this) ? "yes" : "no")
                + ", screen off " + (Inputs.pocket(this) ? "yes" : "no") + "\n"
                + "Last screen off: " + Pocket.lastStart + "\n" + Pocket.lastPress + "\n\n" + Remote.readLog(this);
        ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE))
                .setPrimaryClip(ClipData.newPlainText("Review Remote messages", all));
        toast("Copied.");
    }

    @Override
    protected void onDestroy() {
        if (testVoice != null) testVoice.shutdown();
        testVoice = null;
        super.onDestroy();
    }

    private void confirmReset() {
        new AlertDialog.Builder(this)
                .setTitle("Reset all to defaults?")
                .setMessage("Every setting on this page goes back to how it started. "
                        + "Your chosen decks and \"My shorthand\" are kept.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Reset", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        Scripts.reset(MainActivity.this);
                        CarDisplay.apply(MainActivity.this);
                        pushToWatch();
                        recreate();  // builds the page again, so that every box and choice shows its default
                    }
                })
                .show();
    }

    private void pickAction(final int input) {
        final int n = Inputs.ACTIONS.size();
        String[] items = Inputs.ACTIONS.toArray(new String[n + 1]);
        items[n] = "Nothing";
        new AlertDialog.Builder(this)
                .setTitle(Inputs.NAMES[input])
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        Inputs.set(MainActivity.this, input, which < n ? Inputs.ACTIONS.get(which) : Inputs.NONE);
                        refresh();
                        pushToWatch();
                    }
                })
                .show();
    }

    /** Sends the new labels to the watch, in case the remote is open on it right now. */
    private void pushToWatch() {
        new Thread(new Runnable() {
            @Override
            public void run() {
                for (String p : WatchLink.pebbleApps(MainActivity.this)) {
                    WatchLink.send(MainActivity.this, p, null, WatchLink.statusAndLabels(MainActivity.this));
                }
            }
        }).start();
    }

    private void testAction() {
        toast("Switch to AnkiDroid now…");
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    Thread.sleep(5000);
                } catch (InterruptedException e) {
                    return;
                }
                final boolean ok = Remote.deliver(MainActivity.this, Inputs.get(MainActivity.this, 0));
                final String why = Remote.describe(Remote.status(MainActivity.this));
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        toast(ok ? "Done." : "Didn't work: " + why + ".");
                    }
                });
            }
        }).start();
    }

    private interface Ticked {
        void ticked(boolean on);
    }

    private CheckBox check(String name, boolean on, final Ticked ticked) {
        CheckBox box = new CheckBox(this);
        box.setText(name);
        box.setChecked(on);
        box.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton b, boolean now) {
                ticked.ticked(now);
            }
        });
        root.addView(box);
        return box;
    }

    private Button button(String name, final Runnable pressed) {
        Button b = new Button(this);
        b.setText(name);
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pressed.run();
            }
        });
        root.addView(b);
        return b;
    }

    private interface Picked {
        void picked(int index);
    }

    private void radios(String[] names, int selected, final Picked picked) {
        RadioGroup g = new RadioGroup(this);
        for (int i = 0; i < names.length; i++) {
            final int index = i;
            RadioButton r = new RadioButton(this);
            r.setId(View.generateViewId());
            r.setText(names[i]);
            g.addView(r);
            if (i == selected) r.setChecked(true);
            r.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton b, boolean on) {
                    if (on) picked.picked(index);
                }
            });
        }
        root.addView(g);
    }

    private void heading(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(0, dp(16), 0, dp(6));
        root.addView(t);
    }

    private TextView text(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        t.setLineSpacing(0, 1.15f);
        root.addView(t);
        return t;
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }
}
