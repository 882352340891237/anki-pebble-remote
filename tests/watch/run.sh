#!/bin/sh
# Runs the watch app on this computer with a fake Pebble SDK, for each kind of screen, and compares what it
# draws and sends with expected/. Needs only a C compiler and Python. After a change that is meant:
#   sh tests/watch/run.sh --accept     (then read the difference in git)
set -e
cd "$(dirname "$0")"
ACCEPT=$1
OUT=$(mktemp -d)
trap 'rm -r "$OUT"' EXIT
python3 -c '
import json
for name, key in json.load(open("../../watchapp/package.json"))["pebble"]["messageKeys"].items():
    print("#define MESSAGE_KEY_%s %d" % (name, key))' > "$OUT/message_keys.auto.h"

# The sample screens for pictures are left out of normal builds, so see that they still compile.
printf '#define DEMO_%s\n' 'STATUS 0' 'FLASH -1' FAIL COUNTS 'PACE 20' SIMCOUNTS 'TAP "Show card"' 'START ""' 'DECKS "0\tKnots\t5"' \
  'OPEN 0' 'SEL 0' REVIEW 'CARD_Q "?"' 'CARD_A "!"' 'CARD_TAG ""' 'GLANCE_Y 0' CARDMODE FOLLOW HIDDEN 'DOT 0' 'TOAST ""' 'TEXT 1' \
  MUTED AUTOSCROLL > "$OUT/demo_shot.h"
cc -std=gnu11 -Wall -Werror -fsyntax-only -I"$OUT" -I. -DPBL_DISPLAY_WIDTH=200 ../../watchapp/src/c/demo.c
rm "$OUT/demo_shot.h"

FAILED=0
# The UUID and the message keys: the phone app and what is installed already count on them.
python3 -c '
import json
app = json.load(open("../../watchapp/package.json"))["pebble"]
print("uuid", app["uuid"])
for name, key in sorted(app["messageKeys"].items(), key=lambda item: item[1]): print(key, name)' > "$OUT/agreement.txt"
[ "$ACCEPT" != --accept ] || cp "$OUT/agreement.txt" expected/agreement.txt
diff expected/agreement.txt "$OUT/agreement.txt" && echo "ok   watch: agreement with the phone app" || FAILED=1

run() {  # name, width, height, further compiler flags
  NAME=$1 SIZE="-DPBL_DISPLAY_WIDTH=$2 -DPBL_DISPLAY_HEIGHT=$3"
  shift 3
  FLAGS="-std=gnu11 -g -Wall -Wno-return-type -Werror -fsanitize=address,undefined -fno-sanitize-recover -I$OUT -I. $SIZE $*"
  # The sanitizers stop at writes outside an array, which the watch would let pass or crash on.
  for FILE in ../../watchapp/src/c/*.c; do
    cc $FLAGS -Dmain=watch_main -c "$FILE" -o "$OUT/$NAME-$(basename "$FILE" .c).o"
  done
  cc $FLAGS -o "$OUT/$NAME" "$OUT/$NAME"-*.o fake_pebble.c scenarios.c
  for SCENARIO in $("$OUT/$NAME"); do "$OUT/$NAME" "$SCENARIO"; done > "$OUT/$NAME.txt"
  [ "$ACCEPT" != --accept ] || cp "$OUT/$NAME.txt" "expected/$NAME.txt"
  if diff -u "expected/$NAME.txt" "$OUT/$NAME.txt" > "$OUT/diff"; then echo "ok   watch: $NAME"
  else echo "FAIL watch: $NAME"; head -60 "$OUT/diff"; FAILED=1; fi
}
run emery 200 228 -DPBL_COLOR -DFAKE_TOUCH
run basalt 144 168 -DPBL_COLOR
run diorite 144 168
exit $FAILED
