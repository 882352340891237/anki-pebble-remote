package com.reviewremote.helper.wording;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Splits settings pasted as text into their sections. People paste these from a chatbot too, so it
 * copes with code fences, talk around the block, bullets and curly quotes.
 */
public final class PastedText {
    private static final String FIRST_LINE = "Hands-free Review settings", LAST_LINE = "End of settings";

    public enum Section { RULES, SETTINGS, VOICES, DECKS }

    /** The rules, or null if the text has none. */
    public List<Rule> rules;
    /** {name, value} of each line in the other sections. A section that wasn't there is missing. */
    public final Map<Section, List<String[]>> values = new EnumMap<>(Section.class);
    /** Lines that couldn't be read. */
    public final List<String> wrong = new ArrayList<>();

    private static final Pattern HEADER = Pattern.compile("(?i)[\\s\\[#*]*(rules|settings|voices|decks)[\\s\\]*:]*");
    private static final Pattern BULLET = Pattern.compile("(?i)^(?:[-*\u2022]|\\d+[.)])\\s+(?=`?(question|hint|both sides|stress|skip|off)\\b)");

    public PastedText(String text) {
        List<String> lines = block(text.replace("\r", "").replace('\u00a0', ' ').split("\n"));
        Section section = Section.RULES;
        for (String line : lines) {
            line = line.trim();
            if (line.isEmpty() || line.startsWith("```")) continue;
            Matcher header = HEADER.matcher(line);
            if (header.matches()) {
                section = Section.valueOf(header.group(1).toUpperCase(Locale.ROOT));
                if (section == Section.RULES) {
                    if (rules == null) rules = new ArrayList<>();
                } else if (!values.containsKey(section)) {
                    values.put(section, new ArrayList<String[]>());
                }
                continue;
            }
            if (section == Section.RULES) line = BULLET.matcher(line).replaceFirst("");
            if (line.length() > 2 && line.startsWith("`") && line.endsWith("`")) line = line.substring(1, line.length() - 1).trim();
            if (section == Section.RULES) {
                Rule rule = parseRule(line);
                if (rule == null) {
                    wrong.add(line);
                    continue;
                }
                if (rules == null) rules = new ArrayList<>();
                rules.add(rule);
            } else {
                int equals = line.indexOf(" = ");
                if (equals < 0) wrong.add(line);
                else values.get(section).add(new String[] {
                        withPlainQuotes(line.substring(0, equals)).trim(), withPlainQuotes(line.substring(equals + 3)).trim()});
            }
        }
    }

    /** The lines between the first and last line that a copy has, or all of them if there is no first one. */
    private static List<String> block(String[] all) {
        int start = -1;
        for (int i = 0; i < all.length; i++) {
            if (isMark(all[i], FIRST_LINE)) start = i;  // the last one: a chatbot may have shown a draft before
        }
        List<String> out = new ArrayList<>();
        for (int i = start + 1; i < all.length; i++) {
            if (isMark(all[i], LAST_LINE) || start >= 0 && all[i].trim().startsWith("```")) break;
            out.add(all[i]);
        }
        return out;
    }

    private static boolean isMark(String line, String mark) {
        return line.replaceAll("[^\\p{L}\\- ]", "").trim().equalsIgnoreCase(mark);
    }

    /** A rule, also with quotes around its parts. */
    private static Rule parseRule(String line) {
        Rule rule = Rule.parse(line);
        if (rule == null || !rule.hasWords()) return rule;
        // Question: "()" = "dissimilar word"
        String words = unquoted(rule.words), sign = unquoted(rule.sign);
        if (words.equals(rule.words)) return rule;
        Rule bare = Rule.parse(new Rule(Rule.isSign(sign) ? sign : rule.sign, words, rule).toString());
        return bare == null ? rule : bare;
    }

    private static String unquoted(String s) {
        String plain = withPlainQuotes(s);
        return plain.length() > 2 && plain.startsWith("\"") && plain.endsWith("\"") ? s.substring(1, s.length() - 1).trim() : s;
    }

    private static String withPlainQuotes(String s) {
        return s.replaceAll("[\u201c\u201d\u201e]", "\"").replaceAll("[\u2018\u2019]", "'");
    }

    /** The text for a copy, with only the sections that aren't null. */
    public static String format(List<Rule> rules, Map<Section, List<String[]>> values) {
        StringBuilder text = new StringBuilder(FIRST_LINE).append("\n");
        if (rules != null) text.append("\n[Rules]\n").append(Rule.format(rules)).append(rules.isEmpty() ? "" : "\n");
        for (Map.Entry<Section, List<String[]>> e : values.entrySet()) {
            String name = e.getKey().name();
            text.append("\n[").append(name.charAt(0)).append(name.substring(1).toLowerCase(Locale.ROOT)).append("]\n");
            for (String[] v : e.getValue()) text.append(v[0]).append(" = ").append(v[1]).append("\n");
        }
        return text.append("\n").append(LAST_LINE).toString();
    }
}
