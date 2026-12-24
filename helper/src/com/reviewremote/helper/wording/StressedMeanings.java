package com.reviewremote.helper.wording;

import static com.reviewremote.helper.wording.Mark.*;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * People mark the meaning closest to the word on the other side, or the main one: "(regular), usual", or with bold or
 * underlined text. That one is said with more stress. Only in a list of short meanings, where some are marked and some
 * aren't: "run (fast)" is just a remark.
 */
final class StressedMeanings {
    /** Between two meanings; not inside brackets. */
    private static final Pattern LIST_SEPARATOR = Pattern.compile("[,;/](?![^()\\[\\]]*[)\\]])");
    /** A whole meaning in brackets, or all but a small word of it: "to (finish)", "(look) for". */
    private static final Pattern BRACKETED_ITEM = Pattern.compile("((?:\\p{L}{1,3} )?)\\(([^()]*\\p{L}[^()]*)\\)((?: \\p{L}{1,3})?)");
    private static final Pattern BOLD_ITEM = Pattern.compile("((?:\\p{L}{1,3} )?)" + BOLD + "([^" + BOLD + BOLD_END + "]*\\p{L}[^" + BOLD + BOLD_END + "]*)" + BOLD_END + "((?: \\p{L}{1,3})?)");
    /** Signs that a line is a sentence or has something in it already, so it isn't a list of meanings. */
    private static final Pattern SENTENCE = Pattern.compile("[?¿!¡:" + GAP + PAUSE + "]|\\.(\\s|$)");
    /** More words than this is not a meaning but an explanation. */
    private static final int MOST_WORDS = 5, MOST_MARKED_WORDS = 4;

    private final BracketNotes notes;

    StressedMeanings(BracketNotes notes) {
        this.notes = notes;
    }

    String inBrackets(String line) {
        return line.indexOf('(') < 0 ? line : marked(line, line.replace(",)", "),"), BRACKETED_ITEM);
    }

    String inBold(String line) {
        return marked(line, line, BOLD_ITEM);
    }

    /** The line with pauses and stress for the meanings that fit the pattern, or the line itself if it isn't such a list. */
    private String marked(String line, String list, Pattern markedMeaning) {
        String[] meanings = LIST_SEPARATOR.split(list);
        int marked = 0, others = 0;
        for (int i = 0; i < meanings.length; i++) {
            meanings[i] = withoutOuterSpaces(meanings[i]);
            // Remarks such as "(noun)" don't belong to a meaning.
            StringBuilder core = new StringBuilder(), remarks = new StringBuilder();
            int at = 0;
            Matcher brackets = Brackets.PAIR.matcher(meanings[i]);
            while (brackets.find()) {
                boolean isSquare = brackets.group(2) != null;
                if (!isSquare && !notes.isRemark(brackets.group(1))) continue;
                core.append(meanings[i], at, brackets.start());
                remarks.append(' ').append(brackets.group());
                at = brackets.end();
            }
            String meaning = withoutOuterSpaces(core.append(meanings[i].substring(at)).toString().replaceAll("\\s+", " "));
            if (meaning.isEmpty()) continue;
            Matcher m = markedMeaning.matcher(meaning);
            boolean isMarked = m.matches();
            // "table (as in rows of numbers)" is as short as "table".
            String own = isMarked ? meaning : withoutOuterSpaces(Brackets.PAIR.matcher(meaning).replaceAll("").replaceAll(" +", " "));
            if (SENTENCE.matcher(own).find() || own.split(" ").length > MOST_WORDS) return line;
            if (isMarked && m.group(2).trim().split(" ").length <= MOST_MARKED_WORDS) {
                marked++;
                meanings[i] = PAUSE + STRESS + withoutBold(m.group(1) + m.group(2).trim() + m.group(3)) + PAUSE + remarks;
            } else {
                others++;
            }
        }
        if (marked == 0 || others == 0) return line;
        StringBuilder out = new StringBuilder();
        for (String meaning : meanings) out.append(out.length() == 0 ? "" : ", ").append(meaning);
        return withoutBold(out.toString());
    }

    private static String withoutBold(String text) {
        return text.replaceAll("[" + BOLD + BOLD_END + "]", "");
    }

    private static String withoutOuterSpaces(String text) {
        return text.replaceAll("^ +| +$", "");
    }
}
