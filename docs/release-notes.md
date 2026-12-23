# Release notes for GitHub releases

How to make a release, at the same time as a Pebble store update:

1. Make sure `watchapp/package.json` has the new version, `CHANGELOG.md` has a `## <version>` section, and `release/` holds the new files.
2. On github.com open the repo > **Actions** > **Make a release** > **Run workflow** > **Run workflow**.
3. About a minute later the release appears under **Releases**, with both files and that version's changelog notes. The README's "latest release" link points to it.

By hand instead: Releases > Draft a new release, tag `v<version>`, paste the notes, drag in both files from `release/`.

## 0.4.0

**Download both files below on your Android phone:** the `.apk` is the phone app, the `.pbw` is the watch app. Setup steps are in the README.

- Every watch input is a setting, with more actions: replay audio, bury, suspend, mark and flags.
- Buzz settings per input type, and buzz strength.
- Battery saver: no backlight and no ticking timers by default.
- The remote opens on the watch with a buzz when you start a review, and goes back to the watchface when you stop or use the phone instead (each can be turned off).
