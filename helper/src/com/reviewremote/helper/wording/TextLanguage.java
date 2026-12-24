package com.reviewremote.helper.wording;

/**
 * What language a text is in, as seen from the card. Which two languages DECK and HOME are is in
 * {@link LanguagePair}. The order matters: the app keeps counts for each kind of card in this order.
 */
public enum TextLanguage {
    /** It could be either. */
    UNCLEAR,
    /** The language that is being learned. */
    DECK,
    /** The user's own. */
    HOME,
    /** "mi" has spelling rules of its own, so it is told apart without a word list, in any deck. */
    MI;

    /** The language that a side of a kind of card usually has, from how often each was seen. */
    public static TextLanguage usual(int[] seen) {
        int best = 0, sum = 0;
        for (int i = 1; i < seen.length; i++) {
            sum += seen[i];
            if (seen[i] > (best == 0 ? 0 : seen[best])) best = i;
        }
        boolean clear = best != 0 && seen[best] * 10 >= sum * 7;
        return clear ? values()[best] : UNCLEAR;
    }
}
