package com.reviewremote.helper.wording;

import static com.reviewremote.helper.wording.Mark.*;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;

/** The rules of the user that are on, and what they do to a line. */
final class RuleSet {
    private final List<Rule> rules = new ArrayList<>();
    /** Whether the rule for "(regular), usual" is on (see {@link StressedMeanings}). */
    final boolean stressesMeaningInBrackets;

    RuleSet(List<Rule> all) {
        boolean stresses = false;
        for (Rule rule : all) {
            if (!rule.isOn) continue;
            if (rule.action == Rule.Action.STRESS && rule.sign.equals(Rule.MEANING_IN_BRACKETS)) stresses = true;
            else rules.add(rule);
        }
        stressesMeaningInBrackets = stresses;
    }

    /** Applies all rules to a line of the question or of the answer. */
    String applied(String line, boolean isQuestion, boolean isLanguageDeck) {
        for (Rule rule : rules) {
            if (isLanguageDeck || !rule.languageDecksOnly) line = applied(rule, line, isQuestion, isLanguageDeck);
        }
        return line;
    }

    /** Whether there is a rule for this text in brackets, such as "(careful)". */
    boolean hasNote(String inBrackets, boolean isLanguageDeck) {
        for (Rule rule : rules) {
            if (rule.isNote() && (isLanguageDeck || !rule.languageDecksOnly) && rule.pattern.matcher(inBrackets).matches()) return true;
        }
        return false;
    }

    private static String applied(Rule rule, String line, boolean isQuestion, boolean isLanguageDeck) {
        Matcher m = rule.pattern.matcher(line);
        boolean[] paired = rule.isUneven ? Brackets.paired(line) : null;
        StringBuilder out = new StringBuilder();
        int done = 0;
        for (int from = 0; from <= line.length() && m.find(from); ) {
            if (!fits(rule, line, m, paired, isLanguageDeck)) {
                from = m.start() + 1;
                continue;
            }
            out.append(line, done, m.start()).append(' ').append(said(rule, m, isQuestion)).append(' ');
            done = from = m.end();
        }
        return done == 0 ? line : out.append(line.substring(done)).toString();
    }

    private static boolean fits(Rule rule, String line, Matcher m, boolean[] paired, boolean isLanguageDeck) {
        // Nothing, or the words of another rule.
        if (m.end() == m.start() || m.group().contains(IN_HOME_LANGUAGE)) return false;
        // ")word(" is only a sign if those brackets have no other half.
        if (paired != null) for (int i = m.start(); i < m.end(); i++) if (paired[i]) return false;
        if (rule.sign.equals("()") && isLanguageDeck && Brackets.isGap(line, line.indexOf('(', m.start()), m.end())) return false;
        // "(careful), cautious" is a list of meanings, unless there are exclamation marks.
        boolean startsList = line.substring(0, m.start()).trim().isEmpty() && line.substring(m.end()).matches("\\s*[,;/].*");
        return !(rule.isNote() && startsList && m.group().indexOf('!') < 0);
    }

    /** What takes the place of a sign. */
    private static String said(Rule rule, Matcher m, boolean isQuestion) {
        String text = m.group(1).trim();
        if (BracketNotes.HINT.matcher(text).matches()) return "(" + text + ")";  // a hint with a wrong bracket
        if (rule.action == Rule.Action.STRESS) return PAUSE + STRESS + (text.isEmpty() ? m.group().trim() : text) + PAUSE;
        if (rule.hasWords() && (isQuestion || rule.action == Rule.Action.BOTH_SIDES)) {
            boolean isAbbreviation = Character.isLetterOrDigit(rule.sign.codePointAt(0));
            int star = rule.words.indexOf('*');
            if (star < 0) return words(rule.words, isAbbreviation);
            String apart = rule.action == Rule.Action.HINT ? PAUSE : "";
            return apart + words(rule.words.substring(0, star), isAbbreviation) + text
                    + words(rule.words.substring(star + 1), isAbbreviation) + apart;
        }
        return rule.action == Rule.Action.SKIP || rule.action == Rule.Action.HINT ? "" : text;
    }

    /**
     * The words of a rule are read in the user's own language, apart from the card's text. Those for a sign are a note
     * in brackets from here on, so that they don't count as a meaning.
     */
    private static String words(String text, boolean isAbbreviation) {
        text = text.replaceAll("^[\\s,]+|[\\s,]+$", "");
        if (text.isEmpty()) return "";
        if (isAbbreviation) return PAUSE + IN_HOME_LANGUAGE + text + PAUSE;
        return " (" + IN_HOME_LANGUAGE + text.replaceAll("[()\\[\\]]", ",") + ") ";
    }
}
