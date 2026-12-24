package com.reviewremote.helper;

import android.app.Dialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.speech.tts.TextToSpeech;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** The screens about reading cards aloud. Which one it is comes with the intent. */
public class ReadingActivity extends Page {
    static final String ALOUD = "aloud", DECKS = "decks", WORDING = "wording", WATCH_DECKS = "watch_decks";

    private static final String SCREEN_OFF = "While the screen is off";

    /** Decks switched on since the last look through their cards (see checkDecks). */
    private static final Set<String> unchecked = new LinkedHashSet<>();

    private String page;
    private Group top;
    private Row access, decks, playing, home, empty, the;
    private TextView deckNote, voiceText;
    private TextToSpeech testVoice;
    /** Decks that still play recordings of their own, for the explanation. */
    private List<String> loud = new ArrayList<>();

    private DeckTree tree;
    /** The decks page for the watch (reviewed there with the phone locked), not for reading aloud. */
    private boolean forWatch;
    /** Of a sample of each deck's cards, the share that needs its picture, in percent; -1 = none sampled. */
    private final Map<String, Integer> pictures = new HashMap<>();
    private final Set<String> open = new HashSet<>();
    private final Map<String, Row> deckRows = new LinkedHashMap<>();

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        page = String.valueOf(getIntent().getStringExtra(PAGE));
        forWatch = page.equals(WATCH_DECKS);
        frame(page.equals(DECKS) ? "Decks to read aloud" : forWatch ? "Decks for the watch" : page.equals(WORDING) ? "Wording" : "Reading aloud", true);
    }

    @Override
    void build() {
        if (page.equals(DECKS) || forWatch) decks();
        else if (page.equals(WORDING)) wording();
        else aloud();
    }

    @Override
    void refresh() {
        if (!page.equals(ALOUD)) return;
        boolean allowed = Pocket.allowed(this);
        access.setVisibility(allowed ? View.GONE : View.VISIBLE);
        StringBuilder b = new StringBuilder();
        for (String d : Decks.on(this)) b.append(b.length() == 0 ? "" : ", ").append(DeckTree.shortName(d));
        int except = Decks.off(this).size();
        decks.below(b.length() == 0 ? "None yet" : except == 0 ? b : b + ", with " + except + " left out");
        top.shape();
        checkAudio();
        checkDecks();
    }

    // ------------------------------------------------------------------ reading aloud

    private void aloud() {
        top = group(null);
        access = row("Access needed", "Tap to let this app use AnkiDroid's cards.").tap(new Runnable() {
            @Override
            public void run() {
                requestPermissions(new String[] {Pocket.PERMISSION}, 1);
            }
        });
        access.icon(R.drawable.ic_problem, R.color.on_bad).back.color(getColor(R.color.bad));
        access.title.setTextColor(getColor(R.color.on_bad));
        access.sub.setTextColor(getColor(R.color.on_bad));
        decks = link("Decks", null, ReadingActivity.class, DECKS);
        link("Wording", "Your language, brackets and shorthand", ReadingActivity.class, WORDING);
        deckNote = note("");
        deckNote.setVisibility(View.GONE);

        group("Read cards aloud");
        toggle("While the screen is on", null, Inputs.aloud(this), new Ticked() {
            @Override
            public void ticked(boolean on) {
                Inputs.setAloud(ReadingActivity.this, on);
            }
        });
        toggle(SCREEN_OFF, "Turn the screen off during a review and carry on with the watch.", Inputs.pocket(this), new Ticked() {
            @Override
            public void ticked(boolean on) {
                Inputs.setPocket(ReadingActivity.this, on);
            }
        });
        toggle("Say what each press did", "Such as \"Good\" or \"Undone\"", Inputs.sayActions(this), new Ticked() {
            @Override
            public void ticked(boolean on) {
                Inputs.setSayActions(ReadingActivity.this, on);
            }
        });

        final Group sound = group("Sound");
        toggle("Replace AnkiDroid's voice", "Off: AnkiDroid plays its own audio first, and this app reads the rest.",
                Inputs.ownVoice(this), new Ticked() {
            @Override
            public void ticked(boolean on) {
                Inputs.setOwnVoice(ReadingActivity.this, on);
                checkAudio();
            }
        });
        playing = row("", "Tap to see how to stop that.").icon(R.drawable.ic_info, R.color.primary).tap(new Runnable() {
            @Override
            public void run() {
                explainAudio();
            }
        });
        playing.setVisibility(View.GONE);
        row("Test the voice and setup", null).tap(new Runnable() {
            @Override
            public void run() {
                testVoice();
            }
        });
        sound.shape();

        buttons("Quiet moment before the first words", new String[] {"None", "\u00bd s", "1 s", "2 s"}, Inputs.lead(this), new Picked() {
            @Override
            public void picked(int index) {
                Inputs.setLead(ReadingActivity.this, index);
            }
        });
        note("Stops a car or Bluetooth speaker from cutting them off. Only used after 30 seconds without speech.");
    }

    @Override
    public void onRequestPermissionsResult(int request, String[] names, int[] results) {
        super.onRequestPermissionsResult(request, names, results);
        if (results.length > 0 && results[0] != PackageManager.PERMISSION_GRANTED && !shouldShowRequestPermissionRationale(Pocket.PERMISSION)) {
            // Android doesn't ask a third time, so that leaves the phone's settings.
            toast("Choose Permissions and allow it there.");
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())));
        }
        refresh();
    }

    /** Says for how many decks AnkiDroid still plays recordings by itself, which only AnkiDroid can stop. */
    private void checkAudio() {
        if (!Inputs.ownVoice(this) || !Pocket.allowed(this)) {
            showPlaying(new ArrayList<String>());
            return;
        }
        new Thread(new Runnable() {
            @Override
            public void run() {
                List<String> found = new ArrayList<>();
                try {
                    found = Decks.playing(ReadingActivity.this);
                } catch (RuntimeException e) {
                    Remote.log(ReadingActivity.this, "Couldn't get the deck options: " + e);
                }
                final List<String> now = found;
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        if (Inputs.ownVoice(ReadingActivity.this)) showPlaying(now);
                    }
                });
            }
        }).start();
    }

    private void showPlaying(List<String> now) {
        loud = now;
        playing.title.setText(now.size() == 1 ? "1 deck may still play its own recordings"
                : now.size() + " decks may still play their own recordings");
        playing.setVisibility(now.isEmpty() ? View.GONE : View.VISIBLE);
        ((Group) playing.getParent()).shape();
    }

    private void explainAudio() {
        StringBuilder b = new StringBuilder("Recordings on cards can only be stopped in AnkiDroid. Long-press the deck there, "
                + "open its options and turn on \"Don't play audio automatically\".\n\nNot turned on yet for:");
        for (int i = 0; i < loud.size() && i < 8; i++) b.append("\n\u2022 ").append(arrows(loud.get(i)));
        if (loud.size() > 8) b.append("\nand ").append(loud.size() - 8).append(" more");
        ask("Recordings on cards", b.toString(), null, null, "OK", false, nothing());
    }

    private static Runnable nothing() {
        return new Runnable() {
            @Override
            public void run() {
            }
        };
    }

    /** Looks through some cards of each newly chosen deck and says whether it can be read aloud. */
    private void checkDecks() {
        final List<String> added = new ArrayList<>(unchecked);
        unchecked.clear();
        if (added.isEmpty()) return;
        say("Checking " + (added.size() == 1 ? "the deck" : added.size() + " decks") + "\u2026");
        new Thread(new Runnable() {
            @Override
            public void run() {
                final StringBuilder b = new StringBuilder();
                int done = 0, ready = 0;
                for (String deck : added) {
                    String line;
                    try {
                        line = Decks.check(ReadingActivity.this, deck);
                    } catch (RuntimeException e) {
                        line = "\u2717 " + deck + ": couldn't be checked (" + e + ").";
                    }
                    if (line == null) ready++;
                    else b.append(arrows(line)).append("\n");
                    final String soFar = b + (++done < added.size() ? "Checked " + done + " of " + added.size() + "\u2026"
                            : ready == 0 ? "" : "\u2713 " + ready + (ready == 1 ? " new deck is" : " new decks are") + " ready.");
                    main.post(new Runnable() {
                        @Override
                        public void run() {
                            say(soFar.trim());
                        }
                    });
                }
            }
        }).start();
    }

    private void say(String s) {
        deckNote.setText(s);
        deckNote.setVisibility(View.VISIBLE);
    }

    // ------------------------------------------------------------------ the voice test

    /** Lists what reading aloud needs, and says a line in each language of the decks. */
    private void testVoice() {
        StringBuilder b = new StringBuilder();
        b.append(TapService.isOn() ? "\u2713 Tap mode is on.\n" : "\u2717 Tap mode is off (see Setup and help).\n");
        b.append(Inputs.pocket(this) ? "" : "\u2717 \"" + SCREEN_OFF + "\" is off.\n");
        b.append(ListenerService.remoteOpen ? "\u2713 The remote is open on the watch.\n"
                : "\u2717 The remote isn't open on the watch. Open it before you turn the screen off.\n");
        String deck = Pocket.allowed(this) ? Pocket.deckProblem(this)
                : "this app isn't allowed to use AnkiDroid's cards yet";
        b.append(deck == null ? "\u2713 The deck open in AnkiDroid can be read aloud.\n" : "\u2717 Problem: " + deck + ".\n");
        AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
        b.append(am.getStreamVolume(AudioManager.STREAM_MUSIC) > 0 ? "\u2713 Media volume is up.\n"
                : "\u2717 Media volume is at zero. Turn it up.\n");
        final String checks = b.toString();
        voiceText = new TextView(this);
        voiceText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        voiceText.setTextColor(getColor(R.color.quiet));
        voiceText.setLineSpacing(0, 1.3f);
        voiceText.setPadding(dp(24), 0, dp(24), dp(8));
        voiceText.setText(checks + "Starting the voice\u2026");
        ask("Voice and setup", null, voiceText, null, "Close", false, nothing());
        if (testVoice != null) testVoice.shutdown();
        testVoice = new TextToSpeech(this, new TextToSpeech.OnInitListener() {
            @Override
            public void onInit(final int status) {
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        voiceText.setText(checks + sayTest(status));
                    }
                });
            }
        });
    }

    private String sayTest(int status) {
        if (testVoice == null) return "";
        if (status != TextToSpeech.SUCCESS) {
            return "\u2717 This phone's text-to-speech didn't start. Look for Text-to-speech in the phone's settings.";
        }
        StringBuilder out = new StringBuilder();
        for (String code : deckLanguages()) {
            Locale l = new Locale(code);
            String name = l.getDisplayLanguage(Locale.ENGLISH);
            if (!Pocket.language(testVoice, code)) {
                out.append("\u2717 No ").append(name).append(" voice. Install one in the phone's Text-to-speech settings.\n");
                continue;
            }
            // Each voice says the name of its own language.
            testVoice.speak(l.getDisplayLanguage(l), TextToSpeech.QUEUE_ADD, null, code);
            String from = code.equals("es") ? Pocket.accent(testVoice) : "";
            if (from.isEmpty() || from.equals("ES") == Inputs.spain(this)) {
                out.append("\u2713 ").append(name).append(" voice found.\n");
            } else {
                out.append("\u2717 The Spanish voice on this phone has the other accent (").append(from).append("). Install Spanish (")
                        .append(Inputs.spain(this) ? "Spain" : "United States").append(") in the phone's Text-to-speech settings.\n");
            }
        }
        return out.append("Other languages are tested once a deck named after them is on.").toString();
    }

    /** The user's own language, and those of the decks that are read aloud, going by their names. */
    private Set<String> deckLanguages() {
        List<String> names = new ArrayList<>(Decks.on(this));
        try {
            if (Pocket.allowed(this)) for (String d : Decks.all(this)) if (Decks.isOn(this, d)) names.add(d);
        } catch (RuntimeException e) {
            Remote.log(this, "Couldn't get the deck names: " + e);
        }
        Set<String> out = new LinkedHashSet<>();
        out.add(Inputs.home(this));
        for (String d : names) {
            String code = Scripts.language(this, d);
            if (code != null) out.add(code);
        }
        return out;
    }

    @Override
    protected void onDestroy() {
        if (testVoice != null) testVoice.shutdown();
        testVoice = null;
        super.onDestroy();
    }

    // ------------------------------------------------------------------ decks

    private void decks() {
        final TextView note = note(Pocket.allowed(this) ? "Getting your decks\u2026"
                : "First go back and allow access to AnkiDroid's cards.");
        final Group list = group(null);
        if (!Pocket.allowed(this)) return;
        new Thread(new Runnable() {
            @Override
            public void run() {
                List<String> found = null;
                try {
                    found = Decks.all(ReadingActivity.this);
                } catch (RuntimeException e) {
                    Remote.log(ReadingActivity.this, "Couldn't get the deck names: " + e);
                }
                final List<String> all = found;
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        if (all == null || all.isEmpty()) {
                            note.setText("AnkiDroid didn't give its decks. Open AnkiDroid once, then try again.");
                            return;
                        }
                        note.setText(forWatch
                                ? "With the phone locked, you can go through these decks on the watch: start them there, or turn "
                                + "the screen off during a review. They are silent unless they are also read aloud. Leave out "
                                + "decks whose cards need their picture. A deck covers all the decks inside it."
                                : "Your phone's own voices read the cards, in your language or the one the deck is named "
                                + "after, such as French. A deck covers all the decks inside it. Nothing changes on your cards.");
                        tree = forWatch ? new DeckTree(all, Decks.onWatch(ReadingActivity.this), Decks.offWatch(ReadingActivity.this))
                                : new DeckTree(all, Decks.on(ReadingActivity.this), Decks.off(ReadingActivity.this));
                        for (String d : all) {
                            int some = tree.count(d, true);
                            if (some > 0 && some < tree.count(d, false)) open.add(d);
                        }
                        listDecks(list);
                        if (forWatch) countPictures(all);
                    }
                });
            }
        }).start();
    }

    /** Looks at a sample of each deck's cards, to say how many need their picture. A guide: the ticks are the user's. */
    private void countPictures(final List<String> all) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                for (String d : all) {
                    if (isFinishing()) return;
                    int share = -1;
                    try {
                        int[] n = Decks.pictures(ReadingActivity.this, d);
                        if (n[0] > 0) share = Math.round(100f * n[1] / n[0]);
                    } catch (RuntimeException e) {
                        Remote.log(ReadingActivity.this, "Couldn't look at a deck's cards: " + e);
                    }
                    final String deck = d;
                    final int got = share;
                    main.post(new Runnable() {
                        @Override
                        public void run() {
                            pictures.put(deck, got);
                            showDecks();
                        }
                    });
                }
            }
        }).start();
    }

    private void listDecks(Group list) {
        list.removeAllViews();
        deckRows.clear();
        listDecks(list, null, 0);
        showDecks();
    }

    private void listDecks(final Group list, String above, int depth) {
        for (final String deck : tree.below(above)) {
            final Row r = new Row(this, DeckTree.shortName(deck), null);
            r.setPaddingRelative(dp(16 + 24 * depth), dp(4), dp(4), dp(4));
            r.tap(new Runnable() {
                @Override
                public void run() {
                    setDeck(deck, !tree.isOn(deck));
                }
            });
            deckRows.put(deck, r);
            list.add(r);
            if (tree.count(deck, false) == 0) continue;
            final boolean isOpen = open.contains(deck);
            r.expander(isOpen, DeckTree.shortName(deck), new Runnable() {
                @Override
                public void run() {
                    if (isOpen) open.remove(deck);
                    else open.add(deck);
                    listDecks(list);
                }
            });
            if (isOpen) listDecks(list, deck, depth + 1);
        }
    }

    private void setDeck(String deck, boolean on) {
        Set<String> before = new HashSet<>();
        for (String d : allDecks()) if (tree.isOn(d)) before.add(d);
        tree.set(deck, on);
        if (forWatch) Decks.saveWatch(this, tree);
        else Decks.save(this, tree);
        for (String d : allDecks()) {
            if (!tree.isOn(d)) unchecked.remove(d);
            else if (!before.contains(d) && tree.count(d, false) == 0) unchecked.add(d);
        }
        showDecks();
    }

    private List<String> allDecks() {
        List<String> out = new ArrayList<>();
        addBelow(out, null);
        return out;
    }

    private void addBelow(List<String> out, String above) {
        for (String d : tree.below(above)) {
            out.add(d);
            addBelow(out, d);
        }
    }

    /** Puts the ticks and counts on the decks that are listed. */
    private void showDecks() {
        for (Map.Entry<String, Row> e : deckRows.entrySet()) {
            int all = tree.count(e.getKey(), false), some = tree.count(e.getKey(), true);
            boolean on = tree.isOn(e.getKey());
            e.getValue().box(on, on ? some < all : some > 0);
            String inside = all == 0 ? null : on && some == 0 ? (all == 1 ? "Without the deck inside" : "Without the decks inside") : some == 0 ? all + (all == 1 ? " deck inside" : " decks inside")
                    : some == all ? (all == 1 ? "With the deck inside" : "With all " + all + " decks inside")
                    : some + " of " + all + " decks inside";
            Integer p = forWatch ? pictures.get(e.getKey()) : null;
            String pics = p == null || p < 0 ? null : p == 0 ? "No pictures needed" : "About " + Math.max(p, 1) + "% need their picture";
            e.getValue().below(pics == null ? inside : inside == null ? pics : inside + ". " + pics);
        }
    }

    // ------------------------------------------------------------------ wording

    /** How the text of a card is put in words. */
    private void wording() {
        group("Languages");
        home = row("My language", null).tap(new Runnable() {
            @Override
            public void run() {
                pickHome();
            }
        });
        toggle("Spanish with Spain's accent", "Off: Latin America's", Inputs.spain(this), new Ticked() {
            @Override
            public void ticked(boolean on) {
                Inputs.setSpain(ReadingActivity.this, on);
            }
        });
        note("My language is the one your decks explain things in. The language a deck teaches comes from its name, such as "
                + "\"Swedish\".");
        the = toggle("Add \"the\" and \"to\"", "\"window\" is read \"the window\" if the answer is \"la ventana\", and "
                + "\"walk\" is read \"to walk\" if it's \"caminar (v)\".", Inputs.sayThe(this), new Ticked() {
            @Override
            public void ticked(boolean on) {
                Scripts.sayThe(ReadingActivity.this, on);
            }
        });
        choices("One of several meanings in brackets", new String[] {"Stress it\n\"(regular), usual\" stresses \"regular\"",
                "Read it like the others", "Leave it out"}, Inputs.brackets(this), new Picked() {
            @Override
            public void picked(int index) {
                Scripts.brackets(ReadingActivity.this, index);
            }
        });
        note("A meaning in bold or underlined among others that aren't is always stressed.");
        group("Signs and short forms");
        empty = toggle("Say \"" + Wording.DISSIMILAR + "\" for empty brackets ()", "On vocabulary cards. For other words, add () to "
                + "My shorthand.", Inputs.emptyBrackets(this), new Ticked() {
            @Override
            public void ticked(boolean on) {
                Scripts.emptyBrackets(ReadingActivity.this, on);
            }
        });
        row("My shorthand", "What the signs on your own cards mean").tap(new Runnable() {
            @Override
            public void run() {
                editShorthand(Inputs.shorthand(ReadingActivity.this));
            }
        });
        note("Notes in brackets, such as (noun) or (no D), are read after the question.");
        showHome();
    }

    private void showHome() {
        String code = Inputs.home(this);
        home.below(new Locale(code).getDisplayLanguage(Locale.ENGLISH));
        empty.setVisibility(code.equals("en") ? View.VISIBLE : View.GONE);  // the words are English
        the.setVisibility(code.equals("en") ? View.VISIBLE : View.GONE);
        ((Group) empty.getParent()).shape();
        ((Group) the.getParent()).shape();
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
        pick("My language", items, codes.indexOf(Inputs.home(this)), new Picked() {
            @Override
            public void picked(int which) {
                Scripts.home(ReadingActivity.this, codes.get(which));
                showHome();
            }
        });
    }

    /** The list of the user's own signs and what to say for them. */
    private void editShorthand(String now) {
        final EditText rules = new EditText(this);
        rules.setText(now);
        rules.setMinLines(5);
        rules.setGravity(Gravity.TOP | Gravity.START);
        rules.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        rules.setTextColor(getColor(R.color.text));
        rules.setHintTextColor(getColor(R.color.outline));
        rules.setHint("() = nothing similar\n)*( = *, not quite similar\nWOTD = word of the day");
        rules.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        Segment back = new Segment(getColor(R.color.row));
        back.corners(dp(12), dp(12), dp(12), dp(12), dp(12));
        rules.setBackground(back);
        rules.setPadding(dp(16), dp(12), dp(16), dp(12));
        FrameLayout field = new FrameLayout(this);
        field.setPadding(dp(24), 0, dp(24), dp(8));
        field.addView(rules);
        final Dialog[] d = new Dialog[1];
        d[0] = ask("My shorthand", "One per line: what is on the card = what to say. A * stands for any text. It is said with "
                + "the question and left out of the answer.", field, "Cancel", "Save", true, new Runnable() {
            @Override
            public void run() {
                String wrong = Scripts.shorthand(ReadingActivity.this, rules.getText().toString());
                if (wrong == null) {
                    d[0].dismiss();
                    toast("Saved.");
                } else {
                    toast("This line needs \" = \" and something to look for: " + wrong);
                }
            }
        });
    }
}
