#!/bin/bash
# Nieuwe release: verhoog eerst versionCode/versionName in AndroidManifest.xml.
# Gebruik: ./release.sh "Wat is er nieuw"
set -e
cd "$(dirname "$0")"
./build.sh
CODE=$(grep -o 'versionCode="[0-9]*"' AndroidManifest.xml | grep -o '[0-9]*')
NAME=$(grep -o 'versionName="[^"]*"' AndroidManifest.xml | sed 's/versionName="//;s/"//')
mkdir -p release
rm -f release/apk.part*.b64
base64 -w 76 build/Macros.apk | split -l 210 -d -a 1 --additional-suffix=.b64 - release/apk.part
python3 - "$CODE" "$NAME" "${1:-}" <<'PY'
import json, sys, glob
code, name, notes = int(sys.argv[1]), sys.argv[2], sys.argv[3]
base = "https://raw.githubusercontent.com/SkyQuality/Macro-app/main/"
parts = [base + p for p in sorted(glob.glob("release/apk.part*.b64"))]
json.dump({"versionCode": code, "versionName": name, "notes": notes,
           "apk": base + "release/apk.part0.b64", "parts": parts},
          open("version.json", "w"), ensure_ascii=False, indent=2)
PY
echo "Klaar: release/apk.part*.b64 + version.json ($NAME / $CODE). Commit en push."
