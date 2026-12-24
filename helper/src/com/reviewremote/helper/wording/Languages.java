package com.reviewremote.helper.wording;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Which languages there are, what decks call them, and which alphabet they use. */
public final class Languages {
    private Languages() {}

    /** The languages that can be the user's own: those that assets/letters.bin knows. */
    public static final List<String> HOMES = Arrays.asList(("en ar bg bs ca cs da de el es fa fi fr he hi hr hu id is it ja ko lt lv "
            + "mk ms nb nl pl pt ro ru sk sl sr sv th tl tr uk ur vi zh").split(" "));

    /** Languages in other alphabets. Of those that share one, the first is meant unless the deck or the user says otherwise. */
    private static final List<List<String>> ALPHABETS = Arrays.asList(
            Arrays.asList("ru", "uk", "bg", "sr", "mk", "be", "kk", "ky", "mn", "tg"),
            Arrays.asList("ar", "fa", "ur", "ps", "ug", "sd"),
            Arrays.asList("hi", "mr", "ne", "sa"),
            Arrays.asList("he", "yi"),
            Arrays.asList("el"),
            Arrays.asList("th"),
            Arrays.asList("ja"),
            Arrays.asList("zh"),
            Arrays.asList("ko"));

    /** Names that people give their decks: the code, then what the language calls itself and other common names. */
    private static final String[] DECK_LANGUAGES = ("es spanish español espanol castellano,fr french français francais,"
            + "de german deutsch,it italian italiano,pt portuguese português portugues,nl dutch nederlands,sv swedish svenska,"
            + "nb norwegian norsk,da danish dansk,fi finnish suomi,pl polish polski,cs czech čeština,tr turkish türkçe,"
            + "id indonesian,vi vietnamese,ro romanian,hu hungarian magyar,ca catalan català,ja japanese kanji 日本語,"
            + "zh chinese mandarin hsk 中文,ko korean 한국어,ru russian русский,uk ukrainian,el greek,ar arabic,he hebrew,"
            + "hi hindi,th thai,fa farsi,mi reo").split(",");

    /** Names a deck can have for its language, in lower case, and the code. */
    private static final Map<String, String> CODES_BY_NAME = new LinkedHashMap<>();
    static {
        for (String language : DECK_LANGUAGES) {
            String[] codeAndNames = language.split(" ");
            for (int i = 1; i < codeAndNames.length; i++) CODES_BY_NAME.put(codeAndNames[i], codeAndNames[0]);
            addEnglishName(codeAndNames[0]);
        }
        // Every other language that Android knows by a name of one word.
        for (String code : Locale.getISOLanguages()) if (code.length() == 2) addEnglishName(code);
        // These are more often a country or an English word.
        for (String name : "tonga nauru kongo ido".split(" ")) CODES_BY_NAME.remove(name);
    }

    private static void addEnglishName(String code) {
        String name = nameOf(code, Locale.ENGLISH);
        for (String spelling : new String[] {name, withoutAccents(name)}) {
            if (!CODES_BY_NAME.containsKey(spelling)) CODES_BY_NAME.put(spelling, code);
        }
    }

    private static String nameOf(String code, Locale in) {
        return new Locale(code).getDisplayLanguage(in).toLowerCase(Locale.ROOT);
    }

    private static String withoutAccents(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
    }

    /** What the languages are called in the user's own language, such as "englisch", and their codes. */
    static Map<String, String> namesIn(String home) {
        Map<String, String> names = new LinkedHashMap<>();
        for (String code : new LinkedHashSet<>(CODES_BY_NAME.values())) {
            String name = nameOf(code, new Locale(home));
            names.put(name, code);
            names.put(withoutAccents(name), code);
        }
        return names;
    }

    /** The language that a deck's name mentions, other than the user's own, or null. homeNames: see {@link #namesIn}. */
    static String inDeckName(String deck, String home, Map<String, String> homeNames) {
        // "Latin America" isn't a deck for Latin.
        Set<String> words = new HashSet<>(Arrays.asList(
                deck.toLowerCase(Locale.ROOT).replace("latin america", "").split("[^\\p{L}]+")));
        for (Map<String, String> names : Arrays.asList(CODES_BY_NAME, homeNames)) {
            for (Map.Entry<String, String> name : names.entrySet()) {
                if (words.contains(name.getKey()) && !name.getValue().equals(home)) return name.getValue();
            }
        }
        return null;
    }

    private static final Pattern LANGUAGE_ATTRIBUTE = Pattern.compile("(?i)<[a-z0-9]+\\b[^>]*?\\slang=[\"']?([a-z]{2})\\b");

    /** The language that the card's own HTML gives for a part of it (lang="ja"), or null. */
    static String inHtml(String html, String home) {
        Matcher m = LANGUAGE_ATTRIBUTE.matcher(html);
        while (m.find()) {
            String code = m.group(1).toLowerCase(Locale.ROOT);
            if (!code.equals(home) && !code.equals("en") && CODES_BY_NAME.containsValue(code)) return code;
        }
        return null;
    }

    /** Whether a language isn't written in Latin letters. */
    static boolean hasOtherAlphabet(String code) {
        for (List<String> alphabet : ALPHABETS) if (alphabet.contains(code)) return true;
        return false;
    }

    /** Which language a text in the alphabet of this one is in: the deck's or the user's, if they share the alphabet. */
    static String sharingAlphabet(String code, LanguagePair pair) {
        for (List<String> alphabet : ALPHABETS) {
            if (!alphabet.get(0).equals(code)) continue;
            return alphabet.contains(pair.deck) ? pair.deck : alphabet.contains(pair.home) ? pair.home : code;
        }
        return code;
    }
}
