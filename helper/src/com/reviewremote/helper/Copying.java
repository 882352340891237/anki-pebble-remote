package com.reviewremote.helper;

import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.reviewremote.helper.wording.PastedText;
import com.reviewremote.helper.wording.Rule;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Copies settings as text, and pastes them after showing what would change. */
final class Copying {
    private Copying() {}

    static void copy(Page p, String text, String done) {
        ((ClipboardManager) p.getSystemService(Context.CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Hands-free Review", text));
        p.toast(done);
    }

    /** Asks for the text, with what was copied last already in it. */
    static void paste(final Page p, final Runnable after) {
        String copied = "";
        try {
            ClipData clip = ((ClipboardManager) p.getSystemService(Context.CLIPBOARD_SERVICE)).getPrimaryClip();
            if (clip != null && clip.getItemCount() > 0) copied = String.valueOf(clip.getItemAt(0).coerceToText(p));
        } catch (RuntimeException e) {
            // nothing copied that can be read
        }
        final EditText text = field(p, copied, "Hands-free Review settings\n\n[Rules]\n\u2026");
        text.setMinLines(6);
        text.setMaxLines(12);
        text.setGravity(Gravity.TOP | Gravity.START);
        text.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        text.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        FrameLayout box = new FrameLayout(p);
        box.setPadding(p.dp(24), 0, p.dp(24), p.dp(8));
        box.addView(text);
        final Dialog[] d = new Dialog[1];
        d[0] = p.ask("Paste", "Text around the settings doesn't matter.", box, "Cancel", "Next", true, new Runnable() {
            @Override
            public void run() {
                d[0].dismiss();
                show(p, new PastedText(text.getText().toString()), after);
            }
        });
    }

    /** Says what would change, and does it once agreed. */
    private static void show(final Page p, final PastedText t, final Runnable after) {
        final List<Rule> now = Settings.rules(p);
        final List<Backup.Change> changes = Backup.changes(p, t);
        final boolean rules = t.rules != null && !t.rules.isEmpty();
        // A copy of everything is meant to take the place of what is here.
        final boolean[] replace = {t.values.containsKey(PastedText.Section.DECKS)};
        LinearLayout box = new LinearLayout(p);
        box.setOrientation(LinearLayout.VERTICAL);
        final TextView what = new TextView(p);
        what.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        what.setTextColor(p.getColor(R.color.quiet));
        what.setLineSpacing(0, 1.2f);
        what.setPadding(p.dp(24), 0, p.dp(24), p.dp(8));
        what.setTextIsSelectable(true);
        if (rules && !now.isEmpty()) {
            final Group g = new Group(p);
            g.setPadding(p.dp(16), 0, p.dp(16), p.dp(16));
            final Row add = new Row(p, "Add to my rules", null), instead = new Row(p, "Replace my rules", null);
            for (final Row r : new Row[] {add, instead}) {
                r.choice(replace[0] == (r == instead));
                g.add(r);
                r.tap(new Runnable() {
                    @Override
                    public void run() {
                        replace[0] = r == instead;
                        add.choice(r == add);
                        instead.choice(r == instead);
                        g.shape();
                        what.setText(describe(now, wanted(now, t, replace[0]), changes, t.wrong));
                    }
                });
            }
            box.addView(g);
        }
        what.setText(describe(now, wanted(now, t, replace[0]), changes, t.wrong));
        box.addView(what);
        final boolean any = rules || !changes.isEmpty();
        p.ask(any ? "What will change" : "Nothing to change", null, box, any ? "Cancel" : "Close", any ? "Save" : null, false, new Runnable() {
            @Override
            public void run() {
                List<Rule> to = wanted(now, t, replace[0]);
                if (!rules || Rule.format(to).equals(Rule.format(now))) to = null;
                if (to != null || !changes.isEmpty()) Backup.apply(p, to, changes);
                p.pushToWatch();
                p.toast("Saved. You can undo it under My rules.");
                after.run();
            }
        });
    }

    private static List<Rule> wanted(List<Rule> now, PastedText t, boolean replace) {
        return t.rules == null || t.rules.isEmpty() ? now : replace ? Rule.merged(new java.util.ArrayList<Rule>(), t.rules) : Rule.merged(now, t.rules);
    }

    private static String describe(List<Rule> from, List<Rule> to, List<Backup.Change> changes, List<String> wrong) {
        StringBuilder b = new StringBuilder();
        Map<String, String> old = new HashMap<>();
        Set<String> kept = new HashSet<>();
        for (Rule r : from) old.put(r.sign, r.toString());
        for (Rule r : to) {
            String was = old.get(r.sign);
            kept.add(r.sign);
            if (was == null) b.append("New: ").append(r).append("\n");
            else if (!was.equals(r.toString())) b.append("Changed: ").append(r).append("\n    was: ").append(was).append("\n");
        }
        for (Rule r : from) if (!kept.contains(r.sign)) b.append("Removed: ").append(r).append("\n");
        for (Backup.Change c : changes) {
            boolean decks = c.section == PastedText.Section.DECKS;
            b.append(c.name).append(": ").append(decks ? count(c.from) + " \u2192 " + count(c.to) : c.from + " \u2192 " + c.to).append("\n");
        }
        if (b.length() == 0) b.append("Everything in it is the same here already.\n");
        if (!wrong.isEmpty()) {
            b.append("\nCouldn't be read, and is left out:\n");
            for (int i = 0; i < wrong.size() && i < 12; i++) b.append("\u2022 ").append(wrong.get(i)).append("\n");
            if (wrong.size() > 12) b.append("and ").append(wrong.size() - 12).append(" more lines\n");
        }
        return b.toString().trim();
    }

    private static String count(String decks) {
        int n = decks.isEmpty() ? 0 : decks.split("\n").length;
        return n == 1 ? "1 deck" : n + " decks";
    }

    static EditText field(Page p, String text, String hint) {
        EditText e = new EditText(p);
        e.setText(text);
        e.setHint(hint);
        e.setTextColor(p.getColor(R.color.text));
        e.setHintTextColor(p.getColor(R.color.outline));
        Segment back = new Segment(p.getColor(R.color.row));
        back.corners(p.dp(12), p.dp(12), p.dp(12), p.dp(12), p.dp(12));
        e.setBackground(back);
        e.setPadding(p.dp(16), p.dp(12), p.dp(16), p.dp(12));
        return e;
    }
}
