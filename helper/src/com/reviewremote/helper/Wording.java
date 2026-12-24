package com.reviewremote.helper;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns any card into something that sounds right when read aloud, with rules only: no audio in
 * the cards, no AI service and no internet, so a new text card works as soon as it is added.
 *
 * 1. The card's HTML becomes plain lines, without what can't be heard (scripts, hidden text,
 *    pictures, small print) and without template labels and footers that are on every card.
 * 2. Abbreviations and symbols become words: "mesa (nf)" is read as "la mesa".
 * 3. Each piece of text is read in its own language. That comes from a word list
 *    (assets/words.bin), then from what this side of this kind of card usually is.
 *
 * No Android classes in here, so it can be run and tested on a computer (see tools/).
 */
final class Wording {
    /**
     * Text languages. ES is the language being learned: Spanish, or another one
     * if the deck's name says so ("French::Verbs"). Only Spanish has a word list; for the others,
     * whatever isn't English is taken for the deck's language.
     */
    static final int ANY = 0, ES = 1, EN = 2, MI = 3;
    private static final String[] CODE = {"en", "es", "en", "mi"};
    private static final String[] DECK_LANGUAGES = ("es spanish español espanol castellano,fr french français francais,"
            + "de german deutsch,it italian italiano,pt portuguese português portugues,nl dutch nederlands,sv swedish svenska,"
            + "nb norwegian norsk,da danish dansk,fi finnish suomi,pl polish polski,cs czech čeština,tr turkish türkçe,"
            + "id indonesian,vi vietnamese,ro romanian,hu hungarian magyar,ca catalan català,ja japanese kanji 日本語,"
            + "zh chinese mandarin hsk 中文,ko korean 한국어,ru russian русский,uk ukrainian,el greek,ar arabic,he hebrew,"
            + "hi hindi,th thai,fa farsi,mi reo").split(",");
    /** The user's own language, in the EN slot. Only English has a word list; see {@link #setHome}. */
    private String home = "en";
    private boolean homeEnglish = true;
    /** The code of the language in the ES slot, for the card being worded. */
    private String other = "es";
    private boolean isSpanish = true, languageDeck;

    /** The language a deck teaches, going by its name, or null. "mi" has its own rules (see miWords). */
    private String taught(String deck) {
        String l = named(deck);
        return homeEnglish && "mi".equals(l) ? null : l;
    }

    private static final Pattern LANG = Pattern.compile("(?i)<[a-z0-9]+\\b[^>]*?\\slang=[\"']?([a-z]{2})\\b");

    /** The language that the card's own HTML gives for a part of it (lang="ja"), or null. */
    private String marked(String html) {
        Matcher m = LANG.matcher(html);
        while (m.find()) {
            String code = m.group(1).toLowerCase(Locale.ROOT);
            if (!code.equals(home) && !code.equals("en") && LANGUAGE_NAMES.containsValue(code)) return code;
        }
        return null;
    }

    private static String plainLetters(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
    }

    /** The same with "mi" included. */
    synchronized String named(String deck) {
        Set<String> words = new HashSet<>(Arrays.asList(deck.toLowerCase(Locale.ROOT).replace("latin america", "").split("[^\\p{L}]+")));
        for (Map<String, String> names : Arrays.asList(LANGUAGE_NAMES, homeNames)) {
            for (Map.Entry<String, String> l : names.entrySet()) {
                if (words.contains(l.getKey()) && !l.getValue().equals(home)) return l.getValue();
            }
        }
        return null;
    }

    /** Names a deck can have for its language, and the code. */
    private static final Map<String, String> LANGUAGE_NAMES = new LinkedHashMap<>();
    static {
        for (String l : DECK_LANGUAGES) {
            String[] n = l.split(" ");
            for (int i = 1; i < n.length; i++) LANGUAGE_NAMES.put(n[i], n[0]);
            addLanguage(n[0]);
        }
        // Every other language that Android knows by a name of one word.
        for (String code : Locale.getISOLanguages()) if (code.length() == 2) addLanguage(code);
        // These are more often a country or an English word.
        for (String n : "tonga nauru kongo ido".split(" ")) LANGUAGE_NAMES.remove(n);
    }

    /** Its English name, with and without accents. */
    private static void addLanguage(String code) {
        String name = new Locale(code).getDisplayLanguage(Locale.ENGLISH).toLowerCase(Locale.ROOT);
        for (String n : new String[] {name, plainLetters(name)}) if (!LANGUAGE_NAMES.containsKey(n)) LANGUAGE_NAMES.put(n, code);
    }

    /** A card in words. question or answer is null if that side has nothing to read. */
    static final class Spoken {
        String question, answer;
        /** The main language of each side, or ANY if it could be either. */
        int questionLang, answerLang;
        /** Whether the side has a picture, which may be all it has. */
        boolean questionPicture, answerPicture;
    }

    // ---- a home language other than English

    /** How typical each letter triple is of a language (see tools/make_letters.py). */
    private final Map<String, byte[]> letters = new HashMap<>();
    /** The languages' names in the user's own language: "Englisch". */
    private Map<String, String> homeNames = new LinkedHashMap<>();
    /** Languages in other alphabets. Of those that share one, the first is meant unless the deck or the user says otherwise. */
    private static final List<List<String>> ALPHABETS = Arrays.asList(
            Arrays.asList("ru", "uk", "bg", "sr", "mk", "be", "kk", "ky", "mn", "tg"), Arrays.asList("ar", "fa", "ur", "ps", "ug", "sd"),
            Arrays.asList("hi", "mr", "ne", "sa"), Arrays.asList("he", "yi"), Arrays.asList("el"), Arrays.asList("th"),
            Arrays.asList("ja"), Arrays.asList("zh"), Arrays.asList("ko"));

    /** The languages that can be the user's own. */
    static final List<String> HOMES = Arrays.asList(("en ar bg bs ca cs da de el es fa fi fr he hi hr hu id is it ja ko lt lv "
            + "mk ms nb nl pl pt ro ru sk sl sr sv th tl tr uk ur vi zh").split(" "));

    /**
     * Sets the user's own language, and how words look in each language (made by tools/make_letters.py).
     * With English, the word lists are used as well.
     */
    synchronized void setHome(String code, InputStream file) throws IOException {
        home = code;
        homeEnglish = code.equals("en");
        letters.clear();
        homeNames = new LinkedHashMap<>();
        DataInputStream in = new DataInputStream(file);
        try {
            byte[] name = new byte[4];
            while (in.read(name, 0, 1) == 1) {
                in.readFully(name, 1, 3);
                byte[] table = new byte[TRIPLES];
                in.readFully(table);
                letters.put(new String(name, "US-ASCII").trim(), table);
            }
        } finally {
            in.close();
        }
        if (homeEnglish) return;
        for (String l : new LinkedHashSet<>(LANGUAGE_NAMES.values())) {
            String n = new Locale(l).getDisplayLanguage(new Locale(home)).toLowerCase(Locale.ROOT);
            homeNames.put(n, l);
            homeNames.put(plainLetters(n), l);
        }
    }

    private static boolean otherAlphabet(String code) {
        for (List<String> a : ALPHABETS) if (a.contains(code)) return true;
        return false;
    }

    /** One word: the deck's language (+) or the user's own (-). */
    private double byLetters(String w) {
        if (!languageDeck) return -3;
        if (otherAlphabet(home)) return 3;  // these words are in Latin letters
        if (otherAlphabet(other)) return -3;
        if (w.length() < 2) return 0;
        byte[] theirs = table(other), mine = table(home);
        String s = "^" + w + "$";
        double sum = 0;
        for (int i = 0; i + 3 <= s.length(); i++) {
            int at = (fnv(s.substring(i, i + 3)) & 0x7fffffff) % TRIPLES;
            sum += (theirs == null ? 0 : theirs[at]) - (mine == null ? 0 : mine[at]);
        }
        return Math.max(-3.5, Math.min(3.5, sum / 20));
    }

    private byte[] table(String code) {
        return letters.get("bs hr sr".contains(code) ? "sh" : code);
    }

    private static final int TRIPLES = 16384;
    private final int[] spanish, english;
    private final byte[] triples = new byte[TRIPLES];

    Wording(InputStream words) throws IOException {
        DataInputStream in = new DataInputStream(words);
        try {
            spanish = ints(in);
            english = ints(in);
            in.readFully(triples);
        } finally {
            in.close();
        }
    }

    private static int[] ints(DataInputStream in) throws IOException {
        byte[] b = new byte[in.readInt() * 4];
        in.readFully(b);
        int[] a = new int[b.length / 4];
        java.nio.ByteBuffer.wrap(b).asIntBuffer().get(a);
        return a;
    }

    /**
     * Words the card. deck is its full deck name. usualQ and usualA are the languages these sides
     * usually are on this kind of card (ANY if not known yet). labels are the fixed texts of the
     * card's template (see {@link #labels}).
     */
    synchronized Spoken word(String questionHtml, String answerHtml, String deck, int usualQ, int usualA, Set<String> labels) {
        String taught = taught(deck);
        if (taught == null && named(deck) == null) taught = marked(questionHtml + answerHtml);
        languageDeck = taught != null;
        other = languageDeck ? taught : "es";
        isSpanish = other.equals("es");
        Spoken s = new Spoken();
        s.questionPicture = PICTURE.matcher(visible(questionHtml)).find();
        s.answerPicture = PICTURE.matcher(visible(answerHtml)).find();
        List<String> q = lines(questionHtml, true, homeEnglish), a = lines(answerHtml, true, homeEnglish);
        q = questionPart(q, labels);
        a = answerPart(a, q, labels);
        boolean chinese = HAN.matcher(q + " " + a).find();
        q = withoutSounds(q, chinese);
        a = withoutSounds(withoutRepeats(a), chinese);
        // The gap of a cloze card was filled with a picture: there's nothing to say.
        if (s.answerPicture && onlyGaps(a)) a = new ArrayList<>();

        boolean mi = homeEnglish && "mi".equals(named(deck));
        // A meaning often has an example sentence under it, in the other language: the first lines count.
        boolean firstLines = languageDeck && !(homeEnglish && isSpanish);
        List<String> qFirst = firstLines ? first(q) : q, aFirst = firstLines ? first(a) : a;
        int lq = language(qFirst, mi), la = language(aFirst, mi);
        if (languageDeck) {
            // A word that fits both ("sin", "hotel") is what this side usually is, or else the
            // language that the other side isn't.
            if (lq == ANY && la != ANY && gap(q)) lq = la;  // the answer is the same sentence, filled in
            else if (firstLines && (usualQ == ANY || usualA == ANY) && (lq == la || lq == ANY || la == ANY)) {
                // Unclear, or both alike ("chat", "cat"): the side that looks more like the deck's
                // language is that one, unless both sides are clearly in one language.
                double sq = score(qFirst), sa = score(aFirst);
                if (Math.abs(sq - sa) > .5 && Math.min(Math.abs(sq), Math.abs(sa)) < 5) {
                    lq = sq > sa ? ES : EN;
                    la = sq > sa ? EN : ES;
                }
            }
            if (lq == ANY) lq = usualQ;
            if (la == ANY) la = usualA;
            if (lq == ANY && la != ANY) lq = la == ES ? EN : ES;
            if (la == ANY && lq != ANY) la = lq == ES ? EN : ES;
            // Both the same is unusual: go by what this kind of card normally has.
            if (lq == la && usualQ != ANY && usualA != ANY && usualQ != usualA) {
                lq = usualQ;
                la = usualA;
            }
        }
        if (lq == ANY) lq = usualQ;
        if (la == ANY) la = usualA;
        // Nothing to go on, such as a bare number: on a two-language card it's the other language.
        if (lq == ANY) lq = la == ES || la == MI ? EN : deckLanguage(la);
        if (la == ANY) la = lq == ES || lq == MI ? EN : deckLanguage(lq);
        s.questionLang = lq;
        s.answerLang = la;
        // Elsewhere, an odd word is more likely to be slang or a name than Spanish.
        boolean mixed = languageDeck || lq == ES || la == ES;
        if (sayThe && homeEnglish && languageDeck && lq == EN && la == ES) {
            if (nounWithArticle(a)) addToMeaning(q, "the ", NO_THE);
            else if (verb(a)) addToMeaning(q, "to ", NO_TO);
        }
        s.question = speak(q, lq, mi, mixed, true);
        s.answer = speak(a, la, mi, mixed, false);
        return s;
    }

    /** The language that a side usually has, from how often each was seen; ANY while that's unclear. */
    static int usual(int[] seen) {
        int best = ANY, sum = 0;
        for (int i = 1; i < seen.length; i++) {
            sum += seen[i];
            if (best == ANY ? seen[i] > 0 : seen[i] > seen[best]) best = i;
        }
        return best != ANY && seen[best] * 10 >= sum * 7 ? best : ANY;
    }

    private static final Pattern HAN = Pattern.compile("[\\p{IsHan}]");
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

    /** The lines without phonetic spelling, unless there's nothing else. chinese: the card has Chinese characters. */
    private static List<String> withoutSounds(List<String> lines, boolean chinese) {
        List<String> out = new ArrayList<>();
        for (String l : lines) {
            String t = PHONETIC.matcher(l).replaceAll(" ");
            String bare = t.replaceAll("[\u0012\u0013]", "").trim();
            if (PHONETIC_LINE.matcher(bare).matches() || chinese && PINYIN.matcher(bare).matches()) continue;
            if (t.equals(l)) out.add(l);
            else if (SOUND.matcher(bare).find()) out.add(t.replaceAll("\\s+", " ").trim());
        }
        return out.isEmpty() ? lines : out;
    }

    private static final Pattern NUMBERED = Pattern.compile("\\s*\\d{1,2}[.:)]\\s+(.+)");

    /** Without a numbered line that says what a line above it did: "pants", "1: pants". */
    private static List<String> withoutRepeats(List<String> lines) {
        Set<String> seen = new HashSet<>();
        List<String> out = new ArrayList<>();
        for (String l : lines) {
            Matcher m = NUMBERED.matcher(l);
            boolean numbered = m.matches();
            String k = key(numbered ? m.group(1) : l);
            if (!numbered || k.isEmpty() || !seen.contains(k)) out.add(l);
            seen.add(k);
        }
        return out;
    }

    private static boolean onlyGaps(List<String> lines) {
        for (String l : lines) if (!l.replaceAll("[^\\p{L}\\p{N}]", "").isEmpty()) return false;
        return gap(lines);
    }

    /** The first line that says something. */
    private List<String> first(List<String> lines) {
        for (String l : lines) if (score(Arrays.asList(l)) != 0) return Arrays.asList(l);
        return lines;
    }

    private static boolean gap(List<String> lines) {
        for (String l : lines) if (l.indexOf('\u0003') >= 0) return true;
        return false;
    }

    private int deckLanguage(int otherSide) {
        if (otherSide != EN) return EN;
        return languageDeck ? ES : EN;
    }


    // ------------------------------------------------------------------ 1. HTML to lines

    /** A tag, allowing for ">" inside its quoted attributes. */
    private static final String TAG = "</?[a-zA-Z](?:[\"'](?=\\s*>)|[^>\"']|\"[^\"]*\"|'[^']*')*+>";
    private static final Pattern ANY_TAG = Pattern.compile(TAG);
    private static final Pattern PICTURE = Pattern.compile("(?i)<(img|svg|canvas|video)\\b");
    private static final Pattern PICTURE_TAG = Pattern.compile("(?i)<img\\b(?:[^>\"']|\"[^\"]*\"|'[^']*')*+>");
    private static final Pattern NOT_TEXT = Pattern.compile(
            "(?is)<!--.*?-->|<a\\b[^>]*class=[\"']?hint\\b.*?</a\\s*>|<(script|style|svg|button|audio|video|rt|rp)\\b.*?</\\1\\s*>|\\[(sound|anki):[^\\]]*\\]|\\[\\[type:[^\\]]*\\]\\]");
    /** Opening tag of an element that is hidden or in tiny print (such as a rank number). */
    private static final Pattern HIDDEN = Pattern.compile(
            "(?i)<([a-z0-9]+)\\b(?=[^>]*?"
            + "(?:display:\\s*none|visibility:\\s*hidden|font-size:\\s*(?:\\d|1[0-2])px|\\saria-hidden=[\"']?true)"
            + "|(?:[^>\"']|\"[^\"]*\"|'[^']*')*?\\shidden(?=[\\s=/>]))"
            + "(?:[\"'](?=\\s*>)|[^>\"']|\"[^\"]*\"|'[^']*')*+>");
    private static final Pattern BREAK = Pattern.compile(
            "(?i)</?(br|div|p|li|ul|ol|tr|table|h[1-6]|blockquote|section|center|pre|dd|dt)\\b(?:[\"'](?=\\s*>)|[^>\"']|\"[^\"]*\"|'[^']*')*+>");
    private static final Pattern BOLD = Pattern.compile("(?i)<(b|strong|u)\\b(?:[\"'](?=\\s*>)|[^>\"']|\"[^\"]*\"|'[^']*')*+>");
    private static final Pattern BOLD_END = Pattern.compile("(?i)</(b|strong|u)\\s*>");
    private static final Pattern RULE = Pattern.compile("(?i)<hr\\b(?:[\"'](?=\\s*>)|[^>\"']|\"[^\"]*\"|'[^']*')*+>");
    /** Stands for a line drawn across the card. */
    private static final String SEPARATOR = "\u2014";

    private static String visible(String html) {
        String s = NOT_TEXT.matcher(html == null ? "" : html).replaceAll(" ");
        for (int from = 0, guard = 0; guard < 200; guard++) {
            Matcher m = HIDDEN.matcher(s);
            if (!m.find(from)) break;
            int end = closing(s, m.end(), m.group(1));
            s = s.substring(0, m.start()) + " " + s.substring(end);
            from = m.start();
        }
        return s;
    }

    /** Where the element that opened just before "from" ends (an unclosed one ends at its line). */
    private static int closing(String s, int from, String tag) {
        Matcher m = Pattern.compile("(?i)<(/?)" + tag + "\\b[^>]*>").matcher(s);
        int depth = 1, at = from;
        while (m.find(at)) {
            depth += m.group(1).isEmpty() ? 1 : -1;
            if (depth == 0) return m.end();
            at = m.end();
        }
        return from;
    }

    static List<String> lines(String html) {
        return lines(html, true, true);
    }

    private static final Pattern TYPED = Pattern.compile("\\[\\[type:(?:nc:)?([^\\]:]+)\\]\\]");

    /**
     * The answer with the field that is to be typed filled in. AnkiDroid only gives its name,
     * "[[type:Capital]]", and on many cards that field is the whole answer.
     */
    static String typed(String answerHtml, String[] names, String[] fields) {
        Matcher m = TYPED.matcher(answerHtml);
        StringBuffer b = new StringBuffer();
        while (m.find()) {
            int i = Arrays.asList(names).indexOf(m.group(1).trim());
            String value = i >= 0 && i < fields.length ? fields[i] : "";
            // Often the template shows the same field again below.
            boolean shown = value.trim().isEmpty() || answerHtml.contains(value) || b.indexOf(value) >= 0;
            m.appendReplacement(b, Matcher.quoteReplacement(shown ? " " : "<div>" + value + "</div>"));
        }
        return m.appendTail(b).toString();
    }

    /** Both sides as plain text to look at, without the repeated question or the template's labels. */
    static String[] plain(String questionHtml, String answerHtml, Set<String> labels) {
        List<String> q = lines(questionHtml, false, false), a = lines(answerHtml, false, false);
        q = questionPart(q, labels);
        a = answerPart(a, q, labels);
        return new String[] {join(q), join(a)};
    }

    /** One field of a note as plain text. */
    static String plainField(String html) {
        return join(lines(html, false, false));
    }

    private static String join(List<String> lines) {
        StringBuilder b = new StringBuilder();
        for (String l : lines) {
            l = l.replaceAll("[\u0002\u0010\u0012\u0013]", "").replaceAll(" +", " ").trim();
            if (!l.isEmpty()) b.append(b.length() == 0 ? "" : "\n").append(l);
        }
        return b.toString();
    }

    /** spoken: to be read aloud. inWords: formulas in English words, not with signs. */
    private static List<String> lines(String html, boolean spoken, boolean inWords) {
        String s = visible(html);
        s = spoken ? blanks(s) : PICTURE_TAG.matcher(s).replaceAll(" [picture] ");
        s = SUPER.matcher(s).replaceAll("^{$1}");
        s = RULE.matcher(s).replaceAll("\n" + SEPARATOR + "\n");
        s = s.replaceAll("(?i)</t[dh]>\\s*<t[dh]", ", <t");
        // Line breaks in the HTML source are just spaces, except inside pre.
        s = BREAK.matcher(s).replaceAll("\n");
        s = BOLD.matcher(s).replaceAll("\u0012");
        s = BOLD_END.matcher(s).replaceAll("\u0013");
        s = FORMULA.matcher(s).replaceAll("\\\\(");
        s = FORMULA_END.matcher(s).replaceAll("\\\\)");
        s = ANY_TAG.matcher(s).replaceAll("");
        s = entities(s);
        s = inWords ? maths(s) : signs(s);
        if (spoken) s = NUMBERED_PINYIN.matcher(READING.matcher(s).replaceAll("")).replaceAll("");
        List<String> out = new ArrayList<>();
        for (String l : s.split("\n")) {
            l = ANKI_TAG.matcher(l).replaceAll(" ");
            l = l.replaceAll("[\\s\u00a0\u200b\u200e\u200f\ufeff]+", " ").replaceAll("^ | $", "");
            if (l.equals("--") || l.equals("-") || l.equals("\u2013")) l = SEPARATOR;
            if (!l.replaceAll("[\u0012\u0013 ]", "").isEmpty()) out.add(l);
        }
        return out;
    }

    /** Anki's older and own ways to write \\(...\\). */
    private static final Pattern FORMULA = Pattern.compile("(?i)\\[(latex|\\$\\$?)\\]|<anki-mathjax\\b[^>]*>");
    private static final Pattern FORMULA_END = Pattern.compile("(?i)\\[/(latex|\\$\\$?)\\]|</anki-mathjax\\s*>");
    /** A card's tags, where the template shows them: "#Course::Week1". */
    private static final Pattern ANKI_TAG = Pattern.compile("(?<!\\S)#[^\\s:]+::\\S+");

    /** How a Japanese word is said, in brackets after it: the voice knows that. "\u98df[\u305f]\u3079\u308b" */
    private static final Pattern READING = Pattern.compile(
            "(?<=[\\p{IsHan}\u3005])\\s?[\\[(\uff08]\\s*[\\p{IsHiragana}\\p{IsKatakana}\u30fc\\s]+[\\])\uff09]");

    /** The same for Chinese, with the tones as numbers: "\u4e2a[ge4]" */
    private static final Pattern NUMBERED_PINYIN = Pattern.compile(
            "(?<=\\p{IsHan})\\s?[\\[(\uff08]\\s*(?:[a-zA-Z\u00fc:]{1,6}[1-5]\\s*)+[\\])\uff09]");

    /** The gap of a cloze card, as Anki writes it: a span with [...] or [hint] in it. */
    private static final Pattern BLANK = Pattern.compile(
            "(?is)<span\\b(?=[^>]*\\bclass=[\"']?cloze\\b)(?:[^>\"']|\"[^\"]*\"|'[^']*')*+>\\s*\\[(.*?)\\]\\s*</span>");
    private static final Pattern INFINITIVE = Pattern.compile("(?i)[\\p{L}]*(ar|er|ir|ír)(se)?");

    /**
     * Says where the gap is. "[...]" is "blank" and "[colour]" is "blank, colour". A verb to
     * conjugate is only set apart with pauses: "yo, comer, manzanas".
     */
    private static String blanks(String s) {
        Matcher m = BLANK.matcher(s);
        StringBuffer b = new StringBuffer();
        while (m.find()) {
            String hint = ANY_TAG.matcher(m.group(1)).replaceAll("").replaceAll("^[\\s.\u2026]+|[\\s.\u2026]+$", "");
            String said = hint.isEmpty() ? " \u0003 "
                    : INFINITIVE.matcher(hint).matches() ? " \u0010" + hint + "\u0010 "
                    : " \u0003 \u0010" + hint + "\u0010 ";
            m.appendReplacement(b, Matcher.quoteReplacement(said));
        }
        return m.appendTail(b).toString();
    }

    // ---- maths

    private static final Pattern SUPER = Pattern.compile("(?i)(?<=[\\p{L}\\p{N})])<sup>\\s*([-\u2212]?\\d+)\\s*</sup>");
    private static final Pattern MATHS = Pattern.compile("(?s)\\\\\\((.+?)\\\\\\)|\\\\\\[(.+?)\\\\\\]");
    private static final Pattern POWER = Pattern.compile("(?<=[\\p{L}\\p{N})])\\^\\{([-\u2212]?\\d+)\\}");
    private static final String[][] TEX = {
        {"\\\\(text|mathrm|mathbf|mathit|operatorname|left|right|displaystyle|quad)(?![a-z])", " "}, {"\\\\[,;:!]", " "},
        {"\\\\(?:begin|end)\\s*\\{(?:array|tabular)\\*?\\}\\s*(?:\\{[^{}]*\\})?|\\\\(?:begin|end)\\s*\\{[a-z]*matrix\\}|\\\\(?:begin|end)\\s*\\{[a-zA-Z]+\\*?\\}", " "},
        {"\\\\(?:ce|boldsymbol|bm|rm|bf|it|mathsf|mathcal|mathbb|displaylines|limits|nolimits|space|qquad|big|Big|bigg|Bigg|textbf|textit|label|phantom|hline|imath(?=x))(?![a-zA-Z])", " "},
        {"\\\\c(?=frac)", "\\\\"}, {"\\\\\\\\", " , "}, {"&", " "},
        {"\\\\(?:underset|overset|stackrel|xrightarrow)\\s*\\{[^{}]*\\}", " "},
        {"\\\\(?:vec|overrightarrow|hat|widehat|bar|overline|tilde|dot|ddot|underline)(?![a-zA-Z])", " "},
        {"\\^\\s*\\{?\\s*\\\\circ\\s*\\}?", " degrees "}, {"\\^\\s*\\{?\\s*\\\\prime\\s*\\}?|'", " prime "},
        {"\\\\(?:ldots|cdots|dots|vdots)(?![a-zA-Z])", " and so on "}, {"\\\\var(?=[a-z])", "\\\\"},
        {"\\\\(?:longrightarrow|xrightarrow|Rightarrow|rightleftharpoons|implies)(?![a-z])|->", " gives "},
        {"\\\\propto(?![a-z])", " is proportional to "}, {"\\\\in(?![a-z])", " in "}, {"\\\\cup(?![a-z])", " union "}, {"\\\\cap(?![a-z])", " intersection "},
        {"\\\\(?:oint)(?![a-z])", " the closed integral of "}, {"\\\\partial(?![a-z])", " partial d "}, {"\\\\equiv(?![a-z])", " is equivalent to "},
        {"\\\\(?:mid|vert)(?![a-z])", " given "}, {"\\\\ln(?![a-z])", " natural log "},
        {"\\\\int\\s*_\\s*(\\{[^{}]*\\}|\\w)\\s*\\^\\s*(\\{[^{}]*\\}|\\w|\\\\infty)", " the integral from $1 to $2 of "},
        {"\\\\sum\\s*_\\s*(\\{[^{}]*\\}|\\w)\\s*\\^\\s*(\\{[^{}]*\\}|\\w|\\\\infty)", " the sum from $1 to $2 of "},
        {"\\\\lim\\s*_\\s*(\\{[^{}]*\\})", " the limit as $1 of "},
        {"\\\\[dt]?frac\\s*\\{([^{}]*)\\}\\s*\\{([^{}]*)\\}", " $1 over $2 "},
        {"\\\\sqrt\\s*\\{([^{}]*)\\}", " the square root of $1 "},
        {"\\^\\s*\\{?2\\}?(?!\\d)", " squared "}, {"\\^\\s*\\{?3\\}?(?!\\d)", " cubed "},
        {"\\^\\s*\\{([^{}]*)\\}|\\^\\s*(\\w)", " to the power of $1$2 "}, {"_\\s*\\{([^{}]*)\\}|_(\\w)", " $1$2 "},
        {"\\\\(times|cdot)(?![a-z])", " times "}, {"\\\\div(?![a-z])", " divided by "}, {"\\\\pm(?![a-z])", " plus or minus "},
        {"\\\\leq?(?![a-z])|\u2264", " is at most "}, {"\\\\geq?(?![a-z])|\u2265", " is at least "},
        {"\\\\neq?(?![a-z])", " is not equal to "}, {"\\\\approx(?![a-z])", " is about "}, {"\\\\infty(?![a-z])", " infinity "},
        {"\\\\(to|rightarrow)(?![a-z])", " to "}, {"\\\\int(?![a-z])", " the integral of "}, {"\\\\sum(?![a-z])", " the sum of "},
        {"=", " equals "}, {"\\+", " plus "}, {"[-\u2212]", " minus "}, {"<", " is less than "}, {">", " is more than "}, {"/", " over "},
        {"\\\\([a-zA-Z]+)", " $1 "}, {"[\\\\{}$&]", " "},
    };

    /** Inner parts first: the last two rules, which drop what is left of the TeX, wait for the end. */
    private static String replaced(String f, String[][] rules) {
        for (int i = 0; i < 4; i++) {
            for (int j = 0; j < rules.length - (i < 3 ? 2 : 0); j++) f = f.replaceAll(rules[j][0], rules[j][1]);
        }
        return f;
    }

    /** Electric charges, which aren't powers: "Fe^{2+}" is "Fe 2 plus". */
    private static String charges(String f) {
        // Without braces, only chemistry is clear: "x^2+3" is a power.
        String charge = f.contains("\\ce") ? "\\^\\s*\\{?\\s*(\\d*)\\s*([+-])\\s*\\}?" : "\\^\\s*\\{\\s*(\\d*)\\s*([+-])\\s*\\}";
        return f.replaceAll(charge, " $1 $2 ");
    }

    /** Formulas in words, as far as simple rules go: "x^2" is "x squared". */
    private static String maths(String s) {
        if (s.indexOf('\\') >= 0) {
            Matcher m = MATHS.matcher(s);
            StringBuffer b = new StringBuffer();
            while (m.find()) {
                String f = m.group(1) != null ? m.group(1) : m.group(2);
                f = replaced(charges(f), TEX);
                m.appendReplacement(b, Matcher.quoteReplacement("\u0010\u0002" + f.replace('\n', ' ') + "\u0010"));
            }
            s = m.appendTail(b).toString();
        }
        Matcher m = POWER.matcher(s);
        StringBuffer b = new StringBuffer();
        while (m.find()) {
            String n = m.group(1);
            m.appendReplacement(b, n.equals("2") ? " squared" : n.equals("3") ? " cubed" : " to the power of " + n);
        }
        return m.appendTail(b).toString();
    }

    private static final String[][] TEX_SIGNS = {
        {"\\\\(text|mathrm|mathbf|mathit|operatorname|left|right|displaystyle|quad)(?![a-z])", " "}, {"\\\\[,;:!]", " "},
        {"\\\\[dt]?frac\\s*\\{(\\w+)\\}\\s*\\{(\\w+)\\}", " $1/$2 "}, {"\\\\[dt]?frac\\s*\\{([^{}]*)\\}\\s*\\{([^{}]*)\\}", " ($1)/($2) "},
        {"\\\\sqrt\\s*\\{(\\w+)\\}", " \u221a$1 "}, {"\\\\sqrt\\s*\\{([^{}]*)\\}", " \u221a($1) "},
        {"\\s*\\^\\s*\\{?2\\}?(?!\\d)", "\u00b2"}, {"\\s*\\^\\s*\\{?3\\}?(?!\\d)", "\u00b3"},
        {"\\s*\\^\\s*\\{(\\w+)\\}", "^$1"}, {"\\s*\\^\\s*\\{([^{}]*)\\}", "^($1)"}, {"_\\s*\\{([^{}]*)\\}|_(\\w)", "$1$2"},
        {"\\\\times(?![a-z])", "\u00d7"}, {"\\\\cdot(?![a-z])", "\u00b7"}, {"\\\\div(?![a-z])", "\u00f7"}, {"\\\\pm(?![a-z])", "\u00b1"},
        {"\\\\leq?(?![a-z])", "\u2264"}, {"\\\\geq?(?![a-z])", "\u2265"}, {"\\\\neq?(?![a-z])", "\u2260"},
        {"\\\\approx(?![a-z])", "\u2248"}, {"\\\\infty(?![a-z])", "\u221e"}, {"\\\\(to|rightarrow)(?![a-z])", "\u2192"},
        {"\\\\int(?![a-z])", "\u222b"}, {"\\\\sum(?![a-z])", "\u2211"}, {"\\\\([a-zA-Z]+)", " $1 "}, {"[\\\\{}$&]", " "},
    };

    /** Formulas to look at, with signs: "x\u00b2", "1/3". */
    private static String signs(String s) {
        if (s.indexOf('\\') >= 0) {
            Matcher m = MATHS.matcher(s);
            StringBuffer b = new StringBuffer();
            while (m.find()) {
                String f = m.group(1) != null ? m.group(1) : m.group(2);
                f = replaced(f, TEX_SIGNS);
                m.appendReplacement(b, Matcher.quoteReplacement(f.replace('\n', ' ').trim()));
            }
            s = m.appendTail(b).toString();
        }
        return s.replaceAll("\\^\\{2\\}", "\u00b2").replaceAll("\\^\\{3\\}", "\u00b3").replaceAll("(?<=[\\p{L}\\p{N})])\\^\\{([-\u2212]?\\d+)\\}", "^$1");
    }

    /**
     * The fixed lines of a card template, such as "Translate this word:" or a footer: they are on
     * every card, so they are never the answer.
     */
    static Set<String> labels(String template) {
        Set<String> out = new LinkedHashSet<>();
        if (template == null) return out;
        String t = template.replaceAll("\\{\\{[#^/][^}]*\\}\\}", "\n").replaceAll("\\{\\{[^}]*\\}\\}", "\u0001");
        for (String l : lines(t)) if (l.indexOf('\u0001') < 0 && !l.equals(SEPARATOR)) out.add(key(l));
        return out;
    }

    private static String key(String l) {
        return l.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
    }

    /** The question without its footer or "Translate this word:" label. */
    private static List<String> questionPart(List<String> in, Set<String> labels) {
        List<String> out = new ArrayList<>();
        boolean ruled = false;
        for (String l : in) {
            if (l.equals(SEPARATOR)) {
                ruled = !out.isEmpty();
                continue;
            }
            boolean label = labels.contains(key(l));
            if (label && (ruled || l.toLowerCase(Locale.ROOT).startsWith("translate"))) continue;
            out.add(l);
        }
        return out;
    }

    /**
     * The answer without the repeated question and the template's labels. Anything below a line
     * drawn across the answer is extra, such as notes, and would take too long to listen to.
     */
    private static List<String> answerPart(List<String> in, List<String> question, Set<String> labels) {
        List<String> seen = new ArrayList<>();
        for (String l : question) seen.add(key(l));
        List<String> out = new ArrayList<>(), repeated = new ArrayList<>();
        for (String l : in) {
            if (l.equals(SEPARATOR)) {
                if (!out.isEmpty()) break;
                continue;
            }
            String k = key(l);
            if (labels.contains(k)) continue;
            if (seen.remove(k)) repeated.add(l);  // once each: the answer may be spelled the same
            else out.add(l);
        }
        // An answer can be the same as the question (hotel, hotel).
        if (out.isEmpty() && !repeated.isEmpty()) out.add(repeated.get(repeated.size() - 1));
        return out;
    }

    private static final Map<String, String> NAMED = new HashMap<>();
    static {
        String[] n = ("nbsp= amp=& lt=< gt=> quot=\" apos=' ndash=\u2013 mdash=\u2014 hellip=\u2026 lsquo=' rsquo=' "
                + "ldquo=\" rdquo=\" laquo=\" raquo=\" aacute=á eacute=é iacute=í oacute=ó uacute=ú ntilde=ñ uuml=ü "
                + "Aacute=Á Eacute=É Iacute=Í Oacute=Ó Uacute=Ú Ntilde=Ñ Uuml=Ü iexcl=¡ iquest=¿ agrave=à egrave=è "
                + "ograve=ò ccedil=ç acirc=â ecirc=ê icirc=î ocirc=ô ucirc=û auml=ä euml=ë iuml=ï ouml=ö amacr=ā "
                + "emacr=ē imacr=ī omacr=ō umacr=ū deg=° times=× divide=÷ frac12=½ frac14=¼ frac34=¾ rarr=→ larr=← "
                + "harr=↔ rArr=⇒ ordm=º ordf=ª bull=• middot=· euro=€ pound=£ ne=≠ le=≤ ge=≥ asymp=≈ plusmn=± "
                + "uarr=↑ darr=↓ radic=√ minus=\u2212 infin=∞ sup2=² sup3=³ alpha=α beta=β gamma=γ delta=δ Delta=Δ lambda=λ mu=μ pi=π sigma=σ "
                + "omega=ω Omega=Ω szlig=ß Auml=Ä Ouml=Ö Uuml=Ü aring=å Aring=Å aelig=æ AElig=Æ oslash=ø Oslash=Ø oelig=œ atilde=ã otilde=õ "
                + "Agrave=À Egrave=È Ccedil=Ç Ecirc=Ê igrave=ì ugrave=ù yacute=ý scaron=š thorn=þ eth=ð zwnj= shy=").split(" ");
        for (String e : n) if (e.indexOf('=') > 0) NAMED.put(e.substring(0, e.indexOf('=')), e.substring(e.indexOf('=') + 1));
        NAMED.put("nbsp", " ");
    }
    private static final Pattern ENTITY = Pattern.compile("&(#[0-9]{1,7}|#[xX][0-9a-fA-F]{1,6}|[a-zA-Z0-9]{2,8});");

    private static String entities(String s) {
        Matcher m = ENTITY.matcher(s);
        StringBuffer b = new StringBuffer();
        while (m.find()) {
            String e = m.group(1), r = NAMED.get(e);
            if (e.charAt(0) == '#') {
                int cp = e.charAt(1) == 'x' || e.charAt(1) == 'X' ? Integer.parseInt(e.substring(2), 16)
                        : Integer.parseInt(e.substring(1));
                r = Character.isValidCodePoint(cp) ? new String(Character.toChars(cp)) : " ";
            }
            m.appendReplacement(b, Matcher.quoteReplacement(r == null ? m.group() : r));
        }
        return m.appendTail(b).toString();
    }

    // ------------------------------------------------------------------ 2. text to words

    private static final Pattern BRACKETS = Pattern.compile("\\(([^()]*)\\)|\\[([^\\[\\]]*)\\]");

    /** Whether the side is a single line. In longer answers, notes in brackets are part of the explanation. */
    private boolean oneLine;
    private boolean underFirst;

    private String speak(List<String> lines, int lang, boolean mi, boolean mixed, boolean question) {
        List<String> parts = new ArrayList<>();
        oneLine = lines.size() == 1;
        for (String line : lines) {
            if (!parts.isEmpty()) parts.add("p:350");
            underFirst = !parts.isEmpty();
            line(line, lang, mi, mixed, question, parts);
            if (parts.get(parts.size() - 1).startsWith("p:")) parts.remove(parts.size() - 1);
        }
        StringBuilder b = new StringBuilder();
        for (String p : parts) b.append(b.length() == 0 ? "" : "|").append(p);
        return b.length() == 0 ? null : b.toString();
    }

    /** An ending that can be left out: "word(s)". */
    private static final Pattern ENDING = Pattern.compile("(?<=\\p{Ll}{3})\\((se|es|s|ed|er|ly|ing)\\)(?!\\p{L})");
    /** All of the meaning in brackets: "to (finish)". */
    private static final Pattern WHOLE = Pattern.compile("(?i)((?:to|the) )\\(([^()]+)\\)\\s*");

    /** Adds one line, piece by piece: brackets are pieces of their own, with a short pause. */
    private void line(String line, int lang, boolean mi, boolean mixed, boolean question, List<String> out) {
        out.add("p:0");  // so that there is always a last part to look at; removed by add()
        boolean marked = line.indexOf('\u0012') >= 0;
        String plain = marked ? line.replaceAll("[\u0012\u0013]", "") : line;
        String l = marked ? stressed(line, true) : plain;
        if (l.equals(line)) l = plain;
        l = signs(repaired(gender(l)), question);
        if (homeEnglish) l = numberOnce(l);
        l = stressed(l, false);
        if (languageDeck) l = ENDING.matcher(l).replaceAll("$1");
        Matcher whole = WHOLE.matcher(l);
        if (whole.matches() && !remark(whole.group(2))) l = whole.group(1) + whole.group(2);
        int at = 0;
        Matcher m = BRACKETS.matcher(l);
        while (m.find()) {
            add(loose(l.substring(at, m.start())), lang, mi, mixed, out);
            String in = m.group(1) != null ? m.group(1) : m.group(2);
            String said = in.matches("\\s*(\\.{3}|\u2026)\\s*") && SOUND.matcher(l).region(m.end(), l.length()).find()
                    ? " \u0003 " : in.trim().isEmpty() ? question && isGap(l, m.start(), m.end()) ? " \u0003 " : null : bracket(bare(in), question);
            if (said != null && !englishBeside(said, out)) add(symbols(said), lang, mi, mixed, out);
            at = m.end();
        }
        add(loose(l.substring(at)), lang, mi, mixed, out);
        if (out.get(out.size() - 1).equals("p:0")) out.remove(out.size() - 1);
        if (out.isEmpty()) out.add("p:0");
    }

    /** Says the English in brackets beside a word in the deck's language: "sofá [also diván]", "patata (Spain, Morocco)". */
    private boolean englishBeside(String in, List<String> out) {
        if (!homeEnglish || !languageDeck || other.equals("en")) return false;
        String foreign = null;  // the last one on this line
        for (String part : out) {
            if (part.equals("p:350") || part.equals("p:0")) foreign = null;  // a new line
            else if (part.matches(other + "\\+?:.*")) foreign = part;
        }
        if (foreign == null) return false;
        boolean also = in.matches("(?i)also [^.]+");
        if (!also && !names().containsAll(Arrays.asList(in.split(", ?")))) return false;
        out.add("p:150");
        out.add("en:" + (also ? "also" : in));
        if (also) out.add(other + ":" + in.substring(5).trim());
        return true;
    }

    /**
     * Whether empty brackets are a gap to fill in, inside a sentence. Beside a meaning they are a
     * sign (see Rule.START). Only for language decks: elsewhere "print()" is just that.
     */
    private boolean isGap(String l, int start, int end) {
        if (!languageDeck || l.charAt(start) != '(') return false;
        String before = l.substring(0, start).trim(), after = BRACKETS.matcher(l.substring(end)).replaceAll("").trim();
        return !before.isEmpty() && after.matches(".*\\p{L}.*[.?!]");
    }

    /** Without spaces around it. String.trim would also take the signs this class uses, such as the one for "the user's language". */
    private static String bare(String s) {
        return s.replaceAll("^\\s+|\\s+$", "");
    }

    /** Text outside brackets, without brackets that have lost their other half. */
    private String loose(String s) {
        return symbols(s.replaceAll("[()\\[\\]]", ", "));
    }

    // ---- the meaning that matters most

    /**
     * People mark the meaning closest to the word on the other side, or the main one: "(regular),
     * usual", or with bold or underlined text. That one is said with more stress. Only in a list of
     * short meanings, where some are marked and some aren't: "run (fast)" is just a remark.
     */
    private String stressed(String l, boolean bold) {
        if (!bold && (!stressBrackets || l.indexOf('(') < 0)) return l;
        String[] parts = LIST.split(bold ? l : l.replace(",)", "),"));
        String[] signs = new String[parts.length];
        boolean[] mark = new boolean[parts.length];
        int marked = 0, others = 0;
        for (int i = 0; i < parts.length; i++) {
            String p = spaces(parts[i]), rest = "";
            // Remarks such as "(noun)" don't belong to a meaning.
            StringBuilder core = new StringBuilder();
            int at = 0;
            Matcher m = BRACKETS.matcher(p);
            while (m.find()) {
                String in = m.group(1) != null ? m.group(1) : m.group(2);
                if (m.group(2) == null && !remark(in)) continue;
                core.append(p, at, m.start());
                rest += " " + m.group();
                at = m.end();
            }
            String c = core.append(p.substring(at)).toString().replaceAll("\\s+", " ");
            c = spaces(c);
            if (c.isEmpty()) continue;
            Matcher w = (bold ? BOLD_ITEM : ITEM).matcher(c);
            // "passage (as in a part of a book)" is as short as "passage".
            String own = w.matches() ? c : spaces(BRACKETS.matcher(c).replaceAll("").replaceAll(" +", " "));
            if (SENTENCE.matcher(own).find() || own.split(" ").length > 5) return l;
            mark[i] = w.matches() && w.group(2).trim().split(" ").length <= 4;
            if (mark[i]) {
                marked++;
                signs[i] = "\u0010\u0011" + (w.group(1) + w.group(2).trim() + w.group(3)).replaceAll("[\u0012\u0013]", "") + "\u0010" + rest;
            } else {
                others++;
            }
        }
        if (marked == 0 || others == 0) return l;
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            b.append(b.length() == 0 ? "" : ", ").append(mark[i] ? signs[i] : spaces(parts[i]));
        }
        return b.toString().replaceAll("[\u0012\u0013]", "");
    }

    /** Like trim(), which would drop the signs too. */
    private static String spaces(String s) {
        return s.replaceAll("^ +| +$", "");
    }

    /** Between two meanings; not inside brackets. */
    private static final Pattern LIST = Pattern.compile("[,;/](?![^()\\[\\]]*[)\\]])");
    /** A whole meaning in brackets, or all but a small word of it: "to (finish)", "(look) for". */
    private static final Pattern ITEM = Pattern.compile("((?:\\p{L}{1,3} )?)\\(([^()]*\\p{L}[^()]*)\\)((?: \\p{L}{1,3})?)");
    private static final Pattern BOLD_ITEM = Pattern.compile("((?:\\p{L}{1,3} )?)\u0012([^\u0012\u0013]*\\p{L}[^\u0012\u0013]*)\u0013((?: \\p{L}{1,3})?)");
    private static final Pattern SENTENCE = Pattern.compile("[?¿!¡:\u0003\u0010]|\\.(\\s|$)");

    /** A word kind or a hint, not a meaning. */
    private boolean remark(String in) {
        String t = bare(in), said = bracket(t, true);
        return said == null || said.startsWith("\u0002") || said.startsWith("\u0014") || t.matches(".*[!?].*");
    }

    // ---- the user's own rules

    private List<Rule> rules = new ArrayList<>();
    /** Whether the rule for "(regular), usual" is on (see stressed). */
    private boolean stressBrackets;

    /** Sets what to do with the signs people put on their cards. */
    synchronized void rules(List<Rule> all) {
        rules = new ArrayList<>();
        stressBrackets = false;
        for (Rule r : all) {
            if (!r.on) continue;
            if (r.how == Rule.STRESS && r.sign.equals(Rule.ONE_MEANING)) stressBrackets = true;
            else rules.add(r);
        }
    }

    private String signs(String l, boolean question) {
        for (Rule r : rules) if (languageDeck || !r.languages) l = apply(r, l, question);
        return l;
    }

    /** Applies one rule. ")word(" is only seen as a sign if those brackets have no other half. */
    private String apply(Rule r, String l, boolean question) {
        Matcher m = r.pattern.matcher(l);
        boolean[] paired = r.uneven ? pairs(l) : null;
        StringBuilder b = new StringBuilder();
        int at = 0;
        for (int from = 0; from <= l.length() && m.find(from); ) {
            boolean fits = m.end() > m.start() && m.group().indexOf('\u0014') < 0;
            if (paired != null) for (int i = m.start(); i < m.end(); i++) if (paired[i]) fits = false;
            if (fits && r.sign.equals("()") && isGap(l, l.indexOf('(', m.start()), m.end())) fits = false;
            // "(careful), cautious" is a list of meanings, unless there are exclamation marks.
            if (r.isNote() && l.substring(0, m.start()).trim().isEmpty() && m.group().indexOf('!') < 0
                    && l.substring(m.end()).matches("\\s*[,;/].*")) fits = false;
            if (!fits) {
                from = m.start() + 1;
                continue;
            }
            b.append(l, at, m.start()).append(' ');
            String text = m.group(1).trim();
            if (HINT.matcher(text).matches()) {
                b.append('(').append(text).append(')');  // a hint with a wrong bracket
            } else if (r.how == Rule.STRESS) {
                b.append("\u0010\u0011").append(text.isEmpty() ? m.group().trim() : text).append('\u0010');
            } else if (r.hasWords() && (question || r.how == Rule.BOTH)) {
                int star = r.words.indexOf('*');
                boolean note = !Character.isLetterOrDigit(r.sign.codePointAt(0));
                String apart = r.how == Rule.HINT ? "\u0010" : "";
                if (star >= 0) b.append(apart).append(mine(r.words.substring(0, star), note)).append(text).append(mine(r.words.substring(star + 1), note)).append(apart);
                else b.append(mine(r.words, note));
            } else if (r.how != Rule.SKIP && r.how != Rule.HINT) {
                b.append(text);
            }
            b.append(' ');
            at = from = m.end();
        }
        return at == 0 ? l : b.append(l.substring(at)).toString();
    }

    /**
     * The words of a rule are read in the user's own language, apart from the card's text. Those for
     * a sign are a note in brackets from here on, so that they don't count as a meaning.
     */
    private static String mine(String s, boolean note) {
        s = s.replaceAll("^[\\s,]+|[\\s,]+$", "");
        if (s.isEmpty()) return "";
        return note ? " (\u0014" + s.replaceAll("[()\\[\\]]", ",") + ") " : "\u0010\u0014" + s + "\u0010";
    }

    /** Which brackets have another half. */
    private static boolean[] pairs(String l) {
        boolean[] is = new boolean[l.length()];
        int[] open = new int[l.length() + 1];
        int n = 0;
        for (int i = 0; i < l.length(); i++) {
            char c = l.charAt(i);
            if (c == '(' || c == '[') open[n++] = i;
            else if ((c == ')' || c == ']') && n > 0) is[i] = is[open[--n]] = true;
        }
        return is;
    }

    private static final Map<String, String> KIND = new HashMap<>();
    static {
        for (String e : ("v=verb,vb=verb,verb=verb,adj=adjective,adjective=adjective,adv=adverb,adverb=adverb,"
                + "n=noun,noun=noun,sustantivo=noun,verbo=verb,adjetivo=adjective,adverbio=adverb,nc=noun,nm=masculine,nf=feminine,m=masculine,f=feminine,masc=masculine,fem=feminine,"
                + "impf=imperfective,ipf=imperfective,imperf=imperfective,pf=perfective,perf=perfective,sep=separable,insep=inseparable,"
                + "conj=conjunction,prep=preposition,pron=pronoun,num=number,interj=interjection,art=article,"
                + "pl=plural,sing=singular,sg=singular,nmf=masculine or feminine,nm/f=masculine or feminine,"
                + "m/f=masculine or feminine,nf el=feminine").split(",")) {
            KIND.put(e.substring(0, e.indexOf('=')), e.substring(e.indexOf('=') + 1));
        }
    }

    /** Notes in brackets about the word asked for, such as "(doesn't start with M)" or "(no D)". */
    private static final Pattern HINT = Pattern.compile("(?i)(((doesn?'?t|does not|not) )?(start|end)(s|ing)? (with|in) .{1,20}"
            + "|no \\p{L}(( or |, ?| and |/)\\p{L})*|(longer|shorter|short|long)( word)?|(\\d|one|two|three) (words?|letters?|syllables?|ways)"
            + "|(more|less|fewer) than \\d+ letters)\\W*");
    private static final Pattern ENGLISH_NOTE = Pattern.compile("(?i)((not|note|doesn?'?ts?|does not|isn'?t|no letter)\\b|no \\p{L}\\b(?! \\p{L}{2})).*");
    /** Several hints in one, such as "(shorter, no S)" or "(no S doesn't end with A)". */
    private static final Pattern SPELLING = Pattern.compile("(?i)((noun|verb|adjective|adverb)\\W+)?(?=(not?|doesn?'?ts?|does not|longer|shorter|short|long|only|one|more|less|fewer|first|second|third|last)\\b)"
            + ".*\\b((no|one) \\p{L}\\b(?!'|(?! (in|and|or|doesn?'?ts?|not|start|end)\\b) \\p{L}{2})|letter not \\p{L}\\b|(start|end)(s|ing)? (with|in|the) ).*");
    /** A letter by itself in a hint, which isn't the word "a" ("not a verb"). */
    private static final Pattern LETTER = Pattern.compile("(?<![\\p{L}'])(\\p{L})(?=\\W*$|\\s*[,/]|\\s+(or|and|in|at)\\b)");

    /**
     * What to say for the text in brackets, or null for nothing. Word kinds and hints help with a
     * question ("heavy (adj)"), and only slow an answer down.
     */
    private String bracket(String in, boolean question) {
        if (in.isEmpty()) return null;
        if (in.charAt(0) == '\u0014') return in;  // the words of a rule
        boolean reminder = homeEnglish && REMINDER.matcher(in).matches();
        boolean hint = HINT.matcher(in).matches() || SPELLING.matcher(in).matches();
        if ((hint || reminder) && !question && oneLine) return null;
        String bare = in.toLowerCase(Locale.ROOT).replaceAll("[.!]+", "").trim();
        String kind = KIND.get(bare);
        if (kind == null && bare.length() < 14) {  // "adj/pron"
            for (String k : bare.split("[ ,/&]+")) {
                String one = KIND.get(k);
                if (one == null) {
                    kind = null;
                    break;
                }
                kind = kind == null ? one : kind + " or " + one;
            }
        }
        if (kind == null && homeEnglish) kind = grammar(bare);
        if (kind != null && GRAMMAR_WORDS.matcher(kind).find()) return "\u0002" + kind;
        if (kind != null && !homeEnglish && !other.equals("en")) return null;  // these words are English
        if (kind != null) return question ? "\u0002" + kind : null;  // \u0002: always English
        if (hint || reminder || ENGLISH_NOTE.matcher(in).matches()) {
            // "(not casa)" rules out a word while the user looks for the answer.
            if (!question && oneLine && in.matches("(?i)not( \\S+){1,4}")) return null;
            if (homeEnglish && NOT_NUMBER.matcher(in).matches()) return "\u0002not the number";
            StringBuffer b = new StringBuffer();
            Matcher m = LETTER.matcher(in);
            while (m.find()) m.appendReplacement(b, m.group(1).toUpperCase(Locale.ROOT));
            return "\u0002" + m.appendTail(b).toString().replaceAll("(?i)\\bno (?=\\p{Lu}\\b)", "no letter ");
        }
        return in;
    }

    /** "hundred (not 100)": digits sound the same as the word they rule out. */
    private static final Pattern NOT_NUMBER = Pattern.compile("(?i)not \\d[\\d.,]*");

    // ---- typing mistakes

    /** "()word()", for ")word(". */
    private static final Pattern TWO_PAIRS = Pattern.compile("\\(\\)([^\\s()\\[\\]](?:[^()\\[\\]]*[^\\s()\\[\\]])?)\\(\\)");

    private static final Pattern WRONG_END = Pattern.compile("([(\\[])([^()\\[\\]{}]{1,60})([(\\[\\]{})])");
    private static final Pattern NO_END = Pattern.compile("([(\\[])([^()\\[\\]{}]{1,60})$");
    private static final Pattern NO_START = Pattern.compile("(?i)(^|[\\p{L})\\]],? |, ?)((?:no|not|doesn?'?ts?|does not|start|end|longer|shorter|careful|be careful)\\b[^()\\[\\]{}]{0,40})\\)");
    private static final Pattern NOTE_AFTER = Pattern.compile("([)\\]] ?,? ?)([^()\\[\\]{}]{2,40})$");
    private static final Pattern NOTE_BEFORE = Pattern.compile("^([^()\\[\\]{}]{2,40})(?= [(\\[])");

    /**
     * Mends brackets on language cards: "bread (no L{" and "bread (no L" are "bread (no L)", and so
     * is "bread () no L" with its empty brackets. Signs such as ")bread(" stay as they are.
     */
    private String repaired(String l) {
        if (!languageDeck || l.indexOf('(') < 0 && l.indexOf('[') < 0 && l.indexOf(')') < 0) return l;
        l = TWO_PAIRS.matcher(l).replaceAll(")$1(");
        boolean[] paired = pairs(l);
        StringBuilder b = new StringBuilder(l);
        Matcher m = WRONG_END.matcher(l);
        for (int from = 0; m.find(from); from = m.start() + 1) {
            char open = m.group(1).charAt(0), end = m.group(3).charAt(0);
            boolean curly = end == '}' || end == '{' && l.indexOf('}', m.end()) < 0;
            // "(word(" and "(word[" may be meant, unless there is a note inside.
            boolean other = open == '(' && end == ']' || open == '[' && end == ')' || (end == '(' || end == '[') && !paired[m.end() - 1] && note(m.group(2));
            // Brackets of different kinds count as a pair in pairs().
            boolean free = !paired[m.start()] || end == ']' || end == ')';
            if (free && (curly || other)) b.setCharAt(m.end() - 1, open == '(' ? ')' : ']');
        }
        l = b.toString();
        paired = pairs(l);
        m = NO_END.matcher(l);
        if (m.find() && !paired[m.start()] && note(m.group(2))) l += m.group(1).equals("(") ? ")" : "]";
        m = NO_START.matcher(l);
        paired = pairs(l);
        if (m.find() && !paired[m.end() - 1] && note(m.group(2))) l = l.substring(0, m.start(2)) + "(" + l.substring(m.start(2));
        m = NOTE_AFTER.matcher(l);
        if (m.find() && note(m.group(2))) l = l.substring(0, m.start(2)) + "(" + m.group(2) + ")";
        m = NOTE_BEFORE.matcher(l);
        if (m.find() && note(m.group(1))) l = "(" + m.group(1) + ")" + l.substring(m.end());
        return l;
    }

    /** A hint, a reminder or a note with a rule, and nothing that could be a meaning. */
    private boolean note(String in) {
        in = in.trim();
        return HINT.matcher(in).matches() && !in.matches("(?i)(longer|shorter|long|short)( word)?") || SPELLING.matcher(in).matches()
                || homeEnglish && REMINDER.matcher(in).matches() || ruled("(" + in + ")");
    }

    /** Whether there is a rule for this text in brackets, such as "(careful)". */
    private boolean ruled(String in) {
        for (Rule r : rules) if (r.isNote() && (languageDeck || !r.languages) && r.pattern.matcher(in).matches()) return true;
        return false;
    }

    /** A reminder of the word kind: "(noun!)", "(adverb not noun!)", "(it's a verb)". */
    private static final Pattern REMINDER = Pattern.compile("(?i)(?=.*!|it'?s |not )((it'?s |not )*(an? )?(noun|verb|adjective|adverb|male|female|masculine|feminine)\\b"
            + "(,? (but )?not (an? )?(noun|verb|adjective|adverb))?( \\p{L}{2,8})?)\\W*");

    // ---- numbers

    private static final Pattern NUMBER_TWICE = Pattern.compile("(?i)([\\p{L} -]+?)\\s*\\(([\\d.,]+)(st|nd|rd|th)?\\)");
    private static final Pattern NUMBER_WORDS = Pattern.compile("(?i)((one|two|twel|twen|thir|three|four|for|fif|five|six|seven|eigh|nin|ten|elev|hund|thou|mill|bill|trill|first|second)\\p{L}*"
            + "|and|an?)([ -]+((one|two|twel|twen|thir|three|four|for|fif|five|six|seven|eigh|nin|ten|elev|hund|thou|mill|bill|trill|first|second)\\p{L}*|and|a))*");
    /** The digits that a number starts with, by how its first word starts. */
    private static final Pattern NUMBER_START = Pattern.compile("(?i)(?:an? )?(?:(one|ten|elev|hund|thou|mill|bill|trill|first)|(twel|two|twen|second)|(thir|three)|(four|for)|(fif|five)|(six)|(seven)|(eigh)|(nin)).*");

    /** "sixty-two (62)" is one number written twice, so it's said once. */
    private static String numberOnce(String l) {
        Matcher m = NUMBER_TWICE.matcher(l);
        if (!m.lookingAt() || !NUMBER_WORDS.matcher(m.group(1).trim()).matches()) return l;
        Matcher start = NUMBER_START.matcher(m.group(1).trim());
        if (!start.matches()) return l;
        char first = m.group(2).charAt(0);
        // Twelve and thirteen to nineteen start with a 1.
        boolean same = m.group(1).trim().matches("(?i)(twel|\\p{L}+teen).*") && first == '1';
        for (int i = 1; i <= 9; i++) if (start.group(i) != null && first == '0' + i) same = true;
        return same ? m.group(1) + l.substring(m.end()) : l;
    }

    /** Short forms for the grammar of pronouns and articles, as in "(subj pl fam)". */
    private static final Map<String, String> GRAMMAR = new HashMap<>();
    static {
        for (String e : ("subj=subject,obj=object,sing=singular,sg=singular,pl=plural,fam=familiar,art=article,prep=prepositional,"
                + "n=neuter,neut=neuter,subject=subject,object=object,singular=singular,plural=plural,familiar=familiar,formal=formal,"
                + "neuter=neuter,masculine=masculine,feminine=feminine,article=article,direct=direct,indirect=indirect").split(",")) {
            GRAMMAR.put(e.substring(0, e.indexOf('=')), e.substring(e.indexOf('=') + 1));
        }
    }
    private static final Pattern GRAMMAR_WORDS = Pattern.compile("\\b(subject|object|neuter)\\b");

    /** The full words for "subj pl fam", or null if it is anything else. */
    private static String grammar(String in) {
        StringBuilder b = new StringBuilder();
        for (String word : in.split("[ ,/-]+")) {
            String full = GRAMMAR.get(word);
            if (full == null) return null;
            b.append(b.length() == 0 ? "" : " ").append(full);
        }
        return b.indexOf(" ") > 0 && GRAMMAR_WORDS.matcher(b).find() ? b.toString() : null;
    }

    /** Whether "the" and "to" are added to the English side of noun and verb cards that leave them out. */
    boolean sayThe = true;

    /** The words for "the", by language. */
    private static final Map<String, Pattern> THE = new HashMap<>();
    static {
        String[] all = {"es=(el|la|los|las) ", "fr=(le |la |les |l')", "it=(il |lo |la |i |gli |le |l')", "pt=(o|a|os|as) ",
                "gl=(o|a|os|as) ", "ca=(el |la |els |les |l')", "de=(der|die|das) ", "nl=(de|het) "};
        for (String e : all) THE.put(e.substring(0, 2), Pattern.compile("(?iu)^" + e.substring(3) + "[^.!?]+$"));
    }

    /** "la mesa" or "mesa (nf)", but not a sentence that begins with "La". */
    private boolean nounWithArticle(List<String> answer) {
        Pattern the = THE.get(other);
        if (the == null || answer.isEmpty()) return false;
        String first = gender(answer.get(0)).replaceFirst("(?i)^el/la ", "el ").split("\\s*[,;/(|]")[0].trim().replace('\u2019', '\'');
        return first.split("\\s+").length <= 4 && the.matcher(first).matches();
    }

    /** How a verb ends in the form that English says with "to", by language. */
    private static final Map<String, Pattern> VERB_ENDING = new HashMap<>();
    static {
        String[] all = {"es=[aei\u00ed]r(se)?", "fr=(er|ir|re)", "it=(re|rsi)", "pt=[aeio\u00f4]r(-se)?", "gl=[aeio]r(se)?", "ca=(ar|er|ir|re)(-se)?", "de=n", "nl=n"};
        for (String e : all) VERB_ENDING.put(e.substring(0, 2), Pattern.compile("(?iu)^(se |s'|sich |zich )?\\p{L}*" + e.substring(3) + "$"));
    }
    private static final Pattern MARKED = Pattern.compile("^([^()]+?)\\s*\\(([^()]+)\\)");

    /** "correr (v)". Without the note it could be an adjective, such as "popular". */
    private boolean verb(List<String> answer) {
        Pattern ending = VERB_ENDING.get(other);
        Matcher m = MARKED.matcher(answer.isEmpty() ? "" : answer.get(0));
        return ending != null && m.find() && "verb".equals(KIND.get(m.group(2).toLowerCase(Locale.ROOT).replace(".", "").trim()))
                && ending.matcher(spaces(m.group(1)).trim()).matches();
    }

    /** A meaning, after any notes in brackets. A comma after brackets shows that they hold a meaning too. */
    private static final Pattern MEANING = Pattern.compile("^((?:[\\s\u0012\u0013]|\\([^()]*\\)(?![\\s\u0012\u0013]*[,;/]))*)([()\\[\u0012\u0013]*)(?=\\p{L})");
    private static final Pattern LONE_BRACKETS = Pattern.compile("^\\s*\\((?=\\p{L}[^()]*\\))");
    private static final Pattern NO_TO = Pattern.compile("(?i)^(the|an?|i|you|he|she|it|we|they|not|can|could|may|might|must|shall|should|will|would|there|let's)\\b.*");
    private static final Pattern SAYS_TO = Pattern.compile("(?i)\\bto\\b");
    private static final Pattern SAYS_THE = Pattern.compile("(?i)^\\W*the ");
    /** Meanings that already have such a word, or aren't nouns. */
    private static final Pattern NO_THE = Pattern.compile("(?i)^(the|an?|some|any|all|each|every|both|no|not|this|that|these|those|my|your|his|her|its|our|their"
            + "|i|you|he|she|it|we|they|who|what|which|where|when|how|why|to|in|on|at|of|for|from|with|by|is|are|there|one|two|three)\\b.*|.*\\bthe\\b.*|\\S+'s .*");

    /** Adds a word to the first meaning, but not to sentences, questions, days, months, languages and countries. */
    private void addToMeaning(List<String> question, String word, Pattern not) {
        for (String l : question) if (l.indexOf('?') >= 0 || l.indexOf('\u0003') >= 0 || SAYS_THE.matcher(l).find()
                || word.equals("to ") && SAYS_TO.matcher(l).find()) return;
        for (int i = 0; i < question.size(); i++) {
            String l = question.get(i);
            Matcher m = MEANING.matcher(l);
            int at;
            if (m.find() && (m.group(1).indexOf('(') < 0 || m.group(2).indexOf('(') < 0)) {
                at = m.end();
            } else {  // several in brackets: "(ladder) (longer)"
                m = LONE_BRACKETS.matcher(l);
                if (!m.find()) continue;
                at = m.end();
                String in = l.substring(at, l.indexOf(')', at)).trim();
                if (!in.equals(bracket(in, true))) continue;  // only a note
            }
            String meaning = l.substring(at).split("\\s*[,;:/()|\u0012\u0013]")[0].trim();
            if (meaning.isEmpty() || meaning.split("\\s+").length > 5 || meaning.matches(".*[.!]")
                    || not.matcher(meaning).matches() || names().contains(meaning)) return;
            question.set(i, l.substring(0, at) + word + l.substring(at));
            return;
        }
    }

    private static Set<String> names;

    /** Days, months, languages and countries, which English says without "the". */
    private static synchronized Set<String> names() {
        if (names != null) return names;
        Set<String> all = new HashSet<>();
        java.text.DateFormatSymbols dates = new java.text.DateFormatSymbols(Locale.ENGLISH);
        all.addAll(Arrays.asList(dates.getWeekdays()));
        all.addAll(Arrays.asList(dates.getMonths()));
        for (String code : Locale.getISOLanguages()) all.add(new Locale(code).getDisplayLanguage(Locale.ENGLISH));
        for (String code : Locale.getISOCountries()) all.add(new Locale("", code).getDisplayCountry(Locale.ENGLISH));
        return names = all;
    }

    private static final Pattern NOUN = Pattern.compile(
            "^([\\p{L}]+(?: [\\p{L}]+)*)((?:, [\\p{L}]+)*) ?\\((nm|nf|nf el|nmf|nm/f|nc)\\)");
    private static final Pattern HAS_ARTICLE = Pattern.compile("(?i)^(el|la|los|las|un|una|unos|unas) .*");

    /** Nouns that end in -s and aren't plural: "el lunes", "el paraguas". */
    private static final Pattern ONE_S = Pattern.compile("(?i)lunes|martes|mi\u00e9rcoles|jueves|viernes|mes|gas|as|dios|caos|cosmos|ethos|pathos|atlas"
            + "|cumplea\u00f1os|(para|saca|lava|abre|rasca|salva|porta|guarda|toca|corta|cuenta|quita|pisa|traba|micro|rompe|limpia)\\p{L}{3,}s");

    /** "mesa (nf)" is read "la mesa": the article says the gender the way Spanish does. */
    private String gender(String l) {
        Matcher m = NOUN.matcher(l);
        if (!isSpanish || !m.find()) return l;
        if (HAS_ARTICLE.matcher(l).matches()) return m.group(1) + m.group(2) + l.substring(m.end());
        String noun = m.group(1), kind = m.group(3), rest = m.group(2) + l.substring(m.end());
        if (score(noun) <= -1) return l;  // an English word with a note about its Spanish
        boolean plural = noun.endsWith("s") && !contains(english, fnv(noun)) && noun.matches(".*[aeo]s") && !ONE_S.matcher(noun).matches();
        if (kind.equals("nm")) return (plural ? "los " : "el ") + noun + rest;
        if (kind.equals("nf")) return (plural ? "las " : "la ") + noun + rest;
        if (kind.equals("nf el")) return "el " + noun + rest + " (feminine)";
        String her = noun.endsWith("o") ? noun.substring(0, noun.length() - 1) + "a"
                : noun.matches(".*[dtls]or") ? noun + "a" : noun;
        return "el " + noun + ", la " + (kind.equals("nm/f") ? her : noun) + rest;
    }

    /** What to look for and what to say. ENGLISH and SPANISH ones are only for cards in that language, WORDS only if home is English. */
    private static final String ENGLISH = "en", SPANISH = "es", WORDS = "words";
    private static final String UNIT = "[km\u00b5\u03bcc]?g|mcg|[mdc\u00b5\u03bc]?[lL]|[kcm\u00b5\u03bcn]?m|m?s|min|h|hr|day|m?mol|kcal|[kM]?J|IU";
    private static final String[][] SYMBOLS = {
        {"[\u201c\u201d\u201e\u00ab\u00bb\"]", ""}, {"[\u2018\u2019]", "'"},
        {"(?i)\\be\\.?g\\.?(?=[\\s,:(]|$)", "for example", ENGLISH}, {"(?i)\\bi\\.e\\.?(?=[\\s,:]|$)", "that is", ENGLISH},
        {"(?i)\\bsth\\b\\.?", "something", ENGLISH}, {"(?i)\\bsmth\\b\\.?", "something", ENGLISH}, {"(?i)\\b(sb|smb)\\b\\.?", "somebody", ENGLISH},
        {"(?i)\\bs\\.o\\.", "someone", ENGLISH}, {"\\bw/o\\b", "without", ENGLISH}, {"\\bw/(?= |\\p{L})", "with ", ENGLISH},
        {"(?i)\\balgn\\b\\.?", "alguien", SPANISH}, {"\\bUds?\\.", "ustedes", SPANISH}, {"(?i)\\bLatAm\\b", "Latin America", ENGLISH},
        {"(?i)\\blit\\.(?=\\s)", "literally", ENGLISH}, {"(?<![\\p{L}\\p{N}])([A-G])#(?![\\p{L}\\p{N}])", "$1 sharp", ENGLISH}, {"(?i)\\bapprox\\b\\.?", "approximately", ENGLISH}, {"!{2,}", "!"},
        {"\\b([Ee]l)/[Ll]a (\\p{L}+)o/a\\b", "$1 $2o, la $2a", SPANISH}, {"\\b([Ee]l)/[Ll]a (\\p{L}+)", "$1 $2, la $2", SPANISH},
        // o/a endings: "nosotros/as" is "nosotros, nosotras"
        {"(\\p{L}+)(os)/as\\b", "$1$2, $1as", SPANISH}, {"(\\p{L}+)o/-?a\\b", "$1o, $1a", SPANISH}, {"(\\p{L}+)or/-?a\\b", "$1or, $1ora", SPANISH},
        {"(\\p{L}+)@s\\b", "$1os", SPANISH},
        // how English and other words are pronounced: a voice would read the signs one by one
        {"(?<=\\S)\\s*[/\\[](?=[^/\\[\\]]*[\u0250-\u02af\u02c8\u02cc\u02d0])[^/\\[\\]]{1,60}[/\\]]", " "},
        // blanks and pauses
        {"_{2,}", " \u0003 "}, {"\\[\\s*(\\.\\.\\.|\u2026)\\s*\\]", " \u0003 "}, {"\\[\u2026([^\\]\u2026]+)\u2026\\]", " $1 "},
        {"\\.{2,}|\u2026", ", "},
        // arrows and maths
        {"\\s*(->|=>|\u2192|\u21d2|\u27f6)\\s*", " \u0004 "}, {"(^|[\\s(\\[])=\\s+", "$1 \u0005 "}, {"(\\d)\\+(?=\\s|$)", "$1 plus", WORDS}, {"\\s*÷\\s*", " \u000f "}, {"\\s*\u2260\\s*", " \u0006 "},
        {"\\s\\+\\s", " \u0007 "}, {"\\s*\u2248\\s*", ", about ", WORDS}, {"(^|\\s)~\\s*(?=[$€£]?\\d)", "$1about ", WORDS},
        {"(\\d)\\s*[x\u00d7]\\s*(?=\\d)", "$1 times ", WORDS}, {"\\s*\u2264\\s*", " at most ", WORDS}, {"\\s*\u2265\\s*", " at least ", WORDS},
        {"(^|[\\s(])<\\s*(?=[-\u2212]?\\d)", "$1less than ", WORDS}, {"(^|[\\s(])>\\s*(?=[-\u2212]?\\d)", "$1more than ", WORDS},
        {"\\s*\u2191\\s*(?=[\\p{L}\\d])|(?<=[\\p{L}\\d] ?)\u2191\\s*", " increased ", WORDS}, {"\\s*\u2193\\s*(?=[\\p{L}\\d])|(?<=[\\p{L}\\d] ?)\u2193\\s*", " decreased ", WORDS}, {"(?<=\\b[A-G])\u266f", " sharp", WORDS}, {"(?<=\\b[A-G])\u266d", " flat", WORDS},
        {"(?<=\\d ?)(" + UNIT + ")/(" + UNIT + ")\\b", "$1 per $2", WORDS}, {"\\s&\\s", " \u0008 "},
        {"\\s*\u00b7\\s*|\\s*\u2022\\s*", ", "}, {"(^|\\s)-(?=\\p{L})", "$1"}, {"(?<=\\p{L})-(?=\\s|$)", ""}, {"\\s[/|]\\s", " \u000e "}, {"(?<=\\p{L})(?<!\\d ?\\p{L}{1,4})/(?=\\p{L})", ", "},
        // minus: "-2", "x = -2", "7 - 5 = ?" (but not "10 - 20 days")
        {"(^|[(=<>\u0005\u0006\u0007,]\\s*|\\p{L}\\s+)[-\u2212](?=[.\\d])", "$1 \u0015 "}, {"\\s*\u2212\\s*", " \u0015 "},
        {"(?<=\\d) - (?=\\d.*[=\u0005])", " \u0015 "}, {"\\s*\u221a\\s*(?=[\\p{L}\\d(])", " the square root of ", WORDS},
        {"\\s[\u2013\u2014-]\\s", ", "}, {"^[-*\u2013\u2014]\\s*", ""},
        {"[*#´^\\\\\\{\\}~|]|[<>](?!\\s*[-\u2212]?\\d)", " "},
    };
    private static final Pattern[] SYMBOL = new Pattern[SYMBOLS.length];
    static {
        for (int i = 0; i < SYMBOLS.length; i++) SYMBOL[i] = Pattern.compile(SYMBOLS[i][0]);
    }

    private String symbols(String l) {
        for (int i = 0; i < SYMBOL.length; i++) if (homeEnglish || SYMBOLS[i].length < 3 || SYMBOLS[i][2].equals(home) || SYMBOLS[i][2].equals(other)) l = SYMBOL[i].matcher(l).replaceAll(SYMBOLS[i][1]);
        // Emoji, dingbats and other signs with no sound.
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < l.length(); ) {
            int cp = l.codePointAt(i), t = Character.getType(cp);
            i += Character.charCount(cp);
            boolean sign = t == Character.OTHER_SYMBOL && cp != '\u00b0' || t == Character.SURROGATE
                    || t == Character.PRIVATE_USE || cp >= 0x1f000 || cp >= 0x2190 && cp < 0x2c00
                    || cp >= 0x3000 && cp < 0x3040 || cp == 0xfe0f || cp == 0x200d;
            // Most voices know these in their own language.
            if (sign && !homeEnglish && "\u2264\u2265\u2248\u221a\u221e".indexOf(cp) >= 0) sign = false;
            if (sign) b.append(' ');
            else b.appendCodePoint(cp);
        }
        return b.toString();
    }

    /** The control characters used above, in English and Spanish, and as signs for the voices of other languages. */
    private static final String[][] SAID = {
        {"\u0004", ", ", ", ", ", "}, {"\u0005", "is", "es", "="}, {"\u0006", "is not", "no es", "\u2260"},
        {"\u0007", "plus", "más", "+"}, {"\b", "and", "y", "&"}, {"\u000f", "divided by", "dividido por", "\u00f7"},
        {"\u0015", "minus", "menos", "\u2212"},
    };

    // ------------------------------------------------------------------ 3. languages

    /** Something to say: a letter, a digit or one of the signs above. */
    private static final Pattern SOUND = Pattern.compile("[\\p{L}\\p{N}\u0003\u0005-\b]");

    /** Splits a piece where the language changes, and adds the parts. */
    private void add(String text, int lang, boolean mi, boolean mixed, List<String> out) {
        // Said in English, so that it doesn't sound like a part of the sentence.
        if (text.indexOf('\u0003') >= 0) text = text.replace("\u0003", homeEnglish ? "\u0010\u0002blank\u0010" : "\u0010");
        if (text.indexOf('\u0010') >= 0) {  // pauses
            for (String t : text.split("\u0010")) add(t, lang, mi, mixed, out);
            return;
        }
        if (text.startsWith("\u0011")) {
            int from = out.get(out.size() - 1).equals("p:0") ? out.size() - 1 : out.size();
            add(text.substring(1), lang, mi, mixed, out);
            for (int i = from; i < out.size(); i++) {
                if (!out.get(i).startsWith("p:")) out.set(i, out.get(i).replaceFirst(":", "+:"));
            }
            return;
        }
        String voice = text.startsWith("\u0002") ? "en" : text.startsWith("\u0014") ? home : null;
        text = tidy(voice != null ? text.substring(1) : text);
        if (!SOUND.matcher(text).find()) return;
        boolean start = out.get(out.size() - 1).equals("p:0");
        if (start) out.remove(out.size() - 1);
        else out.add("p:150");
        int at = 0;
        Matcher m = SCRIPT.matcher(text);
        while (m.find()) {
            words(text.substring(at, m.start()), lang, mi, mixed, voice, start && at == 0, out);
            at = m.end();
            String mark = at < text.length() && "?!\uff1f\uff01\u061f".indexOf(text.charAt(at)) >= 0 ? text.substring(at, ++at) : "";
            out.add(script(m.group(), text) + ":" + tidy(m.group()) + mark);
        }
        words(at == 0 ? text : text.substring(at), lang, mi, mixed, voice, start && at == 0, out);
        if (out.isEmpty()) out.add("p:0");  // a lone sign, such as "=": nothing to say
    }

    /** Runs of text in another alphabet (Greek only from 3 letters: a single one is maths). */
    private static final Pattern SCRIPT = Pattern.compile(
            "(?:\\p{N}[\\p{N}.,]{0,12})?[\\p{IsHan}\\p{IsHiragana}\\p{IsKatakana}\u30fc]([\\p{IsHan}\\p{IsHiragana}\\p{IsKatakana}\u30fc\\s\\p{P}\\p{N}]*[\\p{IsHan}\\p{IsHiragana}\\p{IsKatakana}\u30fc])?"
            + "|\\p{IsHangul}([\\p{IsHangul}\\s\\p{P}\\p{N}]*\\p{IsHangul})?|\\p{IsCyrillic}([\\p{IsCyrillic}\\p{M}\\s\\p{P}\\p{N}]*[\\p{IsCyrillic}\\p{M}])?"
            + "|\\p{IsGreek}{3}([\\p{IsGreek}\\s\\p{P}\\p{N}]*\\p{IsGreek})?|\\p{IsArabic}([\\p{IsArabic}\\p{M}\\s\\p{P}\\p{N}]*[\\p{IsArabic}\\p{M}])?"
            + "|\\p{IsHebrew}([\\p{IsHebrew}\\p{M}\\s\\p{P}\\p{N}]*[\\p{IsHebrew}\\p{M}])?|\\p{IsDevanagari}([\\p{IsDevanagari}\\p{M}\\s\\p{P}\\p{N}]*[\\p{IsDevanagari}\\p{M}])?"
            + "|\\p{IsThai}([\\p{IsThai}\\p{M}\\s\\p{P}\\p{N}]*[\\p{IsThai}\\p{M}])?");

    private String script(String run, String all) {
        int cp = 0;
        for (int i = 0; i < run.length() && !Character.isLetter(cp); i += Character.charCount(cp)) cp = run.codePointAt(i);
        switch (Character.UnicodeScript.of(cp)) {
            case HAN: case HIRAGANA: case KATAKANA:
                if (other.equals("ja") && home.equals("zh") && !japanese(run)) return "zh";
                return other.equals("ja") || home.equals("ja") && !other.equals("zh") || all.matches("(?s).*[\\p{IsHiragana}\\p{IsKatakana}].*") ? "ja" : "zh";
            case HANGUL: return "ko";
            case CYRILLIC: return sharing("ru");
            case GREEK: return "el";
            case ARABIC: return sharing("ar");
            case HEBREW: return sharing("he");
            case DEVANAGARI: return sharing("hi");
            default: return "th";
        }
    }

    /** Whether a text could be Japanese: simplified Chinese characters and the Chinese comma aren't. */
    private static boolean japanese(String run) {
        return run.indexOf('\uff0c') < 0 && Charset.forName("Shift_JIS").newEncoder().canEncode(run);
    }

    /** Which of the languages that share this one's alphabet it is. */
    private String sharing(String first) {
        for (List<String> a : ALPHABETS) {
            if (a.get(0).equals(first)) return a.contains(other) ? other : a.contains(home) ? home : first;
        }
        return first;
    }

    private static final Pattern LATIN = Pattern.compile("\\p{IsLatin}");

    /** Adds text in Latin letters. voice is the language it has to be read in, or null to find out. */
    private void words(String text, int lang, boolean mi, boolean mixed, String voice, boolean start, List<String> out) {
        if (!SOUND.matcher(text).find()) return;
        if (otherAlphabet(home) && LATIN.matcher(text).find()) {
            // Never the user's own language. Without a deck language it is most likely English.
            voice = "en".equals(voice) || !languageDeck || otherAlphabet(other) ? "en" : other;
        }
        boolean english = voice != null;  // or the user's own language, which has the same number
        if (english) lang = EN;
        // Sentences and "a: b" can each be in their own language.
        String[] pieces = text.replace("\u000e", "\n, ").split("(?<=[.?!;:])\\s+(?=\\S)|\n");
        List<String> said = new ArrayList<>();
        List<Integer> langs = new ArrayList<>();
        for (String p : pieces) {
            int l = english ? EN : pick(p, lang, mi, start && said.isEmpty());
            if (l == MI || !mixed && !english) put(said, langs, p, l);
            else foreign(p, l, said, langs);
        }
        for (int i = 0; i < said.size(); i++) {
            String s = said.get(i);
            int l = langs.get(i);
            for (String[] c : SAID) {
                String code = l == ES ? other : l == EN ? home : "en";
                String say = code.equals("es") ? c[2] : code.equals("en") ? c[1] : c[3];
                // "÷ divided by" already says it.
                if (Character.isLetter(say.charAt(0)) && !say.startsWith("is") && !say.equals("es")) s = s.replaceAll(c[0] + "\\s+" + say + "\\b", c[0]);
                s = s.replace(c[0], say);
            }
            s = tidy(l == ES ? quiet(s) : s).replaceAll("\u2212\\s+(?=[.\\d])", "-");  // voices know "-2", not "\u2212 2"
            if (SOUND.matcher(s).find()) out.add((l == ES ? other : l != EN ? CODE[l] : voice != null ? voice : home) + ":" + s);
        }
    }

    private static void put(List<String> said, List<Integer> langs, String text, int lang) {
        int last = langs.size() - 1;
        if (last >= 0 && langs.get(last) == lang) said.set(last, said.get(last) + " " + text);
        else {
            said.add(text);
            langs.add(lang);
        }
    }

    /** Whole words in capitals would be spelled out by some Spanish voices. */
    private static String quiet(String s) {
        return s.length() > 2 && s.equals(s.toUpperCase(Locale.ROOT)) ? s.toLowerCase(Locale.ROOT) : s;
    }

    private static String tidy(String s) {
        return s.replaceAll("\\s+", " ").replaceAll("\\s+([,.;:?!])", "$1").replaceAll("([¡¿(])\\s+", "$1").replaceAll("([,;:])(?:\\s*[,;:])+", "$1")
                .replaceAll("^[\\s,.;:/|)\\]\u2014\u2013-]+|[\\s,;:/|(\\[\u2014\u2013-]+$", "");  // not trim(): it would drop the signs above
    }

    /** The language of one piece: its own if that is clear, else the side's. */
    private int pick(String p, int lang, boolean mi, boolean start) {
        if (homeEnglish && isSpanish && MACRON.matcher(p).find()) return MI;  // other languages have macrons too
        if (mi) {
            int k = miWords(p);
            if (k > 0) return MI;
            if (k == 0) return lang;
            return EN;
        }
        double s = score(p);
        // Beside another alphabet, English words are English, and "kitab" isn't.
        if (homeEnglish && languageDeck && otherAlphabet(other) && s != 0) return s > 0 ? ES : EN;
        // One or two words don't say much by themselves ("red, rojo").
        double sure = start && p.trim().split("\\s+").length <= 2 ? 3.6
                : homeEnglish && isSpanish ? 2 : underFirst ? .5 : 1.5;  // an example sentence is often in the other language
        double lean = lang == ES ? sure : lang == EN ? -sure : 0;
        if (s == 0 && lean == 0) return EN;
        return s + lean > 0 ? ES : EN;
    }

    private String outsideBrackets(List<String> lines) {
        String all = "";
        for (String l : lines) all += " " + BRACKETS.matcher(symbols(l)).replaceAll(" ");
        return all;
    }

    private double score(List<String> lines) {
        return score(outsideBrackets(lines));
    }

    /** A side's language over all its lines, or ANY if it isn't clear. */
    private int language(List<String> lines, boolean mi) {
        String all = outsideBrackets(lines);
        if (mi) {
            int k = miWords(all);
            return k > 0 ? MI : k < 0 ? EN : ANY;
        }
        double s = score(all);
        return s >= (languageDeck ? 2 : 4) ? ES : s <= -2 ? EN : ANY;
    }

    private static final Pattern WORD = Pattern.compile("[\\p{L}']+(?:-[\\p{L}']+)*");
    private static final Set<String> ES_SMALL = new HashSet<>(Arrays.asList(("a el la los las un una unos unas del al y o "
            + "en que con por para se es está son su sus mi mis tu tus lo le les te muy más qué cómo cuándo dónde quién "
            + "cuál si sí yo tú él ella nosotros vosotros ustedes usted ellos ellas pero como de ha he hay fue ser "
            + "estar tener hacer ir soy eres estoy está están ya nos os este esta esto ese esa eso sin sobre").split(" ")));
    private static final Set<String> EN_SMALL = new HashSet<>(Arrays.asList(("the a an of to and is are in on for with "
            + "you i it that this not be or my he she we they do does did what how when why where who your his her its "
            + "from by at as was were have has had can will would if but so there their them us our which one "
            + "than then up out about into name names word words also called used don't doesn't versa per vs it's i'm you're isn't").split(" ")));

    /** In "y = mx + b", the y isn't Spanish and the a of "a + b" isn't English. */
    private static final Pattern FORMULA_SIGN = Pattern.compile("[=\u0005\u0006\u0007\u0015\u00b2\u00b3^]");

    /** How Spanish (+) or English (-) a text is. 0 means there's nothing to go on. */
    private double score(String text) {
        double sum = 0;
        Matcher m = WORD.matcher(text);
        boolean formula = FORMULA_SIGN.matcher(text).find();
        while (m.find()) {
            if (formula && m.group().length() == 1 || !languageDeck && isSymbol(text, m)) continue;
            sum += wordScore(m.group());
        }
        if (text.indexOf('¿') >= 0 || text.indexOf('¡') >= 0) sum += 4;
        return sum;
    }

    /** The O of "O2" and "SE" for "standard error" aren't Spanish words. */
    private static boolean isSymbol(String text, Matcher word) {
        String w = word.group();
        if (w.length() > 2 || !w.equals(w.toUpperCase(Locale.ROOT))) return false;
        boolean digit = word.end() < text.length() && Character.isDigit(text.charAt(word.end()));
        return digit || w.length() == 2;
    }

    private double wordScore(String word) {
        String w = strip(word);
        if (w.isEmpty()) return 0;
        if (!homeEnglish) return byLetters(w);
        if (!isSpanish) {
            if (w.matches(".*[^\\x00-\\x7f'].*")) return 3.5;
            if (w.length() == 1) return 0;
            double list = EN_SMALL.contains(w) ? -2.5 : contains(english, fnv(w)) ? -1.5 : 2;
            // "la", "chat" and "table" are in the English list too: the letters say how French they are.
            return letters.isEmpty() || otherAlphabet(other) ? list : list * .8 + byLetters(w) * .6;
        }
        boolean es = ES_SMALL.contains(w), en = EN_SMALL.contains(w);
        if (es != en) return es ? 2.5 : -2.5;
        if (es) return 0;
        if (w.length() == 1) return 0;
        if (w.matches(".*[áéíóúñü].*")) return 3.5;
        if (word.indexOf('-') > 0 && !contains(spanish, fnv(w)) && !contains(english, fnv(w))) {
            double sum = 0;
            for (String part : word.split("-")) sum += wordScore(part);
            return Math.max(-3, Math.min(3, sum));
        }
        int h = fnv(w);
        es = contains(spanish, h);
        en = contains(english, h);
        double t = letters(w);
        if (es && !en) return 2.5 + Math.max(-1, Math.min(1, t));
        if (en && !es) return -2.5 + Math.max(-1, Math.min(1, t));
        if (es) return Math.max(-1, Math.min(1, t / 2));
        return Math.max(-1.5, Math.min(1.5, t));
    }

    private static String strip(String word) {
        String w = word.toLowerCase(Locale.ROOT);
        if (w.endsWith("'s")) w = w.substring(0, w.length() - 2);
        return w.replaceAll("^'+|'+$|-", "");
    }

    /** Spanish (+) or English (-) going by the letter triples, for words in neither list. */
    private double letters(String w) {
        String s = "^" + w + "$";
        double sum = 0;
        for (int i = 0; i + 3 <= s.length(); i++) sum += triples[(fnv(s.substring(i, i + 3)) & 0x7fffffff) % 16384];
        return sum / 20;
    }

    /** Clearly in the other language, and not a word of this one: +1 yes, -1 no, 0 can't tell. */
    private int isForeign(String word, int lang, boolean first) {
        String w = strip(word);
        if (w.length() < 2 || w.indexOf('\'') >= 0 || !homeEnglish) return 0;
        if (!isSpanish) return lang == EN && w.matches(".*[^\\x00-\\x7f].*") ? 1 : 0;
        Set<String> mine = lang == ES ? ES_SMALL : EN_SMALL, theirs = lang == ES ? EN_SMALL : ES_SMALL;
        if (mine.contains(w)) return theirs.contains(w) ? 0 : -1;
        if (theirs.contains(w)) return contains(lang == ES ? spanish : english, fnv(w)) ? 0 : 1;
        if (lang == EN && w.matches(".*[áéíóúñ].*")) return 1;
        int h = fnv(w);
        if (contains(lang == ES ? spanish : english, h)) return contains(lang == ES ? english : spanish, h) ? 0 : -1;
        if (!first && !Character.isLowerCase(word.charAt(0))) return 0;  // names
        if (lang == EN && w.length() < 4) return 0;
        if (contains(lang == ES ? english : spanish, h)) return 1;
        if (word.indexOf('-') > 0) return 0;
        double t = letters(w);
        return lang == EN && t > 4 ? 1 : 0;
    }

    /** Reads words of the other language inside a sentence with the right voice. */
    private void foreign(String text, int lang, List<String> said, List<Integer> langs) {
        List<int[]> at = new ArrayList<>();
        List<Integer> is = new ArrayList<>();
        Matcher m = WORD.matcher(text);
        while (m.find()) {
            at.add(new int[] {m.start(), m.end()});
            is.add(isForeign(m.group(), lang, is.isEmpty()));
        }
        int from = 0, other = lang == ES ? EN : ES;
        for (int i = 0; i < is.size(); i++) {
            if (is.get(i) != 1) continue;
            int first = i, last = i;
            // Take in unclear words on both sides, as long as nothing but a space is between them.
            while (first > 0 && is.get(first - 1) == 0 && at.get(first - 1)[0] >= from
                    && between(text, at, first - 1) && is.size() > 1 && joins(text, at, first - 1, lang)) first--;
            while (last + 1 < is.size() && between(text, at, last)
                    && (is.get(last + 1) == 1 || is.get(last + 1) == 0 && joins(text, at, last + 1, lang))) last++;
            // Spanish uses single English words as its own ("el chef"), and says them its own way.
            if (lang == ES && last == first && is.size() > 1) continue;
            if (at.get(first)[0] > from) put(said, langs, text.substring(from, at.get(first)[0]), lang);
            int end = at.get(last)[1];
            put(said, langs, text.substring(at.get(first)[0], end), other);
            from = end;
            i = last;
        }
        if (from < text.length() && tidy(text.substring(from)).length() > 0) {
            put(said, langs, text.substring(from), lang);
        }
    }

    private static boolean between(String text, List<int[]> at, int i) {
        return text.substring(at.get(i)[1], at.get(i + 1)[0]).trim().isEmpty();
    }

    /** Whether an unclear word next to foreign ones is one of the small words of that language. */
    private boolean joins(String text, List<int[]> at, int i, int lang) {
        if (!isSpanish) return false;
        String w = strip(text.substring(at.get(i)[0], at.get(i)[1]));
        return (lang == ES ? EN_SMALL : ES_SMALL).contains(w) && w.length() > 1;
    }

    // ---- "mi"

    private static final Pattern MACRON = Pattern.compile("[āēīōūĀĒĪŌŪ]");

    private static final Pattern MI_WORD = Pattern.compile("(?:(?:ng|wh|[hkmnprtw])?[aeiouāēīōū])+");

    /** More than 0: "mi", less than 0: English, 0: can't tell (numbers, or words that fit both). */
    private int miWords(String text) {
        int score = 0;
        Matcher m = WORD.matcher(text);
        while (m.find()) {
            String w = strip(m.group());
            if (w.matches(".*[āēīōū].*")) score += 3;
            else if (!MI_WORD.matcher(w).matches()) score -= 3;
            else if (EN_SMALL.contains(w) || w.length() < 2) continue;
            else score += contains(english, fnv(w)) ? 0 : 2;
        }
        return score;
    }

    // ------------------------------------------------------------------ word list

    private static boolean contains(int[] a, int h) {
        return Arrays.binarySearch(a, h) >= 0;
    }

    private static int fnv(String s) {
        int h = 0x811C9DC5;
        for (byte b : s.getBytes(java.nio.charset.StandardCharsets.UTF_8)) h = (h ^ (b & 0xff)) * 0x01000193;
        return h;
    }
}
