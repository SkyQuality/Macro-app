#!/bin/bash
# Nieuwe release: verhoog eerst versionCode/versionName in AndroidManifest.xml.
# Gebruik: ./release.sh "Wat is er nieuw"
set -e
cd "$(dirname "$0")"
./build.sh
CODE=$(grep -o 'versionCode="[0-9]*"' AndroidManifest.xml | grep -o '[0-9]*')
NAME=$(grep -o 'versionName="[^"]*"' AndroidManifest.xml | sed 's/versionName="//;s/"//')
mkdir -p release
base64 -w 76 build/Macros.apk > release/Macros.apk.b64
python3 - "$CODE" "$NAME" "${1:-}" <<'PY'
import json, sys
code, name, notes = int(sys.argv[1]), sys.argv[2], sys.argv[3]
json.dump({"versionCode": code, "versionName": name, "notes": notes,
           "apk": "https://raw.githubusercontent.com/SkyQuality/Macro-app/main/release/Macros.apk.b64"},
          open("version.json", "w"), ensure_ascii=False, indent=2)
PY
echo "Klaar: release/Macros.apk.b64 + version.json ($NAME / $CODE). Commit en push."
