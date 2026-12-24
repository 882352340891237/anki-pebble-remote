# Making a GitHub release

Done at the same time as a Pebble store update:

1. Make sure `CHANGELOG.md` has a section for the phone app's version (`helper/AndroidManifest.xml`) and one for the watch app's (`watchapp/package.json`), and `release/` holds the new files. One section can cover both. To see the result first: `python3 tools/release_notes.py notes.md`.
2. On github.com open the repo > **Actions** > **Make a release** > **Run workflow** > **Run workflow**.
3. About a minute later the release appears under **Releases**, with both files and the changelog notes of both versions. Its number is the higher of the two.

By hand instead: Releases > Draft a new release, tag `v` and the higher version, paste the notes, drag in both files from `release/`.
