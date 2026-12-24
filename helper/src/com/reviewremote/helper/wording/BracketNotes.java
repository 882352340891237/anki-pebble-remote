package com.reviewremote.helper.wording;

import static com.reviewremote.helper.wording.Mark.*;

import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** What people write in brackets that isn't a meaning: word kinds, hints about the word asked for, and reminders. */
final class BracketNotes {
    /** Word kinds, as people shorten them. */
    private static final Map<String, String> WORD_KINDS = KeyValues.parse("v=verb,vb=verb,verb=verb,adj=adjective,adjective=adjective,adv=adverb,adverb=adverb,"
            + "n=noun,noun=noun,sustantivo=noun,verbo=verb,adjetivo=adjective,adverbio=adverb,nc=noun,nm=masculine,nf=feminine,m=masculine,f=feminine,masc=masculine,fem=feminine,"
            + "impf=imperfective,ipf=imperfective,imperf=imperfective,pf=perfective,perf=perfective,sep=separable,insep=inseparable,"
            + "conj=conjunction,prep=preposition,pron=pronoun,num=number,interj=interjection,art=article,"
            + "pl=plural,sing=singular,sg=singular,nmf=masculine or feminine,nm/f=masculine or feminine,"
            + "m/f=masculine or feminine,nf el=feminine", ",");
    /** The longest text in brackets that can be a list of word kinds, such as "adj/pron". */
    private static final int LONGEST_KIND = 13;

    /** Short forms for the grammar of pronouns and articles, as in "(subj pl fam)". */
    private static final Map<String, String> GRAMMAR = KeyValues.parse("subj=subject,obj=object,sing=singular,sg=singular,pl=plural,fam=familiar,art=article,prep=prepositional,"
            + "n=neuter,neut=neuter,subject=subject,object=object,singular=singular,plural=plural,familiar=familiar,formal=formal,"
            + "neuter=neuter,masculine=masculine,feminine=feminine,article=article,direct=direct,indirect=indirect", ",");
    private static final Pattern GRAMMAR_WORDS = Pattern.compile("\\b(subject|object|neuter)\\b");

    /** Notes in brackets about the word asked for, such as "(doesn't start with M)" or "(no D)". */
    static final Pattern HINT = Pattern.compile("(?i)(((doesn?'?t|does not|not) )?(start|end)(s|ing)? (with|in) .{1,20}"
            + "|no \\p{L}(( or |, ?| and |/)\\p{L})*|(longer|shorter|short|long)( word)?|(\\d|one|two|three) (words?|letters?|syllables?|ways)"
            + "|(more|less|fewer) than \\d+ letters)\\W*");
    private static final Pattern ENGLISH_NOTE = Pattern.compile("(?i)((not|note|doesn?'?ts?|does not|isn'?t|no letter)\\b|no \\p{L}\\b(?! \\p{L}{2})).*");
    /** Several hints in one, such as "(shorter, no S)" or "(no T doesn't end with U)". */
    private static final Pattern SPELLING_HINTS = Pattern.compile("(?i)((noun|verb|adjective|adverb)\\W+)?(?=(not?|doesn?'?ts?|does not|longer|shorter|short|long|only|one|more|less|fewer|first|second|third|last)\\b)"
            + ".*\\b((no|one) \\p{L}\\b(?!'|(?! (in|and|or|doesn?'?ts?|not|start|end)\\b) \\p{L}{2})|letter not \\p{L}\\b|(start|end)(s|ing)? (with|in|the) ).*");
    /** A letter by itself in a hint, which isn't the word "a" ("not a verb"). */
    private static final Pattern LONE_LETTER = Pattern.compile("(?<![\\p{L}'])(\\p{L})(?=\\W*$|\\s*[,/]|\\s+(or|and|in|at)\\b)");
    /** A reminder of the word kind: "(noun!)", "(adverb not noun!)", "(it's a verb)". */
    private static final Pattern REMINDER = Pattern.compile("(?i)(?=.*!|it'?s |not )((it'?s |not )*(an? )?(noun|verb|adjective|adverb|male|female|masculine|feminine)\\b"
            + "(,? (but )?not (an? )?(noun|verb|adjective|adverb))?( \\p{L}{2,8})?)\\W*");
    /** "sixty (not 60)": digits sound the same as the word they rule out. */
    private static final Pattern NOT_NUMBER = Pattern.compile("(?i)not \\d[\\d.,]*");

    private final LanguagePair pair;
    private final RuleSet rules;

    BracketNotes(LanguagePair pair, RuleSet rules) {
        this.pair = pair;
        this.rules = rules;
    }

    /**
     * What to say for the text in brackets, or null for nothing. Word kinds and hints help with a question
     * ("heavy (adj)"), and only slow an answer down. In answers of more than one line (isOnlyLine is false), notes in
     * brackets are part of the explanation.
     */
    String said(String inBrackets, boolean isQuestion, boolean isOnlyLine) {
        if (inBrackets.isEmpty()) return null;
        if (inBrackets.startsWith(IN_HOME_LANGUAGE)) return inBrackets;  // the words of a rule
        boolean isShortAnswer = !isQuestion && isOnlyLine;
        boolean isHint = isHint(inBrackets) || isReminder(inBrackets);
        if (isHint && isShortAnswer) return null;

        String kind = wordKind(inBrackets.toLowerCase(Locale.ROOT).replaceAll("[.!]+", "").trim());
        if (kind != null) {
            // "(subject plural)" tells one "you" from another, so the answer needs it too.
            if (GRAMMAR_WORDS.matcher(kind).find()) return IN_ENGLISH + kind;
            boolean isInOwnLanguages = pair.homeIsEnglish() || pair.deck.equals("en");  // the words for kinds are English
            return isInOwnLanguages && isQuestion ? IN_ENGLISH + kind : null;
        }
        if (isHint || ENGLISH_NOTE.matcher(inBrackets).matches()) {
            // "(not casa)" rules out a word while the user looks for the answer.
            if (isShortAnswer && inBrackets.matches("(?i)not( \\S+){1,4}")) return null;
            if (pair.homeIsEnglish() && NOT_NUMBER.matcher(inBrackets).matches()) return IN_ENGLISH + "not the number";
            return IN_ENGLISH + withClearLetters(inBrackets);
        }
        return inBrackets;
    }

    private static boolean isHint(String inBrackets) {
        return HINT.matcher(inBrackets).matches() || SPELLING_HINTS.matcher(inBrackets).matches();
    }

    private boolean isReminder(String inBrackets) {
        return pair.homeIsEnglish() && REMINDER.matcher(inBrackets).matches();
    }

    /** "no a" as "no letter A", as a voice would say "no uh". */
    private static String withClearLetters(String hint) {
        Matcher m = LONE_LETTER.matcher(hint);
        StringBuffer out = new StringBuffer();
        while (m.find()) m.appendReplacement(out, m.group(1).toUpperCase(Locale.ROOT));
        return m.appendTail(out).toString().replaceAll("(?i)\\bno (?=\\p{Lu}\\b)", "no letter ");
    }

    /** "adjective or pronoun" for "adj/pron", or null if it is anything else. */
    private String wordKind(String note) {
        String kind = WORD_KINDS.get(note);
        if (kind == null && note.length() <= LONGEST_KIND) kind = kindsIn(note);
        if (kind == null && pair.homeIsEnglish()) kind = grammarIn(note);
        return kind;
    }

    private static String kindsIn(String note) {
        String kinds = null;
        for (String word : note.split("[ ,/&]+")) {
            String kind = WORD_KINDS.get(word);
            if (kind == null) return null;
            kinds = kinds == null ? kind : kinds + " or " + kind;
        }
        return kinds;
    }

    /** The full words for "subj pl fam", or null if it is anything else. */
    private static String grammarIn(String note) {
        StringBuilder out = new StringBuilder();
        for (String word : note.split("[ ,/-]+")) {
            String full = GRAMMAR.get(word);
            if (full == null) return null;
            out.append(out.length() == 0 ? "" : " ").append(full);
        }
        return out.indexOf(" ") > 0 && GRAMMAR_WORDS.matcher(out).find() ? out.toString() : null;
    }

    static boolean isVerb(String note) {
        return "verb".equals(WORD_KINDS.get(note.toLowerCase(Locale.ROOT).replace(".", "").trim()));
    }

    /** Whether the text in brackets is a word kind or a hint, not a meaning. */
    boolean isRemark(String inBrackets) {
        String text = Brackets.trim(inBrackets), said = said(text, true, false);
        return said == null || said.startsWith(IN_ENGLISH) || said.startsWith(IN_HOME_LANGUAGE) || text.matches(".*[!?].*");
    }

    /** Whether it is a hint, a reminder or a note with a rule, and nothing that could be a meaning. */
    private boolean isSurelyNote(String text) {
        text = text.trim();
        boolean couldBeMeaning = text.matches("(?i)(longer|shorter|long|short)( word)?");
        return HINT.matcher(text).matches() && !couldBeMeaning || SPELLING_HINTS.matcher(text).matches() || isReminder(text)
                || rules.hasNote("(" + text + ")", pair.isLanguageDeck);
    }

    // ---- typing mistakes

    /** "()word()", for ")word(". */
    private static final Pattern TWO_PAIRS = Pattern.compile("\\(\\)([^\\s()\\[\\]](?:[^()\\[\\]]*[^\\s()\\[\\]])?)\\(\\)");
    /** "(word{": closed by the wrong bracket. */
    private static final Pattern WRONG_END = Pattern.compile("([(\\[])([^()\\[\\]{}]{1,60})([(\\[\\]{})])");
    /** "word (no L": never closed. */
    private static final Pattern NO_END = Pattern.compile("([(\\[])([^()\\[\\]{}]{1,60})$");
    /** "word no L)": never opened. */
    private static final Pattern NO_START = Pattern.compile("(?i)(^|[\\p{L})\\]],? |, ?)((?:no|not|doesn?'?ts?|does not|start|end|longer|shorter|careful|be careful)\\b[^()\\[\\]{}]{0,40})\\)");
    /** "word () no L" and "no L (word)": a note beside the brackets. */
    private static final Pattern NOTE_AFTER = Pattern.compile("([)\\]] ?,? ?)([^()\\[\\]{}]{2,40})$");
    private static final Pattern NOTE_BEFORE = Pattern.compile("^([^()\\[\\]{}]{2,40})(?= [(\\[])");

    /**
     * Mends brackets on language cards: "bread (no L{" and "bread (no L" are "bread (no L)", and so is "bread () no L"
     * with its empty brackets. Signs such as ")bread(" stay as they are.
     */
    String mended(String line) {
        if (!pair.isLanguageDeck || line.indexOf('(') < 0 && line.indexOf('[') < 0 && line.indexOf(')') < 0) return line;
        line = withRightEnds(TWO_PAIRS.matcher(line).replaceAll(")$1("));

        Matcher m = NO_END.matcher(line);
        if (m.find() && !Brackets.paired(line)[m.start()] && isSurelyNote(m.group(2))) line += m.group(1).equals("(") ? ")" : "]";
        m = NO_START.matcher(line);
        if (m.find() && !Brackets.paired(line)[m.end() - 1] && isSurelyNote(m.group(2))) {
            line = line.substring(0, m.start(2)) + "(" + line.substring(m.start(2));
        }
        m = NOTE_AFTER.matcher(line);
        if (m.find() && isSurelyNote(m.group(2))) line = line.substring(0, m.start(2)) + "(" + m.group(2) + ")";
        m = NOTE_BEFORE.matcher(line);
        if (m.find() && isSurelyNote(m.group(1))) line = "(" + m.group(1) + ")" + line.substring(m.end());
        return line;
    }

    private String withRightEnds(String line) {
        boolean[] paired = Brackets.paired(line);
        StringBuilder out = new StringBuilder(line);
        Matcher m = WRONG_END.matcher(line);
        for (int from = 0; m.find(from); from = m.start() + 1) {
            char open = m.group(1).charAt(0), end = m.group(3).charAt(0);
            boolean isCurly = end == '}' || end == '{' && line.indexOf('}', m.end()) < 0;
            boolean isOtherKind = open == '(' && end == ']' || open == '[' && end == ')';
            // "(word(" and "(word[" may be meant, unless there is a note inside.
            boolean isOpening = (end == '(' || end == '[') && !paired[m.end() - 1] && isSurelyNote(m.group(2));
            // Brackets of different kinds count as a pair in Brackets.paired.
            boolean isFree = !paired[m.start()] || end == ']' || end == ')';
            if (isFree && (isCurly || isOtherKind || isOpening)) out.setCharAt(m.end() - 1, open == '(' ? ')' : ']');
        }
        return out.toString();
    }

    // ---- numbers

    /** "sixty-two (62)". */
    private static final Pattern NUMBER_TWICE = Pattern.compile("(?i)([\\p{L} -]+?)\\s*\\(([\\d.,]+)(st|nd|rd|th)?\\)");
    private static final Pattern NUMBER_WORDS = Pattern.compile("(?i)((one|two|twel|twen|thir|three|four|for|fif|five|six|seven|eigh|nin|ten|elev|hund|thou|mill|bill|trill|first|second)\\p{L}*"
            + "|and|an?)([ -]+((one|two|twel|twen|thir|three|four|for|fif|five|six|seven|eigh|nin|ten|elev|hund|thou|mill|bill|trill|first|second)\\p{L}*|and|a))*");
    /** The digits that a number starts with, by how its first word starts. */
    private static final Pattern NUMBER_START = Pattern.compile("(?i)(?:an? )?(?:(one|ten|elev|hund|thou|mill|bill|trill|first)|(twel|two|twen|second)|(thir|three)|(four|for)|(fif|five)|(six)|(seven)|(eigh)|(nin)).*");

    /** "sixty-two (62)" is one number written twice, so it's said once. */
    static String withNumberOnce(String line) {
        Matcher m = NUMBER_TWICE.matcher(line);
        if (!m.lookingAt()) return line;
        String words = m.group(1).trim();
        Matcher start = NUMBER_START.matcher(words);
        if (!NUMBER_WORDS.matcher(words).matches() || !start.matches()) return line;
        char firstDigit = m.group(2).charAt(0);
        // Twelve and thirteen to nineteen start with a 1.
        boolean isSame = words.matches("(?i)(twel|\\p{L}+teen).*") && firstDigit == '1';
        for (int digit = 1; digit <= 9; digit++) if (start.group(digit) != null && firstDigit == '0' + digit) isSame = true;
        return isSame ? m.group(1) + line.substring(m.end()) : line;
    }
}
