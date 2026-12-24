package com.reviewremote.helper.wording;

/** Everything that depends on which two languages a card has, made anew for each card. */
final class CardLanguage {
    final LanguagePair pair;
    final RuleSet rules;
    final Symbols symbols;
    final LanguageGuesser guesser;
    final BracketNotes notes;
    final StressedMeanings stressedMeanings;
    final Articles articles;

    CardLanguage(LanguagePair pair, WordLists wordLists, RuleSet rules) {
        this.pair = pair;
        this.rules = rules;
        symbols = new Symbols(pair);
        guesser = new LanguageGuesser(pair, wordLists, symbols);
        notes = new BracketNotes(pair, rules);
        stressedMeanings = new StressedMeanings(notes);
        articles = new Articles(pair, wordLists, guesser, notes);
    }
}
