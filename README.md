# Anki Pebble Remote

Use a Pebble watch as a hands-free remote for **AnkiDroid** reviews: the card stays on your phone screen, and the watch's buttons, swipes and taps grade it. Made for reviewing hands-free, so I can review on a treadmill without my 8BitDo controller, or even with multi-language TTS while my phone screen is off and I'm walking.

![Review Remote on a Pebble Time 2](screenshots/emery-ready.png)

You need an Android phone (Android 8 or newer) with AnkiDroid set to English. The apps are called **Review Remote** on the watch and the phone. I've only tested it on my own Pebble Time 2 and phone, and it isn't on the Pebble app store yet. See [Limits](#limits) for what I haven't tried.

## Download

You need two files, both downloaded **on your Android phone**:

| File | What it is |
|---|---|
| **[Phone app (.apk)](https://github.com/882352340891237/anki-pebble-remote/raw/main/release/anki-pebble-remote-helper.apk)** | The helper that presses AnkiDroid's buttons |
| **[Watch app (.pbw)](https://github.com/882352340891237/anki-pebble-remote/raw/main/release/anki-pebble-remote.pbw)** | The remote on your Pebble |

1. Tap the **.apk** and install it. If Android asks, allow installing apps from your browser or file manager.
2. Tap the **.pbw** and open it with the **Pebble** app, which puts it on your watch.
3. Open **Review Remote** on the phone and follow the **Setup** checklist until every line shows ✓. The main step is turning on **Review Remote taps** in Android's Accessibility settings (sometimes under "Installed apps" or "Downloaded apps").
4. Start a review in AnkiDroid. The remote opens on your watch by itself.

If Android says the setting is **restricted**, go to Settings > Apps > Review Remote, tap ⋮ and choose **Allow restricted settings**. Android does this for apps from outside the Play Store. It also helps to turn on **Keep screen on** in AnkiDroid's Reviewing settings.

## Make your own version

If you want to use this, I'd point an AI coding tool (such as Claude) at this repository and have it make your own version, built around how *you* review: with the buttons on Bluetooth headphones, another watch, other gestures, or AnkiDroid in another language. That's how I made this one, and [AGENTS.md](AGENTS.md) explains the code to such tools. You're welcome to use the builds here as they are, too.

## See it in action

Drawn in the Pebble emulator with made-up cards.

| Pick a deck and review | Grade from the buttons | Hold to keep the card showing |
| :---: | :---: | :---: |
| <img src="docs/demos/pick-a-deck.gif" width="200" alt="Opening the Spanish deck, choosing Vocab, then a card with its answer"> | <img src="docs/demos/grade-from-the-watch.gif" width="200" alt="The review screen lighting up Good, Again and Undo as each button is pressed"> | <img src="docs/demos/keep-the-card-showing.gif" width="200" alt="Holding a finger on the screen switches the card view off and back on"> |

## Controls

| Watch | Does |
|---|---|
| Up, hold Up | Good, Easy |
| Select, hold Select | Again, Hard |
| Down | Undo |
| Swipe up / right / left / down (Time 2) | Good / Easy / Hard / Again |
| Double tap (Time 2) | Undo |
| Hold a finger, then slide (Time 2) | Scrolls a long card |
| Hold a finger without sliding (Time 2) | Shows the card on the watch, or hides it |
| Back | The deck list, then out |

As in AnkiDroid, the first grade you press on a question only shows the answer, and the next one grades it.

In the helper you can change what every button, hold, swipe and tap does, and switch on the single tap and a flick of the wrist. The choices are Show answer, the four grades, Undo, Replay, Scroll up or down, Bury or Suspend (card or note), Mark note, four flag colours, and Show card.

If a press doesn't work, the watch buzzes twice and says why.

## What else it does

**On the watch.** A big clock, the new, learning and review cards left, the time spent, and a guess at the time to go from your pace. The remote opens when you start a review and closes when you leave AnkiDroid. Buzzes, backlight, and when it opens and closes are all settings.

**Start from the watch.** With no review open, the watch lists the decks with cards due. Pick one and it opens in AnkiDroid. With the phone locked, decks that are read aloud start by ear, and the others are grey.

**See the card on the watch.** For a moment with Show card, for as long as you like by holding a finger, or always. Text only, as big as fits.

**Read cards aloud.** The phone reads the decks you choose, with the screen on or off, and you grade with the watch.
- Each part is read in its own language, going by the deck's name and the text. Nothing is added to your cards.
- Word kinds, hints in brackets, cloze gaps, abbreviations and simple formulas are put into words. If you use signs of your own, tell it once what they mean under **My shorthand**.
- When several meanings are listed, the one in brackets, bold or underlined is stressed. Empty brackets, as in "great, famous ()", are read as "dissimilar word". Both can be changed.
- It can say what each press did, and it plays near-silence first so that cars and Bluetooth speakers don't cut off the first word.
- It can replace AnkiDroid's own text-to-speech. For recordings, turn on "Don't play audio automatically" in AnkiDroid's deck options.
- To set it up, tap **Allow access to AnkiDroid's cards** in the helper, then **Choose decks**. **Test voice and check setup** says what's missing.

**Android Auto (I haven't tried it in a car yet).** Shows the card beside the map. The helper explains how to turn it on.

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

- Button presses need AnkiDroid's review screen in front. With the screen off, only decks that are read aloud can be reviewed, and flags, marks and whole-note actions aren't available.
- Undo, bury, suspend, mark and flags are looked for on AnkiDroid's top bar, then in its ⋮ menu. Menus differ between AnkiDroid versions, so these are less certain than the grades. Showing Undo on the top bar is quicker.
- I've tested grades, undo, opening by itself, starting from the watch, reviewing with the screen off and the card glance on my watch and phone. Android Auto and some newer details have only been tested on a computer.
- The older Pebbles have no touch screen, so there a long card can't be scrolled on the watch.
- With the screen off, the last grade is held back so that it can be undone. The cards left follow when you flip the next card.

## For developers

- `watchapp/`: C, Pebble SDK 4.44, for basalt, diorite, emery and flint. Build with `cd watchapp && pebble build`.
- `helper/`: plain Java without Gradle. Build with `ANDROID_JAR=<android-all 14 jar> KEYSTORE=<your keystore> KS_PASS=<its password> helper/build.sh`; the script lists what it needs.
- [AGENTS.md](AGENTS.md) has the message keys, input numbers and traps. [CHANGELOG.md](CHANGELOG.md) has the history. [`docs/`](docs/) has the research from before the first build and a survey of other Anki remotes.

## Made with Claude

I vibe coded this with Claude (Anthropic's AI model). I said what I wanted, tested it on my watch and phone, and gave feedback. Claude did the research and wrote the code and these docs. Read the code with that in mind.

## Licence and credits

GNU General Public License v3.0 or later, see [LICENSE](LICENSE).

- It talks to the Pebble app with the [PebbleKit Android 2](https://github.com/pebble-dev/PebbleKitAndroid2) protocol (Apache-2.0). Two of its interface files are copied in `helper/src/io/rebble/`.
- The word lists behind the language detection are credited in [docs/word-lists.md](docs/word-lists.md).
- Not affiliated with Anki, AnkiDroid, Core Devices or Rebble.
