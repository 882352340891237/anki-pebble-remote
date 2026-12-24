package com.reviewremote.helper;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * One of "My rules": a sign on a card, and what to do with it. Kept and copied as a line of text,
 * such as "Question, language decks: () = dissimilar word". No Android here, so that it can be
 * tested on a computer.
 */
final class Rule {
    /**
     * QUESTION: say the words with the question only; the answer keeps what * stands for. HINT: the
     * same, but the answer keeps nothing. BOTH: say them on both sides. STRESS what * stands for.
     * SKIP all of it.
     */
    static final int QUESTION = 0, HINT = 1, BOTH = 2, STRESS = 3, SKIP = 4;
    private static final String[] HOW = {"question", "hint", "both sides", "stress", "skip"};
    private static final String OFF = "off", LANGUAGES = "language decks";

    /** A meaning in brackets among others that aren't. Stressing it is worked out from the whole list (Wording.stressed). */
    static final String ONE_MEANING = "(*)";

    /** What the app starts with. Plain examples of what people mark on vocabulary cards. */
    static final String START = "Question, language decks: () = dissimilar word\n"
            + "Question, language decks: )*( = *, not quite similar\n"
            + "Question, language decks: (*( = *, different ending\n"
            + "Question, language decks: )*) = *, different start\n"
            + "Question, language decks: (careful) = be careful!\n"
            + "Question, language decks: (watch out) = watch out!\n"
            + "Stress: (*)";

    String sign = "", words = "";
    int how = QUESTION;
    boolean on = true;
    /** Only in decks named after a language. Elsewhere "()" can be part of the text, as in "print()". */
    boolean languages;

    Pattern pattern;
    /** Its brackets don't belong together, as in ")*(". */
    boolean uneven;

    Rule() {
    }

    /** One like another, for a different sign and words. */
    Rule(String sign, String words, Rule like) {
        this.sign = sign;
        this.words = words;
        how = like.how;
        on = like.on;
        languages = like.languages;
    }

    boolean hasWords() {
        return how <= BOTH;
    }

    /** Whether there is something to look for: more than a *, and only one of those. */
    static boolean isSign(String s) {
        return !s.replace("*", "").trim().isEmpty() && s.indexOf('*') == s.lastIndexOf('*') && s.indexOf('\n') < 0;
    }

    /** Reads one line, or returns null if it isn't a rule. "() = nothing similar" alone is for the question. */
    static Rule parse(String line) {
        Rule r = new Rule();
        String rest = line.trim();
        int colon = rest.indexOf(": ");
        if (colon > 0 && r.options(rest.substring(0, colon))) rest = rest.substring(colon + 2).trim();
        // "Question, some decks: ..." means a rule, but not one this app has.
        else if (colon > 0 && rest.substring(0, colon).matches("(?i)(off, ?)?(question|hint|both sides|stress|skip)( [\\p{L} ]+)?(,.*)?")) return null;
        int is = rest.indexOf(" = ");
        if (r.hasWords()) {
            if (is < 0) return null;
            r.words = rest.substring(is + 3).trim();
            rest = rest.substring(0, is);
        }
        r.sign = rest.trim();
        if (!isSign(r.sign)) return null;
        r.compile();
        return r;
    }

    private boolean options(String list) {
        int found = -1;
        boolean nowOn = true, inLanguages = false;
        for (String s : list.toLowerCase(Locale.ROOT).split(",")) {
            s = s.trim().replaceFirst(" (only|it)$", "");
            if (s.equals(OFF)) {
                nowOn = false;
            } else if (s.equals(LANGUAGES)) {
                inLanguages = true;
            } else {
                int i = 0;
                while (i < HOW.length && !HOW[i].equals(s)) i++;
                if (i == HOW.length || found >= 0) return false;
                found = i;
            }
        }
        if (found >= 0) how = found;
        on = nowOn;
        languages = inLanguages;
        return true;
    }

    @Override
    public String toString() {
        String options = (on ? "" : OFF + ", ") + HOW[how] + (languages ? ", " + LANGUAGES : "");
        return options.substring(0, 1).toUpperCase(Locale.ROOT) + options.substring(1) + ": " + sign + (hasWords() ? " = " + words : "");
    }

    /** The rules in a text, one per line. Lines that aren't rules go to wrong, unless that is null. */
    static List<Rule> read(String text, List<String> wrong) {
        List<Rule> all = new ArrayList<>();
        for (String line : text.split("\n")) {
            if (line.trim().isEmpty()) continue;
            Rule r = parse(line);
            if (r != null) all.add(r);
            else if (wrong != null) wrong.add(line.trim());
        }
        return all;
    }

    static String write(List<Rule> all) {
        StringBuilder b = new StringBuilder();
        for (Rule r : all) b.append(b.length() == 0 ? "" : "\n").append(r);
        return b.toString();
    }

    /** Adds rules to a list. One for a sign that is there already takes its place. */
    static List<Rule> join(List<Rule> all, List<Rule> more) {
        List<Rule> out = new ArrayList<>(all);
        for (Rule r : more) {
            int i = 0;
            while (i < out.size() && !out.get(i).sign.equals(r.sign)) i++;
            if (i < out.size()) out.set(i, r);
            else out.add(r);
        }
        return out;
    }

    /**
     * The rules before anything was changed. The words are English, so they are off for a user whose
     * own language is another.
     */
    static List<Rule> start(boolean english) {
        List<Rule> all = read(START, null);
        if (!english) for (Rule r : all) if (r.hasWords()) r.on = false;
        return all;
    }

    /** The settings of version 0.28 and before as rules: My shorthand, and the two about brackets. */
    static List<Rule> carriedOver(boolean english, String shorthand, boolean emptyBrackets, boolean stress) {
        List<Rule> all = start(english);
        for (Rule r : all) {
            if (r.sign.equals("()") && !emptyBrackets || r.how == STRESS && !stress) r.on = false;
        }
        return join(all, read(shorthand, null));
    }

    private void compile() {
        StringBuilder p = new StringBuilder();
        int open = 0;
        for (int c, i = 0; i < sign.length(); i += Character.charCount(c)) {
            c = sign.codePointAt(i);
            if (c == '(' || c == '[') open++;
            if ((c == ')' || c == ']') && --open < 0) uneven = true;
            // "(careful)" is also "(careful!!!)"
            if ((c == ')' || c == ']') && i > 0 && Character.isLetterOrDigit(sign.codePointBefore(i))) p.append("[\\s!.]*");
            // At the end of the sign, * is all the text up to the next meaning.
            if (c == '*') p.append(i == 0 || i == sign.length() - 1 ? "([^()\\[\\],;/]{1,60})" : "([^()\\[\\]]{1,60}?)");
            else if (c == ' ') p.append("\\s+");
            else if (Character.isLetterOrDigit(c)) p.appendCodePoint(c);
            else p.append("\\s*\\").appendCodePoint(c).append(c == '(' || c == ')' ? "+" : "").append("\\s*");
        }
        if (open != 0) uneven = true;
        // Not after a letter, a digit or a full stop: "1) house 2) home" has no signs.
        String edge = uneven || Character.isLetterOrDigit(sign.codePointAt(0)) ? "(?<![\\p{L}\\p{N}" + (uneven ? "." : "") + "])" : "";
        String end = Character.isLetterOrDigit(sign.codePointBefore(sign.length())) ? "(?![\\p{L}\\p{N}])" : "";
        // "()" must not become "(+)+": brackets that belong together are matched one by one.
        String regex = uneven ? p.toString() : p.toString().replace("(+", "(").replace(")+", ")");
        pattern = Pattern.compile((sign.matches(".*[()\\[\\]].*") ? "(?i)" : "") + edge + (sign.indexOf('*') < 0 ? "()" : "") + regex + end);
    }

    /** Whether the sign is a word or words in brackets, such as "(careful)". */
    boolean isNote() {
        return sign.matches("[(\\[][^()\\[\\]*]*\\p{L}[^()\\[\\]*]*[)\\]]");
    }
}
