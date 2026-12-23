#!/bin/sh
# Tests how the watch app sends presses, on this computer. Needs only a C compiler.
set -e
cd "$(dirname "$0")/.."
OUT=$(mktemp -d)
cc -std=gnu11 -Itools/watch_test -o "$OUT/t" tools/watch_test/link_test.c
"$OUT/t"
rm -r "$OUT"
