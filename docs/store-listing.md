# Pebble appstore listing

Live since watch app 0.28.0: https://apps.repebble.com/d6c93502fff745dbb340d465

The appstore hosts only the watch app. The phone app is downloaded from this repository.

- **App name:** Hands-free Review for AnkiDroid
- **Category:** Tools & Utilities
- **Source code URL and website:** https://github.com/882352340891237/hands-free-review-for-ankidroid
- **Android companion app:** name "Hands-free Review phone app", link https://github.com/882352340891237/hands-free-review-for-ankidroid#download, a 144x144 icon
- **Pictures:** up to 5 for each kind of watch (Time 2: 200x228, the others: 144x168; PNG or GIF), a banner of 720x320, icons of 80x80 and 144x144. Made in the emulator with made-up cards.
- **Naming:** in October 2026 someone from AnkiDroid said on the [Anki forum](https://forums.ankiweb.net/t/third-party-app-using-the-ankidroid-api-ok-to-use-ankidroid-in-the-name-and-package-id/71533) that they had no concerns with "for AnkiDroid" in another app's name, but didn't want `com.ankidroid` as its package. Don't use AnkiDroid's logo.

## Description

```
IMPORTANT: this needs a free Android app and AnkiDroid. Without them the watch app does nothing.
Android app and setup steps: https://github.com/882352340891237/hands-free-review-for-ankidroid
AnkiDroid: https://github.com/ankidroid/Anki-Android
It doesn't work with iPhones or with Anki on a computer.

Review AnkiDroid cards hands-free with your Pebble. The author made it for reviewing on a treadmill, and on walks with the phone's screen off.

- Grade with buttons, or with swipes and taps on the Pebble Time 2
- Undo, replay audio, bury, suspend, mark and flag
- Change what each button, swipe and tap does
- Pick a deck on the watch, or start in AnkiDroid and the watch app opens and closes by itself
- Read the card on the watch (text only, any alphabet)
- Cards left, time spent and time to go
- Cards read aloud by your phone's text-to-speech voices, with each language in its own voice. Plain text cards are enough: no audio or text-to-speech set up in them
- Pick the voice for each language
- Your own rules for signs and short forms, which a chatbot can write for you
- Carry on with the phone's screen off, or while you use the phone for something else
- Turn the voice off and on from the watch or phone
- Show the card in big text in Android Auto
- Settings for buzzes, backlight and text size
- Copy and paste all your settings

Controls to start with
Up: Good. Hold Up: Easy.
Select: Again. Hold Select: Hard.
Down: Undo. Hold Down: voice off or on.
Back: deck list, then exit.
Pebble Time 2: swipe up, right, left or down for Good, Easy, Hard or Again. Double tap to undo. Hold a finger on the screen to show or hide the card. Hold, then slide, to scroll a long card. Tap the speaker by the clock to turn the voice off or on.
On a question, the first grade you press shows the answer. The next one grades it.

What to know first
- Only tested on a Pebble Time 2, with one phone. Other Pebbles have only been tried in the emulator.
- AnkiDroid can be in any language, but only English has been tried.
- The Android app isn't on Google Play. You download it from GitHub and allow the install. In some countries Android makes you do a one-time setup with a day's wait first; the GitHub page has a link.
- It uses Android's Accessibility feature to press AnkiDroid's buttons. You can leave that off and review on the watch only.
- A card can mix your own language and one other. The voice is picked automatically and is sometimes wrong.

Privacy: the Android app has no internet permission, and there are no accounts, ads or tracking. Card text goes to the watch, to your phone's text-to-speech engine and, if you turn it on, to Android Auto. An online text-to-speech engine may send it on. If you use a chatbot to write rules, you send it your cards yourself.

Thanks to the makers of AnkiDroid, the free, open source app this one depends on.

Free and open source (GPLv3). Vibe coded with Claude. Not affiliated with Anki, AnkiDroid or Core Devices.
```

## Release notes

```
First release on the store. Needs the free Android app, version 0.29.0 or newer: https://github.com/882352340891237/hands-free-review-for-ankidroid
```
