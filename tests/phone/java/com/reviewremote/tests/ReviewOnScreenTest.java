package com.reviewremote.tests;

import org.junit.Test;

/** Reviews with the phone unlocked: AnkiDroid's own buttons are pressed. */
public class ReviewOnScreenTest extends ReviewTest {
    /** With the phone unlocked: AnkiDroid's own buttons are pressed. */
    @Test
    public void onScreen() {
        Phone p = phone().start(true);
        p.settings().putString("in6", "Show card").commit();
        p.step("AnkiDroid opens", () -> p.anki.go(FakeAnkiScreen.HOME));
        p.step("a review starts", () -> p.anki.go(FakeAnkiScreen.REVIEW));
        p.step("the remote opens", p.watch::open);
        p.step("hello", () -> p.watch.hello(WATCH_ROOM));
        press(p, "Good shows the answer", GOOD);
        press(p, "Good", GOOD);
        press(p, "glance", TAP);
        press(p, "Again shows the answer", AGAIN);
        press(p, "Again", AGAIN);
        press(p, "Undo", UNDO);
        press(p, "scroll", SCROLL_DOWN);
        press(p, "the card stays on", CARD_ON);
        press(p, "Hard shows the answer", HARD);
        press(p, "Hard", HARD);
        press(p, "the card stays off", CARD_OFF);
        press(p, "voice off", VOICE);
        press(p, "Easy, quietly", EASY);
        press(p, "voice on", VOICE_CORNER);
        p.step("Again with a finger", () -> p.anki.finger("Again 1m"));
        p.step("Undo with nothing left", () -> {
            for (int i = 0; i < 4; i++) p.watch.input(UNDO);
        });
        p.step("AnkiDroid's deck list", () -> p.anki.go(FakeAnkiScreen.HOME));
        press(p, "Good without a review", GOOD);
        p.step("Back on the watch", p.watch::close);
        p.compareWith("review/on_screen.txt");
    }

    /** A grade must never hit another card, however fast the presses come. */
    @Test
    public void fastPresses() {
        Phone p = phone().start(true);
        p.anki.go(FakeAnkiScreen.HOME);
        p.anki.go(FakeAnkiScreen.REVIEW);
        p.watch.open();
        p.settings().putBoolean("muted", true).commit();
        p.slowStep("six at once", () -> {
            p.watch.fast(GOOD, AGAIN, GOOD, HARD, GOOD, EASY);
        });
        p.step("the deck list", () -> p.watch.input(DECKS));
        p.step("another deck, and presses before it is up", () -> {
            p.watch.startDeck(1, "Animals");
            p.pass(100);
            p.watch.fast(GOOD, AGAIN);
        });
        p.step("the deck list again", () -> p.watch.input(DECKS));
        p.anki.deckMs = 4000;
        p.step("a deck that takes too long", () -> {
            p.watch.startDeck(0, "Teapots");
            p.pass(2300);
            p.watch.input(GOOD);
            p.pass(300);
            p.watch.input(GOOD);
            p.pass(300);
            p.watch.input(AGAIN);
        });
        p.anki.sideMs = 3000;
        p.slowStep("AnkiDroid is slow to show the next card", () -> p.watch.fast(GOOD, HARD, GOOD, EASY));
        p.compareWith("review/fast_presses.txt");
    }

    /** The remote opens and closes by itself. */
    @Test
    public void openingAndClosing() {
        Phone p = phone().start(true);
        p.step("a review starts", () -> p.anki.go(FakeAnkiScreen.REVIEW));
        p.step("the remote opens", p.watch::open);
        p.pass(5000);
        p.step("another app", () -> p.anki.go(FakeAnkiScreen.OTHER_APP));
        p.pass(20_000);
        p.step("back in time", () -> p.anki.go(FakeAnkiScreen.REVIEW));
        p.pass(60_000);
        p.step("another app again", () -> p.anki.go(FakeAnkiScreen.OTHER_APP));
        p.step("for 40 seconds", () -> p.pass(40_000));
        p.pass(3 * 60 * 1000);
        p.step("a review again", () -> p.anki.go(FakeAnkiScreen.REVIEW));
        p.step("the remote opens", p.watch::open);
        p.step("Back on the watch", p.watch::close);
        p.pass(30_000);
        p.step("another card", () -> p.anki.finger("Show answer"));
        p.step("the remote opens from the watch, and nothing is pressed", () -> {
            p.anki.go(FakeAnkiScreen.OTHER_APP);
            p.watch.open();
            p.pass(90_000);
        });
        p.settings().putInt("open_when", 3).commit();
        p.step("always: a review", () -> p.anki.go(FakeAnkiScreen.REVIEW));
        p.compareWith("review/opening_and_closing.txt");
    }

    /** Messages that aren't for this app, or aren't from the Pebble app. */
    @Test
    public void strangers() {
        Phone p = phone().start(true);
        android.os.Bundle press = new android.os.Bundle();
        press.putString("0_TYPE", "Int32");
        press.putLong("0_VALUE", GOOD);
        p.step("another app", () -> p.watch.send("ACTION_RECEIVE_DATA_FROM_WATCH", press, "ecb6aecc-cfc9-40e4-b5a6-d8c991f3bce1", 10999));
        p.step("another watchapp", () -> p.watch.send("ACTION_RECEIVE_DATA_FROM_WATCH", press, "00000000-0000-0000-0000-000000000000", 10123));
        p.step("a press before the remote was seen to open", () -> p.watch.input(GOOD));
        p.compareWith("review/strangers.txt");
    }
}
