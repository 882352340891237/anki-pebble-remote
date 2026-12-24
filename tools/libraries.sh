# Downloads what the phone app is built and tested with from Maven Central, once, and says where it is.
# For other scripts:  . tools/libraries.sh; android_jar 14; test_libraries tests/phone/pom.xml
#
# Android itself comes from Robolectric's copies, as Google's own SDK can't be downloaded from everywhere.
CACHE=${HANDS_FREE_CACHE:-$HOME/.cache/hands-free-review}
ANDROID_JARS=$CACHE/android
TEST_LIBRARIES=$CACHE/libraries

# Prints where the classes and resources of an Android version are.
android_jar() {
  case $1 in
    14) VERSION=14-robolectric-10818077 ;;
    16) VERSION=16-robolectric-13921718 ;;
  esac
  JAR=$ANDROID_JARS/android-all-$VERSION.jar
  if [ ! -f "$JAR" ]; then
    mkdir -p "$ANDROID_JARS"
    curl -fsSL --retry 3 --retry-all-errors -o "$JAR.part" "https://repo1.maven.org/maven2/org/robolectric/android-all/$VERSION/android-all-$VERSION.jar" || return 1
    mv "$JAR.part" "$JAR"
  fi
  echo "$JAR"
}

test_libraries() {
  [ -d "$TEST_LIBRARIES" ] || mvn -q -f "$1" dependency:copy-dependencies -DoutputDirectory="$TEST_LIBRARIES"
}
