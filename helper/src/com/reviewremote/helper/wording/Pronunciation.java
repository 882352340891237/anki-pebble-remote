package com.reviewremote.helper.wording;

import static com.reviewremote.helper.wording.Mark.*;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Takes out how a word is pronounced: the voice knows that, and would read the signs one by one. */
final class Pronunciation {
    private Pronunciation() {}

    private static final Pattern CHINESE = Pattern.compile("[\\p{IsHan}]");
    /** Letters that only phonetic spelling has. */
    private static final String IPA = "\u02c8\u02cc\u02d0\u0250-\u0252\u0254\u0255\u0258\u025a-\u02af\u03b8\u0329\u032f";
    /** The same with letters that some languages write too. */
    private static final String IPA_WIDE = IPA + "\u0259\u025b\u014b\u00f0\u00e6\u0153\u00f8\u03b2\u03c7\u0303";
    /** How a word is said, "/\u02c8w\u026and\u0259\u028a/" or "[\u02c8w\u026and\u0259\u028a]": the voice knows that. */
    private static final Pattern PHONETIC = Pattern.compile(
            "/(?=[^/<>]*[" + IPA_WIDE + "])[^/<>\\d]{1,40}/|\\[(?=[^\\]<>]*[" + IPA_WIDE + "])[^\\]<>\\d]{1,40}\\]");
    /** The same without slashes, on a line of its own. */
    private static final Pattern PHONETIC_LINE = Pattern.compile("(?=.*[" + IPA + "])[\\p{L}\\p{M}\\p{Sk}\\p{Lm}\\s.()'-]{1,40}");
    /** Chinese in Latin letters with tones, or in bopomofo: "t\u00fa sh\u016b gu\u01cen", "tu2 shu1 guan3". */
    private static final Pattern PINYIN = Pattern.compile(
            "[\\s,;/()'\u00b7]*(?:[\\p{IsBopomofo}\u02c7\u02ca\u02cb\u02d9\\s]+"
            + "|(?=.*(?:[\u0101\u00e1\u01ce\u00e0\u0113\u00e9\u011b\u00e8\u012b\u00ed\u01d0\u00ec\u014d\u00f3\u01d2\u00f2\u016b\u00fa\u01d4\u00f9\u01d6\u01d8\u01da\u01dc]|[a-z][1-5]))"
            + "(?:(?:[bpmfdtnlgkhjqxrzcsyw]|zh|ch|sh)?[aeiou\u00fc\u0101\u00e1\u01ce\u00e0\u0113\u00e9\u011b\u00e8\u012b\u00ed\u01d0\u00ec\u014d\u00f3\u01d2\u00f2\u016b\u00fa\u01d4\u00f9\u01d6\u01d8\u01da\u01dc]{1,3}(?:ng|n|r)?[1-5]?[\\s,;/()'\u00b7]*)+)",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    static boolean hasChinese(List<String> lines) {
        return CHINESE.matcher(lines.toString()).find();
    }

    /** The lines without phonetic spelling, unless there's nothing else. isChinese: the card has Chinese characters. */
    static List<String> removed(List<String> lines, boolean isChinese) {
        List<String> out = new ArrayList<>();
        for (String line : lines) {
            String rest = PHONETIC.matcher(line).replaceAll(" ");
            String bare = rest.replaceAll("[" + BOLD + BOLD_END + "]", "").trim();
            if (PHONETIC_LINE.matcher(bare).matches() || isChinese && PINYIN.matcher(bare).matches()) continue;
            if (rest.equals(line)) out.add(line);
            else if (Symbols.SOUND.matcher(bare).find()) out.add(rest.replaceAll("\\s+", " ").trim());
        }
        return out.isEmpty() ? lines : out;
    }
}
