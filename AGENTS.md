# Working on this code

For AI coding tools and people. What the app does is in the [README](README.md), why it is built this way in [docs/decisions.md](docs/decisions.md), and what changed when in the [CHANGELOG](CHANGELOG.md).

## Where things stand

- In the Pebble app store and in `release/`: watch app 0.28.0 and phone app 0.29.0. `main` is ahead of them by a clean-up of the code (see "Not released yet" in the CHANGELOG).
- The next versions: both apps have changed, so both get a number above 0.29.0, and the phone app `versionCode` 45 or higher. Steps: [docs/release-notes.md](docs/release-notes.md).
- Not tried by anyone: AnkiDroid in a language other than English, and Pebbles other than the Time 2 outside the emulator.
- Older idea, parked: real key presses through Shizuku, on the branch `shizuku-key-mode`.

## Commands

| | |
|---|---|
| `make` | Builds both apps: `watchapp/build/watchapp.pbw` and `helper/build/review-remote-helper.apk` |
| `make test` | All tests, about 2 minutes. No phone, watch or emulator needed |
| `make test-watch`, `test-wording`, `test-phone` | One part. `sh tests/phone/run.sh ScreensTest` runs one phone test |

Needed: the [Pebble SDK](https://developer.repebble.com/sdk/) (`pebble`) for `make watch` only; a JDK 17 to 21, Maven, curl, zip, a C compiler, Python 3 and the Ubuntu packages `aapt apksigner zipalign dalvik-exchange` for the rest. Libraries come from Maven Central on the first run. GitHub runs the tests on every push (`.github/workflows/tests.yml`).

Most tests write down what the app does (draws, says, sends, keeps) and compare it with the text files in `tests/*/expected`. After a change that is meant, accept the new result (`sh tests/watch/run.sh --accept`, `ACCEPT=1 sh tests/phone/run.sh`) and read the difference in git before committing.

## How it fits together

```
watch buttons and touch -> send.c -> Pebble phone app -> ListenerService -> WatchPresses -> ReviewSession -> AnkiApi     (by ear, watch only)
                                                                                         -> AnkiScreen    (AnkiDroid's own buttons)
watch screen <- receive.c <- Pebble phone app <- WatchLink <- WatchUpdates, CardFeed, DeckStarter
```

**Watch app**, `watchapp/src/c/`, C. [app.h](watchapp/src/c/app.h) lists the files and holds the numbers agreed with the phone app. Each `.h` says how to use its `.c`.

**Phone app**, `helper/src/com/reviewremote/helper/`, Java:

- The review: `ReviewSession` (what is up, who shows it, what is said), `Speaker` (text-to-speech among music, calls and Bluetooth), `SpokenCards` (what to say for a card), `CardFeed` (the card for the watch and the car).
- AnkiDroid: `AnkiApi` (its API for other apps), `TapService` (accessibility service: sees reviews start and end), `AnkiScreen` and `AnkiButtonNames` (find and press its buttons).
- The watch: `ListenerService` (in), `WatchLink` (out), `WatchPresses`, `WatchInputs` (what each input does), `WatchUpdates`, `DeckStarter`, `WatchCardText`, `RemoteState`, `IdleCloser`.
- The car: `CarDisplay`, `CarPicture`.
- Settings: `Settings`, `WatchInputs`, `DeckChoices`, and `Backup` (all of them as text).
- Screens: `MainActivity`, `SettingsActivity`, `ReadingActivity`, `DecksActivity`, `VoicesActivity`, `WordingActivity`, `RulesActivity`, from the building blocks in `Page`, `Group`, `Row`, `Segment` and `Toggle`.
- `wording/`: turns a card's HTML into parts to say, such as `en:red|p:150|es:rojo`. No Android in it, so its tests run anywhere. Start at `Wording`, which lists the steps.

**Made by a tool, so don't edit:** `helper/assets/words.bin` (`tools/make_words.py`), `helper/assets/letters.bin` (`tools/make_letters.py`), `helper/assets/scripts.tsv` and `testdeck/Pocket-Test.apkg` (`testdeck/make.py`), `docs/demos/*.gif` and `screenshots/emery-ready.png` (`docs/pictures/watch.sh`), `release/*`. `helper/src/io/rebble/` is copied from PebbleKit Android 2.

## Adding things

- **An action**, such as "Bury card": `Actions` (at most 12 letters, or bytes in other alphabets, fit on the watch), then `AnkiScreen` and `AnkiButtonNames` to do it on AnkiDroid's screen and `ReviewSession.act` to do it by ear. If it ends the card, also `count_grade` in `send.c`. The settings page and the watch need nothing.
- **A setting**: `Settings`, a row in its activity, a line in `Backup`, and `UpgradeTest` and `CopyAndPasteTest`. If the watch needs it, a new key in `watchapp/package.json`, `WatchLink.greeting` and `receive.c`.
- **An input**, such as another gesture: `app.h`, `buttons.c` or `touch.c`, and `ListenerService.handleMessage`. It can only have a fixed meaning: `app.h` says why.

Then the README, `docs/store-listing.md` and the CHANGELOG.

## Known weak spots

Seen in a review of the code, not in use. None is easy to fix without a phone to try it on.

- Some screens ask AnkiDroid for its decks on the main thread, and `ReviewSession` holds its lock during calls to AnkiDroid. If AnkiDroid is very slow, the app can freeze for that long.
- The phone doesn't know how long a press waited in the Pebble app. If the watch gives up on a press that then still arrives, it says the press failed although it worked.
- Any app that offers Pebble's service counts as the Pebble app (`WatchLink.pebbleApps`), as there is more than one. A harmful app on the phone could pose as one.

## Rules

Things that break people's phones and watches if they change:

- The two apps are updated separately. Input numbers, status codes, setting bits and message keys (`watchapp/package.json`, `WatchLink`) never change their meaning, and a retired number isn't used again.
- The same goes for the names under which settings are kept (`Settings`, `WatchInputs`, `DeckChoices`; `KEEP_...` on the watch), the names of actions (`Actions`), and the lines in copied settings (`Backup`). `UpgradeTest`, `CopyAndPasteTest` and the watch's `kept_settings` and `expected/agreement.txt` check most of it.
- The package `com.reviewremote.helper`, the class names in the manifest, the watch app's UUID and the signing key stay. Android and Pebble would otherwise see another app, or switch its permissions off.

Things that go wrong easily:

- **A press must never grade the wrong card.** It is better to drop one and say so. The watch sends presses one at a time, in order, and drops late ones (`send.c`). The phone waits for AnkiDroid's next side before the next press (`AnkiScreen`).
- When it isn't certain which card is up, stay quiet. AnkiDroid's API can move to the next card while the old one still shows (`ReviewSession`).
- With English as the user's own language, the word lists decide. A change to `wording/` must not change other cards by accident: compare the output over a big deck before and after.
- Android's regular expressions are ICU's: escape `{` and `}`, also inside `[...]`. The tests run on Java's and don't notice.
- Java 8 without lambdas in `helper/src`: dx can't turn them into Android code.
- Window events with Android's own class names (menus, lock screen) say nothing about AnkiDroid's screen. Only `com.ichi2.anki` classes count.

House rules:

- Never commit anyone's real cards, not even as examples or tests, or wording made from them. Made-up cards only. No signing keys, personal names, emails or places.
- Wording rules are general. A sign that somebody made up belongs in the user's own "My rules" (`wording/Rule.java`), not in the code.
- Words people read have no internal names: no "pocket mode" or "key mode" on a screen. A message on the watch needs a brief version that fits 120 px (`status_wording` in `draw_status.c`).
- The default controls are the author's choice. They are in `WatchInputs` and in `default_labels` in `main.c`.
- Names: C in snake_case with UPPER_CASE macros, Java in camelCase, Python as in PEP 8. Whole words. Comments say why.
- A phone screen fits on about one page, with short titles and the current value in the line below. Plain Android views: see decisions.
- A version that changes what people see also changes the README, `docs/`, the pictures and `docs/store-listing.md`, in the same commit. Matter of fact, short, "the author" and never "I".
  - `docs/pictures/phone.png` is made of the first screen, Reading aloud and Controls as `ScreensTest` draws them (`build/phone-tests/pictures`).
  - `docs/pictures/android-auto.png` is a mock-up around the real output of `CarPicture`, on an invented map. Never a photo of a car.
- Releases: [docs/release-notes.md](docs/release-notes.md). `release/` holds what is in the store, so it only changes with a release. The headings in the CHANGELOG start with the version.

## Test touch on the watch app without a person

The SDK's emulated Pebble Time 2 has a working touch screen, but `pebble` has no command for it (checked with pebble-tool 5.5.1 and SDK 4.44). `tools/emu_touch.py` sends the touches through the emulator's VNC server, so no person or display is needed:

```
(cd watchapp && pebble build && pebble install --emulator emery --vnc)
python3 tools/emu_touch.py tap 100 114            # watch pixels, 0 0 is the top left
python3 tools/emu_touch.py doubletap 100 114
python3 tools/emu_touch.py hold 100 114 --ms 900
python3 tools/emu_touch.py swipe left             # or right, up, down, or x0 y0 x1 y1
python3 tools/emu_touch.py drag 100 180 100 60 --hold 700   # hold still, then slide
pebble screenshot --emulator emery --vnc --no-open shot.png
```

- Pass `--vnc` to every `pebble` command. Without it pebble-tool restarts the emulator with VNC off.
- Leave a second or two after a touch before the screenshot, so the watch has drawn the change.
- If the install can't connect because the machine has no IPv6, change `("", self.port)` to `("0.0.0.0", self.port)` in the installed `pypkjs/runner/websocket.py`.
- If you write your own VNC client: send a SetEncodings message first, or every touch lands on 0,0. The VNC picture is 208 wide for a 200 pixel screen, so x needs scaling.
- `touch_service_subscribe` with an `APP_LOG` of `type`, `x` and `y` is the quickest check that touches arrive (`pebble logs --emulator emery --vnc`).
- With no phone app connected the watch app uses its default controls, so swipes and a double tap still move the card count. This tests the watch app only: the phone app and AnkiDroid still need a real phone. The start screen and deck list ignore touch on purpose.
