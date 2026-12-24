package com.reviewremote.helper.wording;

import java.io.FileInputStream;
import java.io.IOException;
import java.util.Collections;
import java.util.List;

/** Checks Wording.java with made-up cards. Run it with: make test-wording */
public class WordingTest {
    private static String words, letters;
    private static Wording wording;
    private static int bad;

    private static void use(String home, List<Rule> rules) throws IOException {
        wording = new Wording(new FileInputStream(words), new FileInputStream(letters), home, rules, true);
    }

    private static void check(String deck, String q, String a, String wantQ, String wantA) {
        Wording.Spoken s = wording.word(q, a, deck, TextLanguage.UNCLEAR, TextLanguage.UNCLEAR, Collections.<String>emptySet());
        boolean ok = String.valueOf(s.question).equals(wantQ) && String.valueOf(s.answer).equals(wantA);
        if (ok) return;
        bad++;
        System.out.println("FAILED " + q + "\n   got  " + s.question + "  >>  " + s.answer
                + "\n   want " + wantQ + "  >>  " + wantA);
    }

    private static void equal(String got, String want) {
        if (got.equals(want)) return;
        bad++;
        System.out.println("FAILED got " + got + "\n      want " + want);
    }

    /** Decks for people whose own language isn't English. */
    private static void otherHomes() throws Exception {
        use("de", Rule.defaults(true));
        for (String deck : new String[] {"English::A1", "Englisch::A1"}) {
            check(deck, "das Fenster", "window", "de:das Fenster", "en:window");
            check(deck, "to run", "laufen, rennen", "en:to run", "de:laufen, rennen");
            check(deck, "She <b>went</b> home early. (gehen)", "Sie ging früh nach Hause.",
                    "en:She went home early.|p:150|de:gehen", "de:Sie ging früh nach Hause.");
            check(deck, "a = b", "gleich", "en:a is b", "de:gleich");
            check(deck, "The sky is <span class=\"cloze\">[...]</span>", "The sky is <span class=\"cloze\">blue</span>",
                    "en:The sky is", "en:The sky is blue");
        }
        check("Polnisch", "okno", "Fenster", "pl:okno", "de:Fenster");
        check("Polish", "Dziękuję bardzo", "Vielen Dank", "pl:Dziękuję bardzo", "de:Vielen Dank");
        check("Lettisch", "māja", "Haus", "lv:māja", "de:Haus");
        check("Russisch", "окно", "Fenster", "ru:окно", "de:Fenster");
        check("Erdkunde", "Was ist die Hauptstadt von Frankreich?", "Paris",
                "de:Was ist die Hauptstadt von Frankreich?", "de:Paris");
        check("Erdkunde", "5 + 3", "8", "de:5 + 3", "de:8");
        use("ru", Rule.defaults(true));
        check("Английский", "to give up (фразовый глагол)", "сдаваться",
                "en:to give up|p:150|ru:фразовый глагол", "ru:сдаваться");
        use("ja", Rule.defaults(true));
        check("英語", "window", "窓", "en:window", "ja:窓");
        check("韓国語", "창문", "窓", "ko:창문", "ja:窓");
        check("Chinese", "窗户", "まど", "zh:窗户", "ja:まど");
        use("fr", Rule.defaults(true));
        check("Italien", "il ragazzo mangia la mela", "le garçon mange la pomme",
                "it:il ragazzo mangia la mela", "fr:le garçon mange la pomme");
        use("en", Rule.defaults(true));
        // Words that English has too
        check("French", "Il y a un chat sur la table.", "There is a cat on the table.",
                "fr:Il y a un chat sur la table.", "en:There is a cat on the table.");
        check("French", "the table", "la table", "en:the table", "fr:la table");
        check("German", "red", "rot", "en:red", "de:rot");
        check("Dutch", "room", "cream", "nl:room", "en:cream");
        check("Italian", "male", "badly", "it:male", "en:badly");
    }

    public static void main(String[] args) throws Exception {
        words = args[0];
        letters = args[1];
        otherHomes();
        use("en", Rule.defaults(true));
        String es = "Spanish::Test", en = "Science";
        check(es, "la ventana", "window", "es:la ventana", "en:window");
        check(es, "mesa (nf)", "table", "es:la mesa", "en:table");
        check(es, "window (doesn't start with P)", "ventana (nf)", "en:the window|p:150|en:doesn't start with P", "es:la ventana");
        check(es, "table", "mesa (nf)", "en:the table", "es:la mesa");
        check(es, "() ladder, steps", "la escalera", "en:dissimilar word|p:150|en:the ladder, steps", "es:la escalera");
        check(es, "(ladder) (longer)", "escalera (nf)", "en:the ladder|p:150|en:longer", "es:la escalera");
        check(es, "the table", "la mesa", "en:the table", "es:la mesa");
        check(es, "Monday", "el lunes (nm)", "en:Monday", "es:el lunes");
        check(es, "umbrella", "paraguas (nm)", "en:the umbrella", "es:el paraguas");
        check(es, "walk, stroll", "caminar (v)", "en:to walk, stroll", "es:caminar");
        check(es, "walk", "caminar", "en:walk", "es:caminar");
        check(es, "(verb) to walk", "caminar (v)", "en:verb|p:150|en:to walk", "es:caminar");
        check(es, "can", "poder (v)", "en:can", "es:poder");
        check(es, "to walk", "caminar", "en:to walk", "es:caminar");
        check(es, "The house is green.", "La casa es verde.", "en:The house is green.", "es:La casa es verde.");
        check(es, "Houses are expensive.", "Las casas son caras.", "en:Houses are expensive.", "es:Las casas son caras.");
        check("German", "table", "der Tisch", "en:the table", "de:der Tisch");
        check(es, "heavy (adj)", "pesado (adj)", "en:heavy|p:150|en:adjective", "es:pesado");
        check(es, "tired", "cansado/a", "en:tired", "es:cansado, cansada");
        check(es, "sin", "without", "es:sin", "en:without");
        check(es, "Use <b>desde</b> for a starting point", "ok", "en:Use|es:desde|en:for a starting point", "en:ok");
        check(es, "3", "tres", "en:3", "es:tres");
        check(en, "What is H2O?", "Water<br>[sound:a.mp3]<script>if (a > b) {}</script>", "en:What is H2O?", "en:Water");
        check(en, "<span style=\"display:none\">secret</span>Shown &amp; read", "a = b", "en:Shown and read", "en:a is b");
        check(en, "<img src=\"x.png\">", "Everest", "null", "en:Everest");
        check(en, "Q", "Answer<hr>A long note", "en:Q", "en:Answer");
        check(en, "=", "equals", "null", "en:equals");
        check(en, "<span class=\"cloze\">[...]</span>", "x", "en:blank", "en:x");
        // Notes and hints in brackets are read in English, and only with the question.
        check(es, "sofa (no S)", "diván (nm)", "en:the sofa|p:150|en:no letter S", "es:el diván");
        check(es, "sofa (not sofá)", "diván (nm)", "en:the sofa|p:150|en:not|es:sofá", "es:el diván");
        check(es, "diván (nm)", "sofa (not sofá) (no S)", "es:el diván", "en:sofa");
        check(es, "to jump (not a noun!)", "saltar", "en:to jump|p:150|en:not a noun!", "es:saltar");
        // Several hints in one pair of brackets, and short forms for grammar
        check(es, "sofa (shorter, no S)", "diván", "en:sofa|p:150|en:shorter, no letter S", "es:diván");
        check(es, "diván", "sofa (no T doesn't end with U)", "es:diván", "en:sofa");
        check(es, "diván", "sofa (last letter not B)", "es:diván", "en:sofa");
        check(es, "us (obj pl)", "nos", "en:us|p:150|en:object plural", "es:nos");
        // English beside a word in the deck's language
        check(es, "sofá [also diván]", "sofa", "es:sofá|p:150|en:also|es:diván", "en:sofa");
        check(es, "patata (Cuba, Belize)", "potato", "es:patata|p:150|en:Cuba, Belize", "en:potato");
        // An ending or a whole meaning in brackets
        check(es, "sentar(se)", "to (sit)", "es:sentarse", "en:to sit");
        check(en, "sin(s)", "x", "en:sin|p:150|en:s", "en:x");
        // Warnings and reminders to whoever answers, with the question only
        check(es, "sofa, couch (careful!!!)", "diván", "en:sofa, couch|p:150|en:be careful!", "es:diván");
        check(es, "diván", "(watch out) sofa", "es:diván", "en:sofa");
        check(es, "sofa (careful)", "diván (careful)", "en:sofa|p:150|en:be careful!", "es:diván");
        check(es, "(careful), cautious", "prudente", "en+:careful|p:150|en:cautious", "es:prudente");
        check(es, "saltar", "(verb not noun!) jump", "es:saltar", "en:jump");
        check(es, "jump (it's a noun)", "salto", "en:jump|p:150|en:it's a noun", "es:salto");
        // Typing mistakes in brackets
        for (String typo : new String[] {"sofa (no S{", "sofa (no S]", "sofa (no S", "sofa (no S(", "sofa no S)", "sofa [no S)"}) {
            check(es, typo, "diván", "en:sofa|p:150|en:no letter S", "es:diván");
            check(es, "diván", typo, "es:diván", "en:sofa");
        }
        check(es, "sofa () no S", "diván", "en:sofa|p:150|en:dissimilar word|p:150|en:no letter S", "es:diván");
        check(es, "Noun! () jump", "salto", "en:noun|p:150|en:dissimilar word|p:150|en:jump", "es:salto");
        check(es, "sofá [also diván}", "sofa", "es:sofá|p:150|en:also|es:diván", "en:sofa");
        // A number written twice
        check(es, "sixty-two (62)", "sesenta y dos", "en:sixty-two", "es:sesenta y dos");
        check(es, "fifteenth (15th)", "door", "en:fifteenth", "en:door");
        check(es, "two (3)", "door", "en:two|p:150|en:3", "en:door");
        // Gaps
        check("Swedish", "Jag äter <span class=\"cloze\">[bread]</span>", "Jag äter <span class=\"cloze\">bröd</span>",
                "sv:Jag äter|p:150|en:blank|p:150|en:bread", "sv:Jag äter bröd");
        String gap = "<span class=\"cloze\" data-cloze=\"x&#x20;y\" data-ordinal=\"1\">", end = "</span>";
        check(es, "yo " + gap + "[\u2026cantar\u2026]" + end + " (en casa)", "yo " + gap + "canto" + end + " (en casa)",
                "es:yo|p:150|es:cantar|p:150|es:en casa", "es:yo canto|p:150|es:en casa");
        check(en, "The sky is " + gap + "[...]" + end, "The sky is " + gap + "blue" + end,
                "en:The sky is|p:150|en:blank", "en:The sky is blue");
        check(en, "The sky is " + gap + "[colour]" + end + " today", "blue",
                "en:The sky is|p:150|en:blank|p:150|en:colour|p:150|en:today", "en:blue");
        // Maths
        check(en, "\\(\\frac{a}{b} + x^2\\)", "10<sup>3</sup> m", "en:a over b plus x squared", "en:10 cubed m");
        // Other languages, from the deck's name or the alphabet
        check("French::Food", "bread", "le pain", "en:the bread", "fr:le pain");
        // Languages that only the phone's own list names
        check("Swahili", "book", "kitabu", "en:book", "sw:kitabu");
        check("Languages::Icelandic", "hús", "house", "is:hús", "en:house");
        check("Capitals::Tonga", "capital city", "Nukualofa", "en:capital city", "en:Nukualofa");
        check("Latin America", "Which city is Bogotá?", "a capital", "en:Which city is Bogotá?", "en:a capital");
        // Another alphabet is recognised in any deck.
        check("Random", "спасибо", "thank you", "ru:спасибо", "en:thank you");
        check("Deutsch", "das Brötchen", "bread roll", "de:das Brötchen", "en:bread roll");
        check("Japanese", "<ruby>猫<rt>ねこ</rt></ruby>", "cat", "ja:猫", "en:cat");
        check("Languages", "Cat in Russian: кошка", "ok", "en:Cat in Russian|ru:кошка", "en:ok");
        check(en, "What is π?", "3.14", "en:What is π?", "en:3.14");
        // The meaning that is marked in a list is stressed
        check(es, "(regular), usual", "regular", "en+:regular|p:150|en:usual", "es:regular");
        check(es, "usual, (regular) (adj)", "regular", "en:usual|p:150|en+:regular|p:150|en:adjective", "es:regular");
        check(es, "to (finish), stop (no T)", "finalizar", "en+:to finish|p:150|en:stop|p:150|en:no letter T", "es:finalizar");
        check(es, "(notable), famous", "notable", "en+:notable|p:150|en:famous", "es:notable");
        check(es, "(sofa), bench (as in one with cushions)", "sofá", "en+:sofa|p:150|en:bench|p:150|en:as in one with cushions", "es:sofá");
        check(es, "(to finish,) stop", "finalizar", "en+:to finish|p:150|en:stop", "es:finalizar");
        check(es, "usual, <b>regular</b>", "regular", "en:usual|p:150|en+:regular", "es:regular");
        check(es, "<b>usual, regular</b>", "regular", "en:usual, regular", "es:regular");
        check(es, "(noun) window, pane", "ventana", "en:noun|p:150|en:window, pane", "es:ventana");
        check(es, "to run (fast), sprint", "correr", "en:to run|p:150|en:fast|p:150|en:, sprint".replace("en:, ", "en:"), "es:correr");
        use("en", Rule.parseAll("Skip: (*)", null));
        check(es, "(regular), usual", "regular", "en:usual", "es:regular");
        use("en", Rule.parseAll("Off, stress: (*)", null));
        check(es, "(regular), usual", "regular", "en:regular|p:150|en:usual", "es:regular");
        use("en", Rule.defaults(true));
        // Empty brackets: nothing alike, or a gap in a sentence
        check(es, "great, famous (adj) ( )", "ilustre", "en:great, famous|p:150|en:adjective|p:150|en:dissimilar word", "es:ilustre");
        check(es, "() great", "ilustre ()", "en:dissimilar word|p:150|en:great", "es:ilustre");
        check(es, "Ella () al mercado.", "goes", "es:Ella|p:150|en:blank|p:150|es:al mercado.", "en:goes");
        check(en, "What does print() do?", "It prints", "en:What does print|p:150|en:do?", "en:It prints");
        use("en", Rule.parseAll("", null));
        check(es, "great ()", "ilustre", "en:great", "es:ilustre");
        use("en", Rule.defaults(true));
        // The starting rules for brackets the wrong way round
        check(es, ")famous(, great ()", "ilustre", "en:famous|p:150|en:not quite similar|p:150|en:great|p:150|en:dissimilar word", "es:ilustre");
        check(es, "(famous(, great", "ilustre", "en:famous|p:150|en:different ending|p:150|en:great", "es:ilustre");
        check(es, ")famous), great", "ilustre", "en:famous|p:150|en:different start|p:150|en:great", "es:ilustre");
        check(es, "ilustre", ")famous(, great", "es:ilustre", "en:famous, great");
        check(es, "1) sofa 2) couch", "sofá", "en:1, sofa 2, couch", "es:sofá");
        check(es, "()sofa()", "sofá", "en:sofa|p:150|en:not quite similar", "es:sofá");
        check(es, "bread (not cake)", "pan", "en:bread|p:150|en:not cake", "es:pan");
        check(es, "pan", "bread (not cake)", "es:pan", "en:bread");
        check(es, "sixty (not 60)", "sesenta", "en:sixty|p:150|en:not the number", "es:sesenta");
        check(es, "diván", "sofa (not bench)", "es:diván", "en:sofa");
        check(es, "couch, (sofa) (careful)", "sofá", "en:couch|p:150|en+:sofa|p:150|en:be careful!", "es:sofá");
        // The user's own rules
        use("en", Rule.fromOldSettings(true, "() = nothing similar\n)*( = *, not quite alike\nWOTD = word of the day", true, true));
        check(es, ")famous(, great () (adj)", "ilustre (adj)",
                "en:famous|p:150|en:not quite alike|p:150|en:great|p:150|en:nothing similar|p:150|en:adjective", "es:ilustre");
        check(es, "(noun) table (long) desk (x)", "mesa (nf)", "en:noun|p:150|en:the table|p:150|en:long|p:150|en:desk|p:150|en:x", "es:la mesa");
        check(es, "ilustre", ")famous(, great ()", "es:ilustre", "en:famous, great");
        check(en, "WOTD", "(remark(", "en:word of the day", "en:remark");
        use("en", Rule.parseAll("Both sides: WOTD = word of the day\nQuestion: <*> = *, slang\nStress: ~*~\nSkip: {{*}}\nQuestion: irr = irregular\nHint: ^*^ = a kind of *\nHint: <- * = *", null));
        check(en, "WOTD", "WOTD", "en:word of the day", "en:word of the day");
        check(en, "a ~loud~ noise", "x {{note to self}}", "en:a|p:150|en+:loud|p:150|en:noise", "en:x");
        check(es, "cheese ^food^", "queso", "en:cheese|p:150|en:a kind of|p:150|en:food", "es:queso");
        check(es, "sofa &lt;- the long one, couch", "sofá", "en:sofa|p:150|en:the long one|p:150|en:couch", "es:sofá");
        check(es, "queso", "cheese ^food^", "es:queso", "en:cheese");
        check(es, "to go irr", "irr irritar", "en:to go|p:150|en:irregular", "es:irritar");
        use("en", Rule.defaults(true));
        // Vocabulary cards as shared decks have them
        check("French", "maison", "house<br>La maison est grande.", "fr:maison", "en:house|p:350|fr:La maison est grande.");
        check("Italian", "Come stai?", "How are you?", "it:Come stai?", "en:How are you?");
        check("Russian", "соба\u0301ка", "dog", "ru:соба\u0301ка", "en:dog");
        check("Japanese", "食[た]べる", "to eat", "ja:食べる", "en:to eat");
        check("Mandarin", "你好", "nǐ hǎo<br>hello", "zh:你好", "en:hello");  // the voice knows the sounds
        check("Mandarin", "hello", "你好<br>nǐ hǎo<br>ㄋㄧˇ ㄏㄠˇ", "en:hello", "zh:你好");
        check("Mandarin", "nǐ hǎo", "hello", "zh:nǐ hǎo", "en:hello");  // nothing else to read
        // Signs and units
        check(en, "BP ≥ 140", "enoxaparin 1 mg/kg", "en:BP at least 140", "en:enoxaparin 1 mg per kg");
        check(en, "How tall?", "> 1000 m", "en:How tall?", "en:more than 1000 m");
        check(en, "\\(\\int_0^1 x\\,dx\\)", "↑ K+", "en:the integral from 0 to 1 of x dx", "en:increased K+");
        check(en, "ubiquitous /juːˈbɪkwɪtəs/", "everywhere", "en:ubiquitous", "en:everywhere");
        // Maths, and parts of a card that aren't for reading
        check("Maths", "-5 + 3 = ?", "-2", "en:minus 5 plus 3 is?", "en:minus 2");
        check("Maths", "y = mx + b", "\u221a2", "en:y is mx plus b", "en:the square root of 2");
        check("Maths", "How many days?", "10 - 20 days", "en:How many days?", "en:10, 20 days");
        check(es, "It is -2", "es -2 grados", "en:It is minus 2", "es:es menos 2 grados");
        check("Maths", "\\(\\frac{-b \\pm \\sqrt{b^2-4ac}}{2a}\\)", "[latex]F = ma[/latex]",
                "en:minus b plus or minus the square root of b squared minus 4ac over 2a", "en:F equals ma");
        check(en, "Name it<a class=hint href=\"#\">Show Hint</a> #Bio::Week1", "Mitosis", "en:Name it", "en:Mitosis");
        String[] f = CardText.plain("\\(x^2 \\leq \\frac{1}{3}\\)", "10<sup>8</sup>", Collections.<String>emptySet());
        if (!f[0].equals("x\u00b2 \u2264 1/3") || !f[1].equals("10^8")) {
            bad++;
            System.out.println("FAILED signs: " + f[0] + " >> " + f[1]);
        }
        check("Japanese", "\u7d42\u6226", "1945\u5e74", "ja:\u7d42\u6226", "ja:1945\u5e74");
        // Plain text for the watch
        String[] t = CardText.plain("The <b>sky</b> is " + gap + "[...]" + end + "<br><img src='a.png'>",
                "The <b>sky</b> is " + gap + "blue" + end, Collections.<String>emptySet());
        if (!t[0].equals("The sky is [...]\n[picture]") || !t[1].equals("The sky is blue")) {
            bad++;
            System.out.println("FAILED plain: " + t[0] + " >> " + t[1]);
        }
        bad += DeckTreeTest.run();
        // As seen in shared decks
        check("German", "die Lampe<div>/ˈlampə/</div>", "lamp", "de:die Lampe", "en:lamp");
        check("German", "alte Lampe<br>/altə ˈlampə/", "old lamp", "de:alte Lampe", "en:old lamp");
        check("German", "die Lampe<br>[ˈlampə]", "lamp", "de:die Lampe", "en:lamp");
        check("German", "die Lampe<br>ˈlampə", "lamp", "de:die Lampe", "en:lamp");
        check(en, "<div hidden>id 7</div><div class=\"a\" aria-hidden=\"true\">Iron</div>Symbol Fe", "Iron", "en:Symbol Fe", "en:Iron");
        check("Core 2k", "<span lang=\"ja\">窓</span>", "window", "ja:窓", "en:window");
        check("Korean", "창문을 열까요?", "Shall I open the window?", "ko:창문을 열까요?", "en:Shall I open the window?");
        check("Russian", "окно", "window<br>1: window<br>2: opening", "ru:окно", "en:window|p:350|en:2: opening");
        check(en, "<span class=\"cloze\">[...]</span>", "<span class=\"cloze\">[...]</span><br><img src=\"x.png\">", "en:blank", "null");
        check(en, "How much O2 is there?", "SE", "en:How much O2 is there?", "en:SE");
        check(en, "\\(\\ce{2H2 + O2 -> 2H2O}\\)", "\\(\\cfrac{a}{b}\\)", "en:2H2 plus O2 gives 2H2O", "en:a over b");
        check(en, "\\(\\boldsymbol{\\vec{F}} \\propto x\\)", "\\(90^\\circ\\)", "en:F is proportional to x", "en:90 degrees");
        check(en, "\\(\\ce{Cu^{2+}}\\)", "\\(Cl^{-} + x^2\\)", "en:Cu 2 plus", "en:Cl minus plus x squared");
        check("Mandarin", "measure word: 个[ge4]", "ok", "en:measure word|zh:个", "en:ok");
        String[] names = {"Land", "Capital"}, fields = {"Norway", "Oslo"};
        equal(CardText.withTypedField("Norway<br>[[type:Capital]]<hr id=answer>", names, fields), "Norway<br><div>Oslo</div><hr id=answer>");
        equal(CardText.withTypedField("[[type:Capital]] Oslo", names, fields), "  Oslo");
        use("ru", Rule.defaults(true));
        check("Oxford words", "window", "окно", "en:window", "ru:окно");
        use("zh", Rule.defaults(true));
        check("Japanese", "窓", "这扇窗户", "ja:窓", "zh:这扇窗户");

        System.out.println(bad == 0 ? "All wording tests passed." : bad + " failed.");
        System.exit(bad);
    }
}
