#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
if [[ $# -gt 1 || ( $# == 1 && "$1" != --unsigned ) ]]; then
  echo 'Usage: bash build-apk.sh [--unsigned]' >&2
  exit 2
fi
: "${BUILD_TOOLS:?Set BUILD_TOOLS to Android SDK build-tools 35.0.0}"
mkdir -p build
rm -f build/{aligned.apk,ShiftHours.apk,ShiftHours.apk.idsig}
gradle --no-daemon --console=plain :app:testDebugUnitTest :app:assembleRelease
"$BUILD_TOOLS/zipalign" -f -p 4 app/build/outputs/apk/release/app-release-unsigned.apk build/aligned.apk
"$BUILD_TOOLS/zipalign" -c -p 4 build/aligned.apk
if [[ "${1:-}" != "--unsigned" ]]; then
  bash scripts/sign-apk.sh
fi
