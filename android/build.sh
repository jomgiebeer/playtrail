#!/usr/bin/env bash
# Builds playtrail.apk without Gradle: Go server as native lib + small Java WebView app.
set -euo pipefail
cd "$(dirname "$0")"
ROOT="$(pwd)/.."
export JAVA_HOME="${JAVA_HOME:-/c/Program Files/Eclipse Adoptium/jdk-17.0.21.10002-hotspot}"
export PATH="$JAVA_HOME/bin:/c/Program Files/Go/bin:$PATH"
SDK="${ANDROID_HOME:-$LOCALAPPDATA/Android/Sdk}"
BT="$SDK/build-tools/35.0.0"
JAR="$SDK/platforms/android-35/android.jar"
OUT="$(pwd)/build"
rm -rf "$OUT/apk" && mkdir -p "$OUT/apk/res/mipmap-xxxhdpi" "$OUT/apk/classes" "$OUT/apk/lib/arm64-v8a"

# 1. Go server for Android arm64 (pure Go SQLite, no cgo needed)
(cd "$ROOT/app" && GOOS=android GOARCH=arm64 CGO_ENABLED=0 \
  go build -trimpath -ldflags="-s -w" -o "$OUT/apk/lib/arm64-v8a/libplaytrail.so" ./cmd/playtrail)

# 2. Resources + manifest
cp -r res/. "$OUT/apk/res/"
cp "$ROOT/app/web/static/icons/icon-192.png" "$OUT/apk/res/mipmap-xxxhdpi/ic_launcher.png"
"$BT/aapt2.exe" compile --dir "$OUT/apk/res" -o "$OUT/apk/res.zip"
"$BT/aapt2.exe" link -I "$JAR" --manifest AndroidManifest.xml -A assets -o "$OUT/apk/base.apk" "$OUT/apk/res.zip"

# 3. Java -> dex
javac -encoding UTF-8 -source 11 -target 11 -nowarn -classpath "$JAR" -d "$OUT/apk/classes" $(find src -name '*.java')
"$BT/d8.bat" --release --min-api 29 --lib "$JAR" --output "$OUT/apk" $(find "$OUT/apk/classes" -name '*.class')

# 4. Add dex + native lib, align, sign
(cd "$OUT/apk" && jar -u -M -f base.apk classes.dex lib/arm64-v8a/libplaytrail.so)
"$BT/zipalign.exe" -f -p 4 "$OUT/apk/base.apk" "$OUT/apk/aligned.apk"
KS="$(pwd)/playtrail.keystore"
[ -f "$KS" ] || keytool -genkeypair -keystore "$KS" -alias playtrail -keyalg RSA -keysize 2048 -validity 10000 \
  -storepass playtrail -keypass playtrail -dname "CN=Playtrail local build" >/dev/null
"$BT/apksigner.bat" sign --ks "$KS" --ks-pass pass:playtrail --out "$OUT/playtrail.apk" "$OUT/apk/aligned.apk"
"$BT/apksigner.bat" verify "$OUT/playtrail.apk"
ls -la "$OUT/playtrail.apk"
