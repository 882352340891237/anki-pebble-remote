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

FAILED=0
run() {  # name, width, height, further compiler flags
  NAME=$1 SIZE="-DPBL_DISPLAY_WIDTH=$2 -DPBL_DISPLAY_HEIGHT=$3"
  shift 3
  FLAGS="-std=gnu11 -g -Wall -Wno-unused-function -Wno-format-truncation -Wno-return-type -fsanitize=address,undefined -fno-sanitize-recover -I$OUT -I. $SIZE $*"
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
