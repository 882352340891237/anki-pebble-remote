# Hands-free Review for AnkiDroid

Review **AnkiDroid** cards hands-free with a Pebble watch. The author made it to review on a treadmill without their 8BitDo controller, and on walks with the phone screen off and multi-language TTS.

- **Watch:** grade with buttons, swipes or taps. The card can show there too.
- **Reading aloud:** cards are read in [any language](#languages), switching voice when the language changes. Plain text cards are enough: no audio files or text-to-speech tags in them.
- **Your own TTS:** uses whichever engine and voices your phone is set to.
- **Screen off:** the phone reads, the watch grades.
- **Phone in use:** review on the watch while the phone does something else.
- **Android Auto:** the card shows and is read in the car.

![Hands-free Review on a Pebble Time 2](screenshots/emery-ready.png)

Formerly called Anki Pebble Remote, and Review Remote on the watch and phone.

Needs [AnkiDroid](https://github.com/ankidroid/Anki-Android) and Android 8 or newer. AnkiDroid can be in any language, though only English has been tried. The watch app is on the [Pebble app store](https://apps.repebble.com/d6c93502fff745dbb340d465). Only tested on the author's Pebble Time 2 and phone. Other Pebbles have only been tried in the emulator.

## Download

You need both, on your Android phone:

- **[Phone app (.apk)](https://github.com/882352340891237/hands-free-review-for-ankidroid/raw/main/release/hands-free-review-helper.apk)**
- **[Watch app (.pbw)](https://github.com/882352340891237/hands-free-review-for-ankidroid/raw/main/release/hands-free-review.pbw)**, or from the [Pebble app store](https://apps.repebble.com/d6c93502fff745dbb340d465)

Both are called **Hands-free Review** once installed.

1. Open the .apk and install it. Allow installs from your browser if Android asks.
2. Open the .pbw with the Pebble app, or add the watch app from the store.
3. Open Hands-free Review on the phone. Tap the box at the top and fix what it lists, until it says **Ready**. The main step is turning on **Hands-free Review taps** in Android's Accessibility settings. Without it, the remote still works for reviews on the watch through AnkiDroid's API, but the phone screen doesn't follow and undo only goes back one card.
4. Start a review in AnkiDroid. The remote opens on the watch.

If Android says the setting is restricted: Settings > Apps > Hands-free Review > ⋮ > **Allow restricted settings**.

In some countries, Android blocks apps whose developer isn't registered with Google, and this one isn't. Google describes [how to install them anyway](https://android-developers.googleblog.com/2026/03/android-developer-verification.html); it includes a one-time wait of a day. Not tried by the author.

## Pictures

Made-up cards. The watch is the Pebble emulator.

| Pick a deck and review | Grade from the buttons | Hold to keep the card showing | Turn the voice off or on |
| :---: | :---: | :---: | :---: |
| <img src="docs/demos/pick-a-deck.gif" width="200" alt="Opening a deck, choosing one inside it, then a card with its answer"> | <img src="docs/demos/grade-from-the-watch.gif" width="200" alt="The review screen lighting up Good, Again and Undo as each button is pressed"> | <img src="docs/demos/keep-the-card-showing.gif" width="200" alt="Holding a finger on the screen switches the card view off and back on"> | <img src="docs/demos/voice-on-off.gif" width="200" alt="The speaker beside Choose a deck, first on, then crossed out"> |

![The phone app: first screen, Reading aloud and Controls](docs/pictures/phone.png)

![Android Auto mock-up: a card in big text beside the map](docs/pictures/android-auto.png)

Android Auto is a mock-up. The card in it is drawn by the app.

## Controls

| Watch | Does |
|---|---|
| Up, hold Up | Good, Easy |
| Select, hold Select | Again, Hard |
| Down, hold Down | Undo, voice off or on |
| Back | Deck list, then exit |
| Hold Select in the deck list | Voice off or on |
| Tap the speaker by the clock * | Voice off or on |
| Swipe up / right / left / down * | Good / Easy / Hard / Again |
| Double tap * | Undo |
| Hold a finger * | Show or hide the card on the watch |
| Hold, then slide * | Scroll a long card |

\* Touch screen only (Time 2).

On a question, the first grade you press shows the answer. The next one grades it.

All of these except Back and the deck list can be changed in the phone app. Other actions: Show answer, Replay, Scroll, Bury, Suspend, Mark, flags, Show card and Voice on/off. A single tap and a wrist flick can be turned on.

If a press fails, the watch buzzes twice and says why.

## Features

**Watch.** Shows the time, cards left, time spent and an estimate of the time to go. Opens when a review starts in AnkiDroid, or whenever its review screen shows. Closes 30 seconds after the review screen has gone if the phone opened it, and after a minute with nothing happening; both times are settings. With no review open, it lists the decks with cards due. A small speaker shows if the voice is on.

**Card on the watch.** Text only, any alphabet. Shows briefly, while you want it, or always. Long cards scroll, and the smallest text size is a setting.

**Reading aloud.** Set it up under **Reading aloud** in the phone app: allow access to the cards, choose the decks, then run **Test the voice and setup**. **Voices** shows which of your languages have a voice, and opens the phone's screen for downloading one. It also works with the screen on.

**Voice switch.** Turns all reading aloud off or on, for example while music plays. On the watch, in the phone app and as a quick settings tile.

**Screen off.** Turn the phone's screen off during a review and it carries on by ear. The first Undo reads the card again. A second one within 10 seconds goes back a card.

**Phone in use.** Start a deck on the watch and it's reviewed there, while the phone is free for other things. Opening AnkiDroid's review screen moves the review back to the phone.

Screen off and Phone in use work for decks that are read aloud, and silently for decks ticked under **Watch screen > Decks for the watch**.

**Android Auto.** The card shows in big text where a music app has its cover. It can also have labels, or show as the song title. Narrow keeps the words in the middle, for the card beside the map; Wide uses the whole picture, for the full screen player. Off by default. The phone app has the steps.

## Languages

A card can mix your own language and one other. Each part is read in the right voice, with nothing to add to the card.

How it works:

1. The deck's name gives the language. "Swedish::Food" is Swedish.
2. Each side is split into lines, sentences and brackets.
3. Each part gets a language, from a word list, its spelling and its alphabet.
4. Unclear words, such as "hotel", go by what that side of the card usually is.
5. Each part goes to the phone's TTS with its language.

To add a language:

1. Install a voice for it. **Reading aloud > Voices** in the phone app shows where, and lets you hear and pick one.
2. Put its English name in the deck's name.
3. Tick the deck under **Reading aloud > Decks**.
4. If your own language isn't English, set it under **Reading aloud > Wording > My language**.

**TTS engines.** Any engine that works with Android will do. If it needs an API key, that goes in the engine's own app. Downloaded voices work offline.

[More on how languages are told apart](docs/reading-aloud.md#languages)

## Signs and short forms

Text is put into words before it's read:

| On the card | Said |
|---|---|
| `heavy (adj)` | heavy, adjective |
| `(quick), fast, rapid` | **quick** (stressed), fast, rapid |
| `bread (no L)` | bread, no letter L |
| `window ()` | window, dissimilar word |
| `apple`, if the answer is `la pomme` | the apple |
| `to give sth to sb` | to give something to somebody |
| `The sky is [...] today` (cloze) | The sky is, blank, today |
| `\(x^2 + 3\)` | x squared plus 3 |

These are fixed rules, not AI. [All the rules](docs/reading-aloud.md)

**My rules** (**Reading aloud > Wording > My rules**) is a list of what your own signs mean. Each rule can say something with the question, give a hint, say something on both sides, stress a meaning, or leave text out. The app starts with rules for brackets such as `()` and `(careful)`. Change, turn off or delete any of them.

**A chatbot can write the rules.** The app saves your cards as a text file and copies a prompt. Send both to any chatbot, then paste its answer into the app. You see what will change before it's saved. The app sends nothing itself, but the chatbot's maker gets those cards.

**New phone.** **Copy all settings** and **Paste settings**, under **Setup and help**, move the settings, rules, voices and chosen decks as text.

## Compared with other card audio

| | Audio files in cards | AnkiDroid's TTS | This app |
|---|---|---|---|
| Setup | A file per card | A [tag in the card template](https://docs.ankiweb.net/templates/fields.html), or a setting that reads everything | Tick the deck |
| Sound | Best, if well recorded | Phone's voice | Phone's voice |
| Two languages on one side | As recorded | If you mark each part | Automatic, sometimes wrong |
| Short forms | As recorded | Read as written | Put into words |
| Grade with the screen off | No | No | Yes |
| Works on | Anything with Anki | Android; the tag also works on computers and iPhones | Android |

If a card has its own audio, that plays and the app reads the rest. To have the app read everything, turn on **Don't play audio automatically** in AnkiDroid's deck options.

## Compared with Anki-pebble

[Anki-pebble](https://apps.repebble.com/anki-pebble_b0593b021ec14a9fb33207e5) by Wyoc also reviews AnkiDroid cards on a Pebble. It's good work and worth a look ([watch app](https://github.com/Wyoc/anki-pebble-watch), [phone app](https://github.com/Wyoc/anki-pebble-companion)).

| | Anki-pebble | This app |
|---|---|---|
| Where you review | On the watch | On the phone, the watch or by ear |
| Setup | One permission | One for reviews on the watch, two for everything, and more settings |
| Install | Pebble app store, plus an .apk from GitHub | Pebble app store or GitHub, plus an .apk from GitHub |
| Scroll a long card | Up and Down buttons | Slide a finger, or by itself |
| Grade | Hold a button. Again is Back | Press, hold, swipe or tap. Can be changed |
| Undo | No | Yes |
| Reading aloud, Android Auto | No | Yes |

Pick Anki-pebble to read cards on the watch with little to set up, or to scroll with buttons on a Pebble without touch. Pick this one to follow along on the phone, or to listen.

This table comes from Anki-pebble's code and README (watch app 1.0.1). Its phone app hasn't been tried here.

## Limits

- Other decks need AnkiDroid's review screen in front.
- With the screen off or the phone in use, flags, marks and whole-note actions don't work.
- Undo, bury, suspend, mark and flags depend on AnkiDroid's menus, so they're less reliable than grades. In the ⋮ menu, all but Undo are only found in English. Put Undo on AnkiDroid's top bar.
- One language per deck besides your own. Other alphabets are recognised in any deck.
- Deck names in other alphabets are spelled in Latin letters on the watch.
- Older Pebbles have no touch, so long cards only scroll if you turn on **Scroll long cards by themselves**.
- Android Auto fades the big text in some cars. The song title isn't faded.

## How it works

A Pebble can't act as a Bluetooth keyboard or game controller, so a phone app sits between the watch and AnkiDroid.

1. The watch app sends each press to the Pebble app, which passes it to the phone app (PebbleKit Android 2). The phone app turns it into an action, such as Good, and tells the watch whether it worked.
2. The phone app reaches AnkiDroid in one of two ways:
   - **Accessibility:** it presses AnkiDroid's own buttons, as a finger would. AnkiDroid stays open and keeps up, like a traditional Anki remote: the screen flips, and Undo, flags and menus work. Buttons are found by their ids first, then by AnkiDroid's own words in the phone's language, then in English.
   - **AnkiDroid's API:** it asks AnkiDroid for the next card and sends the grade back, with no AnkiDroid screen. Used with the screen off, with the phone in use for something else, and when Accessibility is off. The API has no undo, so each grade is held back until the next answer shows; Undo drops it.
3. For reading aloud and the watch's card view, the phone app gets the card's text from the API. Each part is given a language (see [Languages](#languages)) and sent to the phone's TTS engine. The text goes to the watch too; text the watch's fonts lack is drawn on the phone and sent as a picture.
4. Android Auto sees the phone app as a music app. The card is drawn as the song's cover, and the reading plays as its sound.

The phone app explains the same under **How it works**.

## Privacy

Android warns that accessibility apps can see and control everything. This one is limited:

- It can only see AnkiDroid's screen. Of other apps it sees only the name, to tell when you've left AnkiDroid.
- It has no internet permission.
- It reads cards from AnkiDroid only if you allow it.
- Card text goes to the watch, the phone's TTS and, if turned on, Android Auto. An online TTS engine may send it on.
- It stores settings, a short log of presses and the usual language of each card type. No cards.

## Make your own version

The author suggests pointing an AI coding tool at this repo and having it build a version for how you review: another watch, headphone buttons, other gestures. [AGENTS.md](AGENTS.md) explains the code.

## For developers

- `make` builds both apps, `make test` runs the tests. [AGENTS.md](AGENTS.md) lists what they need and how the code fits together.
- `watchapp/`: C, Pebble SDK 4.44. `helper/`: Java, no Gradle.
- [Why it is built this way](docs/decisions.md), [CHANGELOG.md](CHANGELOG.md), [other docs](docs/), and an older version with real key presses on the [`shizuku-key-mode`](../../tree/shizuku-key-mode) branch.

## Credits

Thanks to the makers of [AnkiDroid](https://github.com/ankidroid/Anki-Android), the free, open source app that this one depends on.

Vibe coded by the author with Claude, which wrote the code and these docs.

[GPL-3.0 or later](LICENSE). Uses the [PebbleKit Android 2](https://github.com/pebble-dev/PebbleKitAndroid2) protocol (Apache-2.0), with two of its files in `helper/src/io/rebble/`. Word lists: [docs/word-lists.md](docs/word-lists.md). Not affiliated with Anki, AnkiDroid, Core Devices or Rebble.
