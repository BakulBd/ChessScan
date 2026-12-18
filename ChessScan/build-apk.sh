#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
BT="${BUILD_TOOLS:-${ANDROID_HOME:-}/build-tools/36.0.0}"
JAR="${ANDROID_JAR:-${ANDROID_HOME:-}/platforms/android-37.0/android.jar}"
BASE=app/src/main
RELEASE="$PWD/build/apk"
OUT="$RELEASE"
VERSION="$(python3 publishing/release.py)"
python3 tests/check-overlay.py
NAME="ChessScan-Move-Analyzer-$VERSION"
test -f "$JAR" || { echo 'Set ANDROID_HOME or ANDROID_JAR to an API 36 or newer SDK.'; exit 1; }
test -f "$BASE/assets/nn-1a298aa575a0.nnue" || python3 fetch-model.py
test -f "$BASE/jniLibs/arm64-v8a/libstockfish.so" || ./build-engines.sh
mkdir -p "$OUT" "$OUT/gen" "$RELEASE/key"
rm -rf "$OUT/classes" "$OUT/dex"
mkdir "$OUT/classes" "$OUT/dex"
rm -f "$OUT/input.jar"
R8_JAR="${R8_JAR:-$RELEASE/r8.jar}"
if [[ ! -s "$R8_JAR" ]]; then
    curl -fsSL --retry 1 https://dl.google.com/dl/android/maven2/com/android/tools/r8/8.5.35/r8-8.5.35.jar -o "$R8_JAR"
fi
echo "4733945987ee0a840fafc34080b135259e01678412e07212b23f706334290294  $R8_JAR" | sha256sum -c -
bash build-source.sh "$VERSION"
MANIFEST="$BASE/AndroidManifest.xml"
sources=( "$BASE"/java/app/boardlight/*.java )
"$BT/aapt2" compile --dir "$BASE/res" -o "$OUT/res.zip"
"$BT/aapt2" link -o "$OUT/base.apk" --manifest "$MANIFEST" -I "$JAR" --java "$OUT/gen" "$OUT/res.zip"
java -m jdk.compiler/com.sun.tools.javac.Main -encoding UTF-8 -source 8 -target 8 -Xlint:-options -bootclasspath "$JAR" -classpath "$BT/core-lambda-stubs.jar" -d "$OUT/classes" "$OUT/gen/app/boardlight/R.java" "${sources[@]}"
(cd "$OUT/classes"; zip -q -r -0 "$OUT/input.jar" .)
java -cp "$R8_JAR" com.android.tools.r8.D8 --min-api 29 --release --lib "$JAR" --output "$OUT/dex" "$OUT/input.jar"
(cd "$OUT/dex"; zip -q "$OUT/base.apk" classes*.dex)
python3 - "$OUT/base.apk" "$RELEASE/ChessScan-Source-$VERSION.zip" <<'PY'
import sys,zipfile,pathlib
root=pathlib.Path("app/src/main/jniLibs")
with zipfile.ZipFile(sys.argv[1],"a",compression=zipfile.ZIP_DEFLATED) as z:
    z.write(sys.argv[2], "assets/source.zip",compress_type=zipfile.ZIP_STORED)
    for path in sorted((root.parent/"assets").glob("*")):
        z.write(path, "assets/"+path.name,compresslevel=9)
    for path in sorted(root.glob("*/libstockfish.so")):
        z.write(path, "lib/"+str(path.relative_to(root)),compresslevel=9)
PY
"$BT/zipalign" -f 4 "$OUT/base.apk" "$OUT/aligned.apk"
KEYSTORE="${KEYSTORE:-$RELEASE/key/local.p12}"
if [ -z "${KS_PASS:-}" ]; then
    if [ ! -e "$RELEASE/key/password" ]; then
        (umask 077; openssl rand -hex 24 > "$RELEASE/key/password")
    fi
    export KS_PASS="$(cat "$RELEASE/key/password")"
fi
if [ ! -e "$KEYSTORE" ]; then
    if [[ "$KEYSTORE" != "$RELEASE/key/local.p12" ]]; then echo "Supplied keystore missing" >&2; exit 1; fi
    keytool -genkeypair -keystore "$KEYSTORE" -storetype PKCS12 -storepass:env KS_PASS -alias boardlight -keyalg RSA -keysize 3072 -validity 7500 -dname "CN=Boardlight Local Build"
fi
"$BT/apksigner" sign --ks "$KEYSTORE" --ks-key-alias "${KEY_ALIAS:-boardlight}" --ks-pass env:KS_PASS --v4-signing-enabled false --out "$RELEASE/$NAME.apk" "$OUT/aligned.apk"
"$BT/apksigner" verify --verbose "$RELEASE/$NAME.apk"
"$BT/zipalign" -c 4 "$RELEASE/$NAME.apk"
sha256sum "$RELEASE/$NAME.apk"
if [[ "${BUILD_BUNDLE:-0}" == 1 ]]; then
    BUNDLETOOL="${BUNDLETOOL:-$PWD/build/bundletool.jar}"
    if [[ ! -s "$BUNDLETOOL" ]]; then
        curl -fsSL --retry 2 https://github.com/google/bundletool/releases/download/1.18.3/bundletool-all-1.18.3.jar -o "$BUNDLETOOL"
    fi
    echo "a099cfa1543f55593bc2ed16a70a7c67fe54b1747bb7301f37fdfd6d91028e29  $BUNDLETOOL" | sha256sum -c -
    "$BT/aapt2" link --proto-format -o "$OUT/module.apk" --manifest "$MANIFEST" -I "$JAR" "$OUT/res.zip"
    python3 - "$OUT" <<'PY'
from pathlib import Path
import sys,zipfile
root=Path(sys.argv[1])
with zipfile.ZipFile(root/'base.zip','w',zipfile.ZIP_STORED) as z:
    with zipfile.ZipFile(root/'module.apk') as proto:
        for path in proto.namelist():
            z.writestr('manifest/'+path if path=='AndroidManifest.xml' else path,proto.read(path))
    with zipfile.ZipFile(root/'base.apk') as apk:
        for path in apk.namelist():
            if path.startswith(('assets/','lib/')): z.writestr(path,apk.read(path))
            if path.endswith('.dex'): z.writestr('dex/'+path,apk.read(path))
PY
    # Stockfish is launched as a separate executable from nativeLibraryDir.
    echo '{"optimizations":{"uncompressNativeLibraries":{"enabled":false}}}' > "$OUT/config.json"
    java -jar "$BUNDLETOOL" build-bundle --modules="$OUT/base.zip" --config="$OUT/config.json" --output="$OUT/unsigned.aab" --overwrite
    jarsigner -keystore "$KEYSTORE" -storepass:env KS_PASS -signedjar "$RELEASE/$NAME.aab" "$OUT/unsigned.aab" "${KEY_ALIAS:-boardlight}"
    jarsigner -verify "$RELEASE/$NAME.aab"
    java -jar "$BUNDLETOOL" validate --bundle="$RELEASE/$NAME.aab"
    sha256sum "$RELEASE/$NAME.aab"
fi
