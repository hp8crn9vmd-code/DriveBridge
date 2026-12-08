#!/usr/bin/env bash
# Disposable emulator only. The pinned probe sets and removes its own temporary credential.
set -euo pipefail
out=latency-evidence
mkdir -p "$out"
test "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" = 37
adb shell getprop ro.build.fingerprint > "$out/build-fingerprint.txt"
adb shell getprop ro.hardware > "$out/hardware.txt"
adb install android/app/build/outputs/apk/debug/app-debug.apk
adb install -t android/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
rc=0
timeout 360s adb shell am instrument -w -r -e probe vdm-latency com.headswap.desk.test/com.headswap.desk.qa.CompatibilityProbe > "$out/instrumentation.txt" 2>&1 || rc=1
cat "$out/instrumentation.txt"
# Preserve partial observations even if the existing instrumentation rejects a platform gate.
if adb shell run-as com.headswap.desk test -f files/qa-vdm-latency.json; then
  adb exec-out run-as com.headswap.desk cat files/qa-vdm-latency.json > "$out/windows.json"
fi
grep -Eq '^INSTRUMENTATION_CODE: -1[[:space:]]*$' "$out/instrumentation.txt" || rc=1
grep -Fq 'threeMinutesSecureLockedRawInputCompleted=true' "$out/instrumentation.txt" || rc=1
if grep -Eq '^INSTRUMENTATION_(RESULT: (error|cleanupError|shortMsg)=|FAILED|ABORTED)' "$out/instrumentation.txt"; then rc=1; fi
test "$rc" -eq 0
python3 tools/qa/db-p02-latency-summary.py "$out/windows.json" "$out/summary.json"
