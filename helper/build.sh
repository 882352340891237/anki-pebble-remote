#!/bin/sh
# Builds the Hands-free Review phone app APK without Gradle (plain javac + aapt2 + dx).
# Needs: a JDK (javac) plus Java 8's rt.jar for java.* classes, Ubuntu packages aapt apksigner zipalign dalvik-exchange,
# and an android.jar with framework resources in $ANDROID_JAR (Robolectric's android-all 14 works).
set -e
cd "$(dirname "$0")"
: "${ANDROID_JAR:?set ANDROID_JAR to an android.jar}"
: "${KEYSTORE:?set KEYSTORE to the signing keystore}"
: "${KS_PASS:?set KS_PASS to the keystore password}"
BT=/usr/lib/android-sdk/build-tools/debian
OUT=build
rm -rf $OUT && mkdir -p $OUT/res $OUT/classes $OUT/dex

aapt2 compile --dir res -o $OUT/res/res.zip
aapt2 link -I "$ANDROID_JAR" --manifest AndroidManifest.xml -A assets -o $OUT/base.apk $OUT/res/res.zip --java $OUT/gen --auto-add-overlay

javac -nowarn -source 8 -target 8 -encoding UTF-8 -bootclasspath "$ANDROID_JAR:${JAVA8_RT:-/usr/lib/jvm/java-8-openjdk-amd64/jre/lib/rt.jar}" \
  -d $OUT/classes $(find src $OUT/gen -name '*.java')
$BT/dx --dex --min-sdk-version=26 --output=$OUT/dex/classes.dex $OUT/classes 2>/dev/null || \
  dalvik-exchange --dex --min-sdk-version=26 --output=$OUT/dex/classes.dex $OUT/classes

cp $OUT/base.apk $OUT/unaligned.apk
(cd $OUT/dex && zip -q ../unaligned.apk classes.dex)
zipalign -f -p 4 $OUT/unaligned.apk $OUT/aligned.apk
apksigner sign --ks "$KEYSTORE" --ks-pass env:KS_PASS --out $OUT/review-remote-helper.apk $OUT/aligned.apk
apksigner verify $OUT/review-remote-helper.apk && echo "Built $OUT/review-remote-helper.apk"
