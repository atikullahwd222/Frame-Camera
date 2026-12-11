#!/usr/bin/env bash
# Linux build of FrameCamera.apk (mirror of build.command for macOS)
set -euo pipefail
cd "$(dirname "$(readlink -f "$0")")"
sdk="${ANDROID_HOME:-/opt/android-sdk}"
bt="$sdk/build-tools/35.0.0"
jarfile="$sdk/platforms/android-35/android.jar"
tmp=$(mktemp -d); trap "rm -rf $tmp" EXIT
mkdir "$tmp/classes" "$tmp/dex"
javac --release 8 -classpath "$jarfile" -d "$tmp/classes" src/personal/framecamera/*.java
jar cf "$tmp/classes.jar" -C "$tmp/classes" .
"$bt/d8" --lib "$jarfile" --min-api 28 --output "$tmp/dex" "$tmp/classes.jar"
"$bt/aapt2" compile --dir res -o "$tmp/res.zip"
"$bt/aapt2" link -I "$jarfile" --manifest AndroidManifest.xml "$tmp/res.zip" -o "$tmp/package.apk"
(cd "$tmp/dex" && zip -q "$tmp/package.apk" classes.dex)
"$bt/zipalign" -f 4 "$tmp/package.apk" "$tmp/aligned.apk"
keystore="${FC_KEYSTORE:-$HOME/.android/framecamera-debug.keystore}"
if [[ ! -f "$keystore" ]]; then
  mkdir -p "$(dirname "$keystore")"
  keytool -genkeypair -keystore "$keystore" -storepass android -keypass android -alias framecamera -keyalg RSA -validity 3650 -dname "CN=Local Frame Camera"
fi
"$bt/apksigner" sign --ks "$keystore" --ks-pass pass:android --out "$tmp/FrameCamera.apk" "$tmp/aligned.apk"
"$bt/apksigner" verify "$tmp/FrameCamera.apk"
mkdir -p build && cp "$tmp/FrameCamera.apk" build/FrameCamera.apk
echo "OK -> $(pwd)/build/FrameCamera.apk"
