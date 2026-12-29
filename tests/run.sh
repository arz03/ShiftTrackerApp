#!/usr/bin/env bash
# Compile only in a private test folder. The Android doubles are never packaged into the APK.
set -euo pipefail
cd "$(dirname "$0")/.."
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
if command -v javac >/dev/null; then
    compiler=(javac)
else
    compiler=(java -jar "${ECJ_JAR:?Provide Eclipse Java compiler or install a JDK}" -17 -proc:none)
fi
"${compiler[@]}" -d "$out" app/src/main/java/com/arjun/shifthours/{ShiftMath,Period,TimesheetData,GeoFenceEngine,TrackingPolicy,PointChoice,WorkplaceLookup}.java tests/*Test.java $(find tests/sim -name '*.java')
for test in ShiftMathTest PeriodTest TimesheetTest GeoFenceTest TrackingPolicyTest PointChoiceTest com.arjun.shifthours.LookupTest; do
    java -cp "$out" "$test"
done
