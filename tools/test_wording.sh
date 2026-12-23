#!/bin/sh
# Runs the wording tests on this computer. Needs only a JDK.
set -e
cd "$(dirname "$0")/.."
OUT=$(mktemp -d)
javac -encoding UTF-8 -d "$OUT" helper/src/com/reviewremote/helper/Wording.java \
    helper/src/com/reviewremote/helper/DeckTree.java tools/WordingTest.java tools/DeckTreeTest.java
java -cp "$OUT" com.reviewremote.helper.WordingTest helper/assets/words.bin helper/assets/letters.bin
rm -r "$OUT"
