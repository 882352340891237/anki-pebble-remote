package com.reviewremote.tests;

import org.junit.Test;

/** Reviews without AnkiDroid's screen: through its content provider. */
public class ReviewByEarTest extends ReviewTest {
    /** Locked: the review goes on by ear, through AnkiDroid's provider. */
    @Test
    public void byEar() {
        Phone p = phone().start(true);
        p.step("a review starts", () -> p.anki.go(FakeAnkiScreen.REVIEW));
        p.step("the remote opens", () -> {
            p.watch.open();
            p.watch.hello(WATCH_ROOM);
        });
        p.step("the phone locks", p::lock);
        press(p, "Good shows the answer", GOOD);
        press(p, "Good", GOOD);
        press(p, "Undo reads again", UNDO);
        press(p, "Undo goes back", UNDO);
        press(p, "Good shows the answer", GOOD);
        press(p, "Again", AGAIN);
        p.step("four at once", () -> {
            for (int input : new int[] {GOOD, HARD, GOOD, EASY}) p.watch.input(input);
        });
        press(p, "Good shows the answer", GOOD);
        press(p, "Good, the last one", GOOD);
        press(p, "Again after the last one", AGAIN);
        press(p, "the decks", DECKS);
        p.startDeck("another deck", 1, "Animals");
        press(p, "Good shows the answer", GOOD);
        press(p, "Good", GOOD);
        press(p, "Good shows the answer to type", GOOD);
        press(p, "Easy", EASY);
        p.step("the phone unlocks", p::unlock);
        p.step("AnkiDroid's review screen", () -> p.anki.go(FakeAnkiScreen.REVIEW));
        press(p, "Good on the screen again", GOOD);
        p.compareWith("review/by_ear.txt");
    }

    /** Other actions and settings that change what is said. */
    @Test
    public void byEarWithOtherSettings() {
        Phone p = phone().start(true);
        p.settings().putString("in1", "Bury card").putString("in4", "Suspend card").putString("in3", "Red flag").putString("in5", "Replay")
                .putBoolean("say_actions", true).putBoolean("undo_rereads", false).putBoolean("own_voice", false)
                .putInt("lead_ms", 0).putBoolean("say_the", false).putString("voice_es", "es-us-x-sfb-local").putInt("display", 8 | 256).commit();
        FakeAnkiDroid.open(200, "finger");
        p.step("the remote opens", () -> {
            p.watch.open();
            p.watch.hello(WATCH_ROOM);
        });
        p.step("the phone locks", p::lock);
        press(p, "the decks, from a locked phone", DECKS);
        p.startDeck("a deck by its line", 1, "Animals");
        press(p, "Good shows the answer", GOOD);
        press(p, "Good", GOOD);
        press(p, "Undo", UNDO);
        press(p, "Undo with nothing left", UNDO);
        press(p, "Replay", VOICE);
        press(p, "Red flag", EASY);
        press(p, "Bury", AGAIN);
        press(p, "Suspend", HARD);
        press(p, "Good shows the answer", GOOD);
        p.pass(4 * 60 * 1000);
        press(p, "Good after four minutes", GOOD);
        p.compareWith("review/by_ear_other_settings.txt");
    }

    /** A review started on the watch while the phone is used for something else. */
    @Test
    public void watchOnly() {
        Phone p = phone().start(true);
        p.step("the remote opens", p.watch::open);
        press(p, "the decks", DECKS);
        p.startDeck("a deck", 0, "Teapots");
        press(p, "Good shows the answer", GOOD);
        press(p, "Good", GOOD);
        p.startDeck("a deck not read aloud opens on the phone", 2, "Japanese");
        press(p, "Good on the screen", GOOD);
        p.step("the phone locks", p::lock);
        press(p, "Good, which can't be done by ear", GOOD);
        press(p, "the decks, from a locked phone", DECKS);
        p.startDeck("a deck that can't start now", 2, "Japanese");
        p.startDeck("a line that isn't there", 7, "Cheese");
        p.compareWith("review/watch_only.txt");
    }

    /** Without accessibility everything goes through AnkiDroid's provider, and every deck can be reviewed. */
    @Test
    public void withoutAccessibility() {
        Phone p = phone().start(false);
        p.step("the remote opens", () -> {
            p.watch.open();
            p.watch.hello(WATCH_ROOM);
        });
        press(p, "the decks", DECKS);
        p.startDeck("a deck in letters the watch doesn't have", 2, "Japanese");
        press(p, "Good shows the answer", GOOD);
        press(p, "Good", GOOD);
        press(p, "the decks", DECKS);
        p.startDeck("an old line, with the name of another deck", 0, "Spanish");
        press(p, "Good", GOOD);
        p.compareWith("review/without_accessibility.txt");
    }

    /** A grade held back for Undo isn't lost when the watch app is closed. */
    @Test
    public void closingWithAGradeHeldBack() {
        Phone p = phone().start(true);
        p.step("the remote opens", p.watch::open);
        press(p, "the decks", DECKS);
        p.startDeck("a deck", 0, "Teapots");
        press(p, "Good shows the answer", GOOD);
        press(p, "Good, held back for Undo", GOOD);
        p.step("Back on the watch", p.watch::close);
        p.compareWith("review/closing_with_a_grade_held_back.txt");
    }
}
