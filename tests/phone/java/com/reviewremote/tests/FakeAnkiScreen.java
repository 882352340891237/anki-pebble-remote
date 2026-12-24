package com.reviewremote.tests;

import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import com.reviewremote.helper.TapService;

import org.robolectric.Shadows;
import org.robolectric.util.ReflectionHelpers;
import org.robolectric.util.ReflectionHelpers.ClassParameter;

import java.util.ArrayList;
import java.util.List;

/**
 * The app's accessibility service, with a made-up AnkiDroid on the phone's screen. Like the real one it needs a
 * moment for each step, and ignores what is pressed meanwhile.
 */
public class FakeAnkiScreen extends TapService {
    static final String HOME = "DeckPicker", REVIEW = "Reviewer", OTHER_APP = "";

    static Transcript transcript;
    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile String screen = OTHER_APP;
    private volatile boolean answer;
    private volatile String menu;
    private volatile boolean busy;
    /** How long AnkiDroid takes to do what a button says, and to open a deck. */
    volatile int sideMs = 250, deckMs = 700;
    volatile boolean covered;

    static FakeAnkiScreen connect(Context app) {
        FakeAnkiScreen s = new FakeAnkiScreen();
        FakeWindow.screen = s;
        ReflectionHelpers.callInstanceMethod(ContextWrapper.class, s, "attachBaseContext", ClassParameter.from(Context.class, app));
        ReflectionHelpers.callInstanceMethod(TapService.class, s, "onServiceConnected");
        return s;
    }

    /** Shows another screen, as a finger would. */
    void go(String to) {
        screen = to;
        answer = false;
        menu = null;
        if (!to.equals(OTHER_APP)) event(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED, "com.ichi2.anki." + to, null);
    }

    void finger(String button) {
        event(AccessibilityEvent.TYPE_VIEW_CLICKED, "android.widget.Button", button);
        press(button, "finger");
    }

    private void event(int type, String cls, String text) {
        AccessibilityEvent e = AccessibilityEvent.obtain(type);
        e.setPackageName("com.ichi2.anki");
        e.setClassName(cls);
        if (text != null) e.getText().add(text);
        onAccessibilityEvent(e);
    }

    private boolean press(String button, String by) {
        if (busy) {
            transcript.add("AnkiDroid", "too busy for " + button);
            return true;
        }
        busy = true;
        main.postDelayed(() -> {
            busy = false;
            String was = menu;
            menu = null;
            switch (button) {
                case "Show answer": answer = true; break;
                case "Undo": if (FakeAnkiDroid.undo()) answer = false; break;
                case "More options": menu = ""; break;
                case "Bury": case "Flag": menu = button; break;
                case "Bury card": FakeAnkiDroid.drop("buried", by); answer = false; break;
                case "Red": transcript.add("AnkiDroid", FakeAnkiDroid.top() + " red flag (" + by + ")"); break;
                case "Replay audio": transcript.add("AnkiDroid", "replays (" + by + ")"); break;
                default:
                    for (int i = 1; i < 5; i++) {
                        if (!button.startsWith(FakeAnkiDroid.GRADES[i])) continue;
                        FakeAnkiDroid.grade(i, by);
                        answer = false;
                    }
            }
            if (FakeAnkiDroid.top() == null) go(HOME);
            else event(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED, "android.widget.FrameLayout", null);
        }, sideMs);
        return true;
    }

    @Override
    public void startActivity(Intent intent) {
        long deck = intent.getLongExtra("EXTRA_DECK_ID", 0);
        transcript.add("phone", "opens " + intent.getComponent().getShortClassName() + " for deck " + deck);
        main.postDelayed(() -> {
            FakeAnkiDroid.open(deck, "screen");
            go(REVIEW);
        }, deckMs);
    }

    // ---- What accessibility services see

    @Override
    public AccessibilityNodeInfo getRootInActiveWindow() {
        return screen.equals(OTHER_APP) ? new Node("com.example.game", null, null) : root();
    }

    private Node root() {
        Node root = new Node("com.ichi2.anki", null, null);
        if (!screen.equals(REVIEW)) return root;
        if (menu != null) {
            for (String item : menu.isEmpty() ? new String[] {"Replay audio", "Bury", "Flag"}
                    : menu.equals("Bury") ? new String[] {"Bury card", "Bury note"} : new String[] {"Red", "Orange"}) root.add(item, null);
            return root;
        }
        root.add(null, "Undo");
        root.add(null, "More options");
        if (!answer) root.add("Show answer", null);
        else for (String grade : new String[] {"Again 1m", "Hard 6m", "Good 10m", "Easy 4d"}) root.add(grade, null);
        return root;
    }

    @Override
    public List<AccessibilityWindowInfo> getWindows() {
        List<AccessibilityWindowInfo> out = new ArrayList<>();
        if (covered) return out;
        AccessibilityWindowInfo w = AccessibilityWindowInfo.obtain();
        Shadows.shadowOf(w).setType(AccessibilityWindowInfo.TYPE_APPLICATION);
        out.add(w);
        return out;
    }

    private final class Node extends AccessibilityNodeInfo {
        private final String app;
        private final String text;
        private final String description;
        private final List<Node> children = new ArrayList<>();

        Node(String app, String text, String description) {
            this.app = app;
            this.text = text;
            this.description = description;
        }

        void add(String text, String description) {
            children.add(new Node(app, text, description));
        }

        @Override
        public boolean performAction(int action) {
            return press(text == null ? description : text, "watch");
        }

        @Override
        public List<AccessibilityNodeInfo> findAccessibilityNodeInfosByText(String words) {
            List<AccessibilityNodeInfo> out = new ArrayList<>();
            for (Node n : children) {
                if ((n.text == null ? n.description : n.text).toLowerCase().contains(words.toLowerCase())) out.add(n);
            }
            return out;
        }

        @Override
        public List<AccessibilityNodeInfo> findAccessibilityNodeInfosByViewId(String id) {
            return new ArrayList<>();
        }

        @Override
        public CharSequence getPackageName() {
            return app;
        }

        @Override
        public CharSequence getClassName() {
            return "android.widget.Button";
        }

        @Override
        public CharSequence getText() {
            return text;
        }

        @Override
        public CharSequence getContentDescription() {
            return description;
        }

        @Override
        public CharSequence getTooltipText() {
            return null;
        }

        @Override
        public String getViewIdResourceName() {
            return null;
        }

        @Override
        public boolean isClickable() {
            return text != null || description != null;
        }

        @Override
        public boolean isEnabled() {
            return true;
        }

        @Override
        public boolean isVisibleToUser() {
            return true;
        }

        @Override
        public boolean isScrollable() {
            return false;
        }

        @Override
        public void getBoundsInScreen(Rect out) {
            out.set(0, 0, 100, 100);
        }

        @Override
        public int getChildCount() {
            return children.size();
        }

        @Override
        public AccessibilityNodeInfo getChild(int index) {
            return children.get(index);
        }

        @Override
        public AccessibilityNodeInfo getParent() {
            return null;
        }
    }
}
