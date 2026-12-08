#!/usr/bin/env bash
set -euo pipefail
test "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" = "$1"
adb shell getprop ro.build.fingerprint > matrix-evidence/fingerprint.txt
adb install matrix-apks/host.apk
adb install -t matrix-apks/test.apk
rc=0
for probe in legacy-ime-awake vdm-ime; do
  adb shell input keyevent KEYCODE_WAKEUP
  adb shell wm dismiss-keyguard
  out="matrix-evidence/$probe"
  mkdir -p "$out"
  for name in qa-vdm-functional-failed.png qa-vdm-functional-inputmethod.txt qa-vdm-functional-input.txt qa-vdm-functional-window.txt qa-vdm-ime-visible.png qa-vdm-ime-hidden.png; do
    adb shell run-as com.headswap.desk rm -f "files/$name"
  done
  timeout -k 5s 150s adb shell am instrument -w -r -e probe "$probe" com.headswap.desk.test/com.headswap.desk.qa.CompatibilityProbe > "$out/result.txt" 2>&1 || rc=1
  cat "$out/result.txt"
  for name in qa-vdm-functional-failed.png qa-vdm-functional-inputmethod.txt qa-vdm-functional-input.txt qa-vdm-functional-window.txt qa-vdm-ime-visible.png qa-vdm-ime-hidden.png; do
    if adb shell run-as com.headswap.desk test -f "files/$name"; then
      adb exec-out run-as com.headswap.desk cat "files/$name" > "$out/$name"
    fi
  done
  grep -Eq '^INSTRUMENTATION_CODE: -1[[:space:]]*$' "$out/result.txt" || rc=1
  if grep -Eq '^INSTRUMENTATION_(RESULT: (error|cleanupError|shortMsg)=|FAILED|ABORTED)' "$out/result.txt"; then rc=1; fi
  marker=localImeVisibleWithPhoneOff
  if [ "$probe" = legacy-ime-awake ]; then marker=localImeVisibleWithPhoneOn; fi
  for name in "$marker" textEnteredAndSingleBackKeepsField imeRejectsPrimaryForeignAndWrongToken imeRejectsReleasedChild; do
    grep -Fq "$name=true" "$out/result.txt" || rc=1
  done
done
test "$rc" -eq 0
