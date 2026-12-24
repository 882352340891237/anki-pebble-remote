package com.reviewremote.helper.wording;

/** The two languages of a card: the one being learned, and the user's own. */
final class LanguagePair {
    /** Codes, such as "es" and "en". */
    final String deck, home;
    /** Whether the deck (or the card) says what language it teaches. If not, "deck" is a guess and most text is in the user's own. */
    final boolean isLanguageDeck;
    /** Whether the deck is for "mi", which goes by {@link LanguageGuesser#miScore} instead of word lists. Only with English. */
    final boolean isMi;

    LanguagePair(String deck, String home, boolean isLanguageDeck, boolean isMi) {
        this.deck = deck;
        this.home = home;
        this.isLanguageDeck = isLanguageDeck;
        this.isMi = isMi;
    }

    /** Only English has a word list for the user's side, and the rules that write English words need it too. */
    boolean homeIsEnglish() {
        return home.equals("en");
    }

    /** Only Spanish has a word list for the deck's side. */
    boolean deckIsSpanish() {
        return deck.equals("es");
    }

    boolean deckHasOtherAlphabet() {
        return Languages.hasOtherAlphabet(deck);
    }

    boolean homeHasOtherAlphabet() {
        return Languages.hasOtherAlphabet(home);
    }

    /** The language that the other side of a card most likely has. */
    TextLanguage opposite(TextLanguage side) {
        return side == TextLanguage.HOME && isLanguageDeck ? TextLanguage.DECK : TextLanguage.HOME;
    }

    String codeOf(TextLanguage language) {
        switch (language) {
            case DECK: return deck;
            case HOME: return home;
            case MI: return "mi";
            default: return "en";
        }
    }
}
