#!/usr/bin/env bash
set -euo pipefail
mkdir -p runtime-evidence
collect() {
  adb logcat -d -t 5000 > runtime-evidence/logcat.txt || true
  adb shell dumpsys activity activities > runtime-evidence/activities.txt || true
  for scene in initial reconnect; do
    adb exec-out run-as com.headswap.desk cat "files/qa-launcher-$scene.png" > "runtime-evidence/$scene.png" || true
    test -s "runtime-evidence/$scene.png" || rm -f "runtime-evidence/$scene.png"
  done
}
trap collect EXIT
adb shell getprop ro.build.version.sdk | tr -d '\r' | tee runtime-evidence/api.txt
test "$(cat runtime-evidence/api.txt)" = 36
adb install android/app/build/outputs/apk/debug/app-debug.apk
adb install -t android/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb install independent-launcher/app/build/outputs/apk/debug/app-debug.apk
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
timeout 300s adb shell am instrument -w -r -e probe launcher-split-integration com.headswap.desk.test/com.headswap.desk.qa.CompatibilityProbe 2>&1 | tee runtime-evidence/instrumentation.txt
grep -Eq '^INSTRUMENTATION_CODE: -1[[:space:]]*$' runtime-evidence/instrumentation.txt
grep -q 'reconnectUsesObservedRecord=true' runtime-evidence/instrumentation.txt
! grep -Eq '^INSTRUMENTATION_(RESULT: (error|shortMsg)=|FAILED|ABORTED)' runtime-evidence/instrumentation.txt
