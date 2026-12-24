package com.reviewremote.helper.wording;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Checks DeckTree.java. Run with: make test-wording */
class DeckTreeTest {
    private static int bad;

    private static void check(boolean ok, String what) {
        if (ok) return;
        bad++;
        System.out.println("FAILED decks: " + what);
    }

    static int run() {
        List<String> all = Arrays.asList("French", "French::Food", "French::Verbs", "French::Verbs::Past", "Frenchman", "Maps");
        DeckTree t = new DeckTree(all, Collections.<String>emptySet(), Collections.<String>emptySet());
        t.set("French", true);
        check(t.isOn("French::Verbs::Past") && !t.isOn("Frenchman") && t.count("French", true) == 3, "one tick for a whole tree");
        check(t.isOn("French::New"), "decks added later");
        t.set("French::Verbs", false);
        check(t.isOn("French") && t.isOn("French::Food") && !t.isOn("French::Verbs::Past"), "untick one below");
        t.set("French::Verbs::Past", true);
        check(t.isOn("French::Verbs") && t.off.isEmpty(), "tick it again from the bottom: " + t.on + t.off);
        t.set("French", false);
        check(t.on.isEmpty() && t.off.isEmpty() && t.count("French", true) == 0, "untick all");
        t.set("French::Food", true);
        check(!t.isOn("French"), "one of two");
        t.set("French::Verbs", true);
        check(t.on.equals(Collections.singleton("French")), "all of them: " + t.on);
        check(t.below(null).equals(Arrays.asList("French", "Frenchman", "Maps"))
                && t.below("French").equals(Arrays.asList("French::Food", "French::Verbs")), "levels");
        return bad;
    }
}
