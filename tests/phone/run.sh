#!/bin/sh
# Runs the phone app on this computer with Robolectric, next to a made-up AnkiDroid, watch and voice, and compares
# what it does with expected/. Needs a JDK (17 or newer), Maven and aapt2. After a change that is meant:
#   ACCEPT=1 sh tests/phone/run.sh     (then read the difference in git)
# Some of the tests only: sh tests/phone/run.sh ScreensTest ...
set -e
cd "$(dirname "$0")"
. ../../tools/libraries.sh
ANDROID_JAR=$(android_jar 14)
# Robolectric's own code refers to classes that are newer than the Android it runs.
ANDROID_JAR_16=$(android_jar 16)
test_libraries pom.xml
HELPER=$PWD/../../helper
OUT=${OUT:-$PWD/../../build/phone-tests}
rm -rf "$OUT"
mkdir -p "$OUT/classes/com/android/tools" "$OUT/gen"

aapt2 compile --dir "$HELPER/res" -o "$OUT/res.zip"
aapt2 link -I "$ANDROID_JAR" --manifest "$HELPER/AndroidManifest.xml" -A "$HELPER/assets" -o "$OUT/app.apk" "$OUT/res.zip" \
  --java "$OUT/gen" --auto-add-overlay
cat > "$OUT/classes/com/android/tools/test_config.properties" <<PROPERTIES
android_resource_apk=$OUT/app.apk
android_merged_manifest=$HELPER/AndroidManifest.xml
android_merged_assets=$HELPER/assets
android_custom_package=com.reviewremote.helper
PROPERTIES
javac -nowarn -g -encoding UTF-8 -Xlint:none -cp "$ANDROID_JAR:$TEST_LIBRARIES/*" -d "$OUT/classes" \
  $(find "$HELPER/src" "$OUT/gen" stubs java -name '*.java') 2>&1 | grep -v -e '^Note:' -e '^Picked up' || true

[ $# -gt 0 ] || set -- ReviewOnScreenTest ReviewByEarTest ScreensTest UpgradeTest CopyAndPasteTest
OPEN=""
for PACKAGE in java.lang java.lang.reflect java.io java.net java.nio java.util jdk.internal.access; do
  OPEN="$OPEN --add-opens=java.base/$PACKAGE=ALL-UNNAMED"
done
# Each in a process of its own, at the same time.
for TEST in "$@"; do
  { java $OPEN -Drobolectric.offline=true -Drobolectric.dependency.dir="$ANDROID_JARS" -Drobolectric.usePreinstrumentedJars=false \
      -Dexpected="$PWD/expected" -Dactual="$OUT/actual" -Dpictures="$OUT/pictures" -Dpackage.json="$PWD/../../watchapp/package.json" \
      -cp "$OUT/classes:$TEST_LIBRARIES/*:$ANDROID_JAR_16" org.junit.runner.JUnitCore "com.reviewremote.tests.$TEST" \
      > "$OUT/$TEST.log" 2>&1 && echo ok > "$OUT/$TEST.ok" || true; } &
done
wait
FAILED=0
for TEST in "$@"; do
  if [ -f "$OUT/$TEST.ok" ]; then echo "ok   phone: $TEST"
  else echo "FAIL phone: $TEST"; grep -v -e '^	at ' -e '^Picked up' "$OUT/$TEST.log" | cut -c1-300 | head -60; FAILED=1; fi
done
# What came out different, so that the log of a run elsewhere says it too.
[ $FAILED = 0 ] || (cd "$OUT/actual" && find . -name '*.txt') | while read -r FILE; do
  diff -u "expected/$FILE" "$OUT/actual/$FILE" | cut -c1-300 | head -40
done
exit $FAILED
