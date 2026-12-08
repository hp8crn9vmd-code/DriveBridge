#!/usr/bin/env bash
# Disposable API34 repeatability audit: no retry hides a failed raw route creation.
set -euo pipefail
test "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" = "$1"
adb shell getprop ro.build.fingerprint > matrix-evidence/fingerprint.txt
adb install matrix-apks/host.apk
adb install -t matrix-apks/test.apk
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
report=matrix-evidence/audio-repeat.txt
rc=0
timeout -k 5s 180s adb shell am instrument -w -r -e probe audio-repeat com.headswap.desk.test/com.headswap.desk.qa.CompatibilityProbe > "$report" 2>&1 || rc=1
cat "$report"
grep -Eq '^INSTRUMENTATION_CODE: -1[[:space:]]*$' "$report" || rc=1
grep -Fq 'INSTRUMENTATION_RESULT: audioRouteTrials=20' "$report" || rc=1
grep -Fq 'INSTRUMENTATION_RESULT: audioRoutePassed=20' "$report" || rc=1
grep -Fq 'INSTRUMENTATION_RESULT: audioRouteFailed=0' "$report" || rc=1
for cycle in 1 2 3 4 5; do
  for usage in 1 4 12 16; do
    grep -Fq "INSTRUMENTATION_RESULT: cycle_${cycle}_usage_${usage}=PASS" "$report" || rc=1
  done
done
if grep -Eq '^INSTRUMENTATION_(RESULT: (error|cleanupError|shortMsg)=|FAILED|ABORTED)' "$report"; then rc=1; fi
test "$rc" -eq 0
