#!/usr/bin/env bash
# Provision the same SDK for builds and release verification on GitHub-hosted Linux.
set -euo pipefail
export JAVA_HOME="${JAVA_HOME_17_X64:?JDK 17 required}"
export PATH="$JAVA_HOME/bin:$PATH"
platform="${ANDROID_HOME:?Android SDK required}/platforms/android-35/android.jar"
tools="$ANDROID_HOME/build-tools/35.0.0"
if [[ ! -f "$platform" || ! -x "$tools/apksigner" ]]; then
  sdkmanager 'platforms;android-35' 'build-tools;35.0.0'
fi
test -f "$platform"
test -x "$tools/apksigner"
echo "$JAVA_HOME/bin" >> "$GITHUB_PATH"
printf 'JAVA_HOME=%s\nANDROID_JAR=%s\nBUILD_TOOLS=%s\n' "$JAVA_HOME" "$platform" "$tools" >> "$GITHUB_ENV"
