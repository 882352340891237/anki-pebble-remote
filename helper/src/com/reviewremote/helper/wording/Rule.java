package com.reviewremote.helper.wording;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * One of "My rules": a sign on a card, and what to do with it. Kept and copied as a line of text,
 * such as "Question, language decks: () = dissimilar word", because people get their rules from a
 * chatbot and paste them, and can read and change them by hand.
 */
public final class Rule {
    /** What to do with a sign. The name is how it is written in a rule, which is also how rules are saved. */
    public enum Action {
        /** Say the words with the question only. The answer keeps what * stands for. */
        QUESTION("question"),
        /** The same, but the answer keeps nothing. */
        HINT("hint"),
        BOTH_SIDES("both sides"),
        /** Stress what * stands for. */
        STRESS("stress"),
        /** Leave all of it out. */
        SKIP("skip");

        private final String text;

        Action(String text) {
            this.text = text;
        }

        private static Action of(String text) {
            for (Action action : values()) if (action.text.equals(text)) return action;
            return null;
        }
    }

    private static final String OFF = "off", LANGUAGE_DECKS = "language decks";

    /** A meaning in brackets among others that aren't. Stressing it is worked out from the whole list (see {@link StressedMeanings}). */
    public static final String MEANING_IN_BRACKETS = "(*)";

    /** What the app starts with. Plain examples of what people mark on vocabulary cards. */
    static final String DEFAULTS = "Question, language decks: () = dissimilar word\n"
            + "Question, language decks: )*( = *, not quite similar\n"
            + "Question, language decks: (*( = *, different ending\n"
            + "Question, language decks: )*) = *, different start\n"
            + "Question, language decks: (careful) = be careful!\n"
            + "Question, language decks: (watch out) = watch out!\n"
            + "Stress: (*)";

    public String sign = "", words = "";
    public Action action = Action.QUESTION;
    public boolean isOn = true;
    /** Only in decks named after a language. Elsewhere "()" can be part of the text, as in "print()". */
    public boolean languageDecksOnly;

    Pattern pattern;
    /** Its brackets don't belong together, as in ")*(". */
    boolean isUneven;

    public Rule() {
    }

    /** One like another, for a different sign and words. */
    public Rule(String sign, String words, Rule like) {
        this.sign = sign;
        this.words = words;
        action = like.action;
        isOn = like.isOn;
        languageDecksOnly = like.languageDecksOnly;
    }

    public boolean hasWords() {
        return action != Action.STRESS && action != Action.SKIP;
    }

    /** Whether there is something to look for: more than a *, and only one of those. */
    public static boolean isSign(String text) {
        return !text.replace("*", "").trim().isEmpty() && text.indexOf('*') == text.lastIndexOf('*') && text.indexOf('\n') < 0;
    }

    /** Reads one line, or returns null if it isn't a rule. "() = nothing similar" alone is for the question. */
    public static Rule parse(String line) {
        Rule rule = new Rule();
        String rest = line.trim();
        int colon = rest.indexOf(": ");
        if (colon > 0 && rule.readOptions(rest.substring(0, colon))) rest = rest.substring(colon + 2).trim();
        // "Question, some decks: ..." means a rule, but not one this app has.
        else if (colon > 0 && rest.substring(0, colon).matches("(?i)(off, ?)?(question|hint|both sides|stress|skip)( [\\p{L} ]+)?(,.*)?")) return null;
        if (rule.hasWords()) {
            int equals = rest.indexOf(" = ");
            if (equals < 0) return null;
            rule.words = rest.substring(equals + 3).trim();
            rest = rest.substring(0, equals);
        }
        rule.sign = rest.trim();
        if (!isSign(rule.sign)) return null;
        rule.compile();
        return rule;
    }

    /** Reads what is before the colon. Returns false, and changes nothing, if that is part of the sign. */
    private boolean readOptions(String list) {
        Action found = null;
        boolean isOn = true, languageDecksOnly = false;
        for (String option : list.toLowerCase(Locale.ROOT).split(",")) {
            option = option.trim().replaceFirst(" (only|it)$", "");
            if (option.equals(OFF)) {
                isOn = false;
            } else if (option.equals(LANGUAGE_DECKS)) {
                languageDecksOnly = true;
            } else {
                if (found != null || Action.of(option) == null) return false;
                found = Action.of(option);
            }
        }
        if (found != null) action = found;
        this.isOn = isOn;
        this.languageDecksOnly = languageDecksOnly;
        return true;
    }

    @Override
    public String toString() {
        String options = (isOn ? "" : OFF + ", ") + action.text + (languageDecksOnly ? ", " + LANGUAGE_DECKS : "");
        return options.substring(0, 1).toUpperCase(Locale.ROOT) + options.substring(1) + ": " + sign + (hasWords() ? " = " + words : "");
    }

    /** The rules in a text, one per line. Lines that aren't rules go to wrong, unless that is null. */
    public static List<Rule> parseAll(String text, List<String> wrong) {
        List<Rule> all = new ArrayList<>();
        for (String line : text.split("\n")) {
            if (line.trim().isEmpty()) continue;
            Rule rule = parse(line);
            if (rule != null) all.add(rule);
            else if (wrong != null) wrong.add(line.trim());
        }
        return all;
    }

    /** The rules as a text, one per line. */
    public static String format(List<Rule> all) {
        StringBuilder text = new StringBuilder();
        for (Rule rule : all) text.append(text.length() == 0 ? "" : "\n").append(rule);
        return text.toString();
    }

    /** Adds rules to a list. One for a sign that is there already takes its place. */
    public static List<Rule> merged(List<Rule> all, List<Rule> more) {
        List<Rule> out = new ArrayList<>(all);
        for (Rule rule : more) {
            int i = 0;
            while (i < out.size() && !out.get(i).sign.equals(rule.sign)) i++;
            if (i < out.size()) out.set(i, rule);
            else out.add(rule);
        }
        return out;
    }

    /**
     * The rules before anything was changed. The words are English, so they are off for a user whose
     * own language is another.
     */
    public static List<Rule> defaults(boolean homeIsEnglish) {
        List<Rule> all = parseAll(DEFAULTS, null);
        if (!homeIsEnglish) for (Rule rule : all) if (rule.hasWords()) rule.isOn = false;
        return all;
    }

    /** The settings of version 0.28 and before as rules: My shorthand, and the two about brackets. */
    public static List<Rule> fromOldSettings(boolean homeIsEnglish, String shorthand, boolean emptyBrackets, boolean stress) {
        List<Rule> all = defaults(homeIsEnglish);
        for (Rule rule : all) {
            if (rule.sign.equals("()") && !emptyBrackets || rule.action == Action.STRESS && !stress) rule.isOn = false;
        }
        return merged(all, parseAll(shorthand, null));
    }

    /** Makes the pattern that finds the sign, with what * stands for as its group. */
    private void compile() {
        StringBuilder regex = new StringBuilder();
        int open = 0;
        for (int c, i = 0; i < sign.length(); i += Character.charCount(c)) {
            c = sign.codePointAt(i);
            if (c == '(' || c == '[') open++;
            if ((c == ')' || c == ']') && --open < 0) isUneven = true;
            // "(careful)" is also "(careful!!!)"
            if ((c == ')' || c == ']') && i > 0 && Character.isLetterOrDigit(sign.codePointBefore(i))) regex.append("[\\s!.]*");
            // At the end of the sign, * is all the text up to the next meaning.
            if (c == '*') regex.append(i == 0 || i == sign.length() - 1 ? "([^()\\[\\],;/]{1,60})" : "([^()\\[\\]]{1,60}?)");
            else if (c == ' ') regex.append("\\s+");
            else if (Character.isLetterOrDigit(c)) regex.appendCodePoint(c);
            else regex.append("\\s*\\").appendCodePoint(c).append(c == '(' || c == ')' ? "+" : "").append("\\s*");
        }
        if (open != 0) isUneven = true;
        // Not after a letter, a digit or a full stop: "1) house 2) home" has no signs.
        String start = isUneven || Character.isLetterOrDigit(sign.codePointAt(0)) ? "(?<![\\p{L}\\p{N}" + (isUneven ? "." : "") + "])" : "";
        String end = Character.isLetterOrDigit(sign.codePointBefore(sign.length())) ? "(?![\\p{L}\\p{N}])" : "";
        // "()" must not become "(+)+": brackets that belong together are matched one by one.
        String middle = isUneven ? regex.toString() : regex.toString().replace("(+", "(").replace(")+", ")");
        pattern = Pattern.compile((sign.matches(".*[()\\[\\]].*") ? "(?i)" : "") + start + (sign.indexOf('*') < 0 ? "()" : "") + middle + end);
    }

    /** Whether the sign is a word or words in brackets, such as "(careful)". */
    boolean isNote() {
        return sign.matches("[(\\[][^()\\[\\]*]*\\p{L}[^()\\[\\]*]*[)\\]]");
    }
}
