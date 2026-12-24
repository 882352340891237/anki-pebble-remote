package com.reviewremote.helper.wording;

import static com.reviewremote.helper.wording.Mark.*;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns any card into something that sounds right when read aloud, with rules only: no audio in the cards, no AI
 * service and no internet, so a new text card works as soon as it is added.
 *
 * 1. {@link CardText}: the card's HTML becomes plain lines, without what can't be heard and without template labels and
 *    footers that are on every card. {@link Formulas} and {@link Pronunciation} do their part here.
 * 2. {@link LanguageGuesser}: which language each side is in, from word lists, and then from what this side of this
 *    kind of card usually is.
 * 3. {@link SideReader}: each line becomes parts to say in their own language. On the way, {@link RuleSet} applies the
 *    user's own rules, {@link BracketNotes}, {@link StressedMeanings} and {@link Articles} see to what people write
 *    around a word, and {@link Symbols} turns symbols into words.
 *
 * Nothing in this package uses Android, so it can be run and tested on a computer (tests/wording).
 */
public final class Wording {
    /** A card in words. A side with nothing to read is null. */
    public static final class Spoken {
        public String question, answer;
        /** The main language of each side. */
        public TextLanguage questionLanguage, answerLanguage;
        /** Whether the side has a picture, which may be all it has. */
        public boolean hasQuestionPicture, hasAnswerPicture;
    }

    private final WordLists wordLists;
    private final RuleSet rules;
    /** The user's own language. */
    private final String home;
    private final Map<String, String> homeNames;
    private final boolean addsArticles;

    /**
     * words and letters are the two files in assets (see {@link WordLists}). home is the code of the user's own
     * language. addsArticles: whether "the" and "to" are added to the English side of cards that leave them out.
     */
    public Wording(InputStream words, InputStream letters, String home, List<Rule> rules, boolean addsArticles) throws IOException {
        wordLists = new WordLists(words, letters);
        this.home = home;
        homeNames = home.equals("en") ? new java.util.HashMap<String, String>() : Languages.namesIn(home);
        this.rules = new RuleSet(rules);
        this.addsArticles = addsArticles;
    }

    /** The code of the language that a deck's name mentions, or null. */
    public String languageOfDeck(String name) {
        return Languages.inDeckName(name, home, homeNames);
    }

    /**
     * Words the card. deck is its full deck name. The usual languages are those that these sides mostly have on this
     * kind of card, or UNCLEAR if that isn't known yet. labels are the fixed texts of the card's template (see
     * {@link CardText#labels}).
     */
    public Spoken word(String questionHtml, String answerHtml, String deck, TextLanguage usualQuestion, TextLanguage usualAnswer,
            Set<String> labels) {
        CardLanguage card = new CardLanguage(languagesOf(deck, questionHtml + answerHtml), wordLists, rules);
        LanguagePair pair = card.pair;
        Spoken spoken = new Spoken();
        spoken.hasQuestionPicture = CardText.hasPicture(questionHtml);
        spoken.hasAnswerPicture = CardText.hasPicture(answerHtml);

        List<String> question = CardText.questionPart(CardText.toHear(questionHtml, pair.homeIsEnglish()), labels);
        List<String> answer = CardText.answerPart(CardText.toHear(answerHtml, pair.homeIsEnglish()), question, labels);
        boolean isChinese = Pronunciation.hasChinese(question) || Pronunciation.hasChinese(answer);
        question = Pronunciation.removed(question, isChinese);
        answer = Pronunciation.removed(withoutRepeats(answer), isChinese);
        // The gap of a cloze card was filled with a picture: there's nothing to say.
        if (spoken.hasAnswerPicture && isOnlyGaps(answer)) answer = new ArrayList<>();

        guessLanguages(spoken, card, question, answer, usualQuestion, usualAnswer);
        TextLanguage questionLanguage = spoken.questionLanguage, answerLanguage = spoken.answerLanguage;
        if (addsArticles && pair.homeIsEnglish() && pair.isLanguageDeck
                && questionLanguage == TextLanguage.HOME && answerLanguage == TextLanguage.DECK) {
            card.articles.addToMeaning(question, answer);
        }
        boolean isMixed = pair.isLanguageDeck || questionLanguage == TextLanguage.DECK || answerLanguage == TextLanguage.DECK;
        spoken.question = new SideReader(card, questionLanguage, true, isMixed).read(question);
        spoken.answer = new SideReader(card, answerLanguage, false, isMixed).read(answer);
        return spoken;
    }

    /** The deck's name says which language it teaches, or else the card's HTML may. */
    private LanguagePair languagesOf(String deck, String html) {
        String named = languageOfDeck(deck);
        boolean isMi = home.equals("en") && "mi".equals(named);
        String taught = isMi ? null : named != null ? named : Languages.inHtml(html, home);
        // Spanish has a word list, so outside language decks that is the one language that can be told from English.
        return new LanguagePair(taught != null ? taught : "es", home, taught != null, isMi);
    }

    /** Works out the language of both sides together, because one can settle the other. */
    private static void guessLanguages(Spoken spoken, CardLanguage card, List<String> questionLines, List<String> answerLines,
            TextLanguage usualQuestion, TextLanguage usualAnswer) {
        LanguagePair pair = card.pair;
        TextLanguage unclear = TextLanguage.UNCLEAR;
        // A meaning often has an example sentence under it, in the other language: the first lines count. With both
        // word lists, all lines together are the better guess.
        boolean firstLinesCount = pair.isLanguageDeck && !(pair.homeIsEnglish() && pair.deckIsSpanish());
        if (firstLinesCount) {
            questionLines = card.guesser.firstClearLine(questionLines);
            answerLines = card.guesser.firstClearLine(answerLines);
        }
        TextLanguage question = card.guesser.language(questionLines), answer = card.guesser.language(answerLines);
        if (pair.isLanguageDeck) {
            // A word that fits both ("sin", "hotel") is what this side usually is, or else the language that the other
            // side isn't.
            boolean isUsualKnown = usualQuestion != unclear && usualAnswer != unclear;
            if (question == unclear && answer != unclear && hasGap(questionLines)) {
                question = answer;  // the answer is the same sentence, filled in
            } else if (firstLinesCount && !isUsualKnown && (question == answer || question == unclear || answer == unclear)) {
                // Unclear, or both alike ("chat", "cat"): the side that looks more like the deck's language is that
                // one, unless both sides are clearly in one language.
                double questionScore = card.guesser.score(questionLines), answerScore = card.guesser.score(answerLines);
                if (Math.abs(questionScore - answerScore) > .5 && Math.min(Math.abs(questionScore), Math.abs(answerScore)) < 5) {
                    question = questionScore > answerScore ? TextLanguage.DECK : TextLanguage.HOME;
                    answer = pair.opposite(question);
                }
            }
            if (question == unclear) question = usualQuestion;
            if (answer == unclear) answer = usualAnswer;
            if (question == unclear && answer != unclear) question = pair.opposite(answer);
            if (answer == unclear && question != unclear) answer = pair.opposite(question);
            // Both the same is unusual: go by what this kind of card normally has.
            if (question == answer && isUsualKnown && usualQuestion != usualAnswer) {
                question = usualQuestion;
                answer = usualAnswer;
            }
        }
        if (question == unclear) question = usualQuestion;
        if (answer == unclear) answer = usualAnswer;
        // Nothing to go on, such as a bare number: on a two-language card it's the other language.
        if (question == unclear) question = pair.opposite(answer);
        if (answer == unclear) answer = pair.opposite(question);
        spoken.questionLanguage = question;
        spoken.answerLanguage = answer;
    }

    private static final Pattern NUMBERED_LINE = Pattern.compile("\\s*\\d{1,2}[.:)]\\s+(.+)");

    /** Without a numbered line that says what a line above it did: "pants", "1: pants". */
    private static List<String> withoutRepeats(List<String> lines) {
        Set<String> seen = new HashSet<>();
        List<String> out = new ArrayList<>();
        for (String line : lines) {
            Matcher m = NUMBERED_LINE.matcher(line);
            boolean isNumbered = m.matches();
            String key = CardText.key(isNumbered ? m.group(1) : line);
            if (!isNumbered || key.isEmpty() || !seen.contains(key)) out.add(line);
            seen.add(key);
        }
        return out;
    }

    private static boolean hasGap(List<String> lines) {
        for (String line : lines) if (line.contains(GAP)) return true;
        return false;
    }

    private static boolean isOnlyGaps(List<String> lines) {
        for (String line : lines) if (!CardText.key(line).isEmpty()) return false;
        return hasGap(lines);
    }
}
