#!/bin/sh
# Checks how made-up cards are turned into speech. Needs only a JDK, as that part of the app has no Android in it.
set -e
cd "$(dirname "$0")/../.."
APP=helper/src/com/reviewremote/helper/wording
OUT=build/wording-tests
rm -rf "$OUT"
mkdir -p "$OUT"
javac -encoding UTF-8 -d "$OUT" "$APP"/*.java tests/wording/*.java
java -cp "$OUT" com.reviewremote.helper.wording.WordingTest helper/assets/words.bin helper/assets/letters.bin
java -cp "$OUT" com.reviewremote.helper.wording.RulesTest
