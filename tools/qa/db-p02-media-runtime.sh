#!/usr/bin/env bash
set -euo pipefail
out=media-evidence
mkdir -p "$out"
test "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" = 36
adb install android/app/build/outputs/apk/debug/app-debug.apk
adb install -t android/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
rc=0
for probe in surface-timing audio av-playout; do
  adb shell am force-stop com.headswap.desk
  adb shell am force-stop com.headswap.desk.test
  adb shell input keyevent KEYCODE_WAKEUP
  adb shell wm dismiss-keyguard
  if timeout 180s adb shell am instrument -w -r -e probe "$probe" com.headswap.desk.test/com.headswap.desk.qa.CompatibilityProbe > "$out/$probe.txt" 2>&1 &&
     grep -Eq '^INSTRUMENTATION_CODE: -1[[:space:]]*$' "$out/$probe.txt" &&
     ! grep -Eq '^INSTRUMENTATION_(RESULT: (error|cleanupError|shortMsg)=|FAILED|ABORTED)' "$out/$probe.txt"; then
    case "$probe" in
      surface-timing) grep -q 'eglToCodec=PASS' "$out/$probe.txt" && grep -q 'virtualDisplayClock=PASS' "$out/$probe.txt" || rc=1 ;;
      audio) for usage in 4 1 12 16; do grep -q "INSTRUMENTATION_RESULT: usage_$usage=" "$out/$probe.txt" || rc=1; done ;;
      av-playout) for mode in unpacedDecoded pacedDecoded calibratedDecoded unpacedWire pacedWire calibratedWire; do grep -q "INSTRUMENTATION_RESULT: ${mode}Samples=6" "$out/$probe.txt" || rc=1; done ;;
    esac
  else
    rc=1
  fi
  cat "$out/$probe.txt"
done
exit "$rc"
