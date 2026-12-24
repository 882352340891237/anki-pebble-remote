package com.reviewremote.tests;

import android.content.Context;
import android.content.SharedPreferences;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;

import java.util.Arrays;
import java.util.HashSet;

/**
 * Settings that an earlier version of the app left on the phone must keep their meaning: the names and values here
 * are what is stored on people's phones, so they never change. The result, as the watch and the first
 * screen show it, is compared with expected/upgrade/.
 */
@RunWith(FreshProcessRunner.class)
@Config(sdk = 34, shadows = {FakeSpeech.class, FakeWindow.class})
public class UpgradeTest {
    private Phone phone;

    private SharedPreferences.Editor stored() {
        phone = new Phone(
                new FakeAnkiDroid.Deck(100, "Moon facts", true).card(1, "What is the moon made of?", "()cheese() (Mond)"),
                new FakeAnkiDroid.Deck(200, "German::Kitchen", false).card(2, "der Kochlöffel [holz]", "wooden spoon (big)"));
        return phone.settings();
    }

    /** All settings of phone 0.29.0, the first version in the Pebble store, most of them set to something other than usual. */
    @Test
    public void fromTheStoreVersion() {
        stored().putString("in0", "Again").putString("in1", "Good").putString("in2", "").putString("in3", "Voice on/off")
                .putString("in6", "Show card").putString("in11", "Replay").putString("in12", "Bury note")
                .putInt("vibes", 5).putInt("vibe_level", 2).putInt("display", 8 | 64 | 128).putInt("scroll_mode", 2)
                .putInt("start_where", 1).putBoolean("unlock_keeps", false).putBoolean("undo_rereads", false)
                .putInt("open_when", 3).putInt("close_after", 120).putInt("idle_close", 300)
                .putString("home", "de").putString("voice_de", "de-de-x-nfh-local").putBoolean("say_actions", false)
                .putBoolean("own_voice", false).putInt("lead_ms", 1000).putBoolean("say_the", false)
                .putInt("car", 2).putBoolean("car_v26", true).putBoolean("car_wide", true)
                .putString("rules", "Both sides: [*] = made of *\nOff, question, language decks: () = nothing like it\nSkip: (big)").putBoolean("pocket", true).putBoolean("muted", false).putBoolean("aloud", true)
                .commit();
        phone.app.getSharedPreferences("start", Context.MODE_PRIVATE).edit().putLong("deck", 200).putString("list", "100,200").commit();
        decks("German");
        result("store_0.29.0");
    }

    /** Names and numbers that older versions used, each since replaced by something else. */
    @Test
    public void fromTheOldestVersions() {
        stored().putString("in0", "10:0:Good").putInt("display", 5).putBoolean("auto_open", false).putBoolean("close_with_anki", false)
                .putInt("lead", 2).putInt("car", 1).putString("shorthand", "() = completely different").putBoolean("empty_brackets", false)
                .putInt("brackets", 2).commit();
        decks("Moon facts");
        result("oldest");
    }

    @Test
    public void closingFrom027() {
        stored().putInt("close_when", 1).putInt("car", 3).commit();
        decks("Moon facts");
        result("closing_0.27");
    }

    private void decks(String... aloud) {
        phone.app.getSharedPreferences("decks", Context.MODE_PRIVATE).edit().putStringSet("decks", new HashSet<>(Arrays.asList(aloud)))
                .putStringSet("off", new HashSet<>()).putStringSet("watch", new HashSet<>(Arrays.asList("Moon facts")))
                .putStringSet("watch_off", new HashSet<>()).commit();
    }

    private void result(String name) {
        phone.start(true);
        phone.step("what the watch is told", () -> {
            phone.watch.open();
            phone.watch.input(16);
        });
        for (String[] taps : new String[][] {{}, {"Opening and closing"}, {"Android Auto"}, {"Reading aloud"},
                {"Reading aloud", "Wording"}, {"Reading aloud", "Wording", "My rules"}}) {
            phone.transcript.begin("screen " + String.join(" > ", taps));
            for (String line : ScreensTest.text(ScreensTest.open(phone.app, taps)).split("\n")) {
                phone.transcript.add("shows", line.replaceAll("Version [0-9.]+", "Version ..."));
            }
        }
        phone.step("the phone locks", phone::lock);
        phone.startDeck("moon", 0, "");
        phone.step("the answer", () -> phone.watch.input(phone.app.getSharedPreferences("mapping", 0).contains("rules") ? 1 : 0));
        phone.startDeck("kitchen", 1, "");
        phone.compareWith("upgrade/" + name + ".txt");
    }
}
