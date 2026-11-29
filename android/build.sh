#!/usr/bin/env bash
set -euo pipefail

if [[ $# -ne 3 ]]; then
  echo "Użycie: android/build.sh PLIK_KLUCZA ALIAS PLIK_APK" >&2
  exit 2
fi

root="$(cd "$(dirname "$0")/.." && pwd)"
tools="${ANDROID_HOME:?Ustaw ANDROID_HOME}/build-tools/35.0.0"
platform="$ANDROID_HOME/platforms/android-35/android.jar"
jdk="${JAVA_HOME:?Ustaw JAVA_HOME}/bin"
build="$(mktemp -d)"
trap 'rm -rf "$build"' EXIT

mkdir -p "$build/classes" "$build/dex" "$build/assets"
for file in index.html app.js style.css manifest.webmanifest icon-192.png icon-512.png; do
  cp "$root/dist/$file" "$build/assets/"
done

"$tools/aapt2" compile --dir "$root/android/res" -o "$build/res.zip"
"$tools/aapt2" link -I "$platform" --manifest "$root/android/AndroidManifest.xml" \
  -A "$build/assets" -o "$build/base.apk" "$build/res.zip"
"$jdk/javac" --release 11 -classpath "$platform" -d "$build/classes" \
  "$root/android/src/pl/reservationapp/MainActivity.java"
"$jdk/jar" cf "$build/classes.jar" -C "$build/classes" .
JAVA_HOME="${JAVA_HOME}" "$tools/d8" --lib "$platform" --min-api 30 \
  --output "$build/dex" "$build/classes.jar"
zip -q -j "$build/base.apk" "$build/dex/classes.dex"
"$tools/zipalign" -p -f 4 "$build/base.apk" "$build/aligned.apk"
JAVA_HOME="${JAVA_HOME}" "$tools/apksigner" sign --ks "$1" --ks-key-alias "$2" \
  --out "$3" "$build/aligned.apk"
JAVA_HOME="${JAVA_HOME}" "$tools/apksigner" verify --verbose "$3"
