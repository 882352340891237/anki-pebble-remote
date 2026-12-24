package com.reviewremote.helper.wording;

import static com.reviewremote.helper.wording.Mark.*;

import java.util.regex.Pattern;

/** Turns abbreviations and symbols into words, and drops signs that have no sound. */
final class Symbols {
    /** Something to say: a letter, a digit or a {@link Mark} that becomes a word. */
    static final Pattern SOUND = Pattern.compile("[\\p{L}\\p{N}" + GAP + EQUALS + NOT_EQUAL + PLUS + AND + "]");

    /** For cards with English or Spanish on them. */
    private static final String ENGLISH = "en", SPANISH = "es";
    /** Writes English words, so only for users whose own language is English. */
    private static final String WORDS = "words";
    private static final String UNIT = "[km\u00b5\u03bcc]?g|mcg|[mdc\u00b5\u03bc]?[lL]|[kcm\u00b5\u03bcn]?m|m?s|min|h|hr|day|m?mol|kcal|[kM]?J|IU";

    /** What to look for, what to say, and for whom if not for everyone. In this order: later ones see what earlier ones did. */
    private static final String[][] SYMBOLS = {
        {"[\u201c\u201d\u201e\u00ab\u00bb\"]", ""},
        {"[\u2018\u2019]", "'"},
        {"(?i)\\be\\.?g\\.?(?=[\\s,:(]|$)", "for example", ENGLISH},
        {"(?i)\\bi\\.e\\.?(?=[\\s,:]|$)", "that is", ENGLISH},
        {"(?i)\\bsth\\b\\.?", "something", ENGLISH},
        {"(?i)\\bsmth\\b\\.?", "something", ENGLISH},
        {"(?i)\\b(sb|smb)\\b\\.?", "somebody", ENGLISH},
        {"(?i)\\bs\\.o\\.", "someone", ENGLISH},
        {"\\bw/o\\b", "without", ENGLISH},
        {"\\bw/(?= |\\p{L})", "with ", ENGLISH},
        {"(?i)\\balgn\\b\\.?", "alguien", SPANISH},
        {"\\bUds?\\.", "ustedes", SPANISH},
        {"(?i)\\bLatAm\\b", "Latin America", ENGLISH},
        {"(?i)\\blit\\.(?=\\s)", "literally", ENGLISH},
        {"(?<![\\p{L}\\p{N}])([A-G])#(?![\\p{L}\\p{N}])", "$1 sharp", ENGLISH},
        {"(?i)\\bapprox\\b\\.?", "approximately", ENGLISH},
        {"!{2,}", "!"},
        {"\\b([Ee]l)/[Ll]a (\\p{L}+)o/a\\b", "$1 $2o, la $2a", SPANISH},
        {"\\b([Ee]l)/[Ll]a (\\p{L}+)", "$1 $2, la $2", SPANISH},
        // o/a endings: "nosotros/as" is "nosotros, nosotras"
        {"(\\p{L}+)(os)/as\\b", "$1$2, $1as", SPANISH},
        {"(\\p{L}+)o/-?a\\b", "$1o, $1a", SPANISH},
        {"(\\p{L}+)or/-?a\\b", "$1or, $1ora", SPANISH},
        {"(\\p{L}+)@s\\b", "$1os", SPANISH},
        // how English and other words are pronounced: a voice would read the signs one by one
        {"(?<=\\S)\\s*[/\\[](?=[^/\\[\\]]*[\u0250-\u02af\u02c8\u02cc\u02d0])[^/\\[\\]]{1,60}[/\\]]", " "},
        // blanks and pauses
        {"_{2,}", " " + GAP + " "},
        {"\\[\\s*(\\.\\.\\.|\u2026)\\s*\\]", " " + GAP + " "},
        {"\\[\u2026([^\\]\u2026]+)\u2026\\]", " $1 "},
        {"\\.{2,}|\u2026", ", "},
        // arrows and maths
        {"\\s*(->|=>|\u2192|\u21d2|\u27f6)\\s*", " " + ARROW + " "},
        {"(^|[\\s(\\[])=\\s+", "$1 " + EQUALS + " "},
        {"(\\d)\\+(?=\\s|$)", "$1 plus", WORDS},
        {"\\s*÷\\s*", " " + DIVIDED + " "},
        {"\\s*\u2260\\s*", " " + NOT_EQUAL + " "},
        {"\\s\\+\\s", " " + PLUS + " "},
        {"\\s*\u2248\\s*", ", about ", WORDS},
        {"(^|\\s)~\\s*(?=[$€£]?\\d)", "$1about ", WORDS},
        {"(\\d)\\s*[x\u00d7]\\s*(?=\\d)", "$1 times ", WORDS},
        {"\\s*\u2264\\s*", " at most ", WORDS},
        {"\\s*\u2265\\s*", " at least ", WORDS},
        {"(^|[\\s(])<\\s*(?=[-\u2212]?\\d)", "$1less than ", WORDS},
        {"(^|[\\s(])>\\s*(?=[-\u2212]?\\d)", "$1more than ", WORDS},
        {"\\s*\u2191\\s*(?=[\\p{L}\\d])|(?<=[\\p{L}\\d] ?)\u2191\\s*", " increased ", WORDS},
        {"\\s*\u2193\\s*(?=[\\p{L}\\d])|(?<=[\\p{L}\\d] ?)\u2193\\s*", " decreased ", WORDS},
        {"(?<=\\b[A-G])\u266f", " sharp", WORDS},
        {"(?<=\\b[A-G])\u266d", " flat", WORDS},
        {"(?<=\\d ?)(" + UNIT + ")/(" + UNIT + ")\\b", "$1 per $2", WORDS},
        {"\\s&\\s", " " + AND + " "},
        {"\\s*\u00b7\\s*|\\s*\u2022\\s*", ", "},
        {"(^|\\s)-(?=\\p{L})", "$1"},
        {"(?<=\\p{L})-(?=\\s|$)", ""},
        {"\\s[/|]\\s", " " + SLASH + " "},
        {"(?<=\\p{L})(?<!\\d ?\\p{L}{1,4})/(?=\\p{L})", ", "},
        // minus: "-2", "x = -2", "7 - 5 = ?" (but not "10 - 20 days")
        {"(^|[(=<>" + EQUALS + NOT_EQUAL + PLUS + ",]\\s*|\\p{L}\\s+)[-\u2212](?=[.\\d])", "$1 " + MINUS + " "},
        {"\\s*\u2212\\s*", " " + MINUS + " "},
        {"(?<=\\d) - (?=\\d.*[=" + EQUALS + "])", " " + MINUS + " "},
        {"\\s*\u221a\\s*(?=[\\p{L}\\d(])", " the square root of ", WORDS},
        {"\\s[\u2013\u2014-]\\s", ", "},
        {"^[-*\u2013\u2014]\\s*", ""},
        {"[*#´^\\\\\\{\\}~|]|[<>](?!\\s*[-\u2212]?\\d)", " "},
    };
    private static final Pattern[] SYMBOL_PATTERNS = new Pattern[SYMBOLS.length];
    static {
        for (int i = 0; i < SYMBOLS.length; i++) SYMBOL_PATTERNS[i] = Pattern.compile(SYMBOLS[i][0]);
    }

    /** Marks in English, in Spanish, and as signs for the voices of other languages, which know how to say them. */
    private static final String[][] SAID = {
        {ARROW, ", ", ", ", ", "},
        {EQUALS, "is", "es", "="},
        {NOT_EQUAL, "is not", "no es", "\u2260"},
        {PLUS, "plus", "más", "+"},
        {"\b", "and", "y", "&"},
        {DIVIDED, "divided by", "dividido por", "\u00f7"},
        {MINUS, "minus", "menos", "\u2212"},
    };

    private final LanguagePair pair;

    Symbols(LanguagePair pair) {
        this.pair = pair;
    }

    String replaced(String text) {
        for (int i = 0; i < SYMBOLS.length; i++) {
            if (isForThisCard(SYMBOLS[i])) text = SYMBOL_PATTERNS[i].matcher(text).replaceAll(SYMBOLS[i][1]);
        }
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < text.length(); ) {
            int codePoint = text.codePointAt(i);
            i += Character.charCount(codePoint);
            if (isSilent(codePoint)) out.append(' ');
            else out.appendCodePoint(codePoint);
        }
        return out.toString();
    }

    private boolean isForThisCard(String[] symbol) {
        return pair.homeIsEnglish() || symbol.length < 3 || symbol[2].equals(pair.home) || symbol[2].equals(pair.deck);
    }

    /** Emoji, dingbats and other signs with no sound. */
    private boolean isSilent(int codePoint) {
        // Most voices know these in their own language. For English there are words above.
        if (!pair.homeIsEnglish() && "\u2264\u2265\u2248\u221a\u221e".indexOf(codePoint) >= 0) return false;
        int type = Character.getType(codePoint);
        return type == Character.OTHER_SYMBOL && codePoint != '\u00b0' || type == Character.SURROGATE || type == Character.PRIVATE_USE
                || codePoint >= 0x1f000  // emoji
                || codePoint >= 0x2190 && codePoint < 0x2c00  // arrows, maths, boxes, dingbats
                || codePoint >= 0x3000 && codePoint < 0x3040  // Chinese and Japanese punctuation
                || codePoint == 0xfe0f || codePoint == 0x200d;  // parts of emoji
    }

    /** Says the marks for symbols in the language of the text around them. */
    static String marksInWords(String text, String languageCode) {
        for (String[] said : SAID) {
            String mark = said[0];
            String word = languageCode.equals("es") ? said[2] : languageCode.equals("en") ? said[1] : said[3];
            boolean isWord = Character.isLetter(word.charAt(0)) && !word.startsWith("is") && !word.equals("es");
            // "÷ divided by" already says it.
            if (isWord) text = text.replaceAll(mark + "\\s+" + word + "\\b", mark);
            text = text.replace(mark, word);
        }
        return text;
    }
}
