# Changelog

Each version below is a commit in this repository's history. `main` is the latest version. Key mode through Shizuku is kept on the `shizuku-key-mode` branch.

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

## 0.20.1 (not released yet)

Watch app and helper: a review of the whole project for bugs, unclear words and leftovers.

- Watch: notes such as "Unlock the phone to start" no longer get cut off on the older, smaller Pebbles. They use shorter words there.
- Watch: while a deck opens, its own name shows. It was the name of the deck selected first.
- Watch: picking another deck during a review shows that it's opening, not the old deck's buttons and card.
- Watch: a quick press right after a review opens no longer stops the cards from showing, and a card switched off stays off.
- Watch: closing the remote for a few minutes no longer adds to the time spent.
- With "always show each card" on, the first card shows when a deck is started with the phone locked.
- Watch: if a picked deck doesn't open, the deck list comes back with the reason.
- Watch: a wrist flick no longer grades a card while the deck list is showing.
- Watch: with "always show each card" on, holding a finger hides the card the first time (it took two), and the line at the bottom says "on" while the card shows.
- Watch: a note in the card view takes the place of the bottom line instead of covering half of it. The dot is grey, not red, while waiting for the phone.
- Watch: changing to a deck with a similar number of cards left no longer counts as cards done in the time to go.
- "Check pocket mode" is now "Can't do that while locked". With the phone locked, Undo with nothing to undo says so instead of showing as a fault.
- Reading aloud knows nearly every language by the deck's name, not just 28. Name the deck after it, such as "Swahili".
- Reading aloud mixes up the languages of short cards much less in French, Italian, German, Dutch and similar decks. It used only an English word list, which also has "la", "chat" and "table" in it. It now also goes by how typical the letters are of each language, and compares the two sides.
- Reading aloud no longer needs one side of the cards to be English. Set "My language" on the helper's page, and a deck such as "Polish" is split between Polish and your language. With English set, cards are read as before.
- Helper: "Reset all to defaults" also resets how brackets are read straight away, not only after a restart.
- Cards in Japanese, Chinese, Korean, Russian, Greek, Arabic, Hebrew, Hindi, Thai, Vietnamese and other letters can now be read on the watch. They showed as empty boxes, because the watch's fonts only have Latin letters. The phone now draws such cards for the watch.
- Android Auto: long Japanese, Chinese and Thai sentences are as big as other text. They were tiny, because they have no spaces to break the lines at.
- Watch: holding a finger to show the card also works when every tap and swipe is set to "nothing" and scrolling is off.
- Watch: no row of dashes at the bottom when swipes do nothing.
- Android Auto: says "All done" when there are no more cards, not "Question".
- Watch: in the deck list during a review, the selection no longer jumps back when the fresh list arrives, and a deck picked quickly no longer brings the list back over it.
- Watch: if tap mode is off, picking a deck goes back to the list instead of staying on "Opening...".
- Watch: signs its fonts lack, such as ×, ←, ✓ and ₂, no longer show as empty boxes in cards.
- Watch: deck names in other alphabets are spelled out in Latin letters instead of empty boxes (Android 10 or later).
- Reading aloud: stops when the phone rings. Replay reads the card again afterwards.
- Reading aloud: very long cards are read as far as Android allows, instead of not at all.
- Reading aloud: uses your phone's own kind of a language, such as Austrian German, if it is the same language.
- Changing "My language" forgets what was learnt about each kind of card, so the first cards no longer get the wrong voice.
- Reading aloud: a side with only a sign on it, such as "=", or only a gap, no longer stops the card from being read.
- "My shorthand" also works with emoji.
- Watch: with hundreds or thousands of cards left, the numbers get smaller instead of running into "Good". Decks with more than 32,767 cards show their number.
- Watch: the lines between question, answer and header show on black and white Pebbles.
- Watch: nothing overlaps any more on the smaller Pebbles or with wide times such as 22:48.
- Helper: the voice test tries the languages of your own decks, not always Spanish.
- Helper: "Red flag" can no longer press AnkiDroid's "Redo" instead.
- Helper: clearer settings page. The privacy text says exactly when AnkiDroid's screen is looked at and where card text goes.
- Helper: the log no longer loses lines.
- README about half as long, with each thing said once.
