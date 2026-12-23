# Pebble remote for AnkiDroid reviews: research and plan

*Written on 21 December 2026, before anything was built, for the person who asked for it ("you" below). Kept as it was. What was built is approach A; see the [README](../README.md).*

## Summary in plain words

- **A Pebble Anki app already exists.** "Anki-pebble" (free, GPL-3, on the Pebble store, Pebble Time 2 supported) shows the card **on the watch** and grades it with the buttons. A small Android companion app reads AnkiDroid's deck and saves the grade. Garmin ("Garmanki") and Wear OS ("AnkiDroid-Wear") have the same idea.
- **What you described is different:** the card stays on the **phone screen** (images, audio, long text all work), and the watch is just a **clicker**: show answer, Again/Hard/Good/Easy, maybe undo. I found no Pebble app that does that.
- **AnkiDroid has no official "press this button" API for other apps.** Its official API can grade cards in the database, but it does not move the card that is open on the phone screen. So a true remote has to "press" AnkiDroid's on-screen buttons for you.
- **Recommended approach (A):** a Pebble watchapp + a small Android helper app. The watch sends "Good" to the helper, and the helper uses Android's accessibility feature to tap the matching AnkiDroid button. The watch can show the due counts, a per-card timer and the next intervals. About **4 to 7 days** of build work, mostly the Android helper.
- **Cheapest route (B):** try the existing Anki-pebble app first. If reading the card on the watch is good enough, you may not need a new app at all, or we could fork it (it is open source).
- **Things to check before building:** which AnkiDroid version you run (the "new reviewer" changes the button layout), and whether your phone lets you enable an accessibility service for a sideloaded app (Android 13+ hides this behind "Allow restricted settings").

## 1. What AnkiDroid lets other apps do

| Way in | Can it flip or grade the card on the phone screen? | Notes |
|---|---|---|
| **ContentProvider API** (`FlashCardsContract`, permission `com.ichi2.anki.permission.READ_WRITE_DATABASE`) | **No.** It grades cards in the database, separately from the screen. | `ReviewInfo` URI gives the next due card (note id, card ord, button count, next intervals). `update()` with `EASE` 1-4 and `TIME_TAKEN` (ms) answers it; bury and suspend also exist. Deck URI gives due counts per deck. This is what Anki-pebble, Garmanki and AnkiDroid-Wear use. If the AnkiDroid reviewer is open at the same time, it gets out of step. |
| **Intents** | No. | Only add-note (`ACTION_SEND`), open AnkiDroid, and an experimental sync (`com.ichi2.anki.DO_SYNC`). There is no "show answer" or "answer card" intent. The Anki developers have pushed back on adding one. |
| **Keyboard and gamepad bindings** (Settings > Controls) | **Yes**, while AnkiDroid is in front. | Show answer and Again/Hard/Good/Easy (and undo, flags etc.) can be bound to keys or gamepad buttons. The new reviewer got key bindings in 2.21. Other apps **cannot send key presses** to AnkiDroid without root, so a companion app can't use this directly. A Bluetooth keyboard or game controller can, but a Pebble can't act as a Bluetooth keyboard. |
| **Media and earbud buttons** | Not supported today. | Open feature request (ankidroid/Anki-Android #12425). The Pebble's built-in Music app's buttons therefore won't drive AnkiDroid. |
| **Tap zones and gestures** (Settings > Controls) | **Yes.** | You can map screen taps (for example the left/right/centre of the screen) and swipes to Show answer and the grades. An accessibility service can perform these taps, which gives a fallback if button finding breaks. |
| **Accessibility service** (Android) | **Yes.** | A helper app with an accessibility service can find AnkiDroid's "Show answer" / "Again" / "Good" buttons and click them, or do a tap gesture on a tap zone. It can also read text off the screen (due counts, next intervals on the buttons). This is how tools like Key Mapper and Tasker's AutoInput work. |
| **Card JavaScript API** (`AnkiDroidJS`: `ankiShowAnswer`, `buttonAnswerEase1-4`, `ankiGetNewCardCount` etc.) | Yes, but only from inside a card. | A card template could poll a tiny local web server in a helper app and press the buttons itself. It works without accessibility, but needs every note type edited and is brittle. Kept as a backup idea. |

## 2. How the Pebble side can reach the phone

- **PebbleKit JS** (the JavaScript that runs inside the Pebble phone app, as Last Light uses) cannot send Android intents or touch other apps. It is not enough on its own.
- **PebbleKit Android 2** (`io.rebble.pebblekit2:client`, Apache-2.0) is the current way for an Android app to talk to a watchapp. It works with the official Core Devices Pebble app (from 1.0.7.7) and microPebble. The Pebble app **binds to the helper app's service while the watchapp is open**, which wakes it and keeps it running, so no always-on background service is needed. Anki-pebble's companion already uses it.
- **Tasker-style no-code route:** watch -> Tasker plugin -> AutoInput tap. I couldn't confirm that a Pebble Tasker plugin works with the new Core Devices app, so this is unverified.

## 3. Similar projects

| Project | Watch | How it works | Card shown on |
|---|---|---|---|
| [Anki-pebble](https://apps.repebble.com/anki-pebble_b0593b021ec14a9fb33207e5) (Wyoc), companion [anki-pebble-companion](https://github.com/Wyoc/anki-pebble-companion) | Pebble Time 2, Pebble 2, 2 Duo | PebbleKit Android 2 + `FlashCardsContract`, v3 scheduler. Deck menu with due counts, scrollable Q/A, hold Up/Select/Down = Easy/OK/Hard, Back = Again, font sizes, Latin + Cyrillic. v1.0.1, June 2026. GPL-3. Near-port of AnkiDroid-Wear. | Watch |
| [AnkiDroid-Wear](https://github.com/nbossard/AnkiDroid-Wear) | Wear OS | Phone module + wear module over the AnkiDroid API. Wrist gestures to answer, images and audio. | Watch |
| [Garmanki](https://apps.garmin.com/apps/f3cb31bc-f5d9-4818-b730-4c67e98e3b7a) | Garmin | Android companion syncs with AnkiDroid; answers are queued on the watch and replayed at the next sync (offline). | Watch |
| [Anki on my wrist](https://dev.to/matheusmaldaner/anki-on-my-wrist-3gi6) | Garmin | Desktop Anki + AnkiConnect + a web bridge. Hit watch memory limits with big decks and long cards. | Watch |
| Couch Review, Ankimote | Phone browser | Remotes for **desktop** Anki (add-ons). | Computer |
| Anki Clicker / AnkiWatch | Apple Watch | Remote for AnkiMobile on iPhone. | Phone |

Lessons: everyone who shows cards on the watch fights small memory and long text. Remotes that drive the real reviewer avoid that, and keep images, audio, cloze and the user's own card styling.

## 4. Approaches, ranked

### A. Watch clicker + helper app that presses AnkiDroid's buttons (recommended)

- **Watch:** a watchapp (not a watchface, so touch and buttons are both available). Question screen: tap or Select = show answer. Answer screen: buttons or swipes for the four grades, hold for undo. Big, glanceable labels, a short buzz when a new card arrives.
- **Phone:** a small Android helper app with PebbleKit Android 2 and an accessibility service. On "show answer", "good" etc. it finds the AnkiDroid button by its id or label and clicks it, falling back to a tap-zone gesture. It reads the due counts and the interval text on the grade buttons and sends them back to the watch.
- **On the watch:** new/learning/review counts, cards done this session, a per-card timer and session timer, next intervals for each grade, and whether the phone is on the question or the answer.
- **Effort:** watchapp 1-2 days, helper app 3-5 days (accessibility mapping, testing across AnkiDroid's old and new reviewer). Needs the Android SDK in the build environment, which means allowing a new download host (dl.google.com) once.
- **Limits:** AnkiDroid must be open on the phone with the screen on (AnkiDroid has a keep-screen-on option). It breaks if AnkiDroid renames its buttons, so it needs a quick fix after some AnkiDroid updates. The helper is sideloaded, and Android 13+ needs "Allow restricted settings" before an accessibility service can be turned on. Google Play restricts accessibility apps, so it would ship as an APK from GitHub (like Anki-pebble's companion).

### B. Use or fork Anki-pebble (cards on the watch)

- **Effort:** none to try it. A fork to add touch/swipes, a session timer or undo is perhaps 1-3 days.
- **Limits:** text only (no images, audio or rich styling), long cards need scrolling, and it doesn't drive the phone screen. Grades do save to AnkiDroid properly through the official API.
- Best as a first test: if it's good enough, approach A may not be needed. A could also be added to it as a "remote mode", since both use the same companion setup.

### C. No-code route: Key Mapper or Tasker + AutoInput

- **Effort:** under a day if it works, but it depends on a Pebble-to-Tasker bridge that I couldn't confirm works with the new Pebble app.
- **Limits:** several third-party apps to set up, and no counts or timer on the watch. Fine as a quick experiment, not for publishing.

(The card-JavaScript idea from section 1 is a fourth option, but needs every note type edited, so it's not recommended.)

## 5. Suggested next steps (when you want to continue)

1. Install Anki-pebble from the store and try a review session, to see whether cards on the watch are enough.
2. Tell me your AnkiDroid version and whether you use the new reviewer.
3. Choose A, B or both. For A, the first step is a small proof of concept: watchapp with three buttons + helper that clicks "Show answer" and "Good".
4. Name and publishing: same rules as Last Light (GPL-3, no personal details, store + GitHub).

## Sources

- AnkiDroid API wiki: https://github-wiki-see.page/m/ankidroid/Anki-Android/wiki/AnkiDroid-API
- AnkiDroid JavaScript API wiki: https://github-wiki-see.page/m/ankidroid/Anki-Android/wiki/AnkiDroid-Javascript-API
- ReviewInfo usage example: https://www.mintlify.com/Veddevved/AnkiDroid-Companion-with-minimal-html-support/development/api-integration
- AnkiDroid key bindings: https://forums.ankiweb.net/t/ankidroid-controls-not-working/58401
- Earbud/media button request: https://forums.ankiweb.net/t/recognise-earbud-controls-as-buttons-that-can-be-mapped/63810
- "API to show answer" discussion: https://forums.ankiweb.net/t/api-to-show-answer/40237
- PebbleKit Android 2: https://github.com/pebble-dev/PebbleKitAndroid2 and https://developer.repebble.com/guides/communication/using-pebblekit-android/
- Anki-pebble: https://apps.repebble.com/anki-pebble_b0593b021ec14a9fb33207e5 , companion https://github.com/Wyoc/anki-pebble-companion
- AnkiDroid-Wear: https://github.com/nbossard/AnkiDroid-Wear
- Garmanki: https://apps.garmin.com/apps/f3cb31bc-f5d9-4818-b730-4c67e98e3b7a
- Anki on my wrist: https://dev.to/matheusmaldaner/anki-on-my-wrist-3gi6
- Key Mapper: https://f-droid.org/en/packages/io.github.sds100.keymapper/
