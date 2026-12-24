# How cards are read aloud

TTS reads exactly what it's given, so the phone app puts the text into words first. The rules are fixed, not AI, and are in [Wording.java](../helper/src/com/reviewremote/helper/wording/Wording.java).

## Steps

1. Fill in an answer that is to be typed. Drop scripts, pictures, sound tags, hidden text and tiny print.
2. Mark cloze gaps. Put formulas and powers into words.
3. Drop template labels, the question repeated on the answer side, and anything below a line across the answer. Drop phonetic spelling (`/ˈlampə/`), pinyin beside Chinese characters, and a numbered line that repeats one above it.
4. Stress bold or underlined text, if it's one of several meanings.
5. Apply My rules. The one for `(*)` stresses the meaning in brackets, if the others aren't in brackets.
6. Decide what each other pair of brackets is: a word kind, a hint, a gap, empty, or plain text.
7. Put abbreviations and symbols into words. Drop emoji.
8. Give each piece a language and pass it to the phone's TTS, with short pauses between.

## Languages

- The language comes from the deck's name, or that of a deck above it. Nearly every language works by its English name, and many by their own ("Deutsch", "Italiano").
- If the name has no language, a `lang` attribute in the card's HTML counts (`<span lang="ja">`).
- Japanese, Chinese, Korean, Cyrillic, Greek, Arabic, Hebrew, Hindi and Thai are recognised in any deck by their alphabet.
- Other words are looked up in an English word list. In a Swedish deck, "bread" is in the list, so it's English. "Bröd" isn't, so it's Swedish.
- Many words are in both languages. Then the spelling counts, and which side of the card looks more Swedish.
- If it's still unclear, it goes by the language that side of that card type usually has.
- If your own language isn't English, only spelling and alphabet are used.
- With no voice for a language, your own language's voice is used.

What goes wrong:

- A word in both languages can get the wrong voice until a few cards of that type have been seen.
- If your own language isn't English, single short words can get the wrong voice, mostly between similar languages such as Danish and Swedish.
- A deck whose name has no language, such as a course code, gets the English voice for words in Latin letters. Put the language in the name.
- Chinese meanings beside Japanese can get the Japanese voice, if every character is used in both.
- Two languages with the same non-Latin alphabet, such as Russian and Ukrainian, get one voice.

## Examples

Made-up cards, run through the real code. The deck is "Swedish", or "Science" for the last group. A dot (·) is a short pause and **bold** is stressed.

| On the card | What is said | Why |
|---|---|---|
| `heavy (adj)` | heavy · adjective | Word kinds are spelled out, with the question only |
| `apple`, with `la pomme` as the answer | the apple | The other side has an article and this one doesn't. Not for days, months, languages, countries or sentences |
| `walk`, with `marcher (v)` as the answer | to walk | The other side is marked as a verb |
| `bread (no L)` | bread · no letter L | A hint |
| `bread (doesn't start with L)` | bread · doesn't start with L | A hint, always in the English voice |
| `bread (longer, no L)` | bread · longer, no letter L | Several hints together. On a one-line answer, all hints about spelling and length are skipped |
| `bread (careful!)` | bread · be careful! | A warning, with the question only. `(careful), cautious` is still a meaning |
| `bread (not cake)` | bread · not cake | With the question only |
| `sixty (not 60)` | sixty · not the number | With the question only |
| `bread (it's a noun)` | bread · it's a noun | A reminder, with the question only |
| `sixty-two (62)` | sixty-two | The same number twice |
| `them (obj pl)` | them · object plural | Short forms for grammar |
| `smör [also margarin]` | smör · also margarin | "Also" is in the English voice, the rest in the Swedish one |
| `word(s)` | words | An ending in brackets is part of the word |
| `(quick), fast, rapid` | **quick** · fast, rapid | One meaning of several is in brackets, so it's the main one |
| `run (fast)` | run · fast | One meaning with a remark, so nothing is stressed |
| `window ()` | window · dissimilar word | Empty brackets after the word |
| `)bread(, loaf` | bread · not quite similar · loaf | Brackets the wrong way round, on both sides of a word |
| `(bread(, loaf` | bread · different ending · loaf | The bracket after the word is the wrong way round |
| `)bread), loaf` | bread · different start · loaf | The bracket before the word is the wrong way round |
| `Jag äter () varje dag.` | Jag äter · blank · varje dag. | Empty brackets inside a sentence are a gap. "Blank" is in the English voice, the rest in the Swedish one |
| `to give sth to sb` | to give something to somebody | Abbreviations |
| `for a drink, e.g. tea` | for a drink, for example tea | |
| `bread w/o butter` | bread without butter | |
| `smör → smöret` | smör, smöret | An arrow is a pause |
| `kaffe ☕` | kaffe | Emoji have no sound |
| `The sky is [...] today` (a cloze card) | The sky is · blank · today | |
| `The sky is [colour]` (a cloze card with a hint) | The sky is · blank · colour | |
| `Water = H2O` | Water is H2O | Symbols |
| `≈ 20 km` | about 20 km | |
| `\(x^2 + 3\)` | x squared plus 3 | Simple formulas only |
| `\(\frac{a}{b}\)` | a over b | |
| `\(\ce{Cu^{2+}}\)` | Cu 2 plus | Chemistry |

## My rules

What the signs on your own cards mean: **Reading aloud > Wording > My rules**. `*` stands for any text.

| What to do | With the question | In the answer |
|---|---|---|
| Say something with the question | The words are said | The sign is left out, the text of `*` stays |
| Give a hint with the question | The words are said | All of it is left out |
| Say something on both sides | The words are said | The words are said |
| Stress it | The text of `*` is stressed | The same |
| Leave it out | Nothing | Nothing |

A new install has these rules, which can be changed, turned off or deleted:

```
Question, language decks: () = dissimilar word
Question, language decks: )*( = *, not quite similar
Question, language decks: (*( = *, different ending
Question, language decks: )*) = *, different start
Question, language decks: (careful) = be careful!
Question, language decks: (watch out) = watch out!
Stress: (*)
```

That is also how rules are copied and pasted. "Language decks" are those with a language in their name. If your own language isn't English, the rules with English words start turned off.

More examples:

| Rule | On the card | Question | Answer |
|---|---|---|---|
| `Both sides: WOTD = word of the day` | `WOTD: bröd` | word of the day · bröd | the same |
| `Question: irr = irregular` | `to go irr` | to go · irregular | to go |
| `Hint: ^*^ = a kind of *` | `cheese ^food^` | cheese · a kind of · food | cheese |
| `Skip: {{*}}` | `bread {{note to self}}` | bread | bread |

Your rules go before the built-in ones. A sign with a wrong or missing bracket, such as `(no L{`, is read as if it were right.

### Rules from a chatbot

At the bottom of My rules:

1. **Save your cards as text.** Choose decks. The file has one card per line, without pictures, sound or review history. It takes a few cards of each kind of sign and some plain ones, so that it's small enough to send. **All cards** is there too.
2. **Copy the prompt.** It explains the rules above and what the app already does. Send it with the file to any chatbot.
3. **Paste the answer.** Text around the rules doesn't matter. You see what will change, and any line that couldn't be read, before you save. **Undo the last change** puts the old rules back.

The app sends nothing itself. Your cards go to the chatbot you use.

## Voices

**Automatic** picks a voice for each language. To choose one yourself, open a language: the phone's voices are listed by country, with a button to hear each. Voices that need the internet are marked. If a picked voice is no longer on the phone, Automatic is used and the page says so.

## Settings

**"The" and "to"** can be switched off. It works when your own language is English and the deck teaches Spanish, French, Italian, Portuguese, Galician, Catalan, German or Dutch.

## Not handled well

- Long or unusual formulas.
- Long notes and conjugation tables on the answer side. They are read in full.
- Abbreviations it doesn't know. Add them to My rules.

To fix a rule, add the card to [WordingTest.java](../tests/wording/WordingTest.java) and run `make test-wording`.
