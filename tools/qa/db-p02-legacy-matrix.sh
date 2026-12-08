#!/usr/bin/env bash
# One shell invocation; preserve the original six probe gates.
set -euo pipefail
test "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" = "$1"
adb shell getprop ro.build.fingerprint > matrix-evidence/fingerprint.txt
adb install matrix-apks/host.apk
adb install -t matrix-apks/test.apk
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
rc=0
for probe in helper-ime; do
  report="matrix-evidence/$probe.txt"
  timeout -k 5s 150s adb shell am instrument -w -r -e probe "$probe" com.headswap.desk.test/com.headswap.desk.qa.CompatibilityProbe > "$report" 2>&1 || rc=1
  cat "$report"
  grep -Eq '^INSTRUMENTATION_CODE: -1[[:space:]]*$' "$report" || rc=1
  if grep -Eq '^INSTRUMENTATION_(RESULT: (error|cleanupError|shortMsg)=|FAILED|ABORTED)' "$report"; then rc=1; fi
  case "$probe" in
    first-run) grep -Fq 'INSTRUMENTATION_RESULT: migration=' "$report" || rc=1 ;;
    offline-ime|helper-ime) grep -Fq 'INSTRUMENTATION_RESULT: child2=' "$report" || rc=1
      grep -Fq 'helperReconnectRetainsChildAndRoute=true' "$report" || rc=1
      grep -Eq '^INSTRUMENTATION_RESULT: helperReconnectMs=[0-9]+[[:space:]]*
    vdm-ime) for marker in localImeVisibleWithPhoneOff textEnteredAndSingleBackKeepsField imeRejectsPrimaryForeignAndWrongToken imeRejectsReleasedChild; do grep -Fq "$marker=true" "$report" || rc=1; done ;;
    density) grep -Fq 'primaryUnchanged=true' "$report" || rc=1 ;;
    hardware-input) grep -Fq 'rotaryAndOkOnFocusedChild=true' "$report" || rc=1 ;;
    audio) for usage in 1 4 12 16; do grep -Fq "INSTRUMENTATION_RESULT: usage_$usage=" "$report" || rc=1; done ;;
    display-isolation) grep -Fq 'INSTRUMENTATION_RESULT: independent=' "$report" || rc=1 ;;
  esac
done
test "$rc" -eq 0
 "$report" || rc=1 ;;
    vdm-ime) for marker in localImeVisibleWithPhoneOff textEnteredAndSingleBackKeepsField imeRejectsPrimaryForeignAndWrongToken imeRejectsReleasedChild; do grep -Fq "$marker=true" "$report" || rc=1; done ;;
    density) grep -Fq 'primaryUnchanged=true' "$report" || rc=1 ;;
    hardware-input) grep -Fq 'rotaryAndOkOnFocusedChild=true' "$report" || rc=1 ;;
    audio) for usage in 1 4 12 16; do grep -Fq "INSTRUMENTATION_RESULT: usage_$usage=" "$report" || rc=1; done ;;
    display-isolation) grep -Fq 'INSTRUMENTATION_RESULT: independent=' "$report" || rc=1 ;;
  esac
done
test "$rc" -eq 0
