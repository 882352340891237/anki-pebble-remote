package com.reviewremote.helper.wording;

import static com.reviewremote.helper.wording.Mark.*;

import com.reviewremote.helper.wording.LanguageGuesser.Run;

import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns the lines of one side of a card into parts to say, each with its language: "es:la mesa", or "es+:la mesa" with
 * stress, and "p:150" for a pause in milliseconds. Use it once.
 */
final class SideReader {
    private static final int PAUSE_IN_LINE = 150, PAUSE_BETWEEN_LINES = 350;
    private static final String PAUSE_PART = "p:";

    /** An ending that can be left out: "word(s)". */
    private static final Pattern OPTIONAL_ENDING = Pattern.compile("(?<=\\p{Ll}{3})\\((se|es|s|ed|er|ly|ing)\\)(?!\\p{L})");
    /** All of the meaning in brackets: "to (finish)". */
    /** All of the meaning in brackets: "to (finish)". */
    private static final Pattern ALL_IN_BRACKETS = Pattern.compile("(?i)((?:to|the) )\\(([^()]+)\\)\\s*");
    /** Runs of text in another alphabet (Greek only from 3 letters: a single one is maths). */
    private static final Pattern OTHER_ALPHABET = Pattern.compile(
            "(?:\\p{N}[\\p{N}.,]{0,12})?[\\p{IsHan}\\p{IsHiragana}\\p{IsKatakana}\u30fc]([\\p{IsHan}\\p{IsHiragana}\\p{IsKatakana}\u30fc\\s\\p{P}\\p{N}]*[\\p{IsHan}\\p{IsHiragana}\\p{IsKatakana}\u30fc])?"
            + "|\\p{IsHangul}([\\p{IsHangul}\\s\\p{P}\\p{N}]*\\p{IsHangul})?|\\p{IsCyrillic}([\\p{IsCyrillic}\\p{M}\\s\\p{P}\\p{N}]*[\\p{IsCyrillic}\\p{M}])?"
            + "|\\p{IsGreek}{3}([\\p{IsGreek}\\s\\p{P}\\p{N}]*\\p{IsGreek})?|\\p{IsArabic}([\\p{IsArabic}\\p{M}\\s\\p{P}\\p{N}]*[\\p{IsArabic}\\p{M}])?"
            + "|\\p{IsHebrew}([\\p{IsHebrew}\\p{M}\\s\\p{P}\\p{N}]*[\\p{IsHebrew}\\p{M}])?|\\p{IsDevanagari}([\\p{IsDevanagari}\\p{M}\\s\\p{P}\\p{N}]*[\\p{IsDevanagari}\\p{M}])?"
            + "|\\p{IsThai}([\\p{IsThai}\\p{M}\\s\\p{P}\\p{N}]*[\\p{IsThai}\\p{M}])?");
    private static final Pattern LATIN = Pattern.compile("\\p{IsLatin}");

    private final CardLanguage card;
    private final LanguagePair pair;
    private final TextLanguage sideLanguage;
    private final boolean isQuestion;
    /** Whether words of the other language get their own voice. Elsewhere, an odd word is more likely to be slang or a name. */
    private final boolean isMixed;

    private final List<String> parts = new ArrayList<>();
    private boolean isOnlyLine;
    /** Where the current line starts in parts, and whether nothing on it has been said yet. */
    private int lineFrom;
    private boolean isLineStart;

    SideReader(CardLanguage card, TextLanguage sideLanguage, boolean isQuestion, boolean isMixed) {
        this.card = card;
        this.pair = card.pair;
        this.sideLanguage = sideLanguage;
        this.isQuestion = isQuestion;
        this.isMixed = isMixed;
    }

    /** All parts with | between them, or null if there is nothing to say. */
    String read(List<String> lines) {
        isOnlyLine = lines.size() == 1;
        for (String line : lines) {
            if (!parts.isEmpty()) addPause(PAUSE_BETWEEN_LINES);
            lineFrom = parts.size();
            isLineStart = true;
            readLine(line);
            int last = parts.size() - 1;
            if (last >= 0 && isPause(parts.get(last))) parts.remove(last);
        }
        return parts.isEmpty() ? null : String.join("|", parts);
    }

    private void addPause(int milliseconds) {
        parts.add(PAUSE_PART + milliseconds);
    }

    private static boolean isPause(String part) {
        return part.startsWith(PAUSE_PART);
    }

    /** Reads a line piece by piece: brackets are pieces of their own, with a short pause. */
    private void readLine(String original) {
        String line = prepared(original);
        int done = 0;
        Matcher m = Brackets.PAIR.matcher(line);
        while (m.find()) {
            readPiece(outsideBrackets(line.substring(done, m.start())));
            String said = inBrackets(line, m);
            if (said != null && !readBesideForeignWord(said)) readPiece(card.symbols.replaced(said));
            done = m.end();
        }
        readPiece(outsideBrackets(line.substring(done)));
    }

    /** The line with everything done that has to see the whole of it. The order matters. */
    private String prepared(String original) {
        String plain = original.replaceAll("[" + BOLD + BOLD_END + "]", "");
        String line = plain;
        if (original.contains(BOLD)) {
            String stressed = card.stressedMeanings.inBold(original);
            if (!stressed.equals(original)) line = stressed;
        }
        line = card.articles.withSpanishArticle(line);
        line = card.notes.mended(line);
        line = card.rules.applied(line, isQuestion, pair.isLanguageDeck);
        if (pair.homeIsEnglish()) line = BracketNotes.withNumberOnce(line);
        if (card.rules.stressesMeaningInBrackets) line = card.stressedMeanings.inBrackets(line);
        if (pair.isLanguageDeck) line = OPTIONAL_ENDING.matcher(line).replaceAll("$1");
        Matcher whole = ALL_IN_BRACKETS.matcher(line);
        if (whole.matches() && !card.notes.isRemark(whole.group(2))) line = whole.group(1) + whole.group(2);
        return line;
    }

    /** Text outside brackets, without brackets that have lost their other half. */
    private String outsideBrackets(String text) {
        return card.symbols.replaced(text.replaceAll("[()\\[\\]]", ", "));
    }

    /** What to say for a pair of brackets, or null for nothing. */
    private String inBrackets(String line, Matcher brackets) {
        String text = Brackets.inside(brackets), gap = " " + GAP + " ";
        boolean isMoreAfter = Symbols.SOUND.matcher(line).region(brackets.end(), line.length()).find();
        if (text.matches("\\s*(\\.{3}|\u2026)\\s*") && isMoreAfter) return gap;
        if (!text.trim().isEmpty()) return card.notes.said(Brackets.trim(text), isQuestion, isOnlyLine);
        boolean isGap = isQuestion && pair.isLanguageDeck && Brackets.isGap(line, brackets.start(), brackets.end());
        return isGap ? gap : null;
    }

    /**
     * Says the English in brackets beside a word in the deck's language: "sofá [also diván]", "patata (Cuba, Belize)".
     * Returns false if it is anything else.
     */
    private boolean readBesideForeignWord(String note) {
        if (!pair.homeIsEnglish() || !pair.isLanguageDeck || pair.deck.equals("en")) return false;
        boolean isAfterForeign = false;
        for (String part : parts.subList(lineFrom, parts.size())) {
            if (part.startsWith(pair.deck + ":") || part.startsWith(pair.deck + "+:")) isAfterForeign = true;
        }
        if (!isAfterForeign) return false;
        boolean isAlso = note.matches("(?i)also [^.]+");
        if (!isAlso && !EnglishNames.containsAll(Arrays.asList(note.split(", ?")))) return false;
        addPause(PAUSE_IN_LINE);
        parts.add("en:" + (isAlso ? "also" : note));
        if (isAlso) parts.add(pair.deck + ":" + note.substring("also ".length()).trim());
        return true;
    }

    /** Splits a piece where the language changes, and adds the parts. */
    private void readPiece(String text) {
        // Said in English, so that it doesn't sound like a part of the sentence.
        if (text.contains(GAP)) text = text.replace(GAP, pair.homeIsEnglish() ? PAUSE + IN_ENGLISH + "blank" + PAUSE : PAUSE);
        if (text.contains(PAUSE)) {
            for (String piece : text.split(PAUSE)) readPiece(piece);
            return;
        }
        if (text.startsWith(STRESS)) {
            int from = parts.size();
            readPiece(text.substring(1));
            for (int i = from; i < parts.size(); i++) {
                if (!isPause(parts.get(i))) parts.set(i, parts.get(i).replaceFirst(":", "+:"));
            }
            return;
        }
        String onlyLanguage = text.startsWith(IN_ENGLISH) ? "en" : text.startsWith(IN_HOME_LANGUAGE) ? pair.home : null;
        text = tidy(onlyLanguage != null ? text.substring(1) : text);
        if (!Symbols.SOUND.matcher(text).find()) return;
        boolean startsLine = isLineStart;
        if (!startsLine) addPause(PAUSE_IN_LINE);
        isLineStart = false;
        int done = 0;
        Matcher m = OTHER_ALPHABET.matcher(text);
        while (m.find()) {
            readLatin(text.substring(done, m.start()), onlyLanguage, startsLine && done == 0);
            done = m.end();
            boolean hasEndMark = done < text.length() && "?!\uff1f\uff01\u061f".indexOf(text.charAt(done)) >= 0;
            String endMark = hasEndMark ? text.substring(done, ++done) : "";
            parts.add(languageOfAlphabet(m.group(), text) + ":" + tidy(m.group()) + endMark);
        }
        readLatin(text.substring(done), onlyLanguage, startsLine && done == 0);
        if (parts.isEmpty()) isLineStart = true;  // a lone sign, such as "=": nothing to say
    }

    private String languageOfAlphabet(String run, String wholeText) {
        int letter = 0;
        for (int i = 0; i < run.length() && !Character.isLetter(letter); i += Character.charCount(letter)) letter = run.codePointAt(i);
        switch (Character.UnicodeScript.of(letter)) {
            case HAN: case HIRAGANA: case KATAKANA:
                return isJapanese(run, wholeText) ? "ja" : "zh";
            case HANGUL: return "ko";
            case CYRILLIC: return Languages.sharingAlphabet("ru", pair);
            case GREEK: return "el";
            case ARABIC: return Languages.sharingAlphabet("ar", pair);
            case HEBREW: return Languages.sharingAlphabet("he", pair);
            case DEVANAGARI: return Languages.sharingAlphabet("hi", pair);
            default: return "th";
        }
    }

    private boolean isJapanese(String run, String wholeText) {
        if (pair.deck.equals("ja")) return !pair.home.equals("zh") || canBeJapanese(run);
        if (pair.home.equals("ja") && !pair.deck.equals("zh")) return true;
        return wholeText.matches("(?s).*[\\p{IsHiragana}\\p{IsKatakana}].*");
    }

    /** Simplified Chinese characters and the Chinese comma can't be Japanese. */
    private static boolean canBeJapanese(String run) {
        return run.indexOf('\uff0c') < 0 && Charset.forName("Shift_JIS").newEncoder().canEncode(run);
    }

    /** Adds text in Latin letters. onlyLanguage is the code of the language it has to be read in, or null to find out. */
    private void readLatin(String text, String onlyLanguage, boolean startsLine) {
        if (!Symbols.SOUND.matcher(text).find()) return;
        if (pair.homeHasOtherAlphabet() && LATIN.matcher(text).find()) {
            // Never the user's own language. Without a deck language it is most likely English.
            boolean isEnglish = "en".equals(onlyLanguage) || !pair.isLanguageDeck || pair.deckHasOtherAlphabet();
            onlyLanguage = isEnglish ? "en" : pair.deck;
        }
        // Sentences and "a: b" can each be in their own language.
        String[] pieces = text.replace(SLASH, "\n, ").split("(?<=[.?!;:])\\s+(?=\\S)|\n");
        List<Run> runs = new ArrayList<>();
        for (String piece : pieces) {
            TextLanguage language = onlyLanguage != null ? TextLanguage.HOME
                    : card.guesser.languageOfPiece(piece, sideLanguage, startsLine && runs.isEmpty(), lineFrom > 0);
            if (language == TextLanguage.MI || !isMixed && onlyLanguage == null) LanguageGuesser.addRun(runs, piece, language);
            else card.guesser.addRuns(runs, piece, language);
        }
        for (Run run : runs) {
            String said = Symbols.marksInWords(run.text, pair.codeOf(run.language == TextLanguage.MI ? TextLanguage.UNCLEAR : run.language));
            if (run.language == TextLanguage.DECK) said = withoutCapitals(said);
            said = tidy(said).replaceAll("\u2212\\s+(?=[.\\d])", "-");  // voices know "-2", not "\u2212 2"
            if (!Symbols.SOUND.matcher(said).find()) continue;
            String code = run.language == TextLanguage.HOME && onlyLanguage != null ? onlyLanguage : pair.codeOf(run.language);
            parts.add(code + ":" + said);
        }
    }

    /** Whole words in capitals would be spelled out by some Spanish voices. */
    private static String withoutCapitals(String text) {
        return text.length() > 2 && text.equals(text.toUpperCase(Locale.ROOT)) ? text.toLowerCase(Locale.ROOT) : text;
    }

    /** Without doubled, leading and trailing punctuation and spaces, which make voices stumble. */
    static String tidy(String text) {
        return text.replaceAll("\\s+", " ")
                .replaceAll("\\s+([,.;:?!])", "$1")
                .replaceAll("([¡¿(])\\s+", "$1")
                .replaceAll("([,;:])(?:\\s*[,;:])+", "$1")
                // not trim(): it would drop the marks
                .replaceAll("^[\\s,.;:/|)\\]\u2014\u2013-]+|[\\s,;:/|(\\[\u2014\u2013-]+$", "");
    }
}
