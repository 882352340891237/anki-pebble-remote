package com.reviewremote.helper;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Splits settings pasted as text into their sections. People paste these from a chatbot too, so it
 * copes with code fences, talk around the block, bullets and curly quotes. No Android here, so that
 * it can be tested on a computer.
 */
final class PastedText {
    static final String FIRST = "Hands-free Review settings", LAST = "End of settings";

    enum Section { RULES, SETTINGS, VOICES, DECKS }

    /** The rules, or null if the text has none. */
    List<Rule> rules;
    /** {name, value} of each line in the other sections. A section that wasn't there is missing. */
    final Map<Section, List<String[]>> values = new EnumMap<>(Section.class);
    /** Lines that couldn't be read. */
    final List<String> wrong = new ArrayList<>();

    private static final Pattern HEADER = Pattern.compile("(?i)[\\s\\[#*]*(rules|settings|voices|decks)[\\s\\]*:]*");
    private static final Pattern BULLET = Pattern.compile("(?i)^(?:[-*\u2022]|\\d+[.)])\\s+(?=`?(question|hint|both sides|stress|skip|off)\\b)");

    PastedText(String text) {
        List<String> lines = block(text.replace("\r", "").replace('\u00a0', ' ').split("\n"));
        Section in = Section.RULES;
        for (String line : lines) {
            line = line.trim();
            if (line.isEmpty() || line.startsWith("```")) continue;
            Matcher h = HEADER.matcher(line);
            if (h.matches()) {
                in = Section.valueOf(h.group(1).toUpperCase(Locale.ROOT));
                if (in == Section.RULES) {
                    if (rules == null) rules = new ArrayList<>();
                } else if (!values.containsKey(in)) {
                    values.put(in, new ArrayList<String[]>());
                }
                continue;
            }
            if (in == Section.RULES) line = BULLET.matcher(line).replaceFirst("");
            if (line.length() > 2 && line.startsWith("`") && line.endsWith("`")) line = line.substring(1, line.length() - 1).trim();
            if (in == Section.RULES) {
                Rule r = rule(line);
                if (r == null) {
                    wrong.add(line);
                    continue;
                }
                if (rules == null) rules = new ArrayList<>();
                rules.add(r);
            } else {
                int is = line.indexOf(" = ");
                if (is < 0) wrong.add(line);
                else values.get(in).add(new String[] {quotes(line.substring(0, is)).trim(), quotes(line.substring(is + 3)).trim()});
            }
        }
    }

    /** The lines between the first and last line that a copy has, or all of them if there is no first one. */
    private static List<String> block(String[] all) {
        int start = -1;
        for (int i = 0; i < all.length; i++) {
            if (is(all[i], FIRST)) start = i;  // the last one: a chatbot may have shown a draft before
        }
        List<String> out = new ArrayList<>();
        for (int i = start + 1; i < all.length; i++) {
            if (is(all[i], LAST) || start >= 0 && all[i].trim().startsWith("```")) break;
            out.add(all[i]);
        }
        return out;
    }

    private static boolean is(String line, String mark) {
        return line.replaceAll("[^\\p{L}\\- ]", "").trim().equalsIgnoreCase(mark);
    }

    private static Rule rule(String line) {
        Rule r = Rule.parse(line);
        if (r == null || !r.hasWords()) return r;
        // Question: "()" = "dissimilar word"
        String words = unquoted(r.words), sign = unquoted(r.sign);
        if (words.equals(r.words)) return r;
        Rule bare = Rule.parse(new Rule(sign.equals(r.sign) || !Rule.isSign(sign) ? r.sign : sign, words, r).toString());
        return bare == null ? r : bare;
    }

    private static String unquoted(String s) {
        String q = quotes(s);
        return q.length() > 2 && q.startsWith("\"") && q.endsWith("\"") ? s.substring(1, s.length() - 1).trim() : s;
    }

    private static String quotes(String s) {
        return s.replaceAll("[\u201c\u201d\u201e]", "\"").replaceAll("[\u2018\u2019]", "'");
    }

    /** The text for a copy, with only the sections that aren't null. */
    static String write(List<Rule> rules, Map<Section, List<String[]>> values) {
        StringBuilder b = new StringBuilder(FIRST).append("\n");
        if (rules != null) b.append("\n[Rules]\n").append(Rule.write(rules)).append(rules.isEmpty() ? "" : "\n");
        for (Map.Entry<Section, List<String[]>> e : values.entrySet()) {
            String name = e.getKey().name();
            b.append("\n[").append(name.charAt(0)).append(name.substring(1).toLowerCase(Locale.ROOT)).append("]\n");
            for (String[] v : e.getValue()) b.append(v[0]).append(" = ").append(v[1]).append("\n");
        }
        return b.append("\n").append(LAST).toString();
    }
}
