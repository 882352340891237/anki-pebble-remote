package com.reviewremote.helper.wording;

import static com.reviewremote.helper.wording.Mark.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The text of a card's HTML, as lines, without what isn't part of the card itself: scripts, hidden text, small print,
 * and the labels and footers that the template puts on every card.
 */
public final class CardText {
    private CardText() {}

    /** The rest of a tag, up to its ">", allowing for ">" inside its quoted attributes and for one quote too many. */
    private static final String REST_OF_TAG = "(?:[\"'](?=\\s*>)|[^>\"']|\"[^\"]*\"|'[^']*')*+>";
    private static final Pattern ANY_TAG = Pattern.compile("</?[a-zA-Z]" + REST_OF_TAG);
    private static final Pattern PICTURE = Pattern.compile("(?i)<(img|svg|canvas|video)\\b");
    private static final Pattern PICTURE_TAG = Pattern.compile("(?i)<img\\b" + REST_OF_TAG);
    /** Comments, hint links, scripts, sounds, the small readings above Japanese characters, and fields to type in. */
    private static final Pattern NOT_TEXT = Pattern.compile("(?is)<!--.*?-->"
            + "|<a\\b[^>]*class=[\"']?hint\\b.*?</a\\s*>"
            + "|<(script|style|svg|button|audio|video|rt|rp)\\b.*?</\\1\\s*>"
            + "|\\[(sound|anki):[^\\]]*\\]"
            + "|\\[\\[type:[^\\]]*\\]\\]");
    /** Opening tag of an element that is hidden or in tiny print (such as a rank number). */
    private static final Pattern HIDDEN = Pattern.compile("(?i)<([a-z0-9]+)\\b(?=[^>]*?"
            + "(?:display:\\s*none|visibility:\\s*hidden|font-size:\\s*(?:\\d|1[0-2])px|\\saria-hidden=[\"']?true)"
            + "|(?:[^>\"']|\"[^\"]*\"|'[^']*')*?\\shidden(?=[\\s=/>]))" + REST_OF_TAG);
    private static final Pattern BREAK = Pattern.compile(
            "(?i)</?(br|div|p|li|ul|ol|tr|table|h[1-6]|blockquote|section|center|pre|dd|dt)\\b" + REST_OF_TAG);
    private static final Pattern BOLD_TAG = Pattern.compile("(?i)<(b|strong|u)\\b" + REST_OF_TAG);
    private static final Pattern BOLD_END_TAG = Pattern.compile("(?i)</(b|strong|u)\\s*>");
    private static final Pattern LINE_ACROSS = Pattern.compile("(?i)<hr\\b" + REST_OF_TAG);
    /** A line of its own that stands for a line drawn across the card. */
    private static final String SEPARATOR = "\u2014";
    /** More hidden elements than this on a side means that something is wrong with it. */
    private static final int MOST_HIDDEN = 200;

    /** Anki's older and own ways to write \\(...\\). */
    private static final Pattern FORMULA = Pattern.compile("(?i)\\[(latex|\\$\\$?)\\]|<anki-mathjax\\b[^>]*>");
    private static final Pattern FORMULA_END = Pattern.compile("(?i)\\[/(latex|\\$\\$?)\\]|</anki-mathjax\\s*>");
    private static final Pattern SUPERSCRIPT = Pattern.compile("(?i)(?<=[\\p{L}\\p{N})])<sup>\\s*([-\u2212]?\\d+)\\s*</sup>");
    /** A card's tags, where the template shows them: "#Course::Week1". */
    private static final Pattern ANKI_TAG = Pattern.compile("(?<!\\S)#[^\\s:]+::\\S+");
    /** How a Japanese word is said, in brackets after it: the voice knows that. "\u98df[\u305f]\u3079\u308b" */
    private static final Pattern JAPANESE_READING = Pattern.compile(
            "(?<=[\\p{IsHan}\u3005])\\s?[\\[(\uff08]\\s*[\\p{IsHiragana}\\p{IsKatakana}\u30fc\\s]+[\\])\uff09]");
    /** The same for Chinese, with the tones as numbers: "\u4e2a[ge4]" */
    private static final Pattern NUMBERED_PINYIN = Pattern.compile(
            "(?<=\\p{IsHan})\\s?[\\[(\uff08]\\s*(?:[a-zA-Z\u00fc:]{1,6}[1-5]\\s*)+[\\])\uff09]");

    // ---- what the app asks for

    /** A side as it is to be read aloud, with {@link Mark}s. formulasInWords: in English words, not with signs. */
    static List<String> toHear(String html, boolean formulasInWords) {
        String text = basics(gapsInWords(visible(html)));
        text = formulasInWords ? Formulas.inWords(text) : Formulas.withSigns(text);
        text = JAPANESE_READING.matcher(text).replaceAll("");
        return lines(NUMBERED_PINYIN.matcher(text).replaceAll(""));
    }

    private static List<String> toSee(String html) {
        return lines(Formulas.withSigns(basics(PICTURE_TAG.matcher(visible(html)).replaceAll(" [picture] "))));
    }

    /** Both sides as plain text to look at, without the repeated question or the template's labels. */
    public static String[] plain(String questionHtml, String answerHtml, Set<String> labels) {
        List<String> question = questionPart(toSee(questionHtml), labels);
        return new String[] {joined(question), joined(answerPart(toSee(answerHtml), question, labels))};
    }

    /** One field of a note as plain text. */
    public static String plainField(String html) {
        return joined(toSee(html));
    }

    static boolean hasPicture(String html) {
        return PICTURE.matcher(visible(html)).find();
    }

    private static final Pattern TYPED_FIELD = Pattern.compile("\\[\\[type:(?:nc:)?([^\\]:]+)\\]\\]");

    /**
     * The answer with the field that is to be typed filled in. AnkiDroid only gives its name, "[[type:Capital]]", and
     * on many cards that field is the whole answer.
     */
    public static String withTypedField(String answerHtml, String[] names, String[] fields) {
        Matcher m = TYPED_FIELD.matcher(answerHtml);
        StringBuffer out = new StringBuffer();
        while (m.find()) {
            int i = Arrays.asList(names).indexOf(m.group(1).trim());
            String value = i >= 0 && i < fields.length ? fields[i] : "";
            // Often the template shows the same field again below.
            boolean isShown = value.trim().isEmpty() || answerHtml.contains(value) || out.indexOf(value) >= 0;
            m.appendReplacement(out, Matcher.quoteReplacement(isShown ? " " : "<div>" + value + "</div>"));
        }
        return m.appendTail(out).toString();
    }

    // ---- HTML to lines

    /** The HTML without what can't be seen. */
    private static String visible(String html) {
        String text = NOT_TEXT.matcher(html == null ? "" : html).replaceAll(" ");
        for (int from = 0, count = 0; count < MOST_HIDDEN; count++) {
            Matcher m = HIDDEN.matcher(text);
            if (!m.find(from)) break;
            text = text.substring(0, m.start()) + " " + text.substring(endOfElement(text, m.end(), m.group(1)));
            from = m.start();
        }
        return text;
    }

    /** Where the element that opened just before "from" ends. If it is never closed, only its tag is hidden. */
    private static int endOfElement(String html, int from, String tag) {
        Matcher m = Pattern.compile("(?i)<(/?)" + tag + "\\b[^>]*>").matcher(html);
        int depth = 1, at = from;
        while (m.find(at)) {
            depth += m.group(1).isEmpty() ? 1 : -1;
            if (depth == 0) return m.end();
            at = m.end();
        }
        return from;
    }

    /** Text without tags. Formulas are still TeX, all between \( and \). */
    private static String basics(String html) {
        String text = SUPERSCRIPT.matcher(html).replaceAll("^{$1}");
        text = LINE_ACROSS.matcher(text).replaceAll("\n" + SEPARATOR + "\n");
        text = text.replaceAll("(?i)</t[dh]>\\s*<t[dh]", ", <t");
        text = BREAK.matcher(text).replaceAll("\n");
        text = BOLD_TAG.matcher(text).replaceAll(BOLD);
        text = BOLD_END_TAG.matcher(text).replaceAll(BOLD_END);
        text = FORMULA.matcher(text).replaceAll("\\\\(");
        text = FORMULA_END.matcher(text).replaceAll("\\\\)");
        return characters(ANY_TAG.matcher(text).replaceAll(""));
    }

    private static List<String> lines(String text) {
        List<String> lines = new ArrayList<>();
        for (String line : text.split("\n")) {
            line = ANKI_TAG.matcher(line).replaceAll(" ");
            line = line.replaceAll("[\\s\u00a0\u200b\u200e\u200f\ufeff]+", " ").replaceAll("^ | $", "");
            if (line.equals("--") || line.equals("-") || line.equals("\u2013")) line = SEPARATOR;
            if (!line.replaceAll("[" + BOLD + BOLD_END + " ]", "").isEmpty()) lines.add(line);
        }
        return lines;
    }

    private static String joined(List<String> lines) {
        StringBuilder out = new StringBuilder();
        for (String line : lines) {
            line = line.replaceAll("[" + IN_ENGLISH + PAUSE + BOLD + BOLD_END + "]", "").replaceAll(" +", " ").trim();
            if (!line.isEmpty()) out.append(out.length() == 0 ? "" : "\n").append(line);
        }
        return out.toString();
    }

    /** The gap of a cloze card, as Anki writes it: a span with [...] or [hint] in it. */
    private static final Pattern CLOZE_GAP = Pattern.compile(
            "(?is)<span\\b(?=[^>]*\\bclass=[\"']?cloze\\b)" + REST_OF_TAG + "\\s*\\[(.*?)\\]\\s*</span>");
    private static final Pattern SPANISH_INFINITIVE = Pattern.compile("(?i)[\\p{L}]*(ar|er|ir|ír)(se)?");

    /**
     * Says where the gap is. "[...]" is "blank" and "[colour]" is "blank, colour". A verb to conjugate is only set
     * apart with pauses: "yo, comer, manzanas".
     */
    private static String gapsInWords(String html) {
        Matcher m = CLOZE_GAP.matcher(html);
        StringBuffer out = new StringBuffer();
        while (m.find()) {
            String hint = ANY_TAG.matcher(m.group(1)).replaceAll("").replaceAll("^[\\s.\u2026]+|[\\s.\u2026]+$", "");
            String apart = PAUSE + hint + PAUSE;
            String said = hint.isEmpty() ? GAP : SPANISH_INFINITIVE.matcher(hint).matches() ? apart : GAP + " " + apart;
            m.appendReplacement(out, Matcher.quoteReplacement(" " + said + " "));
        }
        return m.appendTail(out).toString();
    }

    private static final Map<String, String> NAMED_CHARACTERS = KeyValues.parse(
            "nbsp= amp=& lt=< gt=> quot=\" apos=' ndash=\u2013 mdash=\u2014 hellip=\u2026 lsquo=' rsquo=' "
                + "ldquo=\" rdquo=\" laquo=\" raquo=\" aacute=á eacute=é iacute=í oacute=ó uacute=ú ntilde=ñ uuml=ü "
                + "Aacute=Á Eacute=É Iacute=Í Oacute=Ó Uacute=Ú Ntilde=Ñ Uuml=Ü iexcl=¡ iquest=¿ agrave=à egrave=è "
                + "ograve=ò ccedil=ç acirc=â ecirc=ê icirc=î ocirc=ô ucirc=û auml=ä euml=ë iuml=ï ouml=ö amacr=ā "
                + "emacr=ē imacr=ī omacr=ō umacr=ū deg=° times=× divide=÷ frac12=½ frac14=¼ frac34=¾ rarr=→ larr=← "
                + "harr=↔ rArr=⇒ ordm=º ordf=ª bull=• middot=· euro=€ pound=£ ne=≠ le=≤ ge=≥ asymp=≈ plusmn=± "
                + "uarr=↑ darr=↓ radic=√ minus=\u2212 infin=∞ sup2=² sup3=³ alpha=α beta=β gamma=γ delta=δ Delta=Δ lambda=λ mu=μ pi=π sigma=σ "
                + "omega=ω Omega=Ω szlig=ß Auml=Ä Ouml=Ö Uuml=Ü aring=å Aring=Å aelig=æ AElig=Æ oslash=ø Oslash=Ø oelig=œ atilde=ã otilde=õ "
                + "Agrave=À Egrave=È Ccedil=Ç Ecirc=Ê igrave=ì ugrave=ù yacute=ý scaron=š thorn=þ eth=ð zwnj= shy=", " ");
    static {
        NAMED_CHARACTERS.put("nbsp", " ");  // the table is split at spaces, so it can't hold one
    }
    private static final Pattern ENTITY = Pattern.compile("&(#[0-9]{1,7}|#[xX][0-9a-fA-F]{1,6}|[a-zA-Z0-9]{2,8});");

    /** Characters that HTML writes with a name or a number: "&amp;eacute;" or "&amp;#233;". */
    private static String characters(String text) {
        Matcher m = ENTITY.matcher(text);
        StringBuffer out = new StringBuffer();
        while (m.find()) {
            String name = m.group(1), character = NAMED_CHARACTERS.get(name);
            if (name.charAt(0) == '#') {
                boolean isHex = name.charAt(1) == 'x' || name.charAt(1) == 'X';
                int codePoint = isHex ? Integer.parseInt(name.substring(2), 16) : Integer.parseInt(name.substring(1));
                character = Character.isValidCodePoint(codePoint) ? new String(Character.toChars(codePoint)) : " ";
            }
            m.appendReplacement(out, Matcher.quoteReplacement(character == null ? m.group() : character));
        }
        return m.appendTail(out).toString();
    }

    // ---- what the template adds

    /**
     * The fixed lines of a card template, such as "Translate this word:" or a footer: they are on every card, so they
     * are never the answer. They are in the form of {@link #key}.
     */
    public static Set<String> labels(String template) {
        Set<String> labels = new LinkedHashSet<>();
        if (template == null) return labels;
        String text = template.replaceAll("\\{\\{[#^/][^}]*\\}\\}", "\n").replaceAll("\\{\\{[^}]*\\}\\}", FIELD);
        for (String line : toHear(text, true)) {
            if (!line.contains(FIELD) && !line.equals(SEPARATOR)) labels.add(key(line));
        }
        return labels;
    }

    /** A line by its letters and digits only, to compare it with others. */
    static String key(String line) {
        return line.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
    }

    /** The question without its footer or "Translate this word:" label. */
    static List<String> questionPart(List<String> lines, Set<String> labels) {
        List<String> out = new ArrayList<>();
        boolean isFooter = false;
        for (String line : lines) {
            if (line.equals(SEPARATOR)) {
                isFooter = !out.isEmpty();
                continue;
            }
            boolean isLabel = labels.contains(key(line));
            // Other labels stay: "Capital of" is what makes sense of the question.
            if (isLabel && (isFooter || line.toLowerCase(Locale.ROOT).startsWith("translate"))) continue;
            out.add(line);
        }
        return out;
    }

    /**
     * The answer without the repeated question and the template's labels. Anything below a line drawn across the
     * answer is extra, such as notes, and would take too long to listen to.
     */
    static List<String> answerPart(List<String> lines, List<String> question, Set<String> labels) {
        List<String> questionKeys = new ArrayList<>();
        for (String line : question) questionKeys.add(key(line));
        List<String> out = new ArrayList<>(), repeated = new ArrayList<>();
        for (String line : lines) {
            if (line.equals(SEPARATOR)) {
                if (!out.isEmpty()) break;
                continue;
            }
            String key = key(line);
            if (labels.contains(key)) continue;
            if (questionKeys.remove(key)) repeated.add(line);  // once each: the answer may be spelled the same
            else out.add(line);
        }
        // An answer can be the same as the question (hotel, hotel).
        if (out.isEmpty() && !repeated.isEmpty()) out.add(repeated.get(repeated.size() - 1));
        return out;
    }
}
