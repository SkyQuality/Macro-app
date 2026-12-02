#!/bin/bash
# Bouwt Macros.apk zonder Gradle: aapt + javac + dx + apksigner.
set -e
cd "$(dirname "$0")"
SDK=/home/claude/sdk
JAR=$SDK/android.jar
rm -rf build && mkdir -p build/gen build/classes

aapt package -f -m -J build/gen -M AndroidManifest.xml -S res -I "$JAR" \
  --min-sdk-version 26 --target-sdk-version 28 -F build/app.unaligned.apk

javac -nowarn -source 8 -target 8 -encoding UTF-8 -bootclasspath "$JAR" \
  -d build/classes $(find src build/gen -name '*.java') 2>&1 | grep -v "^warning\|bootstrap\|^Note:\|^1 warning\|^[0-9]* warnings" || true
test -f build/classes/nl/macro/MainActivity.class

dalvik-exchange --dex --min-sdk-version=26 --output=build/classes.dex build/classes
(cd build && aapt add app.unaligned.apk classes.dex >/dev/null)

zipalign -f 4 build/app.unaligned.apk build/app.aligned.apk
if [ ! -f keystore.jks ]; then
  keytool -genkeypair -keystore keystore.jks -storepass macro123 -keypass macro123 -alias macro \
    -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Macro, O=Terry, C=NL" 2>/dev/null
fi
apksigner sign --ks keystore.jks --ks-pass pass:macro123 --key-pass pass:macro123 \
  --out build/Macros.apk build/app.aligned.apk
apksigner verify build/Macros.apk && echo "OK: build/Macros.apk"
