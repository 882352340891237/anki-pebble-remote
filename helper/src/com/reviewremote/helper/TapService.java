package com.reviewremote.helper;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.List;
import java.util.Locale;

/**
 * "Tap mode", the way that needs no Shizuku: an accessibility service that presses AnkiDroid's own
 * on-screen buttons ("Show answer", "Again", "Hard", "Good", "Easy", "Undo").
 *
 * Which button to press comes from the input's label (see Inputs), so the same mapping screen works
 * for both modes. Like AnkiDroid's grade keys, a grade pressed while the question is showing first
 * shows the answer. Button texts are matched in English, so AnkiDroid must use English.
 */
public class TapService extends AccessibilityService {
    private static volatile TapService instance;

    public static boolean isOn() {
        return instance != null;
    }

    @Override
    protected void onServiceConnected() {
        instance = this;
    }

    @Override
    public boolean onUnbind(android.content.Intent intent) {
        instance = null;
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        instance = null;
        super.onDestroy();
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // Nothing to watch: the screen is only read when the watch sends an input.
    }

    @Override
    public void onInterrupt() {
    }

    /** Results of {@link #press}; the failures are also status codes for the watch. */
    public static final int OK = 0;
    public static final int NOT_ANKIDROID = 4;
    public static final int NOT_FOUND = 5;
    public static final int OFF = 6;

    /** Presses the AnkiDroid button named by this label. */
    public static int press(String label) {
        TapService s = instance;
        if (s == null) return OFF;
        String action = actionFor(label);
        if (action == null) return NOT_FOUND;
        AccessibilityNodeInfo root = s.getRootInActiveWindow();
        if (root == null) return NOT_ANKIDROID;
        CharSequence pkg = root.getPackageName();
        if (pkg == null || !pkg.toString().startsWith("com.ichi2.anki")) return NOT_ANKIDROID;

        boolean grade = !action.equals("Undo") && !action.equals("Show answer");
        if (grade || action.equals("Show answer")) {
            // Question side: any grade first shows the answer, like AnkiDroid's grade keys.
            if (click(root, "Show answer")) return OK;
            if (action.equals("Show answer")) return NOT_FOUND;
        }
        if (click(root, action)) return OK;
        // Toolbar icons (Undo) often have no text: look at their id, description and tooltip.
        AccessibilityNodeInfo icon = findIcon(root, action.toLowerCase(Locale.ROOT));
        if (icon != null && icon.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return OK;
        lastMiss = describeTopBar(root);
        return NOT_FOUND;
    }

    /** What the top bar held when a button wasn't found, for the helper's log. */
    public static volatile String lastMiss = "";

    /** Walks the whole screen for a clickable node whose id, description or tooltip names the word. */
    private static AccessibilityNodeInfo findIcon(AccessibilityNodeInfo n, String word) {
        if (n == null) return null;
        if (n.isVisibleToUser() && !"android.webkit.WebView".contentEquals(cls(n)) && names(n, word)) {
            AccessibilityNodeInfo c = n;
            for (int up = 0; c != null && !c.isClickable() && up < 3; up++) c = c.getParent();
            if (c != null && c.isClickable() && c.isEnabled()) return c;
        }
        if (cls(n).contains("WebView")) return null;  // never press words on the card
        for (int i = 0; i < n.getChildCount(); i++) {
            AccessibilityNodeInfo hit = findIcon(n.getChild(i), word);
            if (hit != null) return hit;
        }
        return null;
    }

    private static String cls(AccessibilityNodeInfo n) {
        CharSequence c = n.getClassName();
        return c == null ? "" : c.toString();
    }

    private static boolean names(AccessibilityNodeInfo n, String word) {
        String id = n.getViewIdResourceName();
        if (id != null && id.toLowerCase(Locale.ROOT).contains(word)) return true;
        CharSequence d = n.getContentDescription();
        if (d != null && d.toString().toLowerCase(Locale.ROOT).startsWith(word)) return true;
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            CharSequence t = n.getTooltipText();
            if (t != null && t.toString().toLowerCase(Locale.ROOT).startsWith(word)) return true;
        }
        return false;
    }

    /** Lists clickable things near the top of the screen (id / description / tooltip). */
    private static String describeTopBar(AccessibilityNodeInfo root) {
        StringBuilder sb = new StringBuilder();
        collectTop(root, sb, 0);
        return sb.length() == 0 ? "nothing clickable at the top" : sb.toString();
    }

    private static void collectTop(AccessibilityNodeInfo n, StringBuilder sb, int depth) {
        if (n == null || depth > 25 || sb.length() > 300 || cls(n).contains("WebView")) return;
        android.graphics.Rect r = new android.graphics.Rect();
        n.getBoundsInScreen(r);
        if (n.isClickable() && n.isVisibleToUser() && r.top < 400) {
            String id = n.getViewIdResourceName();
            CharSequence d = n.getContentDescription();
            CharSequence t = android.os.Build.VERSION.SDK_INT >= 28 ? n.getTooltipText() : null;
            sb.append('[').append(id == null ? "-" : id.replaceAll(".*/", ""))
              .append(' ').append(d == null ? "-" : d).append(' ').append(t == null ? "-" : t).append("] ");
        }
        for (int i = 0; i < n.getChildCount(); i++) collectTop(n.getChild(i), sb, depth + 1);
    }

    /** For the helper screen: what is in front right now. */
    public static String frontPackage() {
        TapService s = instance;
        AccessibilityNodeInfo root = s == null ? null : s.getRootInActiveWindow();
        CharSequence p = root == null ? null : root.getPackageName();
        return p == null ? "?" : p.toString();
    }

    /** Turns a watch label into the AnkiDroid button text to look for. */
    static String actionFor(String label) {
        String l = label.trim().toLowerCase(Locale.ROOT);
        if (l.startsWith("show")) return "Show answer";  // "Show" and "Show/Good"
        if (l.startsWith("again")) return "Again";
        if (l.startsWith("hard")) return "Hard";
        if (l.startsWith("good")) return "Good";
        if (l.startsWith("easy")) return "Easy";
        if (l.startsWith("undo")) return "Undo";
        return null;
    }

    /**
     * Finds a visible button whose text or description starts with the word (the grade buttons also
     * show the next interval, e.g. "Good 10m") and clicks it. Native buttons are tried first, so a
     * word on the card itself is not pressed; if AnkiDroid draws its buttons inside the card view
     * (WebView), the lowest match on screen is used, because the buttons sit below the card.
     */
    private static boolean click(AccessibilityNodeInfo root, String word) {
        List<AccessibilityNodeInfo> found = root.findAccessibilityNodeInfosByText(word);
        String w = word.toLowerCase(Locale.ROOT);
        AccessibilityNodeInfo lowestWeb = null;
        int lowestY = -1;
        android.graphics.Rect r = new android.graphics.Rect();
        for (AccessibilityNodeInfo n : found) {
            if (!n.isVisibleToUser()) continue;
            CharSequence t = n.getText() != null ? n.getText() : n.getContentDescription();
            if (t == null || !t.toString().trim().toLowerCase(Locale.ROOT).startsWith(w)) continue;
            AccessibilityNodeInfo c = n;
            for (int up = 0; c != null && !c.isClickable() && up < 4; up++) c = c.getParent();
            if (c == null || !c.isClickable() || !c.isEnabled()) continue;
            if (insideWebView(n)) {
                c.getBoundsInScreen(r);
                if (r.top > lowestY) { lowestY = r.top; lowestWeb = c; }
                continue;
            }
            if (c.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true;
        }
        return lowestWeb != null && lowestWeb.performAction(AccessibilityNodeInfo.ACTION_CLICK);
    }

    private static boolean insideWebView(AccessibilityNodeInfo n) {
        for (AccessibilityNodeInfo p = n; p != null; p = p.getParent()) {
            CharSequence cls = p.getClassName();
            if (cls != null && cls.toString().contains("WebView")) return true;
        }
        return false;
    }
}
