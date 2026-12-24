package com.reviewremote.helper.wording;

import static com.reviewremote.helper.wording.Mark.*;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * TeX formulas, "\(x^2\)", as far as simple rules go: in words to be heard ("x squared"), or with signs to be seen
 * ("x²"). Each rule is a regular expression and what takes its place, and the order matters.
 */
final class Formulas {
    private Formulas() {}

    private static final Pattern MATHS = Pattern.compile("(?s)\\\\\\((.+?)\\\\\\)|\\\\\\[(.+?)\\\\\\]");
    private static final Pattern POWER = Pattern.compile("(?<=[\\p{L}\\p{N})])\\^\\{([-\u2212]?\\d+)\\}");

    /** Commands about the looks of a formula, and TeX's spaces. */
    private static final String[] LAYOUT = {"\\\\(text|mathrm|mathbf|mathit|operatorname|left|right|displaystyle|quad)(?![a-z])", " "};
    private static final String[] SPACES = {"\\\\[,;:!]", " "};
    /** What is left at the end: "\foo" is read as "foo". See {@link #replaced}. */
    private static final String[] OTHER_COMMANDS = {"\\\\([a-zA-Z]+)", " $1 "}, OTHER_SIGNS = {"[\\\\{}$&]", " "};

    private static final String[][] TEX = {
        LAYOUT, SPACES,
        {"\\\\(?:begin|end)\\s*\\{(?:array|tabular)\\*?\\}\\s*(?:\\{[^{}]*\\})?|\\\\(?:begin|end)\\s*\\{[a-z]*matrix\\}|\\\\(?:begin|end)\\s*\\{[a-zA-Z]+\\*?\\}", " "},
        {"\\\\(?:ce|boldsymbol|bm|rm|bf|it|mathsf|mathcal|mathbb|displaylines|limits|nolimits|space|qquad|big|Big|bigg|Bigg|textbf|textit|label|phantom|hline|imath(?=x))(?![a-zA-Z])", " "},
        {"\\\\c(?=frac)", "\\\\"},
        {"\\\\\\\\", " , "},
        {"&", " "},
        {"\\\\(?:underset|overset|stackrel|xrightarrow)\\s*\\{[^{}]*\\}", " "},
        {"\\\\(?:vec|overrightarrow|hat|widehat|bar|overline|tilde|dot|ddot|underline)(?![a-zA-Z])", " "},
        {"\\^\\s*\\{?\\s*\\\\circ\\s*\\}?", " degrees "},
        {"\\^\\s*\\{?\\s*\\\\prime\\s*\\}?|'", " prime "},
        {"\\\\(?:ldots|cdots|dots|vdots)(?![a-zA-Z])", " and so on "},
        {"\\\\var(?=[a-z])", "\\\\"},
        {"\\\\(?:longrightarrow|xrightarrow|Rightarrow|rightleftharpoons|implies)(?![a-z])|->", " gives "},
        {"\\\\propto(?![a-z])", " is proportional to "},
        {"\\\\in(?![a-z])", " in "},
        {"\\\\cup(?![a-z])", " union "},
        {"\\\\cap(?![a-z])", " intersection "},
        {"\\\\(?:oint)(?![a-z])", " the closed integral of "},
        {"\\\\partial(?![a-z])", " partial d "},
        {"\\\\equiv(?![a-z])", " is equivalent to "},
        {"\\\\(?:mid|vert)(?![a-z])", " given "},
        {"\\\\ln(?![a-z])", " natural log "},
        {"\\\\int\\s*_\\s*(\\{[^{}]*\\}|\\w)\\s*\\^\\s*(\\{[^{}]*\\}|\\w|\\\\infty)", " the integral from $1 to $2 of "},
        {"\\\\sum\\s*_\\s*(\\{[^{}]*\\}|\\w)\\s*\\^\\s*(\\{[^{}]*\\}|\\w|\\\\infty)", " the sum from $1 to $2 of "},
        {"\\\\lim\\s*_\\s*(\\{[^{}]*\\})", " the limit as $1 of "},
        {"\\\\[dt]?frac\\s*\\{([^{}]*)\\}\\s*\\{([^{}]*)\\}", " $1 over $2 "},
        {"\\\\sqrt\\s*\\{([^{}]*)\\}", " the square root of $1 "},
        {"\\^\\s*\\{?2\\}?(?!\\d)", " squared "},
        {"\\^\\s*\\{?3\\}?(?!\\d)", " cubed "},
        {"\\^\\s*\\{([^{}]*)\\}|\\^\\s*(\\w)", " to the power of $1$2 "},
        {"_\\s*\\{([^{}]*)\\}|_(\\w)", " $1$2 "},
        {"\\\\(times|cdot)(?![a-z])", " times "},
        {"\\\\div(?![a-z])", " divided by "},
        {"\\\\pm(?![a-z])", " plus or minus "},
        {"\\\\leq?(?![a-z])|\u2264", " is at most "},
        {"\\\\geq?(?![a-z])|\u2265", " is at least "},
        {"\\\\neq?(?![a-z])", " is not equal to "},
        {"\\\\approx(?![a-z])", " is about "},
        {"\\\\infty(?![a-z])", " infinity "},
        {"\\\\(to|rightarrow)(?![a-z])", " to "},
        {"\\\\int(?![a-z])", " the integral of "},
        {"\\\\sum(?![a-z])", " the sum of "},
        {"=", " equals "},
        {"\\+", " plus "},
        {"[-\u2212]", " minus "},
        {"<", " is less than "},
        {">", " is more than "},
        {"/", " over "},
        OTHER_COMMANDS, OTHER_SIGNS,
    };

    private static final String[][] TEX_SIGNS = {
        LAYOUT, SPACES,
        {"\\\\[dt]?frac\\s*\\{(\\w+)\\}\\s*\\{(\\w+)\\}", " $1/$2 "},
        {"\\\\[dt]?frac\\s*\\{([^{}]*)\\}\\s*\\{([^{}]*)\\}", " ($1)/($2) "},
        {"\\\\sqrt\\s*\\{(\\w+)\\}", " \u221a$1 "},
        {"\\\\sqrt\\s*\\{([^{}]*)\\}", " \u221a($1) "},
        {"\\s*\\^\\s*\\{?2\\}?(?!\\d)", "\u00b2"},
        {"\\s*\\^\\s*\\{?3\\}?(?!\\d)", "\u00b3"},
        {"\\s*\\^\\s*\\{(\\w+)\\}", "^$1"},
        {"\\s*\\^\\s*\\{([^{}]*)\\}", "^($1)"},
        {"_\\s*\\{([^{}]*)\\}|_(\\w)", "$1$2"},
        {"\\\\times(?![a-z])", "\u00d7"},
        {"\\\\cdot(?![a-z])", "\u00b7"},
        {"\\\\div(?![a-z])", "\u00f7"},
        {"\\\\pm(?![a-z])", "\u00b1"},
        {"\\\\leq?(?![a-z])", "\u2264"},
        {"\\\\geq?(?![a-z])", "\u2265"},
        {"\\\\neq?(?![a-z])", "\u2260"},
        {"\\\\approx(?![a-z])", "\u2248"},
        {"\\\\infty(?![a-z])", "\u221e"},
        {"\\\\(to|rightarrow)(?![a-z])", "\u2192"},
        {"\\\\int(?![a-z])", "\u222b"},
        {"\\\\sum(?![a-z])", "\u2211"},
        OTHER_COMMANDS, OTHER_SIGNS,
    };

    /** Goes over a formula four times, because fractions and roots can be inside each other: inner parts first. */
    private static String replaced(String formula, String[][] rules) {
        for (int round = 1; round <= 4; round++) {
            // The last two rules drop what is left of the TeX, so they wait for the end.
            int count = round < 4 ? rules.length - 2 : rules.length;
            for (int i = 0; i < count; i++) formula = formula.replaceAll(rules[i][0], rules[i][1]);
        }
        return formula;
    }

    /** Electric charges, which aren't powers: "Fe^{2+}" is "Fe 2 plus". */
    private static String charges(String formula) {
        // Without braces, only chemistry is clear: "x^2+3" is a power.
        String charge = formula.contains("\\ce") ? "\\^\\s*\\{?\\s*(\\d*)\\s*([+-])\\s*\\}?" : "\\^\\s*\\{\\s*(\\d*)\\s*([+-])\\s*\\}";
        return formula.replaceAll(charge, " $1 $2 ");
    }

    /** Formulas in English words. */
    static String inWords(String text) {
        if (text.indexOf('\\') >= 0) {
            Matcher m = MATHS.matcher(text);
            StringBuffer out = new StringBuffer();
            while (m.find()) {
                String words = replaced(charges(formula(m)), TEX).replace('\n', ' ');
                m.appendReplacement(out, Matcher.quoteReplacement(PAUSE + IN_ENGLISH + words + PAUSE));
            }
            text = m.appendTail(out).toString();
        }
        Matcher m = POWER.matcher(text);
        StringBuffer out = new StringBuffer();
        while (m.find()) {
            String n = m.group(1);
            m.appendReplacement(out, n.equals("2") ? " squared" : n.equals("3") ? " cubed" : " to the power of " + n);
        }
        return m.appendTail(out).toString();
    }

    /** Formulas to look at: "x\u00b2", "1/3". */
    static String withSigns(String text) {
        if (text.indexOf('\\') >= 0) {
            Matcher m = MATHS.matcher(text);
            StringBuffer out = new StringBuffer();
            while (m.find()) {
                m.appendReplacement(out, Matcher.quoteReplacement(replaced(formula(m), TEX_SIGNS).replace('\n', ' ').trim()));
            }
            text = m.appendTail(out).toString();
        }
        text = text.replaceAll("\\^\\{2\\}", "\u00b2").replaceAll("\\^\\{3\\}", "\u00b3");
        return POWER.matcher(text).replaceAll("^$1");
    }

    private static String formula(Matcher m) {
        return m.group(1) != null ? m.group(1) : m.group(2);
    }
}
