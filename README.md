# Anki Pebble Remote

Use a Pebble watch as a hands-free remote for **AnkiDroid** reviews: the card stays on your phone screen, and the watch's buttons, swipes and taps grade it. Made for reviewing handsfree so I can review on a treadmill without 8bitdo or even review with multi language tts while my phone screen is off and im walking.

*Phone helper 0.20.0, watch app 0.20.0. A personal project, shared as it is: tested on a Pebble Time 2 with an Android phone (grades, undo, auto-open, reviewing with the screen off, the card glance), while the newest features are not all tried on a device yet. Not on the Pebble app store yet. The apps are called "Review Remote" on the watch and phone. Not affiliated with Anki, AnkiDroid or Core Devices.*

![Review Remote on a Pebble Time 2](screenshots/emery-ready.png)

## ⬇️ Download

You need **two files**: one for the phone and one for the watch. Download both **on your Android phone**.

| | File | What it is |
|---|---|---|
| 📱 | **[Download the phone app (.apk)](https://github.com/882352340891237/anki-pebble-remote/raw/main/release/anki-pebble-remote-helper.apk)** | The helper that presses AnkiDroid's buttons |
| ⌚ | **[Download the watch app (.pbw)](https://github.com/882352340891237/anki-pebble-remote/raw/main/release/anki-pebble-remote.pbw)** | The remote on your Pebble |

Or get both from the **[latest release](https://github.com/882352340891237/anki-pebble-remote/releases/latest)** (under "Assets").

**Install in 4 steps** (full details under [Setup](#setup-on-the-phone-once)):

1. Tap the downloaded **.apk** and install it. If Android asks, allow installing apps from your browser or file manager.
2. Tap the downloaded **.pbw**. Open it with the **Pebble** app, and it installs on your watch.
3. Open **Review Remote** on the phone and follow its **Setup** checklist: tap **Open Accessibility settings** and turn on **Review Remote taps**. Every line should show ✓.
4. Start reviewing a deck in AnkiDroid. The remote opens on your watch by itself.

## Want it to work differently? Make your own version

**The author's recommendation:** if you'd like to use this, the best way is to point an AI coding tool (such as Claude) at this repository and have it make your own version, built around how *you* review. For example, grading with the buttons on Bluetooth headphones instead of a watch, another watch or remote, other gestures, or another language for the buttons. The whole project was made that way (see "Made with Claude" below), and [AGENTS.md](AGENTS.md) explains how the pieces fit together so an AI tool can pick it up quickly. You're welcome to use the builds here as they are, too.

## See it in action

Drawn in the Pebble emulator with made-up cards; the phone side isn't shown.

| Pick a deck and review | Grade from the buttons | Hold to keep the card showing |
| :---: | :---: | :---: |
| <img src="docs/demos/pick-a-deck.gif" width="200" alt="Opening the Spanish deck, choosing Vocab, then a card with its answer"> | <img src="docs/demos/grade-from-the-watch.gif" width="200" alt="The review screen lighting up Good, Again and Undo as each button is pressed"> | <img src="docs/demos/keep-the-card-showing.gif" width="200" alt="Holding a finger on the screen switches the card view off and back on"> |

## What it does

**Remote for AnkiDroid**
- Grade cards from the watch while the card stays on the phone: Up = Good (hold Easy), Select = Again (hold Hard), Down = Undo. On the Pebble Time 2 also swipes (up Good, right Easy, left Hard, down Again) and double tap (Undo).
- Every button, hold, tap, swipe and double tap can be changed. Actions: Show answer, Again, Hard, Good, Easy, Undo, Replay audio, Scroll up/down, Bury card or note, Suspend card or note, Mark note, Red/Orange/Green/Blue flag, Show card.
- Scroll long cards from the watch: hold a finger until it buzzes, then slide.
- Opens on the watch by itself, with a buzz, when you start a review, and goes back to the watchface when AnkiDroid is closed (both can be changed).
- The watch shows a big clock, the new, learning and review cards left, the card and session timers, and a banner that says what's wrong if a press didn't work.
- Buzz settings for each kind of press, buzz strength, and a battery saver (on by default).

**Start a review from the watch**
- With no review open, the watch shows the decks that have cards to do, with the one you last opened selected (or one you choose in the helper).
- Decks inside others are folded away, except around the selected one. Select opens a deck that has others inside it, and Select again starts it.
- With the phone unlocked, the deck opens in AnkiDroid. With the phone locked, decks that are read aloud start by ear, and the others are grey in the list.
- The card shows on the watch from the start (can be switched off).

**Review on the watch itself (optional)**
- Shows every card's question and answer on the watch screen as you go. Text only, no pictures.
- Hold a finger on the watch, without sliding, to keep the card showing, and again to stop. Or set it to always show.
- Small coloured marks beside the card show what each button does.

**The card in Android Auto (optional, test)**
- Shows the question, then the answer, beside the map in the car, with the text as big as fits. Grading stays on the watch. Not yet tried in a car. How to turn it on is in the helper, under Android Auto.

**Card glance on the watch (optional)**
- Tap the watch to see the current card's deck, question and answer. Short cards get big text; long ones scroll. Tap or Back to go back; buttons still grade.

**Hands-free: cards read aloud (optional)**
- The phone reads each card aloud in the card's own language, while you grade with the watch, with the screen on or off (phone in your pocket).
- Works with your own decks (choose them in a deck tree). The wording is made on the phone from the card's text: notes and hints in brackets, cloze gaps, simple formulas and your own shorthand are read in words. Cards with their own recordings play them.
- Says what each press did ("Good", "Undone"), a quiet moment before speaking for car and Bluetooth speakers, quiet during calls, stops when headphones are unplugged.

**Phone helper**
- A setup checklist that says what's done and what's left, a test for the voice, and a log of recent presses you can copy.
- Only sees AnkiDroid, has no internet access, open source.

## Made with Claude

Anki Pebble Remote was vibe coded: the whole thing, from the research into how to control AnkiDroid to the watch C code, the Android helper and these docs, was written by Claude (Anthropic's AI model) in conversation with its owner, who described what they wanted, tested it on a real watch and phone and gave feedback. No line was written by hand. Read the code with that in mind, and feel free to keep going the same way: [AGENTS.md](AGENTS.md) is written so that another AI coding tool can pick it up.

## In plain words

- PebbleOS has no keyboard or game controller (Bluetooth HID) mode, so the remote has two parts:
  1. **Watchapp** (`release/anki-pebble-remote.pbw`): buttons, holds, taps, double taps and swipes. It shows the time, what each button does, the cards left, the card and session timers, and buzzes as you set.
  2. **Android helper** (`release/anki-pebble-remote-helper.apk`): receives each press and does it in AnkiDroid.
- The helper presses AnkiDroid's own on-screen buttons (Show answer, Again, Hard, Good, Easy, Undo) using Android's Accessibility feature ("tap mode"). Nothing else to install, and it keeps working after a phone restart. AnkiDroid must be in English.
- **Key mode** (real key presses through the free Shizuku app, like a Bluetooth keyboard or game controller, with "copy a button from your controller") is kept on the [`shizuku-key-mode`](../../tree/shizuku-key-mode) branch for later. It isn't in the current release.

## Reading cards aloud (optional)

The helper can read your cards aloud, so you can review without looking at them. It works on the decks you choose, and with cards you add later, without adding audio to them.

- **Screen on or off.** Start a review in AnkiDroid as normal, then turn the screen off and carry on by ear with the watch buttons. When you unlock the phone, AnkiDroid is on the right card.
- **Undo by ear.** Your last grade can be taken back until you flip the next card. It can also say what each press did ("Good", "Undone").
- **Made for real cards.** Word kinds, hints in brackets, abbreviations, cloze gaps and simple formulas are turned into words. Each part is read in its own language, going by the deck's name and the alphabet. Spanish can have Spain's or Latin America's accent.
- **The meaning that matters most is stressed.** In a list such as "(regular), usual", the one in brackets, bold or underlined is said with more stress. Empty brackets, as in "great, famous ()", are said as "dissimilar word": the answer looks like none of these.
- **My shorthand.** If your cards have signs of your own, say once what they mean.
- **Whole deck trees.** One tick covers a deck and everything below it. The helper checks the decks and tells you which ones need their pictures.
- **Cars and Bluetooth.** A quiet moment before the first words stops Android Auto and Bluetooth speakers cutting them off.
- **Instead of AnkiDroid's voice, or next to it.** The helper's voice can replace AnkiDroid's own text-to-speech. For audio files on cards, turn on "Don't play audio automatically" in AnkiDroid's deck options.

To set it up, open the helper, tap **Allow access to AnkiDroid's cards**, then **Choose decks**. **Test voice and check setup** tells you what is missing.

## How it works

1. **The watch can't be a keyboard.** A Bluetooth game controller like an 8BitDo works because it tells the phone "I'm a keyboard / gamepad" (Bluetooth HID). PebbleOS has no such mode, and watch apps can't add one. So the watch needs a partner app on the phone.
2. **The watch sends a press to the phone.** When you press Up, the watchapp sends one small message ("input 0") over the normal Pebble connection. The official Pebble phone app passes it to the Review Remote helper (using PebbleKit Android 2, the standard way for phone apps to talk to watch apps).
3. **The helper presses AnkiDroid's button.** The helper looks up what that input means (Up = Good) and uses Android's Accessibility feature to press AnkiDroid's own **Good** button, exactly as your finger would. On the question side it presses **Show answer** first.
4. **The watch hears back.** The helper replies "done" or "failed" with a reason (double buzz, and the watch says why, e.g. "Open AnkiDroid reviews" or "Nothing to undo").

## Privacy and security

Android warns that accessibility apps get "full control" of the screen, because in general they can read and press anything. This helper is deliberately limited:

- **Only AnkiDroid.** Android only tells the helper what happens in AnkiDroid (set in `helper/res/xml/tap_service.xml`). While the remote is open on the watch, the helper also checks every second whether AnkiDroid is still on the screen, so that it can close the remote when you're done. If you close the remote yourself, it goes on checking every two seconds until you leave AnkiDroid, so that it can open it again when you come back. It never checks while the phone's screen is off. For that it looks at which app is showing (its name only, never its content), and it doesn't keep it. You can switch that off.
- **Only to find buttons.** It looks at AnkiDroid's screen when a press arrives (to find the button it needs) and when AnkiDroid changes screen (to see whether a review has started, for auto-open). It doesn't read or keep your cards from the screen.
- **Card text on the watch.** The text of a card is only sent to your watch, through the Pebble app on your phone, when you ask for it ("Show card", or keeping the card showing), when you start the review from the watch (you can switch that off), or if you set the watch to always show cards. It comes from AnkiDroid's own API, only if you allow it, and nothing is stored.
- **Reading aloud (test) uses AnkiDroid's own API.** Only if you allow it. It asks which card is next and sends back your grade, and only for the decks you switch on. The phone's own voices read the card's text, in English or the language in the deck's name. Hints in brackets are read in English, and "My shorthand" holds signs of your own. Nothing is added to your cards, and nothing leaves the phone.
- **Nothing leaves the phone.** The helper has no internet permission, so it can't send anything anywhere.
- **Only the Pebble app can talk to it.** Messages from any other app are refused.
- **What it stores:** your button mapping and a short log of the last presses (shown on its screen for troubleshooting). If a button isn't found, the log also lists the buttons in AnkiDroid's top bar.
- **Open source:** all of the code is in this repository, so anyone can check it.

The general risk with accessibility apps is a dishonest app misusing the permission, so only turn it on for apps you trust.

## Default layout

| Watch | Does |
|---|---|
| Up | Good |
| Select | Again |
| Down | Undo |
| Hold Up | Easy |
| Hold Select | Hard |
| Hold Down | nothing |
| Swipe up / right / left / down (Time 2) | Good / Easy / Hard / Again |
| Double tap (Time 2) | Undo |
| Single tap, wrist flick | nothing |
| Back | leaves the remote |

There's no separate "show answer" button: like AnkiDroid's own grade keys, the first grade press on a question shows the answer, and the second press grades it. Every row can be changed in the helper app.

## Setup on the phone (once)

1. Install `anki-pebble-remote-helper.apk` (allow "install unknown apps" for your file manager when Android asks).
2. Open it. The **Setup** checklist at the top says what's done (✓) and what's left (✗). Tap **Open Accessibility settings**. Find **Review Remote taps** (sometimes under "Installed apps" or "Downloaded apps") and turn it on.
   - If Android says the setting is **restricted**: go to Settings > Apps > Review Remote, tap ⋮ (top right) > **Allow restricted settings**, then try again. Android does this for apps installed outside the Play Store.
3. Install `anki-pebble-remote.pbw` on the watch (open it with the Pebble app).
4. Optional: in the helper, tap **Do the Up action in 5 seconds**, switch to AnkiDroid's review screen, and check that the answer shows.
5. In AnkiDroid: Settings > Reviewing > keep screen on, so the phone stays awake on the treadmill.

## How to use

Start a review in AnkiDroid. The remote opens on the watch by itself with one short buzz (or open Review Remote yourself). The dot at the top right turns green once the helper answers. Each press briefly lights the matching label. A double buzz plus a red label means the phone didn't take it: a banner at the bottom says why. Press Back on the watch when you're done. The time shows big in the top left corner while the remote is open.

## Settings (in the phone helper)

- **What each watch input does:** every button, hold, tap, swipe and double tap. Choices: Show answer, Again, Hard, Good, Easy, Undo, Replay audio, Scroll up/down, Bury card or note, Suspend card or note, Mark note, Red/Orange/Green/Blue flag, or nothing. **Reset** goes back to the defaults above.
- **Scroll long cards:** hold a finger on the watch until it buzzes, then slide up or down (default); or plain up/down swipes; or off, and set any button to Scroll up / Scroll down.
- **Watch buzz:** separately for button presses (off by default), holds (on), taps and swipes (on), and failed presses (on). Buzz strength: light, medium or strong.
- **Watch screen and battery:** backlight for presses, taps, swipes and arriving cards (off by default: the watch itself lights up with every button press, and the remote switches that off again straight away unless a card is showing), and live timers (off by default: the screen then only changes when you press, and shows the last card's time and session minutes). Also here: always show each card, hold a finger to keep the card showing (on), and keep it showing when the review was started from the watch (on).
- **Open and close the remote by itself:** open when a review starts (default), when AnkiDroid opens, or never. Go back to the watchface as soon as AnkiDroid is closed or off the screen (default), after a minute away, or never. Turning the phone's screen off during a review keeps it open. If you close it on the watch, it stays closed for as long as you stay in AnkiDroid, and opens again when you come back to a review from another app or the home screen.

## Limits and things still untested

- AnkiDroid's review screen must be in front with the screen on.
- Tap mode presses the buttons on screen. Undo, bury, suspend, mark and flags are found on the top bar or, if hidden, in the ⋮ menu. Showing Undo on the top bar (AnkiDroid's app bar buttons setting) is quicker and more reliable.
- Tap mode reads English button names.
- Privacy: the helper only reads AnkiDroid's screen. From other apps it only sees their name, to notice that AnkiDroid is closed. It has no internet permission. It keeps a short log of recent presses on the phone for troubleshooting.
- Bury, suspend, mark and flag press AnkiDroid's toolbar or ⋮ menu items by name. Menus differ between AnkiDroid versions, so these are less certain than the grade buttons.
- Auto-open recognises the review screen by name (Reviewer) or by its Show answer and grade buttons, so it should work with AnkiDroid's classic and newer study screens. The helper's log shows the screen names it sees, which helps if it doesn't trigger.
- If you're in another watchapp when a review starts, the remote takes over the screen.
- The timers on the watch are a best guess from the keys you press. The cards left come from AnkiDroid, if you allow access to its cards. With the screen off your last grade is held back for Undo, so they follow when you flip the next card.
- Any Android phone with Android 8 or newer. Not for iPhone (AnkiDroid is Android only anyway).

## For developers

- `watchapp/`: Pebble SDK 4.44 C app, UUID `ecb6aecc-cfc9-40e4-b5a6-d8c991f3bce1`. Platforms: basalt, diorite, emery, flint. Message keys and input numbers are listed in `watchapp/package.json` and [AGENTS.md](AGENTS.md) (inputs 0-12 = buttons, holds, taps, swipes; 13/14 scroll; 15/16 start a deck / ask for the deck list; 17/18 keep the card showing / stop).
- `helper/`: Java, no Gradle. `build.sh` uses javac, aapt2, dx, zipalign and apksigner (Ubuntu packages). It talks to the Pebble app with the PebbleKit Android 2 binder protocol (AIDL copied, Apache-2.0). `Remote` hands each press to `TapService` (AccessibilityService). Package `com.reviewremote.helper`. The signing key is kept outside this folder.
- To build the helper: `ANDROID_JAR=<android-all 14 jar> KEYSTORE=<your keystore> KS_PASS=<its password> helper/build.sh`. To build the watchapp: `cd watchapp && pebble build`.
- Background research and a survey of other Anki remotes: [`docs/`](docs/).

## Licence

Anki Pebble Remote is free software under the **GNU General Public License v3.0 or later**. See [LICENSE](LICENSE).

## Credits

- Written by Claude (Anthropic) for its owner; see "Made with Claude" above.
- Talks to the Pebble app with the [PebbleKit Android 2](https://github.com/pebble-dev/PebbleKitAndroid2) protocol (Apache-2.0); its two small binder interface files are copied in `helper/src/io/rebble/`.
- The key-mode branch also uses the [Shizuku](https://shizuku.rikka.app/) API (Apache-2.0).
- Not affiliated with Anki, AnkiDroid, Core Devices or Rebble. "Anki" and "AnkiDroid" are the names of those projects.
