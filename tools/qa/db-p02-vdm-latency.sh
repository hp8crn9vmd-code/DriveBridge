#!/usr/bin/env bash
# Disposable emulator only. Nonsecure panel continuity; no credential changes.
set -euo pipefail
out=latency-evidence
mkdir -p "$out"
test "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" = 37
adb shell getprop ro.build.fingerprint > "$out/build-fingerprint.txt"
adb shell getprop ro.hardware > "$out/hardware.txt"
host_apk="${DB_QA_HOST_APK:-android/app/build/outputs/apk/debug/app-debug.apk}"
test_apk="${DB_QA_TEST_APK:-android/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk}"
if [[ -n "${DB_QA_HOST_SHA256:-}" ]]; then
  printf '%s  %s\n' "$DB_QA_HOST_SHA256" "$host_apk" | sha256sum -c
fi
adb install "$host_apk"
if [[ -n "${DB_QA_HOST_SHA256:-}" ]]; then
  installed=$(adb shell pm path com.headswap.desk | tr -d '\r' | sed -n 's/^package://p')
  test "$(printf '%s\n' "$installed" | wc -l)" -eq 1
  test -n "$installed"
  adb pull "$installed" "$RUNNER_TEMP/installed-drivebridge.apk"
  printf '%s  %s\n' "$DB_QA_HOST_SHA256" "$RUNNER_TEMP/installed-drivebridge.apk" | sha256sum -c | tee "$out/installed-apk-verification.txt"
  adb shell dumpsys package com.headswap.desk > "$out/installed-package.txt"
  grep -F 'versionCode=65 ' "$out/installed-package.txt"
  grep -F 'versionName=0.6.22' "$out/installed-package.txt"
  rm -f "$RUNNER_TEMP/installed-drivebridge.apk"
fi
adb install -t "$test_apk"
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
# Sample only disposable emulator display/group topology while the probe is active.
# No credential, input contents or raw application logs are collected.
sample_display_groups() {
  while true; do
    printf '\n--- %s ---\n' "$(date -u +%FT%TZ)"
    timeout -k 2s 5s adb shell dumpsys display 2>/dev/null |
      grep -Ei 'Display Groups|DisplayGroup|displayGroupId|mGroupId|mDisplayId=|ownerUid|FLAG_ALWAYS_UNLOCKED|FLAG_TRUSTED|FLAG_OWN_DISPLAY_GROUP' || true
    sleep 2
  done
}
sample_display_groups > "$out/display-group-samples.txt" &
sampler_pid=$!
rc=0
timeout -k 5s 1000s adb shell am instrument -w -r -e probe vdm-latency com.headswap.desk.test/com.headswap.desk.qa.CompatibilityProbe > "$out/instrumentation.txt" 2>&1 || rc=1
kill "$sampler_pid" 2>/dev/null || true
wait "$sampler_pid" 2>/dev/null || true
tail -n 80 "$out/instrumentation.txt"
# Preserve partial observations even if the existing instrumentation rejects a platform gate.
if timeout -k 2s 10s adb shell run-as com.headswap.desk test -f files/qa-vdm-latency.json; then
  timeout -k 2s 10s adb exec-out run-as com.headswap.desk cat files/qa-vdm-latency.json > "$out/windows.json"
fi
grep -Eq '^INSTRUMENTATION_CODE: -1[[:space:]]*$' "$out/instrumentation.txt" || rc=1
grep -Fq 'signedLocalInputStressCompleted=true' "$out/instrumentation.txt" || rc=1
grep -Fq 'verifiedTouchEvents=1000' "$out/instrumentation.txt" || rc=1
grep -Fq 'completedPanelCycles=10' "$out/instrumentation.txt" || rc=1
if grep -Eq '^INSTRUMENTATION_(RESULT: (error|cleanupError|shortMsg)=|FAILED|ABORTED)' "$out/instrumentation.txt"; then rc=1; fi
test "$rc" -eq 0
python3 tools/qa/db-p02-latency-summary.py "$out/windows.json" "$out/summary.json"
