#!/bin/bash
# Draws the README's watch pictures in the emulator: screenshots/emery-ready.png and docs/demos/*.gif.
# Needs the Pebble SDK, ImageMagick and Python. Run from anywhere: docs/pictures/watch.sh
# The screens come from watchapp/src/c/demo.h, with the clock fixed at 7:42. The cards are made up.
set -e
root=$(cd "$(dirname "$0")/../.." && pwd); tmp=$(mktemp -d); app=$tmp/app; cp -r "$root/watchapp" "$app"; cd "$app"
python3 - <<'P'
import json
d = json.load(open('package.json')); d['pebble']['targetPlatforms'] = ['emery']; json.dump(d, open('package.json', 'w'))
s = open('src/c/draw.c').read(); a = 'clock_copy_time_string(clock, sizeof(clock));'; assert s.count(a) == 1
open('src/c/draw.c', 'w').write(s.replace(a, 'strcpy(clock, "7:42");'))
P
B=$'#define DEMO_COUNTS\n#define DEMO_PACE 20\n'
F=$'#define DEMO_FOLLOW\n#define DEMO_REVIEW\n#define DEMO_CARD_TAG "French::Words"\n'
D=$'#define DEMO_DECKS "*0\\tFrench\\t60\\n1\\tWords\\t42\\n1\\tPhrases\\t18\\n0\\tCapitals\\t20\\n0\\tFirst aid\\t7\\n"\n'
shot() {  # name, switches for demo.h, flashing input
  printf '%s\n#define DEMO_STATUS 0\n#define DEMO_FLASH %s\n' "$2" "${3:--1}" > src/c/demo_shot.h
  echo "// $1" >> src/c/main.c  # the build doesn't notice a changed demo_shot.h
  pebble build > build.log 2>&1 || { cat build.log; exit 1; }
  pebble install --emulator emery --vnc > /dev/null || { sleep 2; pebble install --emulator emery --vnc > /dev/null; }
  sleep 1
  pebble screenshot --emulator emery --vnc --no-open "$tmp/$1.png" > /dev/null
}
shot main "$B"; shot good "$B" 0; shot again "$B" 1; shot undo "$B" 2
shot card "$B$F"$'#define DEMO_CARD_Q "la pomme"\n#define DEMO_CARD_A "the apple"'
shot card_on "$B$F"$'#define DEMO_CARD_Q "la pomme"\n#define DEMO_CARD_A "the apple"\n#define DEMO_TOAST "Card stays on"'
shot card_off "$B"$'#define DEMO_TOAST "Card stays off"'
shot apple "$B$F"$'#define DEMO_CARD_Q "la pomme"\n#define DEMO_CARD_A ""'
shot dog "$B$F"$'#define DEMO_CARD_Q "le chien"\n#define DEMO_CARD_A ""'
shot dog_a "$B$F"$'#define DEMO_CARD_Q "le chien"\n#define DEMO_CARD_A "the dog"'
shot decks "$D"; shot muted "$D"$'#define DEMO_MUTED'
shot open "$D"$'#define DEMO_OPEN 0'; shot words "$D"$'#define DEMO_OPEN 0\n#define DEMO_SEL 1'
gif() {  # name, then frame:hundredths of a second
  out=$root/docs/demos/$1.gif; shift; a=(); for f; do a+=(-delay "${f#*:}" "$tmp/${f%:*}.png"); done
  convert -loop 0 "${a[@]}" -filter point -resize 200% +dither -layers optimize "$out"
}
gif pick-a-deck decks:150 open:110 words:130 dog:150 dog_a:150 apple:180
gif grade-from-the-watch main:150 good:60 main:90 again:60 main:90 undo:60 main:120
gif keep-the-card-showing card:160 card_off:130 main:140 card_on:130 card:160
gif voice-on-off decks:180 muted:180
cp "$tmp/main.png" "$root/screenshots/emery-ready.png"
rm -r "$tmp"
