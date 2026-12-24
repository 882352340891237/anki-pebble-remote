package com.reviewremote.tests;

import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.view.View;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import static org.junit.Assert.assertEquals;

/** All settings copied as text, and pasted on a phone that has none of them. People keep such texts, so they must go on working. */
@RunWith(FreshProcessRunner.class)
@Config(sdk = 34, shadows = {FakeSpeech.class, FakeWindow.class})
public class CopyAndPasteTest {
    private static final String[] FILES = {"mapping", "decks"};
    private final Phone phone = new Phone(new FakeAnkiDroid.Deck(100, "Moon facts", true).card(1, "What is the moon made of?", "()cheese() (Mond)"));

    @Test
    public void copyAndPaste() {
        phone.start(true);
        phone.settings().putString("in0", "Again").putString("in2", "").putString("in6", "Show card")
                .putInt("vibes", 5).putInt("vibe_level", 2).putInt("display", 1 | 8 | 64 | 128).putInt("scroll_mode", 2)
                .putInt("start_where", 0).putBoolean("unlock_keeps", false).putBoolean("undo_rereads", false)
                .putInt("open_when", 3).putInt("close_after", 300).putInt("idle_close", 120)
                .putString("home", "de").putString("voice_de", "de-de-x-nfh-local").putBoolean("say_actions", false)
                .putBoolean("own_voice", false).putInt("lead_ms", 1000).putBoolean("say_the", false)
                .putInt("car", 2).putBoolean("car_v26", true).putBoolean("car_wide", true)
                .putString("rules", "Both sides: [*] = made of *\nSkip: (big)").putBoolean("pocket", false).putBoolean("aloud", false)
                .commit();
        phone.app.getSharedPreferences("decks", Context.MODE_PRIVATE).edit().putStringSet("decks", set("Moon facts"))
                .putStringSet("off", set("Moon facts::Cheese")).putStringSet("watch", set("Teapots", "Moon facts")).commit();
        tap("Copy all settings");
        String copied = String.valueOf(clipboard().getPrimaryClip().getItemAt(0).getText());
        write("the copy", copied);
        write("the settings", stored());

        for (String file : FILES) preferences(file).edit().clear().commit();
        clipboard().setPrimaryClip(ClipData.newPlainText("", "Here you go:\n\n" + copied.replace("Buzz for presses", "BUZZ FOR PRESSES")
                .replace("[Voices]", "Buzz strength = enormous\nTeapots = 3\n\n[Voices]") + "\n\nHave fun!"));
        tap("Paste settings");
        press("Next");
        write("what will change", ScreensTest.text(ShadowDialog.getLatestDialog().getWindow().getDecorView()));
        press("Save");
        write("the settings after pasting", stored());

        tap("Copy all settings");
        assertEquals(copied, String.valueOf(clipboard().getPrimaryClip().getItemAt(0).getText()));
        phone.compareWith("copy_and_paste.txt");
    }

    private static Set<String> set(String... decks) {
        return new HashSet<>(Arrays.asList(decks));
    }

    private ClipboardManager clipboard() {
        return phone.app.getSystemService(ClipboardManager.class);
    }

    private SharedPreferences preferences(String file) {
        return phone.app.getSharedPreferences(file, Context.MODE_PRIVATE);
    }

    private void tap(String row) {
        click(ScreensTest.open(phone.app, "Setup and help"), row);
    }

    private static void press(String button) {
        Dialog dialog = ShadowDialog.getLatestDialog();
        click(dialog.getWindow().getDecorView(), button);
    }

    private static void click(View root, String label) {
        for (View view : ScreensTest.targets(root)) {
            if (!ScreensTest.label(view).equals(label)) continue;
            view.performClick();
            ScreensTest.settle();
            return;
        }
        throw new AssertionError("no " + label);
    }

    private void write(String title, String text) {
        phone.transcript.begin(title);
        for (String line : text.split("\n")) phone.transcript.add("text", line);
    }

    private String stored() {
        Map<String, String> all = new TreeMap<>();
        for (String file : FILES) {
            for (Map.Entry<String, ?> entry : preferences(file).getAll().entrySet()) {
                Object value = entry.getValue();
                if (value instanceof Set) value = new TreeSet<>((Set<?>) value);
                all.put(file + "/" + entry.getKey(), String.valueOf(value).replace("\n", "|"));
            }
        }
        StringBuilder out = new StringBuilder();
        for (Map.Entry<String, String> entry : all.entrySet()) out.append(entry.getKey()).append(" = ").append(entry.getValue()).append('\n');
        return out.toString();
    }
}
