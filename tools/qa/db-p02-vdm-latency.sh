#!/usr/bin/env bash
# Disposable emulator only. The pinned probe sets and removes its own temporary credential.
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
# Candidate debug host and matching fixture. Fresh test scene per probe.
# Collect only synthetic emulator observations, never personal data.
rc=0
for probe in vdm-ime vdm-audio; do
  adb shell am force-stop com.headswap.desk.test
  adb shell input keyevent KEYCODE_WAKEUP
  adb shell wm dismiss-keyguard
  report="$out/$probe.txt"
  if ! timeout -k 5s 180s adb shell am instrument -w -r -e probe "$probe" com.headswap.desk.test/com.headswap.desk.qa.CompatibilityProbe > "$report" 2>&1; then
    rc=1
  fi
  cat "$report"
  grep -Eq '^INSTRUMENTATION_CODE: -1[[:space:]]*$' "$report" || rc=1
  if grep -Eq '^INSTRUMENTATION_(RESULT: (error|cleanupError|shortMsg)=|FAILED|ABORTED)' "$report"; then rc=1; fi
  if [[ "$probe" == vdm-ime ]]; then
    grep -Fq 'localImeVisibleWithPhoneOff=true' "$report" || rc=1
    grep -Fq 'textEnteredAndSingleBackKeepsField=true' "$report" || rc=1
    grep -Fq 'imeRejectsPrimaryForeignAndWrongToken=true' "$report" || rc=1
    grep -Fq 'imeRejectsReleasedChild=true' "$report" || rc=1
    for name in qa-vdm-ime-visible.png qa-vdm-ime-hidden.png; do
      if adb shell run-as com.headswap.desk test -f "files/$name"; then
        adb exec-out run-as com.headswap.desk cat "files/$name" > "$out/$name"
      fi
    done
  else
    grep -Fq 'externalUidPlaybackFromVdmChild=true' "$report" || rc=1
    grep -Fq 'phoneRemainsOffDuringPlayback=true' "$report" || rc=1
    python3 - "$report" <<'PY' || rc=1
import pathlib, re, sys
data=pathlib.Path(sys.argv[1]).read_text()
for usage in (4,1,12,16):
    matches=re.findall(r'^INSTRUMENTATION_RESULT: usage_'+str(usage)+r'=frames=(\d+) peak=(\d+) frequencyHz=(\d+) matchingWindows=(\d+) display=(\d+)\s*$',data,re.M)
    assert len(matches)==1, usage
    frames, peak, freq, matching, display=map(int,matches[0])
    assert frames>=24000 and display>0 and freq==(1500 if usage==12 else 1000)
    assert (matching==0 if usage==4 else matching>=3), usage
print('VDM_AUDIO_USAGE_GATE=PASS')
PY
  fi
done
test "$rc" -eq 0
echo 'API37_VDM_OWNER_IME_AND_AUDIO=PASS'
