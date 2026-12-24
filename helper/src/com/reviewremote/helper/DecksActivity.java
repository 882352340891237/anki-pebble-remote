package com.reviewremote.helper;

import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.TextView;

import com.reviewremote.helper.wording.CardSample;
import com.reviewremote.helper.wording.DeckTree;

import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Pages with all decks to tick. Which one it is comes with the intent. */
public class DecksActivity extends Page {
    /** What the decks are ticked for: to read aloud, for the watch, or to save their cards as text. */
    static final String ALOUD = "decks", WATCH = "watch_decks", CARDS = "cards";

    /** Decks switched on since the last look through their cards (see ReadingActivity.checkDecks). */
    private static final Set<String> unchecked = new LinkedHashSet<>();

    private String page;
    private DeckTree tree;
    /** Of a sample of each deck's cards, the share that needs its picture, in percent; -1 = none sampled. */
    private final Map<String, Integer> pictures = new HashMap<>();
    private final Set<String> open = new HashSet<>();
    private final Map<String, Row> deckRows = new LinkedHashMap<>();

    /** The decks ticked for reading aloud since the last time this was asked. */
    static List<String> takeUnchecked() {
        List<String> taken = new ArrayList<>(unchecked);
        unchecked.clear();
        return taken;
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        page = String.valueOf(getIntent().getStringExtra(PAGE));
        frame(page.equals(CARDS) ? "Cards as text" : page.equals(WATCH) ? "Decks for the watch" : "Decks to read aloud", true);
    }

    @Override
    void build() {
        if (page.equals(CARDS)) cards();
        decks();
    }

    // ------------------------------------------------------------------ saving cards as text

    private void cards() {
        note("Text of your cards to give to a chatbot, with the prompt from My rules. The file has one card per line, and no "
                + "pictures, sound or review history. The app sends it nowhere: you choose where it goes.");
        choices("Which cards", new String[] {"The ones that help\nA few of each kind of sign, bracket and short form, and some plain ones",
                "All cards\nToo much for many chatbots"}, 0, new Picked() {
            @Override
            public void picked(int index) {
                allCards = index == 1;
            }
        });
        button("Save as a text file", true, new Runnable() {
            @Override
            public void run() {
                collectCards();
            }
        });
    }

    private boolean allCards;
    /** The file's text, while the phone asks where to save it. */
    private String cardText;
    private static final int SAVE = 2;

    private void collectCards() {
        if (tree == null || tree.on.isEmpty()) {
            toast("Tick a deck first.");
            return;
        }
        toast("Getting the cards\u2026");
        final DeckTree from = tree;
        final boolean all = allCards;
        new Thread(new Runnable() {
            @Override
            public void run() {
                List<String> lines = new ArrayList<>();
                try {
                    for (List<String> note : DeckCards.notes(DecksActivity.this, from)) {
                        String line = CardSample.line(note);
                        if (!line.isEmpty()) lines.add(line);
                    }
                } catch (RuntimeException e) {
                    EventLog.add(DecksActivity.this, "Couldn't get the cards: " + e);
                }
                final int count = lines.size();
                final List<String> kept = all ? lines : CardSample.pick(lines);
                final StringBuilder b = new StringBuilder();
                for (String l : kept) b.append(l).append('\n');
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        offerCards(b.toString(), kept.size(), count);
                    }
                });
            }
        }).start();
    }

    private void offerCards(String text, int kept, int count) {
        if (isFinishing()) return;
        if (kept == 0) {
            toast("There are no cards in there.");
            return;
        }
        cardText = text;
        ask(String.format(Locale.ENGLISH, "%,d cards", kept), String.format(Locale.ENGLISH, "Out of %,d in the decks you ticked. The file is about "
                + "%,d kB. Look through it before you send it, if some cards are private.", count, Math.max(1, text.length() / 1000)),
                null, "Cancel", "Save", false, new Runnable() {
            @Override
            public void run() {
                try {
                    startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                            .setType("text/plain").putExtra(Intent.EXTRA_TITLE, "my-cards.txt"), SAVE);
                } catch (RuntimeException e) {
                    toast("This phone has no screen for saving files.");
                }
            }
        });
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != SAVE || result != RESULT_OK || data == null || data.getData() == null || cardText == null) return;
        final Uri file = data.getData();
        try {
            OutputStream out = getContentResolver().openOutputStream(file, "wt");
            try {
                out.write(cardText.getBytes("UTF-8"));
            } finally {
                out.close();
            }
        } catch (IOException | RuntimeException e) {
            toast("The file couldn't be saved.");
            return;
        }
        ask("Saved", "Give the file to a chatbot together with the prompt.", null, "Close", "Share the file", false, new Runnable() {
            @Override
            public void run() {
                Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, file)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                send.setClipData(ClipData.newRawUri(null, file));
                if (!tryOpen(Intent.createChooser(send, null))) toast("No app can take the file.");
            }
        });
    }

    // ------------------------------------------------------------------ the decks

    private void decks() {
        final TextView note = note(AnkiApi.isAllowed(this) ? "Getting your decks\u2026"
                : "First go back and allow access to AnkiDroid's cards.");
        final Group list = group(null);
        if (!AnkiApi.isAllowed(this)) return;
        new Thread(new Runnable() {
            @Override
            public void run() {
                List<String> found = null;
                try {
                    found = DeckNames.all(DecksActivity.this);
                } catch (RuntimeException e) {
                    EventLog.add(DecksActivity.this, "Couldn't get the deck names: " + e);
                }
                final List<String> all = found;
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        if (all == null || all.isEmpty()) {
                            note.setText("AnkiDroid didn't give its decks. Open AnkiDroid once, then try again.");
                            return;
                        }
                        note.setText(page.equals(CARDS) ? "Tick the decks to take cards from. A deck covers all the decks inside it." : page.equals(WATCH)
                                ? "With the phone locked, you can go through these decks on the watch: start them there, or turn "
                                + "the screen off during a review. They are silent unless they are also read aloud. Leave out "
                                + "decks whose cards need their picture. A deck covers all the decks inside it."
                                : "Your phone's own voices read the cards, in your language or the one the deck is named "
                                + "after, such as French. A deck covers all the decks inside it. Nothing changes on your cards.");
                        tree = page.equals(WATCH) ? new DeckTree(all, DeckChoices.ticked(DecksActivity.this, DeckChoices.Use.WATCH), DeckChoices.leftOut(DecksActivity.this, DeckChoices.Use.WATCH))
                                : new DeckTree(all, DeckChoices.ticked(DecksActivity.this, DeckChoices.Use.ALOUD), DeckChoices.leftOut(DecksActivity.this, DeckChoices.Use.ALOUD));
                        for (String d : all) {
                            int some = tree.count(d, true);
                            if (some > 0 && some < tree.count(d, false)) open.add(d);
                        }
                        listDecks(list);
                        if (page.equals(WATCH)) countPictures(all);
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
                        DeckCards.Sample sample = DeckCards.sample(DecksActivity.this, d);
                        if (sample.cards > 0) share = sample.percentNeedingPicture();
                    } catch (RuntimeException e) {
                        EventLog.add(DecksActivity.this, "Couldn't look at a deck's cards: " + e);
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
        if (page.equals(CARDS)) {
            showDecks();
            return;
        }
        if (page.equals(WATCH)) DeckChoices.save(this, DeckChoices.Use.WATCH, tree);
        else DeckChoices.save(this, DeckChoices.Use.ALOUD, tree);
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
            Integer p = page.equals(WATCH) ? pictures.get(e.getKey()) : null;
            String pics = p == null || p < 0 ? null : p == 0 ? "No pictures needed" : "About " + Math.max(p, 1) + "% need their picture";
            e.getValue().below(pics == null ? inside : inside == null ? pics : inside + ". " + pics);
        }
    }
}
