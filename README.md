# Anki Pebble Remote

Hands-free **AnkiDroid** reviews with a Pebble watch. This started as a remote and is now much more. Made for reviewing hands-free, so the author can review on a treadmill without their 8BitDo controller, or even with multi-language TTS while their phone screen is off and they're walking.

- **Grade from the watch** with its buttons, swipes and taps, while the card stays on your phone.
- **See the card on the watch**, for a moment or for the whole review, and pick the next deck there.
- **Have your cards read aloud**, each part in its own language, with one switch (also a quick settings tile) to turn it all off while music plays. Use it for [any language](#use-it-for-any-language) you're learning. Nothing is added to your cards.
- **Bring your own text-to-speech.** It speaks with whichever engine and voices your phone is set to, so install the one you like best.
- **Review with the phone's screen off.** The phone reads from your pocket and the watch grades.
- **See and hear your cards in Android Auto**, beside the map.

![Review Remote on a Pebble Time 2](screenshots/emery-ready.png)

You need an Android phone (Android 8 or newer) with AnkiDroid set to English. The apps are called **Review Remote** on the watch and the phone. The author has only tested it on their own Pebble Time 2 and phone, and it isn't on the Pebble app store yet. See [Limits](#limits).

## Download

You need two files, both downloaded **on your Android phone**:

| File | What it is |
|---|---|
| **[Phone app (.apk)](https://github.com/882352340891237/anki-pebble-remote/raw/main/release/anki-pebble-remote-helper.apk)** | The helper: presses AnkiDroid's buttons, reads aloud, and holds all the settings |
| **[Watch app (.pbw)](https://github.com/882352340891237/anki-pebble-remote/raw/main/release/anki-pebble-remote.pbw)** | Review Remote for your Pebble |

1. Tap the **.apk** and install it. If Android asks, allow installing apps from your browser or file manager.
2. Tap the **.pbw** and open it with the **Pebble** app, which puts it on your watch.
3. Open **Review Remote** on the phone and tap the box at the top and fix what it lists, until it says **Ready**. The main step is turning on **Review Remote taps** in Android's Accessibility settings (sometimes under "Installed apps" or "Downloaded apps").
4. Start a review in AnkiDroid. The remote opens on your watch by itself.

If Android says the setting is **restricted**, go to Settings > Apps > Review Remote, tap ⋮ and choose **Allow restricted settings**. Android does this for apps from outside the Play Store. It also helps to turn on **Keep screen on** in AnkiDroid's Reviewing settings.

## Make your own version

If you want to use this, the author suggests pointing an AI coding tool (such as Claude) at this repository and having it make your own version, built around how *you* review: with the buttons on Bluetooth headphones, another watch, other gestures, or AnkiDroid in another language. That's how this one was made, and [AGENTS.md](AGENTS.md) explains the code to such tools. You're welcome to use the builds here as they are, too.

## See it in action

Drawn in the Pebble emulator with made-up cards.

| Pick a deck and review | Grade from the buttons | Hold to keep the card showing |
| :---: | :---: | :---: |
| <img src="docs/demos/pick-a-deck.gif" width="200" alt="Opening a deck, choosing one inside it, then a card with its answer"> | <img src="docs/demos/grade-from-the-watch.gif" width="200" alt="The review screen lighting up Good, Again and Undo as each button is pressed"> | <img src="docs/demos/keep-the-card-showing.gif" width="200" alt="Holding a finger on the screen switches the card view off and back on"> |

## Controls

| Watch | Does |
|---|---|
| Up, hold Up | Good, Easy |
| Select, hold Select | Again, Hard |
| Down | Undo |
| Swipe up / right / left / down (Time 2) | Good / Easy / Hard / Again |
| Double tap (Time 2) | Undo |
| Hold a finger, then slide (Time 2) | Scrolls a long card: on the watch when the card shows there, otherwise on the phone |
| Hold a finger without sliding (Time 2) | Shows the card on the watch, or hides it |
| Back | The deck list, then out |

As in AnkiDroid, the first grade you press on a question only shows the answer, and the next one grades it.

In the helper you can change what every button, hold, swipe and tap does, and switch on the single tap and a flick of the wrist. The choices are Show answer, the four grades, Undo, Replay, Scroll up or down, Bury or Suspend (card or note), Mark note, four flag colours, and Show card.

If a press doesn't work, the watch buzzes twice and says why.

## More about each part

**The watch.** It shows a big clock, the new, learning and review cards left, the time spent, and a guess at the time to go from your pace. It opens when you start a review and closes when you leave AnkiDroid. Buzzes, backlight, and when it opens and closes are all settings.

**Picking a deck.** With no review open, the watch lists the decks with cards due. Pick one and it opens in AnkiDroid. With the phone locked, decks that are read aloud start by ear, decks ticked under "Decks for the watch" start silently on the watch, and the others are grey.

**The card on the watch.** For a moment with Show card, for as long as you like by holding a finger, or always. Text only, as big as fits, in any alphabet.

**Reading aloud.** You choose the decks.
- To set it up, open **Reading aloud** in the helper, tap **Access needed**, then choose your **Decks**. **Test the voice and setup** says what's missing.
- Card shorthand is turned into words first: see [below](#from-shorthand-to-speech).
- It can say what each press did, and it plays near-silence first so that cars and Bluetooth speakers don't cut off the first word.
- It can replace AnkiDroid's own text-to-speech. For recordings, turn on "Don't play audio automatically" in AnkiDroid's deck options.
- With the screen on it follows AnkiDroid, so it should also read along when you grade with a finger, or with a controller set up in AnkiDroid.

**Screen off.** Turn the screen off during a review with Review Remote open on the watch, and it carries on by ear. Unlock the phone to go back to AnkiDroid.

**Android Auto.** The card shows as big text where a music app has its cover, or as the song title. Pause stops the reading and play carries on. It's off until you turn it on in the helper, which explains the steps.

## Use it for any language

A deck that mixes your own language with another, such as Swedish, Korean or Polish, can be read with the right voice for each part. There's no recording to make and no field to fill in. The phone works it out each time a card comes up:

1. **It cleans up the card.** Pictures, hidden text, labels that are on every card, and notes below a line are left out. Abbreviations and symbols become words.
2. **It works out the deck's language** from the deck's name. "Swedish::Food" is Swedish. Nearly every language works by its English name, and many also by their own ("Deutsch", "Italiano").
3. **It splits each side into parts**: lines, sentences, and text in brackets.
4. **It gives each part a language.** Other alphabets (Japanese, Chinese, Korean, Cyrillic, Greek, Arabic, Hebrew, Hindi and Thai) are recognised in any deck. For the rest it looks the words up in an English word list. In a Swedish deck, "bread" is in the list, so it's English, and "bröd" isn't, so it's Swedish. Many words are in both, so it also looks at how typical the letters are of each language, and at which side of the card looks more Swedish. If your own language isn't English, it goes by the letters alone.
5. **It settles the unclear ones.** A word such as "hotel" could be either. It remembers which language each side of that kind of card usually is, and goes by that.
6. **It passes each part to the phone's text-to-speech** with its language, and the phone switches voices in between.

**The voices are yours.** The helper has none of its own. It uses the engine chosen under **Text-to-speech** in Android's settings, so you can install any engine you like, pick its voices and set its speed there. There's no place in the helper for an API key. A paid online voice works if an app offers it to Android as a text-to-speech engine, and its key goes in that app.

**Without internet** the helper works as usual, because it never goes online itself. The voices need to be ones that are downloaded to the phone. If there is no voice for a language, those parts are read with the one for your own language.

**To set up a new language:**

1. In Android's Text-to-speech settings, install a voice for it.
2. If your own language isn't English, choose it in the helper under **Reading aloud > Wording > My language**.
3. Put the language's English name in the deck's name, or in that of a deck above it, such as "Swedish" or "Languages::Swedish".
4. Tick the deck in the helper under **Reading aloud > Decks**.
5. Tap **Test the voice and setup**. It tries the voice of every language in your deck names.

**What it can't do yet:** each deck has one language besides your own, not counting the other alphabets. If your own language isn't English, a single short word can get the wrong voice, most often when the two languages are alike, such as Danish and Swedish. Two languages that share another alphabet, such as Russian and Ukrainian, are read with one voice.

## From shorthand to speech

Cards are full of things a voice can't read well. Before the text goes to the phone's voice, the helper rewrites it the way a person would say it:

| On the card | What is said |
|---|---|
| `heavy (adj)` | heavy, *pause*, adjective |
| `(quick), fast, rapid` | **quick** (stressed), fast, rapid |
| `bread (no L)` | bread, *pause*, no letter L |
| `window ()` | window, *pause*, dissimilar word |
| `to give sth to sb` | to give something to somebody |
| `The sky is [...] today` (cloze) | The sky is, *pause*, blank, *pause*, today |
| `\(x^2 + 3\)` | x squared plus 3 |

It goes by fixed rules, not AI, and word kinds are only said with the question. For signs of your own, list once what they mean under **My shorthand**, such as `WOTD = word of the day`. [All the steps and more examples](docs/reading-aloud.md)

## Compared with card audio and AnkiDroid's voice

| | Audio files in the cards | AnkiDroid's text-to-speech | This app |
|---|---|---|---|
| **Setup** | A file for every card | A [tag in each card template](https://docs.ankiweb.net/templates/fields.html), or a setting that reads everything | Tick the decks |
| **Sound** | The best, if it's a good recording | The phone's voice | The phone's voice |
| **Two languages on one side** | As recorded | If you mark each part with its language | Worked out, and sometimes wrong |
| **Shorthand and brackets** | As recorded | Read as they are, apart from cloze gaps | Put into words |
| **Grading with the screen off** | No | No | Yes, from the watch |
| **Works on** | Anything with Anki | Android. The tag also works on computers and iPhones | Android |

A good recording beats any phone voice for learning how a word sounds, and a tag never has to guess the language. This app is for decks without audio, for shorthand, and for reviewing without looking. They mix, too: where a card has its own audio, that plays and the app reads only the rest, unless you tell it to use its own voice.

## How it works

PebbleOS can't act as a Bluetooth keyboard or game controller, so the watch needs a partner on the phone. The watch app sends each press through the Pebble app to the helper, which uses Android's Accessibility feature to press the matching button in AnkiDroid, then tells the watch whether it worked.

With the screen off there are no buttons to press. The helper then gets the next card from AnkiDroid's own API, reads it, and sends the grade back.

An older way, with real key presses through Shizuku, is kept on the [`shizuku-key-mode`](../../tree/shizuku-key-mode) branch.

## Privacy and security

Android warns that accessibility apps get "full control", because in general they can read and press anything on the screen. Only turn it on for apps you trust. This one is limited:

- **Android only shows it AnkiDroid's screen** (set in `helper/res/xml/tap_service.xml`). It looks there for buttons, when the watch sends a press and when the screen changes, to see whether a review is open and which side shows.
- **Of other apps it only sees the name**, to notice that you left AnkiDroid. It checks every second or two while the phone's screen is on and the remote is open. If you closed the remote on the watch, it checks until you leave AnkiDroid.
- **Your cards come from AnkiDroid's API, only if you allow it.** They are used for reading aloud and for showing the card on the watch or in the car. With the screen off, it grades only the decks you switched on.
- **It has no internet permission.** Card text goes to your watch (through the Pebble app), to your phone's own voice, and to Android Auto if you turn that on.
- **Only the Pebble app can send it messages.**
- **It stores** your settings, a short log of recent presses, and which language each kind of card is usually in. It doesn't store cards.

## Limits

- Button presses need AnkiDroid's review screen in front. With the screen off, only decks that are read aloud or ticked for the watch can be reviewed, and flags, marks and whole-note actions aren't available.
- Undo, bury, suspend, mark and flags are looked for on AnkiDroid's top bar, then in its ⋮ menu. Menus differ between AnkiDroid versions, so these are less certain than the grades. Showing Undo on the top bar is quicker.
- Deck names in other alphabets, such as Greek or Russian, are spelled out in Latin letters on the watch, because its own fonts have no others. Japanese ones come out as if they were Chinese. On Android 9 and older they show as empty boxes. The cards themselves are fine.
- The Android Auto display hasn't been tried in a real car. It and some newer details have only been tested on a computer. Tested on the author's watch and phone: grades, undo, opening by itself, starting from the watch, reviewing with the screen off, and showing the card for a moment.
- The older Pebbles have no touch screen. There a long card can only scroll by itself, with "Scroll long cards by themselves" switched on.
- With the screen off, the last grade is held back so that it can be undone. The cards left follow when you flip the next card.

## For developers

- `watchapp/`: C, Pebble SDK 4.44, for basalt, diorite, emery and flint. Build with `cd watchapp && pebble build`.
- `helper/`: plain Java without Gradle. Build with `ANDROID_JAR=<android-all 14 jar> KEYSTORE=<your keystore> KS_PASS=<its password> helper/build.sh`; the script lists what it needs.
- [AGENTS.md](AGENTS.md) has the message keys, input numbers and traps. [CHANGELOG.md](CHANGELOG.md) has the history. [`docs/`](docs/) has the research from before the first build and a survey of other Anki remotes.

## Made with Claude

The author vibe coded this with Claude (Anthropic's AI model): they said what they wanted, tested it on their watch and phone, and gave feedback. Claude did the research and wrote the code and these docs. Read the code with that in mind.

## Licence and credits

GNU General Public License v3.0 or later, see [LICENSE](LICENSE).

- It talks to the Pebble app with the [PebbleKit Android 2](https://github.com/pebble-dev/PebbleKitAndroid2) protocol (Apache-2.0). Two of its interface files are copied in `helper/src/io/rebble/`.
- The word lists behind the language detection are credited in [docs/word-lists.md](docs/word-lists.md).
- Not affiliated with Anki, AnkiDroid, Core Devices or Rebble.
