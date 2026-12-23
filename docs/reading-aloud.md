# From card text to speech

A text-to-speech voice reads exactly what it's given. Give it `quick (adj)` and it says something like "quick adj". So before anything goes to the phone's voice, the helper works out what a person reading the card to you would say. The rules are in [Wording.java](../helper/src/com/reviewremote/helper/Wording.java). They are fixed rules, not AI, and the helper sends nothing over the internet.

## The steps, in order

1. **Find the text you can see.** Scripts, pictures, sound tags, hidden text and tiny print are dropped.
2. **Mark the gaps** of cloze cards, and turn formulas and powers into words.
3. **Keep only this side.** Labels from the card's template, the question repeated on the answer side, and anything below a line across the answer are left out.
4. **Stress what's bold or underlined**, if it's one of several meanings.
5. **Apply My shorthand**, your own list of signs.
6. **Stress the meaning in brackets**, if the others aren't in brackets.
7. **Decide on each remaining pair of brackets**: a word kind, a hint, a gap, empty, or just text.
8. **Turn abbreviations and symbols into words.** Emoji are dropped.
9. **Give each piece a language**, put short pauses between them, and pass them to the phone's voice. How the language is chosen is in the [README](../README.md#use-it-for-any-language).

## What is said

These are made-up cards from a deck called "Swedish" or, for the last group, "Science", run through the real code. A dot (·) is a short pause and **bold** is stressed.

| On the card | What is said | Why |
|---|---|---|
| `heavy (adj)` | heavy · adjective | Word kinds are spelled out, with the question only |
| `bread (no L)` | bread · no letter L | A hint |
| `bread (doesn't start with L)` | bread · doesn't start with L | A hint, always in the English voice |
| `(quick), fast, rapid` | **quick** · fast, rapid | One meaning of several is in brackets, so it's the main one |
| `run (fast)` | run · fast | One meaning with a remark, so nothing is stressed |
| `window ()` | window · dissimilar word | Empty brackets after the word |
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

## My shorthand

For signs that only you use. In the helper, open **Reading aloud > Wording > My shorthand** and write one per line: what's on the card, ` = `, then what to say. A `*` stands for any text.

```
WOTD = word of the day
() = nothing similar
)*( = *, not quite similar
irr = irregular verb
```

| On the card | What is said |
|---|---|
| `WOTD: bröd` | word of the day · bröd |
| `window ()` | window · nothing similar |
| `bread, )loaf(` | bread, loaf · not quite similar |
| `to go irr` | to go · irregular verb |

The words from your list are only said with the question. On the answer side the signs are left out: `bread, )loaf(` is just "bread, loaf". Your own rule goes before the built-in one, which is why `()` is no longer "dissimilar word" here.

## Settings that change it

- **A meaning in brackets** can be stressed (the usual), read like the others, or left out.
- **Empty brackets** can be read as "dissimilar word" or skipped.

## Where it goes wrong

- A word that exists in both languages can get the wrong voice until the helper has seen a few cards of that kind.
- Long or unusual formulas come out clumsy.
- Abbreviations it doesn't know are read as they are. Add them to My shorthand.

To fix a rule, add the card to [WordingTest.java](../tools/WordingTest.java) and run `sh tools/test_wording.sh`.
