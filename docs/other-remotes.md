# Other Anki remotes (survey, 22 Dec 2026)

Short answer: plenty of remotes exist for **desktop Anki**, and some hardware works with AnkiDroid, but I found **no app that turns a watch into a remote for AnkiDroid with the cards staying on the phone**. Anki Pebble Remote looks like the first.

## Apps and add-ons

| Name | Remote device | Controls | How it works |
|---|---|---|---|
| [AnkiWatch](https://ankiwatch-site.pages.dev/) | Apple Watch (+ iPhone for setup) | Desktop Anki | Desktop add-on + watch app over home Wi-Fi. Buttons, tap/swipe, Double Tap gesture, wrist gestures. Closest idea to ours, but for the computer, not AnkiDroid. |
| [Anki Clicker](https://apps.apple.com/us/app/id6756890529) | iPhone | Desktop Anki | Add-on shows a QR code; the phone app is the remote. Free with ads. (An Android app of the same name exists; its page couldn't be read.) |
| [Ankimote](https://github.com/akavi1/ankimote) | Any phone browser | Desktop Anki | Add-on runs a local web page with swipe/tap controls, undo, scrolling. |
| [Couch Review](https://forums.ankiweb.net/t/couch-review-a-swipe-remote-for-reviews-in-your-phones-browser-with-a-focus-on-security/75061) | Any phone browser | Desktop Anki | New (14 Dec 2026), AGPL-3. Swipe remote with signed commands for safety. |
| [Unified Remote "Anki"](https://unifiedremote.com/remotes/glutanimate-anki) | Phone | Desktop Anki | A remote layout for the Unified Remote app. |
| [Anki-pebble](https://apps.repebble.com/anki-pebble_b0593b021ec14a9fb33207e5), [AnkiDroid-Wear](https://github.com/nbossard/AnkiDroid-Wear), [Garmanki](https://apps.garmin.com/apps/f3cb31bc-f5d9-4818-b730-4c67e98e3b7a) | Pebble / Wear OS / Garmin | AnkiDroid | Show the card **on the watch** (not a remote for the phone screen). |
| [Key Mapper](https://f-droid.org/en/packages/io.github.sds100.keymapper/) | Any button the phone sees | AnkiDroid | General Android remapping app (accessibility + Shizuku). Can turn earbud/volume buttons into keys AnkiDroid understands. |

## Hardware that works with AnkiDroid today

- **Game controllers** (8BitDo Zero 2 and similar), **Bluetooth page turners / camera shutters**, **ring remotes** and **presentation clickers**: they pair as a keyboard or gamepad, and AnkiDroid's Controls settings map the buttons. Dedicated "Anki remotes" sold online are the same idea. ([guide](https://slidetoanki.com/blog/anki-remote-clicker-guide))
- AnkiDroid does **not** support earbud/media buttons yet ([feature request](https://forums.ankiweb.net/t/recognise-earbud-controls-as-buttons-that-can-be-mapped/63810)).

## Ideas worth borrowing

- AnkiWatch's **Double Tap** and **wrist gestures** modes, with adjustable sensitivity (our wrist flick could get a sensitivity setting).
- Couch Review's **signed commands** idea isn't needed here (Pebble talks to the phone over Bluetooth, not Wi-Fi).
- Ankimote's **scroll up/down** for long cards could be a future watch input.
