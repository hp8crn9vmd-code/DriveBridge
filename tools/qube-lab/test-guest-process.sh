#!/usr/bin/env bash
set -euo pipefail
mkdir -p guest-process-evidence
test "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = 1
test "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" = 37
test "$(adb shell getenforce | tr -d '\r')" = Enforcing
adb install android/app/build/outputs/apk/debug/app-debug.apk
adb install android/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w -r -e probe guest-process com.headswap.desk.test/com.headswap.desk.qa.CompatibilityProbe | tee guest-process-evidence/instrumentation.txt
grep -F 'INSTRUMENTATION_RESULT: outcome=PRIVATE_GUEST_PROCESS_DEATH_AND_RESTART_VERIFIED' guest-process-evidence/instrumentation.txt
grep -F 'INSTRUMENTATION_CODE: -1' guest-process-evidence/instrumentation.txt
if grep -F 'INSTRUMENTATION_RESULT: error=' guest-process-evidence/instrumentation.txt; then exit 1; fi
if [[ "${DB_REQUIRE_NATIVE_LAB:-0}" == 1 ]]; then
  grep -F 'INSTRUMENTATION_RESULT: nativeLoad=PINNED_NATIVE_LIBRARIES_LOADED_NO_VM' guest-process-evidence/instrumentation.txt
  grep -F 'INSTRUMENTATION_RESULT: nativeLoop=QMP_11_1_3_PRELAUNCH_QUIT_VERIFIED' guest-process-evidence/instrumentation.txt
fi
