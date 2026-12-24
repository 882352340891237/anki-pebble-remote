#!/bin/sh
# Runs the wording tests on this computer. Needs only a JDK.
set -e
cd "$(dirname "$0")/.."
OUT=$(mktemp -d)
javac -encoding UTF-8 -d "$OUT" helper/src/com/reviewremote/helper/Wording.java \
    helper/src/com/reviewremote/helper/Rule.java helper/src/com/reviewremote/helper/PastedText.java \
    helper/src/com/reviewremote/helper/CardSample.java helper/src/com/reviewremote/helper/DeckTree.java \
    tools/WordingTest.java tools/RulesTest.java tools/DeckTreeTest.java
java -cp "$OUT" com.reviewremote.helper.WordingTest helper/assets/words.bin helper/assets/letters.bin
java -cp "$OUT" com.reviewremote.helper.RulesTest
rm -r "$OUT"
