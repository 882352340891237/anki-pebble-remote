package com.reviewremote.helper;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import android.graphics.Rect;
import android.os.Build;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Finds and presses the buttons on AnkiDroid's screen. AnkiDroid has no other way for an app to work its review screen.
 *
 * As with AnkiDroid's own grade keys, a grade pressed while the question is showing first shows the answer. Buttons are
 * found by their id, or by their words in AnkiDroid's language or English (see {@link AnkiButtonNames}).
 */
final class AnkiScreen {
    /** AnkiDroid takes this long at most to show the next side. */
    private static final long NEXT_SIDE_MS = 1000, UNDO_MS = 300;
    /** A deck takes this long at most to open. Presses before that would hit the last deck's card, so they fail. */
    private static final long OPEN_DECK_MS = 5000;
    /** For a menu to open. */
    private static final long MENU_MS = 400;
    private static final String MORE_OPTIONS = "More options";

    private final AccessibilityService service;

    /** When a button was last pressed from here, so that these clicks aren't taken for a finger. */
    private volatile long lastClickAt;
    private volatile boolean onlyFlipped;
    /** What the top bar held when a button wasn't found, for the log. */
    private volatile String topBar = "";

    // AnkiDroid needs a moment after each press. A press before that would hit the last card's buttons.
    private final AtomicLong settledAt = new AtomicLong();
    /** The side that shows that it is ready, or NONE to wait for the time only. */
    private volatile Side nextSide = Side.NONE;
    /** Since when a picked deck has been opening, or 0 once AnkiDroid showed a new screen. */
    private volatile long deckOpeningSince;

    AnkiScreen(AccessibilityService service) {
        this.service = service;
    }

    /** Whether the last press only showed the answer (a grade on the question side does that). */
    boolean onlyFlipped() {
        return onlyFlipped;
    }

    long sinceLastClick() {
        return System.currentTimeMillis() - lastClickAt;
    }

    String topBar() {
        return topBar;
    }

    // ---- what is showing

    /** What AnkiDroid is showing right now, going by its buttons. */
    Side side() {
        AccessibilityNodeInfo root = service.getRootInActiveWindow();
        if (root == null || !AnkiApi.isAnkiDroid(root.getPackageName())) return Side.NONE;
        if (hasButton(root, Actions.SHOW_ANSWER)) return Side.QUESTION;
        return hasButton(root, Actions.AGAIN) && hasButton(root, Actions.GOOD) ? Side.ANSWER : Side.NONE;
    }

    private boolean hasButton(AccessibilityNodeInfo root, String name) {
        for (String id : AnkiButtonNames.ids(root.getPackageName(), name)) if (isAnyVisible(withId(root, id))) return true;
        for (String word : AnkiButtonNames.words(service, name)) {
            if (isAnyVisible(root.findAccessibilityNodeInfosByText(word))) return true;
        }
        return false;
    }

    private static List<AccessibilityNodeInfo> withId(AccessibilityNodeInfo root, String id) {
        List<AccessibilityNodeInfo> found = root.findAccessibilityNodeInfosByViewId(id);
        return found == null ? Collections.<AccessibilityNodeInfo>emptyList() : found;
    }

    private static boolean isAnyVisible(List<AccessibilityNodeInfo> nodes) {
        if (nodes == null) return false;
        for (AccessibilityNodeInfo node : nodes) if (node != null && node.isVisibleToUser()) return true;
        return false;
    }

    // ---- waiting for AnkiDroid

    /** The next press waits this long. */
    void holdPresses(long milliseconds) {
        nextSide = Side.NONE;
        settledAt.set(SystemClock.elapsedRealtime() + milliseconds);
    }

    /** A deck is opening. Until it is up, the last deck's card can still be on the screen. */
    void deckIsOpening() {
        holdPresses(2000);
        deckOpeningSince = SystemClock.elapsedRealtime();
    }

    /** AnkiDroid opened a screen: the deck's own, if one was opening. */
    void screenOpened() {
        if (deckOpeningSince == 0) return;
        deckOpeningSince = 0;
        holdPresses(500);
    }

    /** Waits until the last press is done. False if a press now could only hit the last card. */
    private boolean settle() {
        Side expected = nextSide;
        boolean isWaiting = SystemClock.elapsedRealtime() < settledAt.get();
        while (SystemClock.elapsedRealtime() < settledAt.get() && (expected == Side.NONE || side() != expected)) pause(40);
        settledAt.set(0);
        long since = deckOpeningSince;
        if (since != 0 && SystemClock.elapsedRealtime() - since < OPEN_DECK_MS) return false;
        deckOpeningSince = 0;
        // AnkiDroid is slow: the side that the last press should have ended is still up.
        return !isWaiting || expected == Side.NONE || side() != (expected == Side.ANSWER ? Side.QUESTION : Side.ANSWER);
    }

    private static void pause(long milliseconds) {
        try {
            Thread.sleep(milliseconds);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    // ---- pressing

    /** Presses the button for one of the {@link Actions}, once the last press is done. Returns a {@link Status}. */
    int press(String action) {
        if (!settle()) return Status.BUTTON_NOT_FOUND;
        onlyFlipped = false;
        int status = pressNow(action);
        if (status == Status.READY) waitAfter(action);
        return status;
    }

    private void waitAfter(String action) {
        boolean leavesCard = action.startsWith("Bury") || action.startsWith("Suspend");
        if (Actions.isScroll(action)) return;
        if (action.equals(Actions.UNDO)) {
            holdPresses(UNDO_MS);
        } else if (onlyFlipped || Actions.grade(action) != 0 || leavesCard) {
            holdPresses(NEXT_SIDE_MS);
            nextSide = onlyFlipped ? Side.ANSWER : Side.QUESTION;
        }
        // A flag, mark or replay leaves the card as it is: nothing to wait for.
    }

    private int pressNow(String action) {
        AccessibilityNodeInfo root = service.getRootInActiveWindow();
        if (action.equals(Actions.SHOW_CARD)) return Status.BUTTON_NOT_FOUND;  // no button in AnkiDroid (see ListenerService)
        if (root == null || !AnkiApi.isAnkiDroid(root.getPackageName())) return Status.NOT_ANKIDROID;
        if (Actions.isScroll(action)) return scroll(root, action.equals(Actions.SCROLL_DOWN));
        String[] menu = menuPath(action);
        if (menu != null) return pressInMenu(root, menu[0], menu[1]);

        if (!action.equals(Actions.UNDO)) {
            // Question side: any grade first shows the answer.
            onlyFlipped = clickButton(root, Actions.SHOW_ANSWER, true);
            if (onlyFlipped) return Status.READY;
            if (action.equals(Actions.SHOW_ANSWER)) return Status.BUTTON_NOT_FOUND;
        }
        if (clickButton(root, action, true) || clickIcon(root, action)) return Status.READY;
        topBar = describeTopBar(root);
        if (!action.equals(Actions.UNDO)) return Status.BUTTON_NOT_FOUND;
        // Greyed out on the top bar: nothing to undo. Hidden: it may be in the ⋮ menu.
        return hasDisabled(root, "undo") ? Status.NOTHING_TO_UNDO : pressInMenu(root, Actions.UNDO, null);
    }

    /**
     * Actions that live in AnkiDroid's toolbar or its ⋮ menu: {menu item, submenu it may be in}. Matching is by the
     * start of the item's text, e.g. "Replay" also matches "Replay audio".
     */
    static String[] menuPath(String action) {
        switch (action) {
            case Actions.REPLAY: return new String[] {"Replay", null};
            case Actions.BURY_CARD: return new String[] {"Bury card", "Bury"};
            case Actions.BURY_NOTE: return new String[] {"Bury note", "Bury"};
            case Actions.SUSPEND_CARD: return new String[] {"Suspend card", "Suspend"};
            case Actions.SUSPEND_NOTE: return new String[] {"Suspend note", "Suspend"};
            case Actions.MARK_NOTE: return new String[] {"Mark note", null};
            case Actions.RED_FLAG: return new String[] {"Red", "Flag"};
            case Actions.ORANGE_FLAG: return new String[] {"Orange", "Flag"};
            case Actions.GREEN_FLAG: return new String[] {"Green", "Flag"};
            case Actions.BLUE_FLAG: return new String[] {"Blue", "Flag"};
            default: return null;
        }
    }

    /** Presses a toolbar button, or opens the ⋮ menu (and a submenu) to reach the item. submenu can be null. */
    private int pressInMenu(AccessibilityNodeInfo root, String item, String submenu) {
        if (clickItem(item, submenu)) return Status.READY;  // already on screen (toolbar icon)
        if (!clickAnywhere(MORE_OPTIONS)) {
            topBar = describeTopBar(root);
            return Status.BUTTON_NOT_FOUND;
        }
        pause(MENU_MS);
        if (clickItem(item, submenu)) return Status.READY;
        service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK);  // close the menu we opened
        return Status.BUTTON_NOT_FOUND;
    }

    private boolean clickItem(String item, String submenu) {
        if (clickAnywhere(item)) return true;
        if (submenu == null || !clickAnywhere(submenu)) return false;
        pause(MENU_MS);
        return clickAnywhere(item);
    }

    /** Looks in every AnkiDroid window (menus are separate windows), never inside the card. */
    private boolean clickAnywhere(String name) {
        List<AccessibilityWindowInfo> windows = service.getWindows();
        for (int i = windows.size() - 1; i >= 0; i--) {  // topmost (menus) last in the list
            AccessibilityNodeInfo root = windows.get(i).getRoot();
            if (root == null || !AnkiApi.isAnkiDroid(root.getPackageName())) continue;
            if (clickButton(root, name, false) || clickIcon(root, name)) return true;
        }
        return false;
    }

    private boolean click(AccessibilityNodeInfo node) {
        lastClickAt = System.currentTimeMillis();
        return node.performAction(AccessibilityNodeInfo.ACTION_CLICK);
    }

    /** The node itself or the closest one around it that can be clicked, or null if that is off or too far up. */
    private static AccessibilityNodeInfo clickable(AccessibilityNodeInfo node, int levels) {
        for (int i = 0; node != null && !node.isClickable() && i < levels; i++) node = node.getParent();
        return node != null && node.isClickable() && node.isEnabled() ? node : null;
    }

    /** Clicks a button by its id, or else by its words. mayBeOnCard: see {@link #clickWord}. */
    private boolean clickButton(AccessibilityNodeInfo root, String name, boolean mayBeOnCard) {
        for (String id : AnkiButtonNames.ids(root.getPackageName(), name)) {
            for (AccessibilityNodeInfo node : withId(root, id)) {
                AccessibilityNodeInfo button = clickable(node, 3);
                if (button != null && button.isVisibleToUser() && click(button)) return true;
            }
        }
        for (String word : AnkiButtonNames.words(service, name)) if (clickWord(root, word, mayBeOnCard)) return true;
        return false;
    }

    /**
     * Finds a visible button whose text or description starts with the word (the grade buttons also show the next
     * interval, e.g. "Good 10m") and clicks it. Native buttons are tried first, so a word on the card itself is not
     * pressed; if AnkiDroid draws its buttons inside the card view (WebView), the lowest match on screen is used, because
     * the buttons sit below the card.
     */
    private boolean clickWord(AccessibilityNodeInfo root, String word, boolean mayBeOnCard) {
        AccessibilityNodeInfo lowestOnCard = null;
        int lowestTop = -1;
        for (AccessibilityNodeInfo node : root.findAccessibilityNodeInfosByText(word)) {
            CharSequence label = node.getText() != null ? node.getText() : node.getContentDescription();
            if (!node.isVisibleToUser() || !startsWith(label, word)) continue;
            AccessibilityNodeInfo button = clickable(node, 4);
            if (button == null) continue;
            if (!isOnCard(node)) {
                if (click(button)) return true;
                continue;
            }
            Rect bounds = new Rect();
            button.getBoundsInScreen(bounds);
            if (bounds.top > lowestTop) {
                lowestTop = bounds.top;
                lowestOnCard = button;
            }
        }
        return mayBeOnCard && lowestOnCard != null && click(lowestOnCard);
    }

    private static boolean isOnCard(AccessibilityNodeInfo node) {
        for (AccessibilityNodeInfo around = node; around != null; around = around.getParent()) {
            if (isWebView(around)) return true;
        }
        return false;
    }

    private static boolean isWebView(AccessibilityNodeInfo node) {
        return node.getClassName() != null && node.getClassName().toString().contains("WebView");
    }

    // ---- toolbar icons, which often have no text

    /** Clicks an icon whose id, description or tooltip names the word. */
    private boolean clickIcon(AccessibilityNodeInfo root, String word) {
        AccessibilityNodeInfo icon = findIcon(root, word.toLowerCase(Locale.ROOT));
        return icon != null && click(icon);
    }

    private static AccessibilityNodeInfo findIcon(AccessibilityNodeInfo node, String word) {
        if (node == null || isWebView(node)) return null;  // never press words on the card
        if (node.isVisibleToUser() && isIconFor(node, word)) {
            AccessibilityNodeInfo button = clickable(node, 3);
            if (button != null) return button;
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo found = findIcon(node.getChild(i), word);
            if (found != null) return found;
        }
        return null;
    }

    /** True if a visible, greyed-out button is named by the word (text, id, description or tooltip). */
    private static boolean hasDisabled(AccessibilityNodeInfo node, String word) {
        if (node == null || isWebView(node)) return false;
        boolean isNamed = isIconFor(node, word) || startsWith(node.getText(), word);
        if (isNamed && node.isVisibleToUser() && !node.isEnabled()) return true;
        for (int i = 0; i < node.getChildCount(); i++) if (hasDisabled(node.getChild(i), word)) return true;
        return false;
    }

    private static boolean isIconFor(AccessibilityNodeInfo node, String word) {
        String id = node.getViewIdResourceName();
        return id != null && idHasWord(id, word) || startsWith(node.getContentDescription(), word) || startsWith(tooltip(node), word);
    }

    private static CharSequence tooltip(AccessibilityNodeInfo node) {
        return Build.VERSION.SDK_INT >= 28 ? node.getTooltipText() : null;
    }

    /** Whether a label begins with these words (in lower case). Whole words: "red" isn't "Redo". */
    static boolean startsWith(CharSequence label, String words) {
        if (label == null) return false;
        String text = label.toString().trim().toLowerCase(Locale.ROOT);
        if (!text.startsWith(words)) return false;
        String rest = text.substring(words.length());
        return rest.isEmpty() || !Character.isLetter(rest.charAt(0)) || rest.equals("s");
    }

    /** Whether the word is one of those in a view's id, such as "undo" in "id/action_undo" or "id/undoButton". */
    static boolean idHasWord(String id, String word) {
        String words = id.substring(id.lastIndexOf('/') + 1).replaceAll("(?<=[a-z])(?=[A-Z])", "_").toLowerCase(Locale.ROOT);
        return Arrays.asList(words.split("[^a-z]+")).contains(word);
    }

    /** Lists clickable things near the top of the screen (id / description / tooltip), for the log. */
    private static String describeTopBar(AccessibilityNodeInfo root) {
        StringBuilder out = new StringBuilder();
        describeTopBar(root, out, 0);
        return out.length() == 0 ? "nothing clickable at the top" : out.toString();
    }

    private static void describeTopBar(AccessibilityNodeInfo node, StringBuilder out, int depth) {
        if (node == null || depth > 25 || out.length() > 300 || isWebView(node)) return;
        Rect bounds = new Rect();
        node.getBoundsInScreen(bounds);
        if (node.isClickable() && node.isVisibleToUser() && bounds.top < 400) {
            String id = node.getViewIdResourceName();
            CharSequence description = node.getContentDescription(), tooltip = tooltip(node);
            out.append('[').append(id == null ? "-" : id.replaceAll(".*/", "")).append(' ').append(description == null ? "-" : description)
                    .append(' ').append(tooltip == null ? "-" : tooltip).append("] ");
        }
        for (int i = 0; i < node.getChildCount(); i++) describeTopBar(node.getChild(i), out, depth + 1);
    }

    // ---- scrolling

    /**
     * Scrolls a long card a step. Uses the card's own accessibility scroll first; if the card won't take it, drags a
     * finger a quarter of the screen up or down over the middle of the screen.
     */
    private int scroll(AccessibilityNodeInfo root, boolean down) {
        AccessibilityNodeInfo card = findScrollable(root);
        lastClickAt = System.currentTimeMillis();
        if (card != null && card.performAction(down ? AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                : AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)) return Status.READY;
        DisplayMetrics screen = service.getResources().getDisplayMetrics();
        // A slow, short drag scrolls; a fast one could count as one of AnkiDroid's swipe gestures.
        float x = screen.widthPixels / 2f, middle = screen.heightPixels * 0.45f, half = screen.heightPixels / 8f;
        Path path = new Path();
        path.moveTo(x, down ? middle + half : middle - half);  // finger moves up to scroll down
        path.lineTo(x, down ? middle - half : middle + half);
        GestureDescription drag = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(path, 0, 700)).build();
        return service.dispatchGesture(drag, null, null) ? Status.READY : Status.BUTTON_NOT_FOUND;
    }

    /** The card's scrollable view, inside the WebView, or the WebView itself. Null if there is none. */
    private static AccessibilityNodeInfo findScrollable(AccessibilityNodeInfo node) {
        if (node == null) return null;
        if (isWebView(node)) {
            AccessibilityNodeInfo inner = firstScrollable(node);
            return inner != null ? inner : node;
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo found = findScrollable(node.getChild(i));
            if (found != null) return found;
        }
        return null;
    }

    private static AccessibilityNodeInfo firstScrollable(AccessibilityNodeInfo node) {
        if (node == null || node.isScrollable()) return node;
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo found = firstScrollable(node.getChild(i));
            if (found != null) return found;
        }
        return null;
    }
}
