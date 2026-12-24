package com.reviewremote.helper.wording;

import static com.reviewremote.helper.wording.Mark.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Works out which of a card's two languages a text is in. Every word gets a score, more than 0 for the deck's language
 * and less than 0 for the user's own, and a text has the sum of its words. How the score is made depends on what the
 * app knows about the two languages:
 *
 * - Spanish and English: a word list for each, then the letters of the word.
 * - Another language and English: what isn't an English word is the other language, together with its letters.
 * - Any other two: the letters only.
 *
 * The weights and limits were found by trying them on large decks, not by a theory. Change one only with a comparison
 * of the wording of a big deck before and after.
 */
final class LanguageGuesser {
    private static final Pattern WORD = Pattern.compile("[\\p{L}']+(?:-[\\p{L}']+)*");
    /** Small words that the word lists can't settle, as they are in both or stand in many foreign sentences. */
    private static final Set<String> SPANISH_SMALL_WORDS = new HashSet<>(Arrays.asList(("a el la los las un una unos unas del al y o "
            + "en que con por para se es está son su sus mi mis tu tus lo le les te muy más qué cómo cuándo dónde quién "
            + "cuál si sí yo tú él ella nosotros vosotros ustedes usted ellos ellas pero como de ha he hay fue ser "
            + "estar tener hacer ir soy eres estoy está están ya nos os este esta esto ese esa eso sin sobre").split(" ")));
    private static final Set<String> ENGLISH_SMALL_WORDS = new HashSet<>(Arrays.asList(("the a an of to and is are in on for with "
            + "you i it that this not be or my he she we they do does did what how when why where who your his her its "
            + "from by at as was were have has had can will would if but so there their them us our which one "
            + "than then up out about into name names word words also called used don't doesn't versa per vs it's i'm you're isn't").split(" ")));
    /** In "y = mx + b", the y isn't Spanish and the a of "a + b" isn't English. */
    private static final Pattern FORMULA_SIGN = Pattern.compile("[=" + EQUALS + NOT_EQUAL + PLUS + MINUS + "\u00b2\u00b3^]");
    private static final Pattern MACRON = Pattern.compile("[āēīōūĀĒĪŌŪ]");
    /** Any word that "mi" can have: every syllable ends in a vowel. */
    private static final Pattern MI_WORD = Pattern.compile("(?:(?:ng|wh|[hkmnprtw])?[aeiouāēīōū])+");

    private final LanguagePair pair;
    private final WordLists wordLists;
    private final Symbols symbols;

    LanguageGuesser(LanguagePair pair, WordLists wordLists, Symbols symbols) {
        this.pair = pair;
        this.wordLists = wordLists;
        this.symbols = symbols;
    }

    // ---- a side

    /** A side's language over all its lines, or UNCLEAR. */
    TextLanguage language(List<String> lines) {
        String text = outsideBrackets(lines);
        if (pair.isMi) {
            int score = miScore(text);
            return score > 0 ? TextLanguage.MI : score < 0 ? TextLanguage.HOME : TextLanguage.UNCLEAR;
        }
        double score = score(text);
        // A deck that isn't about a language has few foreign texts, so those need to be clearer.
        if (score >= (pair.isLanguageDeck ? 2 : 4)) return TextLanguage.DECK;
        return score <= -2 ? TextLanguage.HOME : TextLanguage.UNCLEAR;
    }

    double score(List<String> lines) {
        return score(outsideBrackets(lines));
    }

    /** Notes in brackets are often in the other language. */
    private String outsideBrackets(List<String> lines) {
        StringBuilder text = new StringBuilder();
        for (String line : lines) text.append(' ').append(Brackets.PAIR.matcher(symbols.replaced(line)).replaceAll(" "));
        return text.toString();
    }

    /** The first line that says something. */
    List<String> firstClearLine(List<String> lines) {
        for (String line : lines) {
            List<String> only = Collections.singletonList(line);
            if (score(only) != 0) return only;
        }
        return lines;
    }

    // ---- a piece of a side

    /** A part of a text that is all in one language. */
    static final class Run {
        String text;
        final TextLanguage language;

        Run(String text, TextLanguage language) {
            this.text = text;
            this.language = language;
        }
    }

    /** Adds text to a list of runs, to the last one if that has the same language. */
    static void addRun(List<Run> runs, String text, TextLanguage language) {
        Run last = runs.isEmpty() ? null : runs.get(runs.size() - 1);
        if (last != null && last.language == language) last.text += " " + text;
        else runs.add(new Run(text, language));
    }

    /**
     * The language of one piece: its own if that is clear, else the side's. startsLine: nothing on this line was said
     * before it. isBelow: there are lines above this one.
     */
    TextLanguage languageOfPiece(String text, TextLanguage side, boolean startsLine, boolean isBelow) {
        // Other languages have macrons too, but not Spanish or English.
        if (pair.homeIsEnglish() && pair.deckIsSpanish() && MACRON.matcher(text).find()) return TextLanguage.MI;
        if (pair.isMi) {
            int score = miScore(text);
            return score > 0 ? TextLanguage.MI : score == 0 ? side : TextLanguage.HOME;
        }
        double score = score(text);
        // Beside another alphabet, English words are English, and "kitab" isn't.
        if (pair.homeIsEnglish() && pair.isLanguageDeck && pair.deckHasOtherAlphabet() && score != 0) {
            return score > 0 ? TextLanguage.DECK : TextLanguage.HOME;
        }
        double needed;  // how clear a piece must be to differ from its side
        if (startsLine && text.trim().split("\\s+").length <= 2) needed = 3.6;  // a word or two don't say much ("red, rojo")
        else if (pair.homeIsEnglish() && pair.deckIsSpanish()) needed = 2;
        else needed = isBelow ? .5 : 1.5;  // an example sentence is often in the other language
        double lean = side == TextLanguage.DECK ? needed : side == TextLanguage.HOME ? -needed : 0;
        return score + lean > 0 ? TextLanguage.DECK : TextLanguage.HOME;
    }

    /** Splits a text so that words of the other language inside a sentence get the right voice. */
    void addRuns(List<Run> runs, String text, TextLanguage language) {
        List<int[]> words = new ArrayList<>();  // where each word starts and ends
        List<Integer> foreign = new ArrayList<>();  // see isForeign
        Matcher m = WORD.matcher(text);
        while (m.find()) {
            words.add(new int[] {m.start(), m.end()});
            foreign.add(isForeign(m.group(), language, foreign.isEmpty()));
        }
        TextLanguage other = language == TextLanguage.DECK ? TextLanguage.HOME : TextLanguage.DECK;
        int done = 0;
        for (int i = 0; i < words.size(); i++) {
            if (foreign.get(i) != 1) continue;
            int first = i, last = i;
            // Take in unclear words on both sides, as long as nothing but a space is between them.
            while (first > 0 && foreign.get(first - 1) == 0 && words.get(first - 1)[0] >= done
                    && areNeighbours(text, words, first - 1) && isSmallWordOfOther(text, words.get(first - 1), language)) first--;
            while (last + 1 < words.size() && areNeighbours(text, words, last)
                    && (foreign.get(last + 1) == 1
                    || foreign.get(last + 1) == 0 && isSmallWordOfOther(text, words.get(last + 1), language))) last++;
            // Spanish uses single English words as its own ("el chef"), and says them its own way.
            if (language == TextLanguage.DECK && last == first && words.size() > 1) continue;
            int start = words.get(first)[0], end = words.get(last)[1];
            if (start > done) addRun(runs, text.substring(done, start), language);
            addRun(runs, text.substring(start, end), other);
            done = end;
            i = last;
        }
        if (!SideReader.tidy(text.substring(done)).isEmpty()) addRun(runs, text.substring(done), language);
    }

    private static boolean areNeighbours(String text, List<int[]> words, int i) {
        return text.substring(words.get(i)[1], words.get(i + 1)[0]).trim().isEmpty();
    }

    private boolean isSmallWordOfOther(String text, int[] word, TextLanguage language) {
        if (!pair.deckIsSpanish()) return false;
        String bare = bare(text.substring(word[0], word[1]));
        return (language == TextLanguage.DECK ? ENGLISH_SMALL_WORDS : SPANISH_SMALL_WORDS).contains(bare) && bare.length() > 1;
    }

    /** Whether a word is clearly in the other language, and not a word of this one: 1 yes, -1 no, 0 can't tell. */
    private int isForeign(String word, TextLanguage language, boolean isFirst) {
        String bare = bare(word);
        boolean inDeckLanguage = language == TextLanguage.DECK;
        if (bare.length() < 2 || bare.indexOf('\'') >= 0 || !pair.homeIsEnglish()) return 0;
        if (!pair.deckIsSpanish()) return !inDeckLanguage && hasNonAscii(bare) ? 1 : 0;

        boolean isMine = inDeckLanguage ? wordLists.isSpanish(bare) : wordLists.isEnglish(bare);
        boolean isTheirs = inDeckLanguage ? wordLists.isEnglish(bare) : wordLists.isSpanish(bare);
        boolean isMySmallWord = (inDeckLanguage ? SPANISH_SMALL_WORDS : ENGLISH_SMALL_WORDS).contains(bare);
        boolean isTheirSmallWord = (inDeckLanguage ? ENGLISH_SMALL_WORDS : SPANISH_SMALL_WORDS).contains(bare);
        if (isMySmallWord) return isTheirSmallWord ? 0 : -1;
        if (isTheirSmallWord) return isMine ? 0 : 1;
        if (!inDeckLanguage && bare.matches(".*[áéíóúñ].*")) return 1;
        if (isMine) return isTheirs ? 0 : -1;
        if (!isFirst && !Character.isLowerCase(word.charAt(0))) return 0;  // names
        if (!inDeckLanguage && bare.length() < 4) return 0;
        if (isTheirs) return 1;
        if (word.indexOf('-') > 0) return 0;
        return !inDeckLanguage && wordLists.spanishByLetters(bare) > 4 ? 1 : 0;
    }

    // ---- scores

    /** How much a text is in the deck's language (+) or the user's own (-). 0 means there's nothing to go on. */
    double score(String text) {
        double sum = 0;
        Matcher m = WORD.matcher(text);
        boolean isFormula = FORMULA_SIGN.matcher(text).find();
        while (m.find()) {
            if (isFormula && m.group().length() == 1 || !pair.isLanguageDeck && isSymbol(text, m)) continue;
            sum += wordScore(m.group());
        }
        if (text.indexOf('¿') >= 0 || text.indexOf('¡') >= 0) sum += 4;
        return sum;
    }

    /** The O of "O2" and "SE" for "standard error" aren't Spanish words. */
    private static boolean isSymbol(String text, Matcher word) {
        String symbol = word.group();
        if (symbol.length() > 2 || !symbol.equals(symbol.toUpperCase(Locale.ROOT))) return false;
        boolean hasDigit = word.end() < text.length() && Character.isDigit(text.charAt(word.end()));
        return hasDigit || symbol.length() == 2;
    }

    private double wordScore(String word) {
        String bare = bare(word);
        if (bare.isEmpty()) return 0;
        if (!pair.homeIsEnglish()) return scoreByLetters(bare);
        return pair.deckIsSpanish() ? spanishOrEnglish(word, bare) : otherOrEnglish(bare);
    }

    /** Without word lists. */
    private double scoreByLetters(String bare) {
        if (!pair.isLanguageDeck) return -3;
        if (pair.homeHasOtherAlphabet()) return 3;  // these words are in Latin letters
        if (pair.deckHasOtherAlphabet()) return -3;
        if (bare.length() < 2) return 0;
        return within(3.5, wordLists.byLetters(bare, pair.deck, pair.home));
    }

    /** With the English word list only. */
    private double otherOrEnglish(String bare) {
        if (hasNonAscii(bare)) return 3.5;
        if (bare.length() == 1) return 0;
        double byList = ENGLISH_SMALL_WORDS.contains(bare) ? -2.5 : wordLists.isEnglish(bare) ? -1.5 : 2;
        if (pair.deckHasOtherAlphabet()) return byList;
        // "la", "chat" and "table" are in the English list too: the letters say how French they are.
        return byList * .8 + scoreByLetters(bare) * .6;
    }

    private double spanishOrEnglish(String word, String bare) {
        boolean isSmallSpanish = SPANISH_SMALL_WORDS.contains(bare), isSmallEnglish = ENGLISH_SMALL_WORDS.contains(bare);
        if (isSmallSpanish != isSmallEnglish) return isSmallSpanish ? 2.5 : -2.5;
        if (isSmallSpanish || bare.length() == 1) return 0;
        if (bare.matches(".*[áéíóúñü].*")) return 3.5;
        boolean isSpanish = wordLists.isSpanish(bare), isEnglish = wordLists.isEnglish(bare);
        if (word.indexOf('-') > 0 && !isSpanish && !isEnglish) {
            double sum = 0;
            for (String part : word.split("-")) sum += wordScore(part);
            return within(3, sum);
        }
        double byLetters = wordLists.spanishByLetters(bare);
        if (isSpanish && isEnglish) return within(1, byLetters / 2);
        if (isSpanish) return 2.5 + within(1, byLetters);
        if (isEnglish) return -2.5 + within(1, byLetters);
        return within(1.5, byLetters);
    }

    private static double within(double limit, double value) {
        return Math.max(-limit, Math.min(limit, value));
    }

    private static boolean hasNonAscii(String word) {
        return word.matches(".*[^\\x00-\\x7f'].*");
    }

    /** As in the word lists: in lower case, without "'s", hyphens and quotes. */
    private static String bare(String word) {
        String bare = word.toLowerCase(Locale.ROOT);
        if (bare.endsWith("'s")) bare = bare.substring(0, bare.length() - 2);
        return bare.replaceAll("^'+|'+$|-", "");
    }

    /** More than 0: "mi", less than 0: English, 0: can't tell (numbers, or words that fit both). */
    private int miScore(String text) {
        int score = 0;
        Matcher m = WORD.matcher(text);
        while (m.find()) {
            String bare = bare(m.group());
            if (MACRON.matcher(bare).find()) score += 3;
            else if (!MI_WORD.matcher(bare).matches()) score -= 3;
            else if (!ENGLISH_SMALL_WORDS.contains(bare) && bare.length() >= 2 && !wordLists.isEnglish(bare)) score += 2;
        }
        return score;
    }
}
