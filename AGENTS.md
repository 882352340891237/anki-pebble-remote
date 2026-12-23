# Notes for AI coding tools

- Two parts that must stay in step: `watchapp/` (Pebble C app) and `helper/` (Android, plain Java, no Gradle).
- Input numbers 0-12 are shared: `watchapp/src/c/main.c` (enum IN_*) and `helper/src/com/reviewremote/helper/Inputs.java`. Message keys (INPUT=0, STATUS=1, LABEL0..12=10..22) are in `watchapp/package.json` and `WatchLink.java`.
- Phone side flow: Pebble app binds `ListenerService` (PebbleKit Android 2 protocol, hand-written) -> `Remote.deliver` -> `TapService` (accessibility, presses AnkiDroid's English buttons) or `Injector` + `InjectService` (Shizuku, real key events).
- Default controls are the owner's choice; change them in both `Inputs.defaultFor` and `DEFAULT_LABELS`.
- Helper code must stay Java 8 without lambdas in our own code (dx is used; retrolambda handles library lambdas).
- Never commit signing keys, personal names, emails or locations.
