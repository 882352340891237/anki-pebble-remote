package com.reviewremote.tests;

import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;

/**
 * For tests of whole reviews: presses on the watch go in; grades, speech and messages to the watch come out, and are
 * compared with expected/review/. All cards are made up.
 */
@RunWith(FreshProcessRunner.class)
@Config(sdk = 34, shadows = {FakeSpeech.class, FakeWindow.class})
abstract class ReviewTest {
    /** Inputs as the watch numbers them, with what they do unless it was changed. */
    protected static final int GOOD = 0, AGAIN = 1, UNDO = 2, EASY = 3, HARD = 4, VOICE = 5, TAP = 6;
    protected static final int SCROLL_DOWN = 14, DECKS = 16, CARD_ON = 17, CARD_OFF = 18, VOICE_CORNER = 19;
    protected static final int WATCH_ROOM = 184180;

    private static FakeAnkiDroid.Deck teapots() {
        return new FakeAnkiDroid.Deck(100, "Teapots", false)
                .card(1, "Where does a teapot sleep?", "In a cosy")
                .card(2, "How many lids has a teapot? <img src=\"lid.png\">", "One <i>(two if it is posh)</i>")
                .card(3, "Is it <b>short</b> and stout?", "Yes")
                .card(4, "Which end do you pour from?", "The spout");
    }

    private static FakeAnkiDroid.Deck spanish() {
        return new FakeAnkiDroid.Deck(200, "Spanish::Animals", true)
                .card(21, "the hedgehog [sound:hedgehog.mp3]", "el erizo [anki:play:a:0]")
                .card(new FakeAnkiDroid.Card(22, 1, 2, "el pulpo<br>[[type:Back]]", "[[type:Back]]", "el pulpo\u001fthe octopus\u001f"))
                .card(23, "the snail", "el caracol [sound:snail.mp3]")
                .card(24, "the llama's hat", "el sombrero de la llama");
    }

    protected static Phone phone() {
        Phone p = new Phone(teapots(), spanish(), new FakeAnkiDroid.Deck(300, "Knots", false),
                new FakeAnkiDroid.Deck(400, "Japanese", true).card(41, "たこ", "octopus"));
        p.aloud("Teapots", "Spanish");
        return p;
    }

    protected static void press(Phone p, String what, int input) {
        p.step(what, () -> p.watch.input(input));
    }
}
