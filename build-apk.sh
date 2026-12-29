#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
: "${ANDROID_JAR:?Set ANDROID_JAR to the Android 35 platform android.jar}"
: "${BUILD_TOOLS:?Set BUILD_TOOLS to the Android SDK build-tools 35.0.0 directory}"
if [[ "${1:-}" != "--unsigned" && $# -ne 0 ]]; then
  echo "Usage: bash build-apk.sh [--unsigned]" >&2
  exit 2
fi
rm -f build/ShiftHours.apk build/ShiftHours.apk.idsig
mkdir -p build/classes build/generated build/dex
rm -rf build/classes/* build/generated/* build/dex/*
sed 's/<manifest /<manifest package="com.arjun.shifthours" /' app/src/main/AndroidManifest.xml > build/AndroidManifest.xml
"$BUILD_TOOLS/aapt2" compile --dir app/src/main/res -o build/resources.zip
"$BUILD_TOOLS/aapt2" link -I "$ANDROID_JAR" --manifest build/AndroidManifest.xml --java build/generated -o build/resources.apk build/resources.zip
if command -v javac >/dev/null; then
  javac -encoding UTF-8 -source 8 -target 8 -bootclasspath "$ANDROID_JAR" -classpath "$BUILD_TOOLS/core-lambda-stubs.jar" -d build/classes $(find app/src/main/java build/generated -name '*.java')
else
  : "${ECJ_JAR:?Install JDK 17+ or provide the Eclipse Java compiler JAR}"
  java -jar "$ECJ_JAR" -8 -proc:none -bootclasspath "$ANDROID_JAR" -classpath "$BUILD_TOOLS/core-lambda-stubs.jar" -d build/classes $(find app/src/main/java build/generated -name '*.java')
fi
"$BUILD_TOOLS/d8" --release --min-api 26 --lib "$ANDROID_JAR" --output build/dex $(find build/classes -name '*.class')
cp build/resources.apk build/unsigned.apk
(cd build/dex && zip -q ../unsigned.apk classes.dex)
"$BUILD_TOOLS/zipalign" -f -p 4 build/unsigned.apk build/aligned.apk
"$BUILD_TOOLS/zipalign" -c -p 4 build/aligned.apk
if [[ "${1:-}" != "--unsigned" ]]; then
  bash scripts/sign-apk.sh
fi
