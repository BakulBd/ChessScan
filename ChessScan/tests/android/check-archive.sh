#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
# Use a dedicated test emulator and the app's compiled classes.
serial="${1:?Pass a test emulator serial, e.g. emulator-5554}"
[[ $serial == emulator-* ]] || { echo 'Use a disposable emulator.'; exit 1; }
BT="${BUILD_TOOLS:-$ANDROID_HOME/build-tools/36.0.0}"
JAR="${ANDROID_JAR:-$ANDROID_HOME/platforms/android-37.0/android.jar}"
dest=build/archive-check
mkdir -p "$dest/classes" "$dest/dex"
cat >"$dest/AndroidManifest.xml" <<'MANIFEST'
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="app.chessscan.archivefixture">
    <uses-sdk android:minSdkVersion="29" android:targetSdkVersion="36"/>
    <application android:allowBackup="false"/>
    <instrumentation android:name="app.boardlight.ArchiveTest" android:targetPackage="app.chessscan.archivefixture"/>
</manifest>
MANIFEST
"$BT/aapt2" link -o "$dest/test.apk" --manifest "$dest/AndroidManifest.xml" -I "$JAR"
java -m jdk.compiler/com.sun.tools.javac.Main -source 8 -target 8 -Xlint:-options -bootclasspath "$JAR" -classpath "build/apk/input.jar:$BT/core-lambda-stubs.jar" -d "$dest/classes" tests/android/ArchiveTest.java
(cd "$dest/classes" && zip -qr -0 ../test.jar app/)
java -Xmx350m -cp build/apk/r8.jar com.android.tools.r8.D8 --min-api 29 --lib "$JAR" --output "$dest/dex" "$dest/test.jar" build/apk/input.jar
(cd "$dest/dex" && zip -q ../test.apk classes.dex)
if [ ! -e "$dest/debug.jks" ]; then
    keytool -genkeypair -keystore "$dest/debug.jks" -storepass android -keypass android -alias fixture -keyalg RSA -validity 365 -dname "CN=ChessScan Test"
fi
"$BT/apksigner" sign --ks "$dest/debug.jks" --ks-pass pass:android "$dest/test.apk"
device(){ "$ANDROID_HOME/platform-tools/adb" -s "$serial" "$@"; }
device install --no-incremental -r "$dest/test.apk"
device shell am instrument -w app.chessscan.archivefixture/app.boardlight.ArchiveTest | tee "$dest/report.txt"
grep -q 'status=PASS' "$dest/report.txt"
