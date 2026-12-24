#!/bin/sh
# Builds the phone app without Gradle: javac, aapt2 and dx. The result is build/review-remote-helper.apk.
#
# Needs a JDK (9 to 21) and the Ubuntu packages aapt, apksigner, zipalign and dalvik-exchange.
# Android only installs an update that is signed with the same key as the app it replaces. For a release give the
# key with KEYSTORE and KS_PASS; without them the app is signed with a throwaway key, for tests.
set -e
cd "$(dirname "$0")"
. ../tools/libraries.sh
ANDROID_JAR=$(android_jar 14)
OUT=build
rm -rf $OUT
mkdir -p $OUT/res $OUT/classes $OUT/dex

aapt2 compile --dir res -o $OUT/res/res.zip
aapt2 link -I "$ANDROID_JAR" --manifest AndroidManifest.xml -A assets -o $OUT/base.apk $OUT/res/res.zip --java $OUT/gen --auto-add-overlay

# dx reads nothing newer than Java 8, and can't rewrite lambdas for Android.
javac --release 8 -nowarn -Xlint:-options -encoding UTF-8 -cp "$ANDROID_JAR" -d $OUT/classes $(find src $OUT/gen -name '*.java')
# --min-sdk-version lets dx keep the code of default and static interface methods, as from Android 8 on.
dalvik-exchange --dex --min-sdk-version=26 --output=$OUT/dex/classes.dex $OUT/classes

cp $OUT/base.apk $OUT/unaligned.apk
(cd $OUT/dex && zip -q ../unaligned.apk classes.dex)
zipalign -f -p 4 $OUT/unaligned.apk $OUT/aligned.apk
if [ -z "$KEYSTORE" ]; then
  echo "No KEYSTORE: signing with a throwaway key. This build can't update an app from a release."
  KEYSTORE=$OUT/throwaway.jks KS_PASS=throwaway
  export KS_PASS
  keytool -genkeypair -keystore $KEYSTORE -storepass $KS_PASS -keypass $KS_PASS -alias test -keyalg RSA -validity 10000 -dname "CN=Test" 2>/dev/null
fi
apksigner sign --ks "$KEYSTORE" --ks-pass env:KS_PASS --out $OUT/review-remote-helper.apk $OUT/aligned.apk
apksigner verify $OUT/review-remote-helper.apk
echo "Built helper/$OUT/review-remote-helper.apk"
