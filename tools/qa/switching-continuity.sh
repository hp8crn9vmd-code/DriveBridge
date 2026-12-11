#!/usr/bin/env bash
# DB-P03 step 4: five-app switching continuity probe on a disposable emulator (B03 scope).
set -euo pipefail
out=continuity-evidence
mkdir -p "$out"
collect() {
  adb logcat -d -b crash > "$out/crash.txt" || true
  adb shell dumpsys activity activities > "$out/activities.txt" || true
}
trap collect EXIT
adb shell getprop ro.build.version.sdk | tr -d '\r' | tee "$out/api.txt"
adb install android/app/build/outputs/apk/debug/app-debug.apk
adb install -t android/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
adb shell getprop ro.build.fingerprint > "$out/fingerprint.txt"
runs=${CONTINUITY_RUNS:-2}
for run in $(seq 1 "$runs"); do
  log="$out/run-$run.txt"
  timeout 600s adb shell am instrument -w -r -e probe switching-continuity \
    com.headswap.desk.test/com.headswap.desk.qa.CompatibilityProbe 2>&1 | tr -d '\r' | tee "$log"
  grep -q 'INSTRUMENTATION_CODE: -1' "$log"
  grep -q 'mediaContinuedEverySwitch=true' "$log"
  grep -q 'steadyTaskKeptEverySwitch=true' "$log"
  adb shell am force-stop com.headswap.desk.test || true
done
