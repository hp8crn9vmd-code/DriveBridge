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
# Sample only disposable emulator display/group topology while the probe is active.
# No credential, input contents or raw application logs are collected.
sample_display_groups() {
  while true; do
    printf '\n--- %s ---\n' "$(date -u +%FT%TZ)"
    timeout -k 2s 5s adb shell dumpsys display 2>/dev/null |
      grep -Ei 'Display Groups|DisplayGroup|displayGroupId|mGroupId|mDisplayId=|ownerUid|FLAG_ALWAYS_UNLOCKED|FLAG_TRUSTED|FLAG_OWN_DISPLAY_GROUP' || true
    sleep 0.25
  done
}
sample_display_groups > "$out/display-group-samples.txt" &
sampler_pid=$!
rc=0
timeout -k 5s 360s adb shell am instrument -w -r -e probe vdm-latency com.headswap.desk.test/com.headswap.desk.qa.CompatibilityProbe > "$out/instrumentation.txt" 2>&1 || rc=1
kill "$sampler_pid" 2>/dev/null || true
wait "$sampler_pid" 2>/dev/null || true
cat "$out/instrumentation.txt"
# Preserve partial observations even if the existing instrumentation rejects a platform gate.
if timeout -k 2s 10s adb shell run-as com.headswap.desk test -f files/qa-vdm-latency.json; then
  timeout -k 2s 10s adb exec-out run-as com.headswap.desk cat files/qa-vdm-latency.json > "$out/windows.json"
fi
grep -Eq '^INSTRUMENTATION_CODE: -1[[:space:]]*$' "$out/instrumentation.txt" || rc=1
grep -Fq 'threeMinutesSecureLockedRawInputCompleted=true' "$out/instrumentation.txt" || rc=1
if grep -Eq '^INSTRUMENTATION_(RESULT: (error|cleanupError|shortMsg)=|FAILED|ABORTED)' "$out/instrumentation.txt"; then rc=1; fi
test "$rc" -eq 0
python3 tools/qa/db-p02-latency-summary.py "$out/windows.json" "$out/summary.json"
