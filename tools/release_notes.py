#!/usr/bin/env python3
"""Name, tag and notes for a GitHub release, for .github/workflows/release.yml.

The phone app and the watch app have their own version numbers, and either can be the newer one. The
release takes the higher number, and its notes hold the CHANGELOG section of each app's version.

  python3 tools/release_notes.py notes.md    writes the notes, and prints "tag=..." and "title=..."
"""
import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
README = "https://github.com/882352340891237/hands-free-review-for-ankidroid#download"
INTRO = """**Download both files below on your Android phone.** The `.apk` is the phone app ({phone}) and the \
`.pbw` is the watch app ({watch}), which is also on the \
[Pebble app store](https://apps.repebble.com/d6c93502fff745dbb340d465). The two have their own version numbers. \
Setup steps are in the [README]({readme}).
"""


def version_key(version):
    """0.9.0 comes before 0.10.0, which comparing the text gets wrong."""
    return [int(part) for part in version.split(".")]


def changelog_section(changelog, version):
    """The section with this version in its heading, which can name two: "## 0.26.3 / 0.27.1 (date)"."""
    for section in re.split(r"^(?=## )", changelog, flags=re.MULTILINE):
        heading = section.split("\n", 1)[0]
        if heading.startswith("## ") and version in re.findall(r"\d+(?:\.\d+)+", heading):
            return section.strip()
    raise SystemExit(f"CHANGELOG.md has no section for {version}")


def release(root):
    watch = json.loads((root / "watchapp/package.json").read_text())["version"]
    manifest = (root / "helper/AndroidManifest.xml").read_text()
    phone = re.search(r'android:versionName="([^"]+)"', manifest).group(1)
    changelog = (root / "CHANGELOG.md").read_text()
    newest_first = sorted({phone, watch}, key=version_key, reverse=True)
    sections = [changelog_section(changelog, version) for version in newest_first]
    sections = list(dict.fromkeys(sections))  # one section can cover both versions
    title = f"Hands-free Review for AnkiDroid: phone app {phone}, watch app {watch}"
    notes = "\n\n".join([INTRO.format(phone=phone, watch=watch, readme=README).strip()] + sections) + "\n"
    return f"v{newest_first[0]}", title, notes


if __name__ == "__main__":
    tag, title, notes = release(ROOT)
    Path(sys.argv[1]).write_text(notes)
    print(f"tag={tag}\ntitle={title}")
