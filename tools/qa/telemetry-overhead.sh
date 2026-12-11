#!/usr/bin/env bash
# DB-P02: run the telemetry overhead probe several times on a disposable emulator.
# Prints only the probe's numeric result bundle; fails if any run is not RESULT_OK.
set -euo pipefail
out=overhead-evidence
mkdir -p "$out"
adb install android/app/build/outputs/apk/debug/app-debug.apk
adb install -t android/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell getprop ro.build.fingerprint > "$out/fingerprint.txt"
runs=${TELEMETRY_OVERHEAD_RUNS:-3}
for run in $(seq 1 "$runs"); do
  log="$out/run-$run.txt"
  timeout 600s adb shell am instrument -w -r -e probe telemetry-overhead \
    com.headswap.desk.test/com.headswap.desk.qa.CompatibilityProbe 2>&1 | tr -d '\r' | tee "$log"
  grep -q 'INSTRUMENTATION_CODE: -1' "$log"
done
echo "== summary"
grep -h 'INSTRUMENTATION_RESULT: \(BASELINE\|OFF\|ON_MEMORY\|ON_FILE\|onFileLines\|device\)=' "$out"/run-*.txt
