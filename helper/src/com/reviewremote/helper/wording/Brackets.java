package com.reviewremote.helper.wording;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Finds brackets in a line. On cards they hold hints, notes and meanings, and people use them as signs of their own. */
final class Brackets {
    private Brackets() {}

    /** One pair with no others inside. {@link #inside} gives what is in it. */
    static final Pattern PAIR = Pattern.compile("\\(([^()]*)\\)|\\[([^\\[\\]]*)\\]");

    static String inside(Matcher pair) {
        return pair.group(1) != null ? pair.group(1) : pair.group(2);
    }

    /** For each character, whether it is a bracket with another half. A round one can be closed by a square one. */
    static boolean[] paired(String line) {
        boolean[] paired = new boolean[line.length()];
        int[] open = new int[line.length() + 1];
        int depth = 0;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '(' || c == '[') open[depth++] = i;
            else if ((c == ')' || c == ']') && depth > 0) paired[i] = paired[open[--depth]] = true;
        }
        return paired;
    }

    /**
     * Whether empty brackets are a gap to fill in, inside a sentence. Beside a meaning they are a sign (see
     * {@link Rule#DEFAULTS}). Only ask for language decks: elsewhere "print()" is just that.
     */
    static boolean isGap(String line, int start, int end) {
        if (line.charAt(start) != '(') return false;
        String before = line.substring(0, start).trim(), after = PAIR.matcher(line.substring(end)).replaceAll("").trim();
        return !before.isEmpty() && after.matches(".*\\p{L}.*[.?!]");
    }

    /** Without spaces around it. String.trim would also take the {@link Mark}s, as it drops all control characters. */
    static String trim(String text) {
        return text.replaceAll("^\\s+|\\s+$", "");
    }
}
