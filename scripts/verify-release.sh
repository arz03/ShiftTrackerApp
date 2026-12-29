#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
apk=build/ShiftHours.apk
"$BUILD_TOOLS/zipalign" -c -p 4 "$apk"
certs=$("$BUILD_TOOLS/apksigner" verify --print-certs "$apk")
digest=$(sed -n 's/^Signer #1 certificate SHA-256 digest: //p' <<< "$certs")
[[ "$digest" == "1c4daba77993e50b7e92818d266a62355013fe7719a374474ec5d48031680275" ]] || {
  echo "Unexpected signing certificate. Publishing stopped." >&2
  exit 1
}
badging=$("$BUILD_TOOLS/aapt" dump badging "$apk")
grep -Fq "package: name='com.arjun.shifthours' versionCode='$VERSION_CODE' versionName='$VERSION_NAME'" <<< "$badging"
(cd build && sha256sum ShiftHours.apk > ShiftHours.apk.sha256)
