#!/bin/sh
# Builds the Review Remote helper APK without Gradle (plain javac + aapt2 + dx).
# Needs: JDK 8 and 21, Ubuntu packages aapt apksigner zipalign dalvik-exchange,
# and an android.jar with framework resources in $ANDROID_JAR (Robolectric's android-all 14 works).
# libs/ holds the Shizuku API jars (Apache-2.0, from Maven Central dev.rikka.shizuku 13.1.5).
set -e
cd "$(dirname "$0")"
: "${ANDROID_JAR:?set ANDROID_JAR to an android.jar}"
: "${RETROLAMBDA:?set RETROLAMBDA to retrolambda-2.5.7.jar}"
: "${KEYSTORE:?set KEYSTORE to the signing keystore}"
JAVA8=${JAVA8:-/usr/lib/jvm/java-8-openjdk-amd64/bin/java}
BT=/usr/lib/android-sdk/build-tools/debian
OUT=build
rm -rf $OUT && mkdir -p $OUT/res $OUT/classes $OUT/desugared $OUT/dex

# Shizuku API jars (Apache-2.0) come from Maven Central; they are not kept in git.
mkdir -p libs
for a in api provider aidl shared; do
  [ -f libs/shz-$a.jar ] && continue
  curl -sfL -o /tmp/shz-$a.aar https://repo1.maven.org/maven2/dev/rikka/shizuku/$a/13.1.5/$a-13.1.5.aar
  unzip -p /tmp/shz-$a.aar classes.jar > libs/shz-$a.jar
done

aapt2 compile --dir res -o $OUT/res/res.zip
aapt2 link -I "$ANDROID_JAR" --manifest AndroidManifest.xml -o $OUT/base.apk $OUT/res/res.zip --java $OUT/gen --auto-add-overlay

CP=$(ls libs/*.jar | tr '\n' ':')
javac -nowarn -source 8 -target 8 -encoding UTF-8 -bootclasspath "$ANDROID_JAR:${JAVA8_RT:-/usr/lib/jvm/java-8-openjdk-amd64/jre/lib/rt.jar}" -cp "$CP" \
  -d $OUT/classes $(find src $OUT/gen -name '*.java')
# Unpack the libraries next to our classes, then turn Java 8 lambdas into plain classes (dx can't).
for j in libs/*.jar; do (cd $OUT/classes && unzip -oq "../../$j" '*.class'); done
$JAVA8 -Dretrolambda.inputDir=$OUT/classes -Dretrolambda.outputDir=$OUT/desugared \
  -Dretrolambda.classpath="${OLD_ANDROID_JAR:-/usr/lib/android-sdk/platforms/android-23/android.jar}:$OUT/classes" -Dretrolambda.defaultMethods=true \
  -jar "$RETROLAMBDA" >/dev/null
$BT/dx --dex --min-sdk-version=26 --output=$OUT/dex/classes.dex $OUT/desugared 2>/dev/null || \
  dalvik-exchange --dex --min-sdk-version=26 --output=$OUT/dex/classes.dex $OUT/desugared

cp $OUT/base.apk $OUT/unaligned.apk
(cd $OUT/dex && zip -q ../unaligned.apk classes.dex)
zipalign -f -p 4 $OUT/unaligned.apk $OUT/aligned.apk
apksigner sign --ks "$KEYSTORE" --ks-pass env:KS_PASS --out $OUT/review-remote-helper.apk $OUT/aligned.apk
apksigner verify $OUT/review-remote-helper.apk && echo "Built $OUT/review-remote-helper.apk"
