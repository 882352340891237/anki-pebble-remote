#!/bin/sh
# Checks how made-up cards are turned into speech. Needs only a JDK, as that part of the app has no Android in it.
set -e
cd "$(dirname "$0")/../.."
APP=helper/src/com/reviewremote/helper
OUT=build/wording-tests
rm -rf "$OUT"
mkdir -p "$OUT"
javac -encoding UTF-8 -d "$OUT" "$APP/Wording.java" "$APP/Rule.java" "$APP/PastedText.java" "$APP/CardSample.java" "$APP/DeckTree.java" \
  tests/wording/*.java
java -cp "$OUT" com.reviewremote.helper.WordingTest helper/assets/words.bin helper/assets/letters.bin
java -cp "$OUT" com.reviewremote.helper.RulesTest
