# Decisions

Why the apps are built the way they are, for whoever changes them next. The code's comments have the details. What isn't known is at the end.

## The whole

**Two apps.** A Pebble can't act as a Bluetooth keyboard or game controller, and Pebble's own JavaScript on the phone can't reach other apps. So an Android app sits between the watch and AnkiDroid. ([The research](research.md), done before anything was built.)

**The watch knows nothing about actions.** It sends the number of a button, swipe or tap, and gets back the words to show. The phone decides what it does. So a new action, or another choice in the settings, needs no new watch app, and works at once.

**Two ways into AnkiDroid.** Pressing its buttons through Android's Accessibility keeps its screen in step and has undo, flags and menus, but needs that screen in front. Its API works with the screen off, but can't show an answer and has no undo. Neither does everything, so the app has both, and `ReviewSession` picks.

- Real key presses through Shizuku came first (0.1.0). They were dropped in 0.3.0: Shizuku has to be started again after each restart of the phone, and pressing AnkiDroid's buttons does the same. The code is on the branch `shizuku-key-mode`.
- AnkiDroid's buttons are found by their id, then by AnkiDroid's own words in the phone's language, then in English, because ids don't change with the language but not every button has one.

## Grading

**A press must never grade the wrong card.** Everything else gives way to this:

- One press at a time, in order. Up to 0.20.0 only the newest waiting press was kept, so show answer, Again, show answer could grade the card Good.
- A press that waited over 1.5 seconds is dropped, with everything behind it. You may have pressed again because nothing happened.
- A failed press is reported, never tried again later.
- After each press the phone waits up to a second for AnkiDroid's next side. If the old one is still up then, or a picked deck is still opening, a press fails.
- A deck is started by its line *and* its name, as the list on the watch can be old.
- A grade through the API names its card, and AnkiDroid only takes it for the card on top.

**The last grade by ear is held back** until the next answer shows, because the API can't undo. Undo drops it. It is sent early if the review ends or the watch app closes, so it isn't lost.

**The first Undo by ear only reads the card again.** Without a screen you may just have missed what was said. A second one goes back a card.

**The first grade on a question shows the answer.** AnkiDroid's own grade keys do the same.

## The watch app

- **Back is never sent to the phone**, so there is always a way out.
- **The light goes off right after a press**, to save the battery: PebbleOS turns it on for every button, and apps can't prevent that. It stays on while a card shows.
- **No timers unless asked for.** The screen changes when something happens. A ticking session time is a setting.
- **The pace for "min to go" comes from the counts AnkiDroid sends**, not from counting presses: the watch can't be sure which presses were grades.
- **The same session goes on after a break of up to 10 minutes**, because the phone closes and opens the watch app by itself.
- **Letters that the watch's fonts lack are drawn by the phone.** Fonts for every alphabet wouldn't fit on a watch. The picture is black and white, sent in parts.
- **The biggest font isn't used for every card.** Bitham lacks letters such as ê and ß, so those cards start one size smaller.
- **A finger that is down when the deck list or a single look at a card comes up does nothing when it lifts**, so that a swipe can't act on something you haven't seen.

## Reading aloud

- **Rules, not AI.** The text is made on the phone when the card comes up. New cards work at once, nothing leaves the phone, and nothing has to be stored in the cards.
- **The language comes from the deck's name** ("Swedish::Food"), then from word lists, spelling and alphabet for each part of a side. AnkiDroid doesn't know what language a card is in.
- **Word lists for Spanish and English only.** They came first. For other languages there are only counts of typical groups of three letters, which take far less room. With another language than English as your own, those are used for all.
- **People's own signs are rules in a list** ("My rules"), not in the code, as `()` means something else on everyone's cards. A chatbot can write the rules, by copy and paste, so the app needs no internet permission.
- **A quiet moment before the first words**, because Bluetooth speakers and Android Auto cut off the start of a sound.
- **Reading stops after 3 minutes without a press**, so that a forgotten review doesn't drain the battery.

## Android Auto

It is a music app there, because Android Auto shows a music app's cover beside the map. The card is the cover. The title is an option because some cars fade the cover, and "Narrow" keeps to the middle because some cut off its sides. It is off by default, and then Android Auto doesn't know of it.

## How it is built

- **No Gradle, Kotlin or libraries in the phone app.** `helper/build.sh` runs javac, aapt2 and dx. It was made where Google's download server can't be reached, so everything comes from Ubuntu and Maven Central. That is also why the code is Java 8 without lambdas: the newer tool that can turn them into Android code is only on Google's server. The app stays small, and its screens are plain Android views in the Material 3 style.
- **The Pebble protocol is written by hand** (`WatchLink`, `ListenerService`), as the official library brings Kotlin with it.
- **The tests compare text files.** They run the real apps against a made-up AnkiDroid, watch and phone, and write down everything that comes out. That finds changes nobody meant, also in places nobody thought of testing. A test per function would have to be rewritten with every clean-up.
- **`ReviewSession` is still long** (about 950 lines). Its parts all depend on which card is up, and share one lock. Splitting that further would spread the most delicate state over several classes.

## Reasons that nobody wrote down

If you know, add them; if you change one, no reason is being overruled.

- Why these numbers: 1.5 seconds until a press is too late, 4 presses in the queue, 3 minutes without a press, 10 seconds for the second Undo, 30 seconds and a minute until the watch app closes.
- Why Again is on Select and Undo on Down. It is the author's own choice.
