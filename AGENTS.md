# Notes for AI coding tools

- Two parts that must stay in step: `watchapp/` (Pebble C app) and `helper/` (Android, plain Java, no Gradle).
- Watch app files: `app.h` (all shared state in `app`, and a list of the files), `main.c`, `link.c` (messages), `input.c`, `decks.c`, `pace.c`, `draw.c`, `picture.c`.
- Input numbers 0-19 are shared (13/14 scroll steps, 16 deck list, 17/18 keep the card showing / stop, 19 voice off or on from a tap on the speaker or the deck list; 15 is no longer used): `watchapp/src/c/app.h` (IN_*) and `helper/src/com/reviewremote/helper/Inputs.java`. Message keys (INPUT=0, STATUS=1, VIBES=3, VIBE_LEVEL=4, DISPLAY=5, SCROLL=6, CARD_TAG/Q/A=7..9, LABEL0..12=10..22, REVIEW_OPEN=28, START_DECK=29, DECKS=30, COUNTS=31 "new,learning,review", CARD_PICTURE=32; 27 is no longer used) are in `watchapp/package.json` and `WatchLink.java`.
- Presses must never grade the wrong card. The watch queues up to 4 in order (`link.c`) and drops late ones; the phone waits for AnkiDroid's next side or newly opened deck before each press (`TapService.settle`). After a change in `link.c` run `sh tools/test_watch.sh`. START_DECK comes with the deck's name in DECKS, because the line can be from an older list (`Start.onLine`). A greeting (labels and settings) makes the watch say again that the card stays on.
- Phone side flow: Pebble app binds `ListenerService` (PebbleKit Android 2 protocol, hand-written) -> `Remote.deliver` -> `TapService` (accessibility, presses AnkiDroid's English buttons). Shizuku key mode (real key events) is parked on branch `shizuku-key-mode`.
- Words people read (settings page, watch, spoken lines): no internal names. "Tap mode" is on the settings page; "pocket mode" and "key mode" are for the code only. Watch notes need a `brief` wording that fits 120 px (`status_wording`).
- Sample screens for pictures and tests: `watchapp/src/c/demo.h`.
- The watch's fonts have Latin letters and some signs only (list in `WatchText.SHOWN`). Cards with anything else are drawn on the phone (`WatchText.java`) and sent as a 1-bit picture in parts, which `picture.c` puts together.
- Default controls are the owner's choice; change them in both `Inputs.DEFAULTS` and `DEFAULT_LABELS`.
- Helper code must stay Java 8 without lambdas (dx is used, no desugaring).
- Never commit signing keys, personal names, emails or locations.
- Auto open/close lives in `TapService.onAccessibilityEvent` (review screen = class name containing "Reviewer"); it calls `WatchLink.startApp` (PebbleKit 2 START_APP). `TapService.watchAnki` closes the remote again once the review screen has been gone for `Inputs.closeAfter` seconds, only if the phone opened it (`ListenerService.openedByPhone`). `Idle.java` closes it after `Inputs.idleClose` seconds with nothing happening, however it was opened.
- Helper screens: `MainActivity` is the first screen, `SettingsActivity` and `ReadingActivity` hold the others (which one comes with the intent). `Page` has the building blocks (groups of `Row`s, choices, dialogs) in the Material 3 Expressive style, in plain Android views on purpose: no Material library, to stay small and build without Gradle. Colours are the roles in `res/values*/colors.xml`; from Android 12 they come from the phone. Keep a screen to about one phone page, titles short, and the current value in the line below.
- Menu actions (bury, suspend, mark, flags) go through `TapService.menuPath` and `pressMenu`, which opens the ⋮ menu if the item isn't on the toolbar.
- **Keep the README, `docs/` and pictures up to date in the same commit as each version.** Matter-of-fact tone, short, "the author" and never "I", each thing once. New feature or limit: one line. Changed settings names: search for the old one. Also check `docs/store-listing.md`. Pictures use made-up French cards and no real places:
  - `screenshots/emery-ready.png` and `docs/demos/*.gif`: run `docs/pictures/watch.sh`.
  - `docs/pictures/phone.png`: the first screen, Reading aloud and Controls, drawn with Robolectric.
  - `docs/pictures/android-auto.png`: a mock-up around the real output of `CardPicture.draw`, on an invented map. Never a photo of a car.
- Making a GitHub release: steps in `docs/release-notes.md` (releases are made by hand on github.com; sessions can't create them).
- Inputs 13/14 are scroll steps from the touch scroll gesture (not settings); `TapService.scroll` uses ACTION_SCROLL on the card WebView, falling back to a drag gesture.
- Android Auto: `CarDisplay.java` is a media browser service, off in the manifest until its setting is on, with a media session that only exists while a car is connected. `CardPicture.java` draws the text. `Pocket.show` feeds both the watch's card mode and the car.
- Pocket mode (screen off): `Pocket.java` gets the top card from AnkiDroid's content provider, speaks it (`Scripts.java`) and sends the grade back. `Remote.deliver` offers each press to it first. AnkiDroid only accepts a grade for the card on top, so a held grade is sent and the top card re-read before flipping the next one. Never read or grade a card whose deck isn't switched on (`Decks.java`).
- Wording (`Wording.java`): rules turn any card's HTML into speech such as `en:red|p:150|es:rojo`, so new text cards need no preparation. Pure Java with no Android classes. After a change run `sh tools/test_wording.sh`. Languages come from `helper/assets/words.bin` (made by `tools/make_words.py` from public word lists) plus what each card type's sides usually are, learned on the phone. Android's regex engine is ICU: escape `{` and `}`, also inside `[...]`. `assets/scripts.tsv` holds hand-written wording for the test deck only.
- Never put anyone's real cards in this repository, not even as examples or tests.
- Reading aloud with the screen on (`Pocket.readScreen`): AnkiDroid stays in charge and presses are still taps, because the API can't show an answer. `TapService.side()` tells question from answer by the buttons on screen. The API's top card can change while a card is showing, so only read an answer for the card whose question was seen; stay quiet when unsure.
- Window events with Android's own class names (FrameLayout, DrawerLayout: menus, lock screen) say nothing about AnkiDroid's screen. Only `com.ichi2.anki` classes count.
- `testdeck/make.py` makes the test deck and its wording together. Never commit wording made from someone's own collection.
- The user's own language (`Inputs.home`) is the EN slot in `Wording.java`. With English the word lists decide, together with `helper/assets/letters.bin` for every deck language but Spanish. With any other home language, letters.bin alone does (made by `tools/make_letters.py`), and rules that write English words are skipped. Reading with English set must not change by accident: compare before and after on a big deck.
- Wording rules must be general. Signs that people make up belong in the "My rules" list (`Rule.java`, `Rule.START` is what a new install has), not in the code of `Wording.java`.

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
- With no phone helper connected the watch app uses its default controls, so swipes and a double tap still move the card count. This tests the watch app only: the helper and AnkiDroid still need a real phone. The start screen and deck list ignore touch on purpose.
