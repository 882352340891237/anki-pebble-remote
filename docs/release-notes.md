# Making a GitHub release

Done at the same time as a Pebble store update:

1. Make sure `watchapp/package.json` has the new version, `CHANGELOG.md` has a `## <version>` section, and `release/` holds the new files.
2. On github.com open the repo > **Actions** > **Make a release** > **Run workflow** > **Run workflow**.
3. About a minute later the release appears under **Releases**, with both files and that version's changelog notes. The README's "latest release" link points to it.

By hand instead: Releases > Draft a new release, tag `v<version>`, paste the notes, drag in both files from `release/`.
