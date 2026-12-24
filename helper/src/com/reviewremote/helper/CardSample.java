package com.reviewremote.helper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Picks the cards worth showing to a chatbot: a few of each way the user writes brackets, signs and
 * short forms, and some plain ones. Every rare way is kept. No Android here, so that it can be
 * tested on a computer.
 */
final class CardSample {
    /** How many cards are kept of each way of writing something, and how many without any of those. */
    private static final int EACH = 3, PLAIN = 60;
    /** Text in brackets that comes back this often is a sign or a short form, not a meaning. */
    private static final int OFTEN = 3;
    /** A longer field isn't cut in the middle of what matters often, and a few would fill the file. */
    private static final int LONGEST = 110;

    private static final Pattern IN_BRACKETS = Pattern.compile("[(\\[{]([^()\\[\\]{}]*)[)\\]}]");
    private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{M}\\p{N}][\\p{L}\\p{M}\\p{N}'\u2019]*");
    /** "sth.", "w/o", "WOTD", "b/c" */
    private static final Pattern SHORT = Pattern.compile("(?<![\\p{L}\\p{N}])(\\p{L}{1,4}\\.(?=[ ,)])|\\p{L}{1,2}/\\p{L}{1,2}|\\p{Lu}{2,5})(?![\\p{L}\\p{N}])");
    private static final Pattern CLOZE = Pattern.compile("\\{\\{c\\d+::|::[^{}:]*\\}\\}|\\}\\}");

    private CardSample() {}

    /** One card as a line: its fields with a tab between them. */
    static String line(List<String> fields) {
        StringBuilder b = new StringBuilder();
        for (String f : fields) {
            f = f.replaceAll("\\s*\\n\\s*", " / ").replace('\t', ' ').trim();
            if (f.isEmpty()) continue;
            if (f.length() > LONGEST) f = f.substring(0, Character.isHighSurrogate(f.charAt(LONGEST - 1)) ? LONGEST - 1 : LONGEST) + "\u2026";
            b.append(b.length() == 0 ? "" : "\t").append(f);
        }
        return b.toString();
    }

    /** The lines to send, in the order they came in. The same lines give the same choice. */
    static List<String> pick(List<String> lines) {
        Map<String, Integer> count = new HashMap<>();
        List<Set<String>> marks = new ArrayList<>();
        for (String l : lines) {
            Set<String> m = marks(l);
            marks.add(m);
            for (String s : m) count.put(s, count(count, s) + 1);
        }
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) order.add(i);
        Collections.shuffle(order, new Random(1));
        Map<String, Integer> kept = new HashMap<>();
        boolean[] keep = new boolean[lines.size()];
        int plain = 0;
        for (int i : order) {
            boolean any = false, wanted = false;
            for (String s : marks.get(i)) {
                if (s.startsWith("w:") && count(count, s) < OFTEN) continue;
                any = true;
                if (count(kept, s) < EACH) wanted = true;
            }
            if (any ? !wanted : plain >= PLAIN) continue;
            if (!any) plain++;
            keep[i] = true;
            for (String s : marks.get(i)) kept.put(s, count(kept, s) + 1);
        }
        List<String> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < keep.length; i++) if (keep[i] && seen.add(lines.get(i))) out.add(lines.get(i));
        return out;
    }

    private static int count(Map<String, Integer> m, String key) {
        Integer n = m.get(key);
        return n == null ? 0 : n;
    }

    /** What is special about a card: "s:" how its signs are placed, "w:" words in brackets and short forms. */
    private static Set<String> marks(String line) {
        Set<String> out = new HashSet<>();
        for (String field : line.split("\t")) {
            String f = CLOZE.matcher(field).replaceAll(" ");
            // Each bracket with what touches it: ")word(" is one thing, "word ()" another.
            for (String piece : WORD.matcher(f).replaceAll("w").replaceAll("w([ -]w)+", "w").split("[,;/]| - ")) {
                piece = piece.replaceAll("[\"\u201c\u201d'\u2019.:]+(?![)\\]])", "").replaceAll("(w )+w|w( \\(w\\))+(?= \\(w\\))", "w").trim();
                if (piece.matches(".*[()\\[\\]{}<>*_~^+=#@|\u2192].*") && piece.length() < 14) out.add("s:" + piece);
            }
            Matcher m = IN_BRACKETS.matcher(f);
            while (m.find()) {
                String in = m.group(1).toLowerCase(Locale.ROOT).trim();
                if (in.split(" ").length <= 3) out.add("w:(" + in);
                Matcher w = WORD.matcher(in);
                if (w.find()) out.add("w:" + w.group());
            }
            m = SHORT.matcher(f);
            while (m.find()) out.add("w:" + m.group());
        }
        return out;
    }
}
