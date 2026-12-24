package com.reviewremote.tests;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.EditText;
import android.widget.TextView;

import com.reviewremote.helper.MainActivity;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowToast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Walks through every screen of the phone app from the first one, and taps everything on it. What is on each
 * screen, where, and what each tap changes is compared with expected/screens/.
 *
 * It knows nothing about the screens, only what Android's own views and accessibility say about them, so the
 * screens can be rebuilt without touching this. Pictures of them all go to build/phone-tests/pictures.
 */
@RunWith(FreshProcessRunner.class)
@Config(sdk = 34, shadows = FakeSpeech.class, qualifiers = "w412dp-h915dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ScreensTest {
    /** The files with settings. The "log" one is left out: it has times in it. */
    private static final String[] SETTINGS = {"mapping", "start", "decks", "languages"};
    /** Of a dialog with a long list only the first ones and the last are tapped. */
    private static final int LIST_TAPS = 4;
    private static final String SMALL_PHONE = "w320dp-h533dp-night-xhdpi";

    private Phone phone;

    /** A screen, by how it was reached: the taps, and the intent that opened it. */
    private static final class Screen {
        final String path;
        final Intent intent;

        Screen(String path, Intent intent) {
            this.path = path;
            this.intent = intent;
        }

        /** Two rules or two languages have the same screen. */
        String kind() {
            Bundle extras = intent.getExtras();
            return intent.getComponent() + (extras == null ? "" : extras.keySet() + " " + extras.get("page"));
        }
    }

    @Test
    public void ready() {
        phone = new Phone(
                new FakeAnkiDroid.Deck(100, "Dinosaurs", true).card(1, "Which one had 500 teeth?", "Nigersaurus"),
                new FakeAnkiDroid.Deck(101, "Dinosaurs::Jurassic", false).card(2, "Which one had a neck like a crane?", "Mamenchisaurus"),
                new FakeAnkiDroid.Deck(200, "German", false),
                new FakeAnkiDroid.Deck(201, "German::Kitchen", false).card(3, "der Kochlöffel (m)", "wooden spoon"),
                new FakeAnkiDroid.Deck(202, "German::Kitchen::Cheese", false).card(4, "der Käse", "cheese"),
                new FakeAnkiDroid.Deck(300, "Knots", false).card(5, "<img src=\"knot.png\">", "Bowline"));
        phone.aloud("German");
        phone.start(true);
        phone.app.getSharedPreferences("log", Context.MODE_PRIVATE).edit().putLong("heard", System.currentTimeMillis()).commit();
        walk("ready");
    }

    /** Nothing is set up yet: no permission, no accessibility service, and no word from the watch. */
    @Test
    public void nothingSetUp() {
        phone = new Phone(new FakeAnkiDroid.Deck(100, "Dinosaurs", true));
        Shadows.shadowOf(phone.app).denyPermissions(Phone.CARD_ACCESS);
        FakeWatch.install(phone.app);
        walk("nothing_set_up");
    }

    private void walk(String folder) {
        Deque<Screen> next = new ArrayDeque<>();
        next.add(new Screen("Start", new Intent(phone.app, MainActivity.class)));
        Set<String> seen = new HashSet<>();
        seen.add(next.peek().kind());
        while (!next.isEmpty()) {
            Screen screen = next.remove();
            StringBuilder out = new StringBuilder();
            Activity activity = open(screen);
            View root = activity.getWindow().getDecorView();
            describe(root, out);
            picture(root, folder + "/" + screen.path);
            int taps = targets(root).size();
            activity.finish();
            for (int i = 0; i < taps; i++) {
                for (Intent to : tap(screen, i, out)) {
                    boolean ours = to.getComponent() != null && to.getComponent().getPackageName().equals(phone.app.getPackageName());
                    String label = label(targets(open(screen).getWindow().getDecorView()).get(i));
                    Screen found = new Screen(screen.path + " > " + label, to);
                    if (ours && seen.add(found.kind())) next.add(found);
                }
            }
            smallPhone(screen, folder, out);
            Transcript.compare("screens/" + folder + "/" + fileName(screen.path) + ".txt",
                    out.toString().replaceAll("Version [0-9.]+", "Version ..."));
        }
    }

    /** The same screen in dark colours and large text, on a phone that is too small for it. */
    private void smallPhone(Screen screen, String folder, StringBuilder out) {
        String usual = RuntimeEnvironment.getQualifiers();
        RuntimeEnvironment.setQualifiers(SMALL_PHONE);
        RuntimeEnvironment.setFontScale(1.5f);
        Activity activity = open(screen);
        out.append("\n==== On a small phone, dark, with large text\n");
        describe(activity.getWindow().getDecorView(), out);
        picture(activity.getWindow().getDecorView(), folder + "/small/" + screen.path);
        RuntimeEnvironment.setFontScale(1);
        RuntimeEnvironment.setQualifiers(usual);
    }

    // ---- Tapping

    /** Taps one thing on a fresh copy of the screen. Returns the screens that it opens. */
    private List<Intent> tap(Screen screen, int target, StringBuilder out) {
        Map<String, String> before = settings();
        Activity activity = open(screen);
        String page = text(activity.getWindow().getDecorView());
        View view = targets(activity.getWindow().getDecorView()).get(target);
        out.append("\n> tap ").append(label(view)).append('\n');
        List<Intent> opened = act(activity, view, page, before, out);
        Dialog dialog = shown(activity);
        restore(before);
        if (dialog == null) return opened;
        out.append("  dialog:\n");
        StringBuilder in = new StringBuilder();
        View root = dialog.getWindow().getDecorView();
        describe(root, in);
        picture(root, "dialogs/" + screen.path + " > " + label(view));
        out.append(in.toString().replaceAll("(?m)^", "    ").trim().replaceAll("^", "    ")).append('\n');
        int count = targets(root).size();
        for (int i = 0; i < count; i++) {
            if (count > 2 * LIST_TAPS && i >= LIST_TAPS && i < count - 2) continue;
            activity = open(screen);
            targets(activity.getWindow().getDecorView()).get(target).performClick();
            settle();
            Dialog again = shown(activity);
            if (again == null) continue;
            View item = targets(again.getWindow().getDecorView()).get(i);
            out.append("  > then ").append(label(item)).append('\n');
            StringBuilder what = new StringBuilder();
            opened.addAll(act(activity, item, page, before, what));
            out.append(what.toString().replaceAll("(?m)^(?=.)", "  "));
            restore(before);
        }
        return opened;
    }

    /** Clicks, and writes down the settings, screens, notes and text that it changes. */
    private List<Intent> act(Activity activity, View view, String page, Map<String, String> before, StringBuilder out) {
        ShadowToast.reset();
        FakeSpeech.transcript = new Transcript();
        view.performClick();
        settle();
        Map<String, String> after = settings();
        Set<String> keys = new TreeSet<>(before.keySet());
        keys.addAll(after.keySet());
        for (String key : keys) {
            String was = before.get(key), is = after.get(key);
            if (was == null || !was.equals(is)) out.append("  setting ").append(key).append(": ").append(was).append(" -> ").append(is).append('\n');
        }
        List<Intent> opened = new ArrayList<>();
        for (Intent i; (i = Shadows.shadowOf(activity).getNextStartedActivity()) != null; ) {
            opened.add(i);
            boolean ours = i.getComponent() != null && i.getComponent().getPackageName().equals(phone.app.getPackageName());
            out.append("  opens ").append(ours ? "another screen" : i.getAction() + " " + (i.getData() == null ? "" : i.getData())).append('\n');
        }
        String note = ShadowToast.getTextOfLatestToast();
        if (note != null) out.append("  note: ").append(note).append('\n');
        if (activity.isFinishing()) {
            out.append("  closes the screen\n");
            return opened;
        }
        List<String> was = new ArrayList<>(Arrays.asList(page.split("\n")));
        for (String line : text(activity.getWindow().getDecorView()).split("\n")) {
            if (!was.remove(line)) out.append("  now shows ").append(line).append('\n');
        }
        for (String line : was) out.append("  no longer shows ").append(line).append('\n');
        return opened;
    }

    private static Dialog shown(Activity activity) {
        Dialog d = ShadowDialog.getLatestDialog();
        return d != null && d.isShowing() ? d : null;
    }

    /** Goes to a screen from the first one by its taps, and returns what is on it. */
    static View open(Context app, String... taps) {
        Activity activity = open(new Intent(app, MainActivity.class));
        for (String tap : taps) {
            for (View v : targets(activity.getWindow().getDecorView())) if (label(v).equals(tap)) v.performClick();
            activity = open(Shadows.shadowOf(activity).getNextStartedActivity());
        }
        return activity.getWindow().getDecorView();
    }

    private static Activity open(Screen screen) {
        return open(screen.intent);
    }

    private static Activity open(Intent intent) {
        ShadowDialog.reset();
        @SuppressWarnings("unchecked")
        Class<? extends Activity> type = (Class<? extends Activity>) classOf(intent);
        ActivityController<? extends Activity> controller = Robolectric.buildActivity(type, new Intent(intent));
        Activity activity = controller.setup().get();
        settle();
        return activity;
    }

    private static Class<?> classOf(Intent intent) {
        try {
            return Class.forName(intent.getComponent().getClassName());
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Waits for the app's own threads, and for what they put on the main one. */
    private static void settle() {
        for (int i = 0; i < 3; i++) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100));
            for (Thread t : Thread.getAllStackTraces().keySet()) {
                if (!t.getName().matches("Thread-\\d+")) continue;
                try {
                    t.join(500);
                } catch (InterruptedException e) {
                    throw new IllegalStateException(e);
                }
            }
        }
    }

    // ---- Settings

    private Map<String, String> settings() {
        Map<String, String> out = new TreeMap<>();
        for (String file : SETTINGS) {
            for (Map.Entry<String, ?> e : preferences(file).getAll().entrySet()) {
                Object value = e.getValue();
                if (value instanceof Set) value = new TreeSet<>((Set<?>) value);
                out.put(file + "/" + e.getKey(), String.valueOf(value).replace("\n", "|").replace("\t", "~"));
            }
        }
        return out;
    }

    private final Map<String, Map<String, Object>> kept = new HashMap<>();

    private SharedPreferences preferences(String file) {
        SharedPreferences p = phone.app.getSharedPreferences(file, Context.MODE_PRIVATE);
        kept.computeIfAbsent(file, f -> new HashMap<>(p.getAll()));
        return p;
    }

    private void restore(Map<String, String> before) {
        if (settings().equals(before)) return;
        for (String file : SETTINGS) {
            SharedPreferences.Editor e = preferences(file).edit().clear();
            kept.get(file).forEach((key, value) -> {
                if (value instanceof String) e.putString(key, (String) value);
                else if (value instanceof Integer) e.putInt(key, (Integer) value);
                else if (value instanceof Long) e.putLong(key, (Long) value);
                else if (value instanceof Boolean) e.putBoolean(key, (Boolean) value);
                else e.putStringSet(key, asSet(value));
            });
            e.commit();
        }
    }

    @SuppressWarnings("unchecked")
    private static Set<String> asSet(Object value) {
        return (Set<String>) value;
    }

    // ---- Looking

    private static List<View> targets(View root) {
        List<View> out = new ArrayList<>();
        collect(root, out);
        return out;
    }

    private static void collect(View v, List<View> out) {
        if (v.getVisibility() != View.VISIBLE) return;
        if (v.hasOnClickListeners()) out.add(v);
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) collect(((ViewGroup) v).getChildAt(i), out);
    }

    private static String label(View v) {
        if (v.getContentDescription() != null) return v.getContentDescription().toString();
        if (v instanceof TextView) return oneLine(((TextView) v).getText());
        if (v instanceof ViewGroup) {
            for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
                View child = ((ViewGroup) v).getChildAt(i);
                String s = child.getVisibility() == View.VISIBLE ? label(child) : "";
                if (!s.isEmpty()) return s;
            }
        }
        return "";
    }

    private static String oneLine(CharSequence s) {
        return s.toString().replace("\n", "|");
    }

    /** All words on the screen, one per line. */
    static String text(View root) {
        StringBuilder out = new StringBuilder();
        describe(root, out, false);
        return out.toString();
    }

    private static void describe(View root, StringBuilder out) {
        describe(root, out, true);
    }

    private static void describe(View v, StringBuilder out, boolean places) {
        if (v.getVisibility() != View.VISIBLE) return;
        AccessibilityNodeInfo info = v.createAccessibilityNodeInfo();
        String what = (v.hasOnClickListeners() ? "tap " : "") + (info.isCheckable() ? info.isChecked() ? "[x] " : "[ ] " : "")
                + (v instanceof EditText ? "field \"" + ((EditText) v).getHint() + "\" " : "")
                + (v instanceof TextView ? oneLine(((TextView) v).getText()) : v.getContentDescription() == null ? "" : v.getContentDescription());
        if (!what.isEmpty() && v.getAlpha() > 0) {
            if (places) {
                Rect r = new Rect();
                v.getGlobalVisibleRect(r);
                int[] at = new int[2];
                v.getLocationInWindow(at);
                out.append(String.format(Locale.ROOT, "%5d %5d %5d x %-5d", at[0], at[1], v.getWidth(), v.getHeight()));
                if (v instanceof TextView) out.append(String.format("#%08X ", ((TextView) v).getCurrentTextColor()));
            }
            out.append(what.trim()).append('\n');
        }
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) describe(((ViewGroup) v).getChildAt(i), out, places);
    }

    /** For looking at, and for comparing by hand: letters look different from one computer to the next. */
    private static void picture(View root, String name) {
        Bitmap bitmap = Bitmap.createBitmap(Math.max(1, root.getWidth()), Math.max(1, root.getHeight()), Bitmap.Config.ARGB_8888);
        root.draw(new Canvas(bitmap));
        File file = new File(System.getProperty("pictures"), fileName(name) + ".png");
        file.getParentFile().mkdirs();
        try (FileOutputStream out = new FileOutputStream(file)) {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String fileName(String path) {
        return path.replace(" > ", "-").replaceAll("[^A-Za-z0-9/-]+", "_").replaceAll("_+(?=-|/|$)", "");
    }
}
