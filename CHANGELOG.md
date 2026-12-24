# Changelog

Each version below is a commit in this repository's history, oldest first. What `main` has on top of the latest version is at the end. Key mode through Shizuku is kept on the `shizuku-key-mode` branch.

## Research (21 December 2026)

Kept in `docs/`.

- Looked at how other apps can control AnkiDroid (its database API, intents, keyboard and gamepad shortcuts, media keys, accessibility) and how a Pebble app can reach the phone.
- Surveyed existing remotes for Pebble, Wear OS, Garmin, Apple Watch and phones. None drives AnkiDroid from a watch while the card stays on the phone.

## 0.1.0 (22 December 2026)

First build: a watchapp plus an Android helper that turned watch presses into real key presses through Shizuku, with a "copy a button from your controller" option.

## 0.2.0 (22 December 2026)

- New default controls: Up Good (hold Easy), Select Again (hold Hard), Down Undo, swipes up/right/left/down = Good/Easy/Hard/Again, double tap Undo.
- Tap mode: presses AnkiDroid's own buttons using Android's Accessibility feature, so Shizuku is no longer needed.
- Grades press "Show answer" first on the question side.

## 0.2.1 - 0.2.3 (22 December 2026)

- Reminder notification to restart Shizuku after a phone restart (key mode).
- The watch says why a press failed; the helper shows a log of recent presses.
- Undo found by its button id, description or tooltip.
- First tests on a real Pebble Time 2 and Android phone: grades work.

## 0.3.0 - 0.3.1 (22 December 2026)

- Tap mode only. Shizuku key mode moved to the `shizuku-key-mode` branch.
- Android now limits the helper to seeing AnkiDroid only.
- "How it works" and "Privacy and security" explained in the README and the helper app.

## 0.4.0 (22 December 2026)

Watchapp 0.4.0, helper 0.4.0.

- More actions for any input: Replay audio, Bury card/note, Suspend card/note, Mark note, and the four flag colours.
- Buzz settings per kind of input (default: no buzz for button presses, buzz for holds and swipes) and buzz strength.
- Battery saver (default): no backlight on presses and no ticking timers; both can be turned back on.
- The phone opens the remote on the watch, with a buzz, when a review starts, and closes it when you leave the review screen or use the phone instead. Each is a setting.

## 0.5.0 (22 December 2026)

Watchapp 0.5.0, helper 0.5.0.

- Scroll long cards from the watch. Default: hold a finger on the screen until it buzzes, then slide up or down. Or choose plain up/down swipes, or buttons (Scroll up and Scroll down are now actions for any input).

## 0.6.0 (test, 22 December 2026)

Helper 0.6.0 only, no new watchapp needed. Not released.

- Pocket mode, first test: start a review in AnkiDroid, turn the screen off, and the phone reads the cards aloud while the watch grades them. Works through AnkiDroid's API instead of button taps. Undo works for the last grade.
- Limited to cards that have a spoken version, which for now is the "Pocket Test" deck in `testdeck/`.

## 0.7.0 (22 December 2026)

Watchapp 0.7.0, helper 0.7.0.

- The watch shows the time in the top right corner.
- Opening the remote when a review starts is more reliable: it also recognises AnkiDroid's newer study screens (by their Show answer and grade buttons) and works again after you've been in another app or had the phone off.
- Closing the remote by itself is now off by default (both settings); Back closes it.
- Menus and the lock screen no longer make the helper think a review has ended.
- Pocket mode (test deck only): any watch press with the screen off starts it, and the phone says why if it can't start.
- Cards are also read aloud while the screen is on (test deck only, can be switched off).
- "Test voice and check setup" and "Copy messages" buttons in the helper.

## 0.8.0 (23 December 2026)

Watchapp 0.8.0, helper 0.8.0.

- Undo: if it's hidden, the helper finds it in AnkiDroid's ⋮ menu; if it's greyed out, the watch says "Nothing to undo".
- The helper's Setup section is a checklist: AnkiDroid, Pebble app, tap mode, whether the watch has been heard from, and a warning if the phone isn't in English.
- Scrolling by drag is slower and shorter, so it doesn't set off AnkiDroid's swipe gestures.
- When the phone opens the remote, the watch gives a full short buzz whatever the buzz strength.
- Reading aloud works for your own decks: choose them under "Choose decks" (only Pocket Test is on to start with). The wording is made on the phone from the card's text, so new cards need nothing extra and no audio is stored in cards.
- Each part is read in its own language (English, Spanish and others), and notes such as "(nf)" are turned into words.
- If a card has its own recording, AnkiDroid plays it and the phone reads only the rest.
- Fixed: pressing again after the last card could grade it a second time.
- Quiet during calls, and stops when headphones are unplugged. A long card is no longer cut off after 3 minutes.

## 0.9.0 (23 December 2026)

Helper 0.9.0 only; the watchapp stays at 0.8.0.

- Notes and hints in brackets, such as "(no D)" or "(not a verb)", are always read in English, after the question. Short hints about the word asked for are left out of the answer.
- "My shorthand": a list of your own signs and what to say for them, such as `() = nothing similar`.
- Gaps in cloze cards are read as "blank", with the hint if there is one. A verb to conjugate is set apart with pauses.
- Fixed: a gap at the end of a sentence was skipped.
- Simple formulas and powers are read in words.
- Decks for other languages: the language comes from the deck's name (such as "French") or from the alphabet.
- Spanish uses a voice from Spain if the phone has one, or from Latin America if you choose that. "Test voice" says which one was found.
- The remote closes on the watch when AnkiDroid has been closed or off the screen for a minute, or if it was already gone when the screen goes off. Can be switched off.

## 0.10.0 (23 December 2026)

Watchapp 0.10.0, helper 0.10.0.

- Turning the screen off or on no longer repeats a side you've just heard.
- New setting: say what each press did ("Good", "Undone") before the next card. On by default.
- After the 3-minute stop, a press carries on from the same side; before, it went back to the question.
- If Android stops the speech engine during a long session, the helper starts it again.
- Fixed: after closing AnkiDroid, each phone lock could read a card aloud. The phone now only carries on by ear if AnkiDroid was on the screen.
- Opening and closing by itself is now two choices. Open: when a review starts, when AnkiDroid opens, or never. Close: about 2 seconds after AnkiDroid leaves the screen, after a minute, or never. They replace four separate settings.
- Big clock in the top left of the watch. The status is now a green dot, with a banner at the bottom only when something's wrong.
- If the remote closes and opens again within 10 minutes, the card count and session time carry on.

## 0.10.1 (23 December 2026)

Helper 0.10.1 only; the watchapp stays at 0.10.0.

- Saves battery: the check for whether AnkiDroid is still showing now only runs while the remote is open and the phone's screen is on.

## 0.11.0

Watchapp 0.11.0, helper 0.11.0.

- New action "Show card": the watch shows the text of the current card for a few seconds. Off by default; a switch in the helper puts it on a single tap. Needs access to AnkiDroid's cards, and works with every deck and with the phone's screen off.
- On the watch, the main screen says "Tap: card" while it's on. The card view shows the deck, question and answer, scrolls long cards by sliding, and says how to get back (tap or Back); any button still grades. It closes by itself after 10 seconds.

## 0.12.0

Watchapp 0.11.0 (unchanged), helper 0.12.0.

- Choose decks shows the deck tree: one tick covers a deck and everything below it, and single decks below can be unticked.
- A quiet moment before the first words, so that Android Auto and Bluetooth speakers don't cut them off. The speaker is then kept awake between cards for up to 30 seconds. The length is a setting.
- When a card lists several meanings and one is in brackets, bold or underlined, that one is stressed. For brackets there is a setting: stress, read as usual, or leave out.
- The helper's voice replaces AnkiDroid's own text-to-speech while the screen is on (a setting). For audio files on cards, turn on "Don't play audio automatically" in AnkiDroid's deck options; the helper lists the decks where that isn't done, and then reads both sides itself.

## 0.13.0

Watchapp 0.13.0, helper 0.13.0.

- Card glance: short cards get bigger text, shrinking to the old size as the card gets longer.
- The quiet moment before the first words can also be half a second.

## 0.15.0

Watchapp 0.15.0, helper 0.15.0 (0.14.0 was not given out).

- Start a review from the watch: with no review open, the watch shows a start screen with one deck and a list of the others that have cards due. With the phone unlocked the deck opens in AnkiDroid. With the phone locked it is read aloud, if that is on for the deck. The helper has a setting for which deck comes first: the one last opened, or a fixed one.
- Review on the watch (off by default): the watch shows each card's question and answer as you go.
- Keep the watch screen still while it's dark (off by default, touch watches): a tap wakes it and shows the latest.
- Reading aloud: when the next card is flipped before its question could be read, its answer is no longer skipped.

## 0.15.1

Watchapp 0.15.1, helper 0.15.1. A code review of both apps: bug fixes and tidier code, no new features.

- A press that the watch can't send is now dropped and shown as failed. Before, it could vanish without a word, or be sent after the next press and grade the wrong card.
- A tap, swipe or wrist flick set in the helper works straight away, not up to a minute later.
- Tapping the watch to bring the card view back no longer buzzes half a second later.
- Card view shows the red message when a press fails.
- Holding a button closes the card glance, as a short press already did.
- "Reset all to defaults" asks first, keeps "My shorthand", and the page shows the defaults straight away.

## 0.15.2

Watchapp 0.15.1 (unchanged), helper 0.15.2.

- Reading aloud: empty brackets on a vocabulary card, as in "great, famous ()", mean that the word asked for looks like none of these. They are now said as "dissimilar word" with the question. This can be switched off, or given other words in "My shorthand". Empty brackets inside a sentence are read as "blank".

## 0.16.0

Watchapp 0.15.1 (unchanged), helper 0.16.0.

- Android Auto (test, off by default): shows the card under review in the panel beside the map, the way a music app shows its song. The text is drawn as big as fits, or shown as the song's title. You still grade with the watch; play and pause go on with and stop the reading. It needs "Unknown sources" in Android Auto's developer settings, as the helper isn't from the Play Store. Not yet tried in a car.

## 0.16.1

Watchapp 0.15.1 (unchanged), helper 0.16.1.

- Reading aloud: a deck's language is also recognised by the phone's own name for it.

## 0.16.2 (23 December 2026)

- Phone helper: voices for every language are now found by language only (no country), the same way for all languages. Nothing else changes.

## 0.17.1 (23 December 2026)

Watchapp 0.17.1, helper 0.17.1.

- Deck list: starts collapsed. Select opens a deck that has others inside it, and Select again starts it.
- With the phone locked, decks that can't start (those not read aloud) are grey.
- The start screen offers a deck that has cards to do, if the one you last opened is finished.
- Keep the card showing: hold a finger on the watch without sliding, and again to stop. A review started from the watch shows the card from the start. Both are settings in the helper, on by default.
- Small coloured marks beside the card show what each button does.
- Removed the option to keep the watch screen still while it's dark: the watch lights up with every button press anyway.
- The backlight setting now says what it does: it is for taps, swipes and arriving cards.

## 0.17.2 (23 December 2026)

Watchapp 0.17.2 (the helper stays 0.17.1).

- The Undo mark beside the card is now a narrow upright U-turn arrow, tucked against the edge.
- Battery: the watch's own software lights the screen on every button press. The remote now switches the light off again straight away, unless you turned on "backlight on presses", a card is showing, or you just tapped the screen to look.

## 0.17.3 (23 December 2026)

Watchapp 0.17.3 (the helper stays 0.17.1).

- The Undo mark is a thin white arrow pointing back, narrow enough that the card text gets more room.

## 0.17.4 (23 December 2026)

Watchapp 0.17.4 (the helper stays 0.17.1).

- The Undo arrow's tail is a little longer.

## 0.18.0 (23 December 2026)

Watchapp 0.18.0, helper 0.18.0.

- The watch shows the cards left, new, learning and to review, in AnkiDroid's blue, red and green, instead of the cards done: on the remote screen and at the top of the card view.
- The card view's top line shows the deck with its parents ("Spanish › Vocab"), dropping outer parents when space is short.
- Bottom line in the card view: "Hold: toggle card on/off", with the state in colour. No pin, and no Back hints.

- The watch gets the new, learning and review cards left in the open deck, as AnkiDroid counts them, after every grade and undo.
- A card on the watch comes with its deck's full name, so that the parent decks can be shown too.
- The text of the backlight setting now says what it does.

## 0.19.0 (23 December 2026)

Helper 0.19.0, watch app 0.19.0.

- The watch opens straight on your decks when no review is open, with the last deck selected and its parents opened. The separate start screen is gone; Back at the top of the list closes the app.
- Review screen: coloured edge marks and the Undo arrow beside the buttons, as in the card view. Time spent and a rough time to go (cards left at this session's pace, after 3 cards) replace the last card's time.
- Problems show as a short rounded note at the bottom instead of a full-width bar, and it takes the place of the swipe hints.
- Deck paths read "Parent>Child". Hints use a small arrow ("Tap → card", "Hold → toggle card on"), and follow your tap and swipe settings.
- Short cards get much bigger text, and the answer is now the same size as the question (question bold, answer in green).
- Smaller fixes: the line under the question no longer touches g, p and y; "Nothing to undo" is grey, not red; grey decks stay readable when selected; the card glance shows the cards left.
- The deck list says which deck to select first: the one you last opened, or the one chosen in the helper. If that one is finished, a deck above it, or else the first one that can start.

## 0.19.1 (23 December 2026)

Watch app 0.19.1.

- "Min to go" shows from the first card: the watch remembers your pace for each deck (the last 8 decks), and for all decks together as a fallback. Cards over 2 minutes count as 2, so a pause doesn't throw it off. On first use it still waits for 3 cards.
- A selected grey deck is readable (light text on grey). No deck name shows when nothing is due.
- Short cards in the tap glance get big text too, with a new in-between size used when a word is too long for the biggest.
- The status note sits clear of the bottom edge.
- A short card that fits on one line at a big Bitham size stays on one line, instead of being split over two lines at the biggest size.
- The card view no longer shows " · answer" after the deck name when it was opened from the tap glance.
- When nothing is due anywhere, the watch says "All reviews done" in the middle (not as a problem). When every deck needs the phone unlocked, the list says so, and an unreadable deck list says "Can't read your decks".

## 0.20.0 (23 December 2026)

Helper 0.20.0, watch app 0.20.0.

- Watch: each deck in the list shows its cards left on the right.
- Watch: Back during a review opens the deck list with the open deck selected; picking it again carries on. Back at the top of the list closes the app.
- Watch: "min to go" also shows on the card view's bottom line, where you look during a review (before, only the review screen without the card had it). The pace now comes from the phone's own cards-left counts going down, not from the watch guessing which presses were grades, which could leave it showing nothing.
- Watch: "All reviews done" also sums up the session: cards, minutes and seconds per card.
- Watch: when reviewing on the watch, a dot by the clock shows the last press in its grade's colour (grey for Undo), once the phone has it.
- Closed on the watch, the remote stays closed while you stay in AnkiDroid. When you come back to a review from the home screen or another app, it opens again.
- The deck list comes with each deck's cards left (new, learning and review together), as in AnkiDroid's own list.
- The deck list can be asked for during a review, and leaves the review alone. The open deck is the one selected, and picking it again carries on with the review.
- Fixed: with the phone locked, picking a deck that can't be read aloud stopped the review that was going on.

## 0.20.1 (not released on its own: it is part of 0.21.0)

A review of the whole project for bugs, unclear words and leftovers. Install the watch app and the helper together.

New:
- **Any alphabet on the watch.** Cards in Japanese, Chinese, Korean, Russian, Greek, Arabic, Hebrew, Hindi, Thai, Vietnamese and others showed as empty boxes, because the watch's fonts only have Latin letters. The phone now draws such cards for the watch. Signs such as ×, ← and ✓ show too, and deck names are spelled out in Latin letters (Android 10 or later).
- **"My language".** One side of the cards no longer has to be English: a deck such as "Polish" is split between Polish and your own language. English is the default.
- **Nearly every language** is known by the deck's name, not just 28. Name the deck after it, such as "Swahili".

Presses:
- **Fast presses all count, in order.** While one press was on its way, only the newest of the others was kept: show answer, Again, show answer could grade the card Good. A press that has waited over 1.5 seconds is dropped with the double buzz, so that it can't grade a card you haven't seen.
- After a press the phone waits until AnkiDroid shows the next side, a second at most, before it does the next one. Quick presses were lost while a card was still changing.
- A press right after picking another deck waits for that deck, and is refused if it doesn't come up. It could grade the last card of the old one.
- A deck picked from a list that has just changed opens the deck you saw, not the one now on that line.
- Unlocking the phone and pressing straight away can't grade the card that was just graded by ear.
- Turning the screen off and straight on again no longer leaves the phone reading by ear while it's in use.
- With the card kept on the watch, it carries on after the phone app or the Pebble app has restarted. The watch kept showing an old card.
- With "Never" for closing, the phone looks every 10 seconds, not every second, whether AnkiDroid is back.

Reading aloud:
- Far fewer mix-ups on short cards in French, Italian, German, Dutch and similar decks, and on cards with an example sentence under the meaning.
- Russian, Arabic and Hebrew words with accents or vowel marks are read in one piece. Japanese readings in brackets aren't said a second time.
- More signs become words: ≥, <, ↑, ♯, units such as mg/kg, and sums, limits and integrals in formulas. Pronunciation between slashes is left out.
- Minus is said: an answer of "-2" was read as "2". Maths such as "y = mx + b" no longer gets a Spanish voice.
- Hint links that aren't open yet, and tags such as #Course::Week1, are left out.
- It stops when the phone rings. Replay reads the card again.
- A side with only a sign or a gap on it no longer stops the card from being read, and very long cards are read as far as Android allows.
- It uses your phone's own kind of a language, such as Austrian German.
- "My shorthand" also works with emoji.

Picking a deck on the watch:
- While a deck opens, its own name shows, also during another review. If it doesn't open, the list comes back with the reason.
- The selection no longer jumps back when a fresh list arrives, and the list no longer comes back over a deck picked quickly.
- A wrist flick no longer grades a card behind the list.

The card on the watch:
- With "always show each card" on, the first card shows after a locked start, and holding a finger hides the card the first time.
- A quick press right after a review opens no longer stops the cards from showing, and a card switched off stays off.
- Formulas show with signs, such as "x²" and "1/3", not written out in words.
- Holding a finger works even if no tap or swipe does anything.
- A note about a failed press stays when the card starts or stops showing.

The rest of the watch app:
- Nothing overlaps or gets cut off any more on the smaller Pebbles, at wide times such as 22:48, or with thousands of cards left.
- The lines between question, answer and header show on black and white Pebbles, and so do decks that can't start while the phone is locked.
- Time spent leaves out the minutes that the remote was closed. Time to go no longer counts a change of deck as cards done.
- "Check pocket mode" is now "Can't do that while locked". The dot is grey, not red, while waiting for the phone or with nothing to undo.

The phone app and Android Auto:
- "Red flag" can no longer press AnkiDroid's "Redo" instead.
- The voice test tries the languages of your own decks, not always Spanish.
- "Reset all to defaults" also resets how brackets are read straight away.
- A clearer settings page. The privacy text says exactly when AnkiDroid's screen is looked at and where card text goes.
- The log no longer loses lines.
- Android Auto shows long Japanese, Chinese and Thai sentences as big as other text, and "All done" when the cards run out.

## 0.21.0 (24 December 2026)

Helper 0.21.0 and watch app 0.21.0, with everything listed under 0.20.1. Install both together.

- Watch: the hints at the bottom of the single look at a card are grey, like on the other screens.

- The one long settings page is now a first screen that fits on the phone, with each group of settings on a screen of its own.
- New look in the current Material Design (Material 3 Expressive), with a dark mode that follows the phone and, from Android 12, the phone's own colours.
- The top of the first screen says "Ready", or what to fix, and a tap goes to the right place.
- Decks to read aloud have their own screen. Ticks are saved straight away.
- All settings, their defaults and what you had chosen stay the same.

## 0.21.1 (24 December 2026)

Watch app 0.21.1 and helper 0.21.1. Install both together.

- Long cards are no longer cut off with "...". The phone sends the whole card (up to about 1,000 letters a side), and on the watch a long card scrolls: hold a finger still until it buzzes, then slide. Small arrows on the lines above and below the text show there is more. Scrolling never grades a card, and on the watch it no longer scrolls the phone.
- With "Scroll by" set to a swipe, a swipe up or down scrolls a long card on the watch by about a page.
- New setting, off unless you switch it on: "Scroll long cards by themselves", a line every 2 seconds after a short pause. Sliding by hand stops it until the next card. Watches without a touch screen can use it to see the rest of a long card.

## 0.22.0 (24 December 2026)

Watch app 0.22.0 and helper 0.22.0. Install both together.

- Phone app: one switch for all reading aloud, at the top of the first screen and as a quick settings tile, so it can be reached from inside AnkiDroid. Off: nothing is said, and music keeps playing without a pause, whatever the decks and other settings say. Switched back on, the deck ticks are as they were.
- Phone app: "Decks for the watch" under Watch screen. Decks ticked there can be gone through on the watch with the phone locked: start them on the watch, or turn the screen off during a review. They are silent unless they are also read aloud, or reading aloud is switched off. Beside each deck it says roughly how many of its cards need their picture, from a sample; the ticks are yours. None are ticked at first, and decks read aloud work as before.
- Watch: a setting for the smallest card text, Small (as before), Medium or Large. Short cards still get bigger text by themselves. A larger smallest size means more cards need scrolling.

## 0.23.0 (24 December 2026)

Helper only; the watch app stays 0.22.0.

- AnkiDroid's buttons are found in any language: first by their ids, which don't change with the language (AnkiDroid's study screen and top bar), then by AnkiDroid's own words in the phone's languages, then in English as before. Bury, suspend, mark and flags in the ⋮ menu are still found by their English words. Only tried in English so far.
- Works without the Accessibility permission. Then every review goes through AnkiDroid's own interface for other apps, as with the screen off: start a deck on the watch and go through it there, silently unless the deck is read aloud. The phone screen doesn't follow, and undo only goes back one card. Setup says what turning on tap mode adds, and doesn't count it as a problem.

## 0.24.0 (24 December 2026)

Watch app and helper 0.24.0. Install both together, over the old ones.

- New name: Hands-free Review for AnkiDroid, shown as "Hands-free Review" on the watch and phone. The repository is now hands-free-review-for-ankidroid, and the download files are hands-free-review.pbw and hands-free-review-helper.apk. Nothing else changes: it installs as an update, keeps every setting, and tap mode stays switched on (its name in Accessibility is now "Hands-free Review taps").


## 0.25.0 (24 December 2026)

Helper only; the watch app stays 0.24.0.

- Android Auto, picture view: the words stay in a narrow column in the middle and above the car's own title, so a car that shows the picture in a tall card no longer cuts them off. Longer cards wrap and get smaller to fit; words are only split when one word alone is too wide. Black background, the heaviest letters and a dark edge, for contrast when the car darkens the picture.

## 0.25.1 (24 December 2026)

Helper only; the watch app stays 0.24.0.

- Android Auto: a third choice, Both: the big text, and the card's words in the song title too. Android Auto fades the big text in some cars, and the song title isn't faded. The choice you had stays as it was.

## 0.26.0 (24 December 2026)

Watch app and helper 0.26.0. Install both together.

- Starting a deck on the watch with the phone unlocked now reviews it on the watch and leaves the phone free for other things, unless AnkiDroid is on the screen. A setting under Opening and closing keeps the old way (open AnkiDroid on the phone). Decks that need the phone always open there.
- Unlocking the phone during a review on the watch carries on on the watch, until AnkiDroid's review screen is opened, which then takes over. A card is never graded from both. A setting hands over at once instead, as before.
- Reading aloud can be turned off and on from the watch: hold Select on the deck list, or set any input to "Voice on/off". The watch, the phone app and the quick settings tile always agree. A small speaker at the top of the watch shows which way it is; turning it off stops a card being read at once.
- Reviewing by ear: the first Undo reads the card again, and a second Undo within 10 seconds goes back a card and says "Back one card". A setting under Controls makes every Undo go back, as before.
- Android Auto: new first choice, big text with nothing under it, which can use more of the height. Phones that showed the card in the car switch to it once; the other choices stay. "Big text and song title" shortens the title at a word and drops notes in brackets, and the big text stays clear of the title lines.
- Reading aloud: "table" is read "the table" when the answer is "la mesa", and "walk" is read "to walk" when the answer is "caminar (v)". One switch for both, under Wording.
- Reading aloud: Spanish nouns that end in -s without being plural are read with "el", as in "el paraguas".

## 0.27.0 (24 December 2026)

Helper only; the watch app stays 0.26.0.

- Reading aloud > Voices: the speech engine in use, and for each of your languages whether a voice is installed, online only or missing. Buttons open the engine's voice download screen and the phone's Text-to-speech settings, with steps, and links to two other engines (Speech Services by Google, RHVoice). The app still has no internet permission: it only opens those screens.
- How it works: a page on the first screen that explains the watch, the two ways into AnkiDroid, starting on the watch, reading aloud, the screen off and Android Auto.

## 0.26.1 (24 December 2026)

Watch app only; the phone app stays 0.27.0.

- Short cards with letters the biggest watch font lacks (such as ê, ß or Ü) were drawn with those letters tiny. Such cards now start at the next font size, which has them.

## 0.26.2 (24 December 2026)

Watch app only.

- The deck list's title says "Decks" on the narrower watches, where "Choose a deck" was cut off.

## 0.26.3 / 0.27.1 (24 December 2026)

Watch app 0.26.3 and phone app 0.27.1.

- New icon, the same on the phone and the watch: a watch with the Good and Again buttons beside it. The watch's menu icon is a simpler drawing of it, with its own black and white version.
- Android Auto: Big text size, Narrow or Wide. Narrow (the default) is as before, for the card beside the map. Wide uses the whole picture, for Android Auto's full screen player. The picture changes straight away. The app can't tell which one the car shows.
- Android Auto: a single word too long for the width is made smaller instead of being split.

## 0.27.2 (24 December 2026)

Phone app only; the watch app stays 0.26.3. Reading aloud, after trying 20 popular shared decks:

- Hidden text on a card is no longer read out.
- Phonetic spelling, and pinyin beside Chinese characters, are skipped.
- Questions in Korean, Japanese, Russian and other alphabets keep their question mark, so they can sound like questions.
- More formulas are read as words, including chemistry.
- If your own language has another alphabet, English is no longer read in your language's voice.
- Cards where you type the answer now read the answer, and show it on the watch.

## 0.27.3 (24 December 2026)

Phone app only; the watch app stays 0.26.3.

- With the screen off, Undo that goes back a card now shows and reads that card's question, as AnkiDroid's own Undo does. The next press shows the answer.
- How it works, in the app and the README, now explains how it's built: the two ways into AnkiDroid, reading aloud and Android Auto.

## 0.28.0 (24 December 2026)

Watch app and phone app.

- Voice off or on during a review: tap the speaker by the clock (Pebble Time 2), or hold Down, which now does this by default. Neither ever grades. Holding Select on the deck list still works too.
- Opening and closing:
  - New choice, open whenever AnkiDroid's review screen shows: also when you come back to it, and after Back on the watch (not again while the same review screen stays up).
  - Going back to the watchface once the review screen has gone now waits 30 seconds by default (2 s, 30 s, 1 min, 5 min or never). It only applies if the phone opened the remote: a review started on the watch, or going on with the screen off, stays open. Settings from before carry over.
  - Also going back to the watchface when nothing happens: no press or touch, no review screen on the phone, nothing being read. A minute by default (30 s, 1, 2 or 5 min, or never). A grade waiting for Undo is sent first.

## 0.29.0 (24 December 2026)

Phone app only; the watch app stays 0.28.0. Reading aloud:

- "My rules" replaces My shorthand and the two bracket settings. Old settings carry over by themselves.
- A chatbot can write the rules: save your cards as text, copy a prompt, paste the answer.
- Exact voices per language. The regional accent switch is gone, pick the voice instead.
- Copy and paste of all settings, under Setup and help.
- The quiet moment before speech has a new quarter-second choice, and starts at half a second instead of 1. A choice made before stays.
- Voices are numbered straight through within each country.
- The chatbot prompt asks for no rules for plain separators.
- "(not cake)" is only read with the question, "(not 100)" says "not the number", and mistyped brackets are mended.
- Several hints in one pair of brackets, short forms for grammar such as (obj pl), [also ...] beside a word, and endings such as (s) are read properly.

## Not released yet

Both apps, after a clean-up of the code. They do the same as before, but for:

- Phone app: on a settings page, the choice you had before no longer keeps its colour until the page is opened again.
- Phone app: reading that was still waiting for the voice to start is dropped when headphones are unplugged, the car stops playing or the phone rings.
- Phone app: closing the watch app while a grade was held back for Undo no longer makes the phone wait for AnkiDroid.
- Phone app: when a picked deck took more than 2 seconds to open, a second press could still grade the last deck's card. Presses now fail until the deck is up, for 5 seconds at most. They also fail while AnkiDroid is still busy with the grade before.
- Phone app: a grade held back for Undo is sent as soon as you leave the watch app, not minutes later.
- Phone app: Undo at the very moment that the last words end no longer stops the reading.
- Watch app: a card or the deck list that comes up under a finger already on the screen is not affected when the finger lifts.

For developers: tests for whole reviews, every phone screen and the watch app, which GitHub runs for each push; smaller files with one job each; `make` and `make test`; and [why things are the way they are](docs/decisions.md).
