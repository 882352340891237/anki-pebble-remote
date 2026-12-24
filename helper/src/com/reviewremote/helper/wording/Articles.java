package com.reviewremote.helper.wording;

import static com.reviewremote.helper.wording.Mark.*;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The small words around nouns and verbs that cards leave out: "la mesa" for "mesa (nf)", because the article says the
 * gender the way Spanish does, and "the table" for "table", so that it can't be the verb.
 */
final class Articles {
    private static final Pattern NOUN_WITH_GENDER = Pattern.compile(
            "^([\\p{L}]+(?: [\\p{L}]+)*)((?:, [\\p{L}]+)*) ?\\((nm|nf|nf el|nmf|nm/f|nc)\\)");
    private static final Pattern HAS_ARTICLE = Pattern.compile("(?i)^(el|la|los|las|un|una|unos|unas) .*");
    /** Nouns that end in -s and aren't plural: "el lunes", "el paraguas". */
    private static final Pattern SINGULAR_IN_S = Pattern.compile("(?i)lunes|martes|mi\u00e9rcoles|jueves|viernes|mes|gas|as|dios|caos|cosmos|ethos|pathos|atlas"
            + "|cumplea\u00f1os|(para|saca|lava|abre|rasca|salva|porta|guarda|toca|corta|cuenta|quita|pisa|traba|micro|rompe|limpia)\\p{L}{3,}s");

    private final LanguagePair pair;
    private final WordLists wordLists;
    private final LanguageGuesser guesser;
    private final BracketNotes notes;

    Articles(LanguagePair pair, WordLists wordLists, LanguageGuesser guesser, BracketNotes notes) {
        this.pair = pair;
        this.wordLists = wordLists;
        this.guesser = guesser;
        this.notes = notes;
    }

    /** "mesa (nf)" as "la mesa". */
    String withSpanishArticle(String line) {
        Matcher m = NOUN_WITH_GENDER.matcher(line);
        if (!pair.deckIsSpanish() || !m.find()) return line;
        String noun = m.group(1), gender = m.group(3), rest = m.group(2) + line.substring(m.end());
        if (HAS_ARTICLE.matcher(line).matches()) return noun + rest;
        if (guesser.score(noun) <= -1) return line;  // an English word with a note about its Spanish
        boolean isPlural = noun.endsWith("s") && !wordLists.isEnglish(noun) && noun.matches(".*[aeo]s") && !SINGULAR_IN_S.matcher(noun).matches();
        switch (gender) {
            case "nm": return (isPlural ? "los " : "el ") + noun + rest;
            case "nf": return (isPlural ? "las " : "la ") + noun + rest;
            case "nf el": return "el " + noun + rest + " (feminine)";  // "el agua"
            case "nm/f": return "el " + noun + ", la " + feminine(noun) + rest;
            default: return "el " + noun + ", la " + noun + rest;  // "el artista, la artista"
        }
    }

    private static String feminine(String noun) {
        if (noun.endsWith("o")) return noun.substring(0, noun.length() - 1) + "a";
        return noun.matches(".*[dtls]or") ? noun + "a" : noun;
    }

    // ---- "the" and "to" on the English side

    /** The words for "the", by language. */
    private static final Map<String, Pattern> NOUNS_WITH_ARTICLE = patterns("(?iu)^", "[^.!?]+$",
            "es=(el|la|los|las) ", "fr=(le |la |les |l')", "it=(il |lo |la |i |gli |le |l')", "pt=(o|a|os|as) ",
            "gl=(o|a|os|as) ", "ca=(el |la |els |les |l')", "de=(der|die|das) ", "nl=(de|het) ");
    /** How a verb ends in the form that English says with "to", by language. */
    private static final Map<String, Pattern> INFINITIVES = patterns("(?iu)^(se |s'|sich |zich )?\\p{L}*", "$",
            "es=[aei\u00ed]r(se)?", "fr=(er|ir|re)", "it=(re|rsi)", "pt=[aeio\u00f4]r(-se)?", "gl=[aeio]r(se)?",
            "ca=(ar|er|ir|re)(-se)?", "de=n", "nl=n");

    private static Map<String, Pattern> patterns(String start, String end, String... byLanguage) {
        Map<String, Pattern> patterns = new HashMap<>();
        for (Map.Entry<String, String> entry : KeyValues.parse(String.join("\n", byLanguage), "\n").entrySet()) {
            patterns.put(entry.getKey(), Pattern.compile(start + entry.getValue() + end));
        }
        return patterns;
    }

    /** The word before a note: "correr (v)". */
    private static final Pattern WORD_WITH_NOTE = Pattern.compile("^([^()]+?)\\s*\\(([^()]+)\\)");

    /** A meaning, after any notes in brackets. A comma after brackets shows that they hold a meaning too. */
    private static final Pattern MEANING = Pattern.compile("^((?:[\\s" + BOLD + BOLD_END + "]|\\([^()]*\\)(?![\\s" + BOLD + BOLD_END + "]*[,;/]))*)([()\\[" + BOLD + BOLD_END + "]*)(?=\\p{L})");
    private static final Pattern MEANING_IN_BRACKETS = Pattern.compile("^\\s*\\((?=\\p{L}[^()]*\\))");
    /** Words that show that a meaning isn't a verb. */
    private static final Pattern NO_TO = Pattern.compile("(?i)^(the|an?|i|you|he|she|it|we|they|not|can|could|may|might|must|shall|should|will|would|there|let's)\\b.*");
    private static final Pattern SAYS_TO = Pattern.compile("(?i)\\bto\\b");
    private static final Pattern SAYS_THE = Pattern.compile("(?i)^\\W*the ");
    /** Meanings that already have such a word, or aren't nouns. */
    private static final Pattern NO_THE = Pattern.compile("(?i)^(the|an?|some|any|all|each|every|both|no|not|this|that|these|those|my|your|his|her|its|our|their"
            + "|i|you|he|she|it|we|they|who|what|which|where|when|how|why|to|in|on|at|of|for|from|with|by|is|are|there|one|two|three)\\b.*|.*\\bthe\\b.*|\\S+'s .*");

    /** Adds "the" or "to" to the English question if the answer is a noun with its article or a verb. Changes the list. */
    void addToMeaning(List<String> question, List<String> answer) {
        if (isNounWithArticle(answer)) addToMeaning(question, "the ", NO_THE);
        else if (isInfinitive(answer)) addToMeaning(question, "to ", NO_TO);
    }

    /** "la mesa" or "mesa (nf)", but not a sentence that begins with "La". */
    private boolean isNounWithArticle(List<String> answer) {
        Pattern withArticle = NOUNS_WITH_ARTICLE.get(pair.deck);
        if (withArticle == null || answer.isEmpty()) return false;
        String line = withSpanishArticle(answer.get(0)).replaceFirst("(?i)^el/la ", "el ");
        String first = line.split("\\s*[,;/(|]")[0].trim().replace('\u2019', '\'');
        return first.split("\\s+").length <= 4 && withArticle.matcher(first).matches();
    }

    /** "correr (v)". Without the note it could be an adjective, such as "popular". */
    private boolean isInfinitive(List<String> answer) {
        Pattern infinitive = INFINITIVES.get(pair.deck);
        if (infinitive == null || answer.isEmpty()) return false;
        Matcher m = WORD_WITH_NOTE.matcher(answer.get(0));
        return m.find() && BracketNotes.isVerb(m.group(2)) && infinitive.matcher(m.group(1).trim()).matches();
    }

    /** Adds a word to the first meaning, but not to sentences, questions, days, months, languages and countries. */
    private void addToMeaning(List<String> question, String word, Pattern not) {
        for (String line : question) {
            boolean hasWord = SAYS_THE.matcher(line).find() || word.equals("to ") && SAYS_TO.matcher(line).find();
            if (line.indexOf('?') >= 0 || line.contains(GAP) || hasWord) return;
        }
        for (int i = 0; i < question.size(); i++) {
            String line = question.get(i);
            int at = startOfMeaning(line);
            if (at < 0) continue;
            String meaning = line.substring(at).split("\\s*[,;:/()|" + BOLD + BOLD_END + "]")[0].trim();
            boolean isShort = !meaning.isEmpty() && meaning.split("\\s+").length <= 5 && !meaning.matches(".*[.!]");
            if (isShort && !not.matcher(meaning).matches() && !EnglishNames.contains(meaning)) {
                question.set(i, line.substring(0, at) + word + line.substring(at));
            }
            return;
        }
    }

    /** Where the first meaning of a line starts, or -1 if it only has notes. */
    private int startOfMeaning(String line) {
        Matcher m = MEANING.matcher(line);
        if (m.find() && (m.group(1).indexOf('(') < 0 || m.group(2).indexOf('(') < 0)) return m.end();
        m = MEANING_IN_BRACKETS.matcher(line);  // several in brackets: "(ladder) (longer)"
        if (!m.find()) return -1;
        String meaning = line.substring(m.end(), line.indexOf(')', m.end())).trim();
        return meaning.equals(notes.said(meaning, true, false)) ? m.end() : -1;
    }
}
