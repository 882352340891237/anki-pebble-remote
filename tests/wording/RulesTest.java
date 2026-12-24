package com.reviewremote.helper.wording;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Tests "My rules" as text, what a chatbot may make of them, and the choice of cards to send it. */
public class RulesTest {
    private static int bad;

    private static void same(String what, Object want, Object got) {
        if (want.equals(got)) return;
        bad++;
        System.out.println("FAIL " + what + "\n  want " + want + "\n  got  " + got);
    }

    private static String rules(String pasted) {
        PastedText t = new PastedText(pasted);
        return t.rules == null ? "none" : Rule.format(t.rules).replace("\n", " ; ");
    }

    public static void main(String[] args) {
        same("starting rules", Rule.DEFAULTS, Rule.format(Rule.defaults(true)));
        same("starting rules in another language", 1L, Rule.defaults(false).stream().filter(rule -> rule.isOn).count());
        same("old shorthand", "Question: () = nothing similar", Rule.fromOldSettings(true, "() = nothing similar", true, true).get(0).toString());
        same("old setting", "Off, question, language decks: () = dissimilar word", Rule.fromOldSettings(true, "", false, true).get(0).toString());
        same("options", "Off, both sides: a = b", String.valueOf(Rule.parse("off, Both Sides:  a = b")));
        same("only", "Question: () = none", String.valueOf(Rule.parse("Question only: () = none")));
        for (String no : new String[] {"oops", "* = x", "Question: ()", "Stress: *", "Question, vocabulary: () = x", "**( = x", "Skip:"}) {
            same("not a rule: " + no, "null", String.valueOf(Rule.parse(no)));
        }

        String two = "Question: () = none ; Both sides: hw = homework";
        String block = "Hands-free Review settings\n\n[Rules]\nQuestion: () = none\nBoth sides: hw = homework\n";
        same("block", two, rules(block + "\nEnd of settings"));
        same("talk around it", two, rules("Sure! Here = your rules:\n\n```text\n" + block + "\nEnd of settings\n```\nTell me = if it works."));
        same("no end", two, rules("```\n" + block + "```\nTell me = if it works."));
        same("a draft first", two, rules(block.replace("none", "draft") + "End of settings\nBetter:\n" + block + "End of settings"));
        same("bold and curly quotes", two, rules("**Hands-free Review settings**\n## Rules\n- Question: \u201c()\u201d = \u201cnone\u201d\n* `Both sides: hw = homework`\nEnd of settings")
                .replace("`", ""));
        same("bare rules", "Question: () = none", rules("() = none"));
        PastedText t = new PastedText(block + "What about this?\n[Settings]\nMy language = German\nEnd of settings");
        same("wrong line", "[What about this?]", t.wrong.toString());
        same("setting", "German", t.values.get(PastedText.Section.SETTINGS).get(0)[1]);
        same("join", "Question: () = new ; Question: x = y", Rule.format(Rule.merged(Rule.parseAll("() = old", null), Rule.parseAll("() = new\nx = y", null))).replace("\n", " ; "));

        List<String> cards = new ArrayList<>();
        for (int i = 0; i < 3000; i++) cards.add("word" + i + (i % 2 == 0 ? " (noun)" : "") + "\tmeaning " + i);
        cards.add("lone\t<sign>");
        cards.add("odd\t)one(");
        List<String> few = CardSample.pick(cards);
        same("rare signs are kept", true, few.contains("lone\t<sign>") && few.contains("odd\t)one("));
        same("a small file", true, few.size() < 100);
        same("line", "a / b\tc", CardSample.line(Arrays.asList("a\nb", "", "c")));

        System.out.println(bad == 0 ? "Rules: all fine" : "Rules: " + bad + " failed");
        if (bad > 0) System.exit(1);
    }
}
