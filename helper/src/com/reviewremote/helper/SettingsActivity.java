package com.reviewremote.helper;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;
import android.widget.TextView;

import java.util.List;

/** The settings screens, except those about reading aloud. Which one it is comes with the intent. */
public class SettingsActivity extends Page {
    static final String CONTROLS = "controls", BUZZ = "buzz", WATCH = "watch", OPENING = "opening", CAR = "car",
            SETUP = "setup", MESSAGES = "messages", ABOUT = "about", HOW = "how";
    static final String[] STRENGTHS = {"Light", "Medium", "Strong"};

    private String page;
    private final Row[] inputs = new Row[WatchInputs.COUNT];
    private Row first;
    private Row[] steps;
    private TextView log;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        page = String.valueOf(getIntent().getStringExtra(PAGE));
        frame(title(), true);
    }

    private String title() {
        switch (page) {
            case CONTROLS: return "Controls";
            case BUZZ: return "Buzz";
            case WATCH: return "Watch screen";
            case OPENING: return "Opening and closing";
            case CAR: return "Android Auto";
            case MESSAGES: return "Messages";
            case ABOUT: return "About and privacy";
            case HOW: return "How it works";
            default: return "Setup and help";
        }
    }

    @Override
    void build() {
        switch (page) {
            case CONTROLS: controls(); break;
            case BUZZ: buzz(); break;
            case WATCH: watch(); break;
            case OPENING: opening(); break;
            case CAR: car(); break;
            case MESSAGES: messages(); break;
            case ABOUT: about(); break;
            case HOW: how(); break;
            default: setup();
        }
    }

    @Override
    void refresh() {
        switch (page) {
            case CONTROLS: showInputs(); break;
            case OPENING: showFirst(); break;
            case MESSAGES: log.setText(EventLog.read(this).trim()); break;
            case SETUP: showSteps(); break;
            default:
        }
    }

    // ------------------------------------------------------------------ controls

    private void controls() {
        group("Buttons");
        for (int i = 0; i < 6; i++) input(i);
        note("While the question shows, a grade first shows the answer. The next press grades the card.");
        group("Touch and wrist");
        for (int i : new int[] {9, 10, 7, 8, 6, 12, 11}) input(i);
        final int[] modes = {1, 2, 0};  // the order here, in Settings.scrollMode's numbers
        int now = Settings.scrollMode(this);
        choices("Scroll long cards", new String[] {
                "Hold, then slide\nHold a finger on the watch until it buzzes, then slide up or down.",
                "Swipe up or down\nTakes the place of what those swipes do above.",
                "Off\nOr set any input above to Scroll up or Scroll down."},
                now == modes[0] ? 0 : now == modes[1] ? 1 : 2, new Picked() {
                    @Override
                    public void picked(int index) {
                        Settings.setScrollMode(SettingsActivity.this, modes[index]);
                        showInputs();
                        pushToWatch();
                    }
                });
        group("Reviewing by ear");
        toggle("Undo reads the card again first", "A second Undo within 10 seconds goes back a card, and says \"Back one "
                + "card\". Off: every Undo goes back.", Settings.undoRereads(this), new Ticked() {
            @Override
            public void ticked(boolean on) {
                Settings.setUndoRereads(SettingsActivity.this, on);
            }
        });
        note("Any input can also be set to Voice on/off, to turn reading aloud off or on from the watch.");
    }

    private void input(final int i) {
        inputs[i] = row(WatchInputs.NAMES[i], null).tap(new Runnable() {
            @Override
            public void run() {
                pickAction(i);
            }
        });
    }

    private void showInputs() {
        for (int i = 0; i < WatchInputs.COUNT; i++) {
            String a = WatchInputs.action(this, i);
            boolean scrolls = Settings.scrollMode(this) == 2 && (i == 9 || i == 10);
            inputs[i].below(scrolls ? "Scrolls the card (see below)" : a.equals(Actions.NONE) ? "Nothing" : a);
        }
    }

    private void pickAction(final int input) {
        final int n = Actions.ALL.size();
        String[] items = new String[n + 1];
        items[0] = "Nothing";
        for (int i = 0; i < n; i++) items[i + 1] = Actions.ALL.get(i);
        String now = WatchInputs.action(this, input);
        pick(WatchInputs.NAMES[input], items, Actions.ALL.indexOf(now) + 1, new Picked() {
            @Override
            public void picked(int which) {
                WatchInputs.setAction(SettingsActivity.this, input, which == 0 ? Actions.NONE : Actions.ALL.get(which - 1));
                showInputs();
                pushToWatch();
            }
        });
    }

    // ------------------------------------------------------------------ buzz

    private void buzz() {
        group("Buzz when");
        vibe("A button press works", null, Settings.BUZZ_PRESS);
        vibe("A hold works", null, Settings.BUZZ_HOLD);
        vibe("A tap or swipe works", null, Settings.BUZZ_TOUCH);
        vibe("A press fails", "Two buzzes", Settings.BUZZ_FAIL);
        note("A buzz says that AnkiDroid got the press, for when you can't see the phone.");
        buttons("Strength", STRENGTHS, Settings.buzzStrength(this), new Picked() {
            @Override
            public void picked(int i) {
                Settings.setBuzzStrength(SettingsActivity.this, i);
                pushToWatch();
            }
        });
    }

    private void vibe(String name, String below, final int bit) {
        toggle(name, below, Settings.buzzesFor(this, bit), new Ticked() {
            @Override
            public void ticked(boolean on) {
                Settings.setBuzzesFor(SettingsActivity.this, bit, on);
                pushToWatch();
            }
        });
    }

    // ------------------------------------------------------------------ watch screen

    private void watch() {
        group("The card on the watch");
        display("Always show the card", "To review on the watch itself", Settings.DISPLAY_CARDS);
        toggle("Tap to glance at the card", "Sets \"Tap screen\" under Controls to Show card", WatchInputs.tapShowsCard(this), new Ticked() {
            @Override
            public void ticked(boolean on) {
                WatchInputs.setTapShowsCard(SettingsActivity.this, on);
                pushToWatch();
            }
        });
        display("Hold to keep the card showing", "Hold a finger on the watch without sliding. Hold again to stop.", Settings.DISPLAY_HOLD_FOR_CARD);
        display("Show the card after starting on the watch", "When you pick the deck on the watch, not on the phone", Settings.DISPLAY_CARD_AFTER_START);
        link("Decks for the watch", "Reviewed on the watch with the phone locked or in use, silently unless also read aloud",
                ReadingActivity.class, ReadingActivity.WATCH_DECKS);
        buttons("Smallest card text", new String[] {"Small", "Medium", "Large"}, Settings.textSize(this), new Picked() {
            @Override
            public void picked(int index) {
                Settings.setTextSize(SettingsActivity.this, index);
                pushToWatch();
            }
        });
        note("Short cards get bigger text by themselves. A larger smallest size means more cards need scrolling.");
        group("Long cards");
        display("Scroll long cards by themselves", "A line every 2 seconds. Hold a finger and slide to scroll at any time.", Settings.DISPLAY_AUTOSCROLL);
        group("Battery");
        display("Light up with each press", "Also for taps and swipes, and when a card arrives", Settings.DISPLAY_LIGHT);
        display("Show seconds in the session time", null, Settings.DISPLAY_SECONDS);
        note("Leaving these two off saves the watch's battery.");
    }

    private void display(String name, String below, final int bit) {
        toggle(name, below, Settings.displays(this, bit), new Ticked() {
            @Override
            public void ticked(boolean on) {
                Settings.setDisplays(SettingsActivity.this, bit, on);
                pushToWatch();
            }
        });
    }

    // ------------------------------------------------------------------ opening and closing

    private void opening() {
        group("When you use AnkiDroid on the phone");
        final int[] opens = {Settings.OPEN_REVIEW, Settings.OPEN_ALWAYS, Settings.OPEN_ANKI, Settings.OPEN_NEVER};
        int open = 0;
        for (int i = 0; i < opens.length; i++) if (opens[i] == Settings.openWhen(this)) open = i;
        choices("Open on the watch, with a buzz", new String[] {"When a review starts\nNot again after Back on the watch, until you leave AnkiDroid",
                "Whenever the review screen shows\nAlso when you come back to it, and after Back on the watch",
                "When AnkiDroid opens", "Never"}, open, new Picked() {
            @Override
            public void picked(int i) {
                Settings.setOpenWhen(SettingsActivity.this, opens[i]);
            }
        });
        final int[] times = Settings.CLOSE_TIMES;
        int close = times.length - 1;
        for (int i = 0; i < times.length; i++) if (times[i] == Settings.closeAfterSeconds(this)) close = i;
        choices("Go back to the watchface once the review screen has gone", new String[] {"After 2 seconds", "After 30 seconds",
                "After a minute", "After 5 minutes", "Never\nPress Back on the watch"}, close, new Picked() {
            @Override
            public void picked(int i) {
                Settings.setCloseAfterSeconds(SettingsActivity.this, times[i]);
            }
        });
        note("Only when the phone opened it. Coming back to the review screen in time keeps it open. A review started on "
                + "the watch, or going on with the phone's screen off, stays open.");
        final int[] idle = Settings.IDLE_CLOSE_TIMES;
        int at = idle.length - 1;
        for (int i = 0; i < idle.length; i++) if (idle[i] == Settings.idleCloseSeconds(this)) at = i;
        choices("Also go back to the watchface when nothing happens", new String[] {"After 30 seconds", "After a minute",
                "After 2 minutes", "After 5 minutes", "Never"}, at, new Picked() {
            @Override
            public void picked(int i) {
                Settings.setIdleCloseSeconds(SettingsActivity.this, idle[i]);
            }
        });
        note("However it was opened: no press or touch on the watch, no review screen on the phone, nothing being read. "
                + "A grade waiting for Undo is sent first. Whichever of the two times runs out first closes it.");
        group("When you start on the watch");
        choices("With the phone unlocked", new String[] {
                "Review on the watch\nThe phone stays free for other things. If AnkiDroid is on the screen, the deck opens there.",
                "Open AnkiDroid on the phone\nAs if you had picked the deck on the phone"},
                Settings.startWhere(this) == Settings.START_PHONE ? 1 : 0, new Picked() {
            @Override
            public void picked(int i) {
                Settings.setStartWhere(SettingsActivity.this, i == 1 ? Settings.START_PHONE : Settings.START_WATCH);
            }
        });
        choices("Unlocking the phone during a review on the watch", new String[] {
                "Carry on on the watch\nUntil you open AnkiDroid's review screen, which then takes over",
                "Hand over to AnkiDroid\nPresses go to AnkiDroid's screen from then on"},
                Settings.unlockKeepsWatch(this) ? 0 : 1, new Picked() {
            @Override
            public void picked(int i) {
                Settings.setUnlockKeepsWatch(SettingsActivity.this, i == 0);
            }
        });
        note("Only decks that are read aloud or ticked for the watch can be reviewed on the watch. Others open in "
                + "AnkiDroid with the phone unlocked, and can't start while it is locked.");
        first = row("First deck in the list", " ").tap(new Runnable() {
            @Override
            public void run() {
                pickFirst();
            }
        });
        note("With no review open, the remote lists the decks that have cards to do. Hold Select there to turn "
                + "reading aloud off or on.");
    }

    /** Shows which deck is selected first in the watch's list. */
    private void showFirst() {
        new Thread(new Runnable() {
            @Override
            public void run() {
                final String name = DeckStarter.firstDeckName(SettingsActivity.this);
                final boolean last = DeckStarter.chosenDeck(SettingsActivity.this) == 0;
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        first.below(!last && !name.isEmpty() ? name
                                : "The deck last opened in AnkiDroid" + (name.isEmpty() ? "" : " (now " + name + ")"));
                    }
                });
            }
        }).start();
    }

    private void pickFirst() {
        if (!AnkiApi.isAllowed(this)) {
            ask("Access needed", "To list your decks, this app needs access to AnkiDroid's cards. You can allow that under "
                    + "Reading aloud.", null, "Cancel", "Open Reading aloud", false, new Runnable() {
                @Override
                public void run() {
                    open(ReadingActivity.class, ReadingActivity.ALOUD);
                }
            });
            return;
        }
        first.below("Getting your decks\u2026");
        new Thread(new Runnable() {
            @Override
            public void run() {
                final List<Deck> decks = DeckStarter.allDecks(SettingsActivity.this);
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing() || isDestroyed()) return;
                        showFirst();
                        if (decks.isEmpty()) {
                            toast("AnkiDroid didn't give its decks. Open AnkiDroid once, then try again.");
                            return;
                        }
                        String[] items = new String[decks.size() + 1];
                        items[0] = "The deck last opened in AnkiDroid";
                        int now = 0;
                        for (int i = 1; i < items.length; i++) {
                            items[i] = arrows(decks.get(i - 1).name);
                            if (decks.get(i - 1).id == DeckStarter.chosenDeck(SettingsActivity.this)) now = i;
                        }
                        pick("First deck in the list", items, now, new Picked() {
                            @Override
                            public void picked(int which) {
                                DeckStarter.chooseDeck(SettingsActivity.this, which == 0 ? 0 : decks.get(which - 1).id);
                                showFirst();
                            }
                        });
                    }
                });
            }
        }).start();
    }

    // ------------------------------------------------------------------ Android Auto

    private void car() {
        final int[] modes = {CarDisplay.BIG_ONLY, CarDisplay.PICTURE, CarDisplay.BOTH, CarDisplay.TITLE, CarDisplay.OFF};
        int now = Settings.carMode(this), at = modes.length - 1;
        for (int i = 0; i < modes.length; i++) if (modes[i] == now) at = i;
        choices("Show the card beside the map", new String[] {
                "Big text\nAs big as fits, where a song's cover would be, with nothing under it",
                "Big text with labels\n\"Question\" or \"Answer\" and the deck under it",
                "Big text and song title\nThe words under it too, shortened to fit",
                "Song title\nWhere a song's name would be: one line, but never faded", "Off"},
                at, new Picked() {
            @Override
            public void picked(int index) {
                CarDisplay.setMode(SettingsActivity.this, modes[index]);
            }
        });
        buttons("Big text size", new String[] {"Narrow", "Wide"}, Settings.isCarWide(this) ? 1 : 0, new Picked() {
            @Override
            public void picked(int index) {
                CarDisplay.setWide(SettingsActivity.this, index == 1);
            }
        });
        note("Narrow keeps the words in the middle, for the card beside the map, which cuts off the sides. "
                + "Wide uses the whole picture, for Android Auto's full screen player. Changes the picture straight away.");
        note("This is still a test. You grade with the watch as always. Pause stops the reading, and play carries on. "
                + "Android Auto fades the big text in some cars; the song title isn't faded. If Android Auto shows "
                + "this app's name under the big text, that is Android Auto's own doing.");
        card("Do this once on the phone", "1. Open Android Auto's settings and tap Version, then tap \"Version and permission info\" "
                + "ten times and choose OK.\n2. In the menu at the top, open Developer settings and tick Unknown sources.\n"
                + "3. Connect the car again and open Hands-free Review on its screen.\n\nIf it isn't there, look under Customize "
                + "launcher in Android Auto's settings.");
    }

    // ------------------------------------------------------------------ setup and help

    private void setup() {
        group("Checklist");
        List<Setup.Step> all = Setup.steps(this);
        steps = new Row[all.size()];
        for (int i = 0; i < steps.length; i++) steps[i] = row("", null);
        group("Help");
        row("Test the Up button", "Tap here, then switch to AnkiDroid's review screen within 5 seconds.").tap(new Runnable() {
            @Override
            public void run() {
                testAction();
            }
        });
        link("Messages from the watch", "What arrived here, and what happened to it", SettingsActivity.class, MESSAGES);
        row("Copy all settings", "With your rules, voices and chosen decks, for another phone").tap(new Runnable() {
            @Override
            public void run() {
                Copying.copy(SettingsActivity.this, Backup.copy(SettingsActivity.this), "All settings copied.");
            }
        });
        row("Paste settings", "You see what changes before it does").tap(new Runnable() {
            @Override
            public void run() {
                Copying.paste(SettingsActivity.this, new Runnable() {
                    @Override
                    public void run() {
                        refresh();
                    }
                });
            }
        });
        row("Reset all settings", "Keeps your chosen decks and My rules").tap(new Runnable() {
            @Override
            public void run() {
                confirmReset();
            }
        });
        card("Tips for AnkiDroid", "\u2022 Turn on Settings > Reviewing > Keep screen on.\n"
                + "\u2022 Undo is quickest when AnkiDroid shows it on its top bar. Otherwise the helper looks in the \u22ee menu.");
    }

    private void showSteps() {
        List<Setup.Step> all = Setup.steps(this);
        if (all.size() != steps.length) {  // the phone's language changed meanwhile
            recreate();
            return;
        }
        for (int i = 0; i < steps.length; i++) {
            final Setup.Step s = all.get(i);
            boolean info = s.ok && s.below != null && s.title.contains("English");
            steps[i].title.setText(s.title);
            steps[i].below(s.below).icon(info ? R.drawable.ic_info : s.ok ? R.drawable.ic_ok : R.drawable.ic_problem,
                    s.ok ? R.color.primary : R.color.on_bad);
            steps[i].back.color(getColor(s.ok ? R.color.row : R.color.bad));
            steps[i].title.setTextColor(getColor(s.ok ? R.color.text : R.color.on_bad));
            steps[i].sub.setTextColor(getColor(s.ok ? R.color.quiet : R.color.on_bad));
            if (s.fix == Setup.ACCESSIBILITY) {
                steps[i].tap(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            startActivity(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS));
                        } catch (RuntimeException e) {
                            toast("Open Settings > Accessibility.");
                        }
                    }
                });
            } else {
                steps[i].setOnClickListener(null);
                steps[i].setClickable(false);
            }
        }
    }

    private void testAction() {
        toast("Switch to AnkiDroid now\u2026");
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    Thread.sleep(5000);
                } catch (InterruptedException e) {
                    return;
                }
                final boolean ok = WatchPresses.deliver(SettingsActivity.this, WatchInputs.action(SettingsActivity.this, 0));
                final String why = Status.describe(Status.now(SettingsActivity.this));
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        toast(ok ? "Done." : "Didn't work: " + why + ".");
                    }
                });
            }
        }).start();
    }

    private void confirmReset() {
        ask("Reset all settings?", "Every setting goes back to how it started. Your chosen decks and \"My rules\" are kept.",
                null, "Cancel", "Reset", false, new Runnable() {
            @Override
            public void run() {
                SpokenCards.resetSettings(SettingsActivity.this);
                CarDisplay.apply(SettingsActivity.this);
                pushToWatch();
                toast("All settings are back to how they started.");
            }
        });
    }

    // ------------------------------------------------------------------ messages

    private void messages() {
        note("The newest is at the top. Copy them if you want to report a problem.");
        log = card(null, "");
        log.setTextIsSelectable(true);
        log.setTypeface(Typeface.MONOSPACE);
        log.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        button("Copy", true, new Runnable() {
            @Override
            public void run() {
                copyLog();
            }
        });
        button("Refresh", false, new Runnable() {
            @Override
            public void run() {
                refresh();
            }
        });
        card("Last time the phone's screen was off", ReviewSession.history());
    }

    /** Copies the log, with the version and setup that make sense of it. */
    private void copyLog() {
        String all = "Hands-free Review phone app " + MainActivity.version(this) + ", Android " + Build.VERSION.RELEASE + "\n"
                + "Tap mode " + (TapService.isOn() ? "on" : "off")
                + ", card access " + (AnkiApi.isAllowed(this) ? "allowed" : "not allowed")
                + ", read aloud: screen on " + (Settings.readsOnScreen(this) ? "yes" : "no")
                + ", screen off " + (Settings.carriesOnLocked(this) ? "yes" : "no") + "\n"
                + "Last screen off: " + ReviewSession.history() + "\n\n" + EventLog.read(this);
        ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE))
                .setPrimaryClip(ClipData.newPlainText("Hands-free Review messages", all));
        if (Build.VERSION.SDK_INT < 33) toast("Copied.");  // from Android 13 on, the phone says so itself
    }

    // ------------------------------------------------------------------ about

    /** What the app does and how, in the README's words. Keep it in step with the settings. */
    private void how() {
        card("Why a phone app", "A Pebble can't act as a Bluetooth keyboard or game controller. The watch sends each press "
                + "through the Pebble app to this app, which turns it into an action, such as Good, and tells the watch whether "
                + "it worked.");
        card("Way 1: Accessibility", "This app presses AnkiDroid's own buttons, as a finger would. AnkiDroid stays open and keeps "
                + "up, like a traditional Anki remote: the screen flips, and Undo, flags and menus work. Buttons are found by "
                + "their ids first, then by AnkiDroid's words in the phone's language, then in English.");
        card("Way 2: AnkiDroid's API", "This app asks AnkiDroid for the next card and sends the grade back, with no AnkiDroid "
                + "screen. Used with the screen off, with the phone in use for something else, and when Accessibility is off. "
                + "The API has no undo, so each grade is held back until the next card shows, and Undo drops it.");
        card("Reading aloud", "The card's text comes from the API. Each part gets a language, from the deck's name, word lists, "
                + "spelling and alphabet, and goes to the phone's speech engine in that language. The same text goes to the "
                + "watch; letters its fonts lack are drawn here and sent as a picture.");
        card("Android Auto", "The car sees this app as a music app. The card is drawn as the song's cover, and the reading "
                + "plays as its sound.");
    }

    private void about() {
        card("Tap mode", "Android warns that accessibility apps get \"full control\", because in general they can read and "
                + "press anything on screen. This one is limited: Android only shows it AnkiDroid's screen. It looks there "
                + "for buttons, when the watch sends a press and when the screen changes, to see whether a review is open "
                + "and which side shows. Of other apps it only sees the name, to notice that AnkiDroid is closed.");
        card("Your cards", "If you allow it, this app gets your cards from AnkiDroid itself, to read them aloud or show them "
                + "on the watch or in the car. With the screen off it also sends back your grades, only for the decks you "
                + "switched on.\n\nIt has no internet permission. Card text only goes to your watch, through the Pebble app, "
                + "to the phone's own voice, and to Android Auto if you switch that on.");
        card("What it keeps", "Your settings, a short log of recent presses, and which language each kind of card is usually "
                + "in. No cards. Only the Pebble app can send it messages.");
        card("This app", "Version " + MainActivity.version(this) + "\nThe code is open source on GitHub (hands-free-review-for-ankidroid).\n"
                + "Icons: Material Symbols by Google, Apache License 2.0.");
    }
}
