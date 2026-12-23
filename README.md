# Anki Pebble Remote

Use a Pebble watch as a hands-free remote for **AnkiDroid** reviews: the card stays on your phone screen, and the watch's buttons, swipes and taps grade it. Made for reviewing on a treadmill without holding a game controller.

*Version 0.2.1, a test build: not yet confirmed on a real phone and watch. The apps are called "Review Remote" on the watch and phone. Not affiliated with Anki, AnkiDroid or Core Devices.*

![Review Remote on a Pebble Time 2](screenshots/emery-ready.png)

**Download:** [`release/anki-pebble-remote.pbw`](release/anki-pebble-remote.pbw) (watch) and [`release/anki-pebble-remote-helper.apk`](release/anki-pebble-remote-helper.apk) (Android phone).

## In plain words

- PebbleOS has no keyboard or game controller (Bluetooth HID) mode, so the remote has two parts:
  1. **Watchapp** (`release/anki-pebble-remote.pbw`): buttons, holds, taps, double taps and swipes. It shows what each button does, a card count, a per-card timer and a session timer, and buzzes once when each press reaches the phone.
  2. **Android helper** (`release/anki-pebble-remote-helper.apk`): receives each press and does it in AnkiDroid.
- **Tap mode (recommended, no Shizuku):** the helper presses AnkiDroid's own on-screen buttons (Show answer, Again, Hard, Good, Easy, Undo) using Android's Accessibility feature. Nothing else to install, and it keeps working after a phone restart. AnkiDroid must be in English.
- **Key mode (optional, needs the free Shizuku app):** sends real key presses, exactly like your 8BitDo Zero 2, so you can copy a controller button. Shizuku has to be started again after each phone restart.
- If both are on, tap mode is used for Again/Hard/Good/Easy/Undo/Show, and key mode for anything else.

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

There's no separate "show answer" button: like AnkiDroid's own grade keys, the first grade press on a question shows the answer, and the second press grades it. Every row can be changed in the helper app. (In key mode the keys are 1 Again, 2 Hard, 3 Good, 4 Easy and Z Undo, AnkiDroid's default shortcuts. If Undo doesn't work in key mode, use "Copy from a controller" with your 8BitDo's undo button.)

## Setup on the phone (once)

1. Install `anki-pebble-remote-helper.apk` (allow "install unknown apps" for your file manager when Android asks).
2. Open it and tap **Open Accessibility settings**. Find **Review Remote taps** (sometimes under "Installed apps" or "Downloaded apps") and turn it on.
   - If Android says the setting is **restricted**: go to Settings > Apps > Review Remote, tap ⋮ (top right) > **Allow restricted settings**, then try again. Android does this for apps installed outside the Play Store.
3. Install `anki-pebble-remote.pbw` on the watch (open it with the Pebble app).
4. Optional: in the helper, tap **Do the Up action in 5 seconds**, switch to AnkiDroid's review screen, and check that the answer shows.
5. In AnkiDroid: Settings > Reviewing > keep screen on, so the phone stays awake on the treadmill.
6. Optional, key mode only: install **Shizuku** from Google Play, start it with "Wireless debugging" (no computer needed, but the phone must be on Wi-Fi while you start it), then tap **Allow in Shizuku** in the helper.

## How to use

Open AnkiDroid's review screen, then open Review Remote on the watch. The dot at the top turns green and says **Ready** once the helper answers. Each press briefly lights the matching label and buzzes once. A double buzz plus a red label means the phone didn't take it. Usually that means AnkiDroid's review screen isn't in front, or the button wasn't on screen (for example Undo hidden in AnkiDroid's ⋮ menu). The top line says if the helper itself isn't set up.

## Limits and things still untested

- Not yet run on a real phone: the helper app was built without Android Studio (the normal Android download site is blocked here), so the first real test may need a fix or two.
- AnkiDroid's review screen must be in front with the screen on.
- Tap mode only presses buttons that are visible. If your AnkiDroid hides Undo in the ⋮ menu, Undo won't work in tap mode: set Undo to always show in AnkiDroid's app bar buttons setting, or use key mode.
- Tap mode reads English button names. Key mode works in any language.
- Shizuku (key mode only) stops when the phone restarts. Once key mode has worked once, the helper shows a notification after every restart reminding you to start Shizuku; tap it to open Shizuku.
- The card count and timers on the watch are a best guess from the keys you press. They don't read AnkiDroid.
- Any Android phone with Android 8 or newer. Not for iPhone (AnkiDroid is Android only anyway).

## For developers

- `watchapp/`: Pebble SDK 4.44 C app, UUID `ecb6aecc-cfc9-40e4-b5a6-d8c991f3bce1`, message keys INPUT=0, STATUS=1, LABEL0..11=10..21. Platforms: basalt, diorite, emery, flint. Inputs 0-12 (12 = double tap), LABEL12=22.
- `helper/`: Java, no Gradle. `build.sh` uses javac, aapt2, retrolambda, dx, zipalign and apksigner (Ubuntu packages). It talks to the Pebble app with the PebbleKit Android 2 binder protocol (AIDL copied, Apache-2.0). Tap mode is `TapService` (AccessibilityService); key mode uses the Shizuku API (Apache-2.0, `libs/`); `Remote` picks between them. Package `com.reviewremote.helper`. The signing key is kept outside this folder.
- To build the helper: `ANDROID_JAR=<android-all 14 jar> RETROLAMBDA=<retrolambda-2.5.7.jar> KEYSTORE=<your keystore> helper/build.sh`. To build the watchapp: `cd watchapp && pebble build`.
- Background research and a survey of other Anki remotes: [`docs/`](docs/).

## Credits and licence

- Vibe-coded with [Claude](https://claude.ai) (Anthropic).
- Uses the PebbleKit Android 2 protocol (Apache-2.0) and the Shizuku API (Apache-2.0, downloaded at build time).
- Licence: GPL-3.0-or-later, see [LICENSE](LICENSE).
