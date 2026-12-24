package com.reviewremote.helper;

import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.util.TypedValue;
import android.view.View;
import android.widget.EditText;

import com.reviewremote.helper.wording.Rule;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** "My rules": the list, one rule to change, and help from a chatbot. Which screen it is comes with the intent. */
public class RulesActivity extends Page {
    static final String RULES = "rules", RULE = "rule";
    /** Which rule the screen is for; none for a new one. */
    private static final String INDEX = "index";

    private String page;
    private Group list;
    private Row undo, all;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        page = String.valueOf(getIntent().getStringExtra(PAGE));
        frame(!page.equals(RULE) ? "My rules" : getIntent().hasExtra(INDEX) ? "Rule" : "New rule", true);
    }

    @Override
    void build() {
        if (page.equals(RULE)) rule();
        else rules();
    }

    @Override
    void refresh() {
        if (!page.equals(RULE)) showRules();
    }

    // ------------------------------------------------------------------ the list

    private void rules() {
        note("What the signs on your cards mean. The app starts with a few common ones: change them to suit your cards.");
        list = group(null);
        button("Add a rule", true, new Runnable() {
            @Override
            public void run() {
                open(RulesActivity.class, RULE);
            }
        });
        group("The whole list");
        undo = row("Undo the last change", null).tap(new Runnable() {
            @Override
            public void run() {
                Backup.undo(RulesActivity.this);
                showRules();
                pushToWatch();  // a paste can have changed the watch's settings
            }
        });
        all = row("", null).tap(new Runnable() {
            @Override
            public void run() {
                List<Rule> now = Settings.rules(RulesActivity.this);
                boolean on = !anyOn(now);
                for (Rule r : now) r.isOn = on;
                save(now);
            }
        });
        row("Put the starting rules back", "Rules for other signs stay").tap(new Runnable() {
            @Override
            public void run() {
                save(Rule.merged(Settings.rules(RulesActivity.this), Rule.defaults(Settings.homeLanguage(RulesActivity.this).equals("en"))));
            }
        });
        row("Copy my rules", "As text, to keep, share or change").tap(new Runnable() {
            @Override
            public void run() {
                Copying.copy(RulesActivity.this, Backup.copyRules(RulesActivity.this), "Rules copied.");
            }
        });
        paste("Paste rules", "From another phone or a chatbot");

        group("Let a chatbot write them");
        link("1. Save your cards as text", "To a file, for the decks you choose", ReadingActivity.class, ReadingActivity.CARDS);
        row("2. Copy the prompt", "Send it with the file to any chatbot").tap(new Runnable() {
            @Override
            public void run() {
                Copying.copy(RulesActivity.this, prompt(), "Prompt copied.");
            }
        });
        paste("3. Paste the answer", "You see what changes before it does");
        note("Your cards go to the chatbot you use, and its maker may keep them. This app sends nothing itself.");
    }

    private void paste(String title, String below) {
        row(title, below).tap(new Runnable() {
            @Override
            public void run() {
                Copying.paste(RulesActivity.this, new Runnable() {
                    @Override
                    public void run() {
                        showRules();
                    }
                });
            }
        });
    }

    private static boolean anyOn(List<Rule> rules) {
        for (Rule r : rules) if (r.isOn) return true;
        return false;
    }

    private void save(List<Rule> rules) {
        Backup.apply(this, rules, new ArrayList<Backup.Change>());
        showRules();
    }

    private void showRules() {
        list.removeAllViews();
        final List<Rule> rules = Settings.rules(this);
        for (int i = 0; i < rules.size(); i++) {
            final int index = i;
            final Rule r = rules.get(i);
            Row row = new Row(this, r.sign.replace("*", "word"), describe(r));
            row.tap(new Runnable() {
                @Override
                public void run() {
                    startActivity(new Intent(RulesActivity.this, RulesActivity.class).putExtra(PAGE, RULE).putExtra(INDEX, index));
                }
            });
            row.ownSwitch(r.isOn, "Use the rule for " + r.sign, new Ticked() {
                @Override
                public void ticked(boolean on) {
                    rules.get(index).isOn = on;
                    Backup.apply(RulesActivity.this, rules, new ArrayList<Backup.Change>());
                    showWhole(rules);
                }
            });
            list.add(row);
        }
        if (rules.isEmpty()) list.add(new Row(this, "No rules", "Signs are read as they are, or left out if they can't be read."));
        showWhole(rules);
    }

    private void showWhole(List<Rule> rules) {
        undo.setVisibility(Settings.undo(this).isEmpty() ? View.GONE : View.VISIBLE);
        all.setVisibility(rules.isEmpty() ? View.GONE : View.VISIBLE);
        all.title.setText(anyOn(rules) ? "Turn all off" : "Turn all on");
        ((Group) all.getParent()).shape();
    }

    /** "Says "dissimilar word" with the question, in language decks" */
    private static String describe(Rule r) {
        String decks = r.languageDecksOnly ? ", in language decks" : "", words = "\"" + r.words.replace("*", "word") + "\"";
        switch (r.action) {
            case STRESS: return (r.sign.equals(Rule.MEANING_IN_BRACKETS) ? "Stressed, if other meanings aren't in brackets" : "Stressed") + decks;
            case SKIP: return "Left out" + decks;
            case BOTH_SIDES: return words + " on both sides" + decks;
            case HINT: return words + " as a hint with the question" + decks;
            default: return words + " with the question" + decks;
        }
    }

    /** The text for a chatbot (assets/prompt.txt), with the user's language and rules in it. */
    private String prompt() {
        StringBuilder b = new StringBuilder();
        try {
            InputStream in = getAssets().open("prompt.txt");
            try {
                byte[] part = new byte[4096];
                java.io.ByteArrayOutputStream whole = new java.io.ByteArrayOutputStream();
                for (int n; (n = in.read(part)) > 0; ) whole.write(part, 0, n);
                b.append(whole.toString("UTF-8"));
            } finally {
                in.close();
            }
        } catch (IOException e) {
            throw new IllegalStateException("the prompt is missing", e);
        }
        String rules = Rule.format(Settings.rules(this));
        return b.toString().replace("{language}", new Locale(Settings.homeLanguage(this)).getDisplayLanguage(Locale.ENGLISH))
                .replace("{rules}", rules.isEmpty() ? "None yet." : rules);
    }

    // ------------------------------------------------------------------ one rule

    private EditText sign, words;
    private Rule edited;

    private void rule() {
        final List<Rule> rules = Settings.rules(this);
        final int index = getIntent().getIntExtra(INDEX, -1);
        final boolean old = index >= 0 && index < rules.size();
        edited = old ? rules.get(index) : new Rule();

        sign = field("On the card", edited.sign, "(rare)");
        note("Use * for any text: (*) is anything in brackets.");
        // In the order of Rule.Action.
        choices("What to do", new String[] {"Say something with the question\nIn the answer the sign is left out, but not the text that * stands for.",
                "Give a hint with the question\nIn the answer all of it is left out.",
                "Say something on both sides\nFor short forms", "Stress it\nThe text that * stands for", "Leave it out\nThe sign and its text"},
                edited.action.ordinal(), new Picked() {
            @Override
            public void picked(int action) {
                edited.action = Rule.Action.values()[action];
                words.setEnabled(edited.hasWords());
                words.setAlpha(edited.hasWords() ? 1 : 0.4f);
            }
        });
        words = field("Words to say", edited.words, "not used much");
        words.setEnabled(edited.hasWords());
        words.setAlpha(edited.hasWords() ? 1 : 0.4f);
        note("A * here puts that text among the words.");
        group(null);
        toggle("Only in language decks", "Decks with a language in their name", edited.languageDecksOnly, new Ticked() {
            @Override
            public void ticked(boolean on) {
                edited.languageDecksOnly = on;
            }
        });
        button("Save", true, new Runnable() {
            @Override
            public void run() {
                saveRule(rules, old ? index : -1);
            }
        });
        if (!old) return;
        button("Delete this rule", false, new Runnable() {
            @Override
            public void run() {
                rules.remove(index);
                Backup.apply(RulesActivity.this, rules, new ArrayList<Backup.Change>());
                finish();
            }
        });
    }

    private void saveRule(List<Rule> rules, int index) {
        String on = sign.getText().toString().trim(), say = words.getText().toString().trim();
        if (!Rule.isSign(on)) {
            toast(on.isEmpty() ? "Write what is on the card first." : "The sign needs something besides *, and only one *.");
            return;
        }
        if (edited.hasWords() && say.isEmpty()) {
            toast("Write the words to say, or choose Leave it out.");
            return;
        }
        Rule made = Rule.parse(new Rule(on, say, edited).toString());
        if (made == null || !made.sign.equals(on)) {
            toast("This sign can't have \" = \" in it.");
            return;
        }
        if (index >= 0) rules.remove(index);
        for (int i = rules.size() - 1; i >= 0; i--) {
            if (!rules.get(i).sign.equals(on)) continue;
            rules.remove(i);  // one rule per sign
            if (i < index) index--;
        }
        rules.add(index >= 0 ? index : rules.size(), made);
        Backup.apply(this, rules, new ArrayList<Backup.Change>());
        finish();
    }

    private EditText field(String label, String text, String hint) {
        group(label);
        EditText e = Copying.field(this, text, hint);
        e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        e.setContentDescription(label);
        add(e, 0);
        return e;
    }
}
