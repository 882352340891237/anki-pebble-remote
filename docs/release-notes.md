# Making a GitHub release

Done at the same time as a Pebble store update:

1. Raise the versions: `versionName` and `versionCode` in `helper/AndroidManifest.xml`, `version` in `watchapp/package.json`. An app that didn't change keeps its version, but the one that did needs a number above both old ones, as the release is named after the higher of the two.
2. Build: `KEYSTORE=... KS_PASS=... make`, with the key that signed the release before. Copy `helper/build/review-remote-helper.apk` to `release/hands-free-review-helper.apk` and `watchapp/build/watchapp.pbw` to `release/hands-free-review.pbw`.
3. Make sure `CHANGELOG.md` has a section for the phone app's version (`helper/AndroidManifest.xml`) and one for the watch app's (`watchapp/package.json`), and `release/` holds the new files. The section "Not released yet" gets the new version as its heading. One section can cover both. To see the result first: `python3 tools/release_notes.py notes.md`.
4. On github.com open the repo > **Actions** > **Make a release** > **Run workflow** > **Run workflow**.
5. About a minute later the release appears under **Releases**, with both files and the changelog notes of both versions. Its number is the higher of the two.

By hand instead: Releases > Draft a new release, tag `v` and the higher version, paste the notes, drag in both files from `release/`.
