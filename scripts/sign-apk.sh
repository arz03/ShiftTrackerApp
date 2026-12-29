#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
: "${BUILD_TOOLS:?Set the Android build tools directory}"
: "${SIGNING_KEYSTORE:?Set the keystore path}"
: "${SIGNING_ALIAS:=shift-hours}"
: "${SIGNING_PASSWORD:?Set the keystore password}"
export SIGNING_PASSWORD SIGNING_KEY_PASSWORD="${SIGNING_KEY_PASSWORD:-$SIGNING_PASSWORD}"
"$BUILD_TOOLS/apksigner" sign --ks "$SIGNING_KEYSTORE" --ks-key-alias "$SIGNING_ALIAS" \
  --ks-pass env:SIGNING_PASSWORD --key-pass env:SIGNING_KEY_PASSWORD \
  --out build/ShiftHours.apk build/aligned.apk
"$BUILD_TOOLS/apksigner" verify --verbose build/ShiftHours.apk
