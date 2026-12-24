package com.reviewremote.helper.wording;

/**
 * Characters that mark something in a card's text between two steps of the wording. No card has control characters
 * of its own, so nothing on a card can be taken for one. None of them reaches the voice.
 *
 * They are Strings, not chars, because "" + 'a' + 'b' is text and 'a' + 'b' is a number.
 */
final class Mark {
    private Mark() {}

    /** Where a template has a field of the note. */
    static final String FIELD = "\u0001";
    /** The rest of this piece is English, whatever the card's languages are: "imperfective". */
    static final String IN_ENGLISH = "\u0002";
    /** The gap of a cloze card. */
    static final String GAP = "\u0003";
    static final String ARROW = "\u0004";
    static final String EQUALS = "\u0005";
    static final String NOT_EQUAL = "\u0006";
    static final String PLUS = "\u0007";
    static final String AND = "\b";
    /** A slash between two texts, which can each be in their own language. */
    static final String SLASH = "\u000e";
    static final String DIVIDED = "\u000f";
    /** A short pause. */
    static final String PAUSE = "\u0010";
    /** The rest of this piece is said with stress. */
    static final String STRESS = "\u0011";
    static final String BOLD = "\u0012";
    static final String BOLD_END = "\u0013";
    /** The rest of this piece is in the user's own language: the words of one of their rules. */
    static final String IN_HOME_LANGUAGE = "\u0014";
    static final String MINUS = "\u0015";
}
