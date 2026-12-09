#!/usr/bin/env bash
set -euo pipefail
mkdir -p guest-process-evidence
test "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = 1
test "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" = 37
test "$(adb shell getenforce | tr -d '\r')" = Enforcing
adb install android/app/build/outputs/apk/debug/app-debug.apk
adb install android/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
# The emulator is freshly created and has no user data. Save only native worker
# diagnostics and the crash buffer, including on instrumentation failure.
collect_native_diagnostics() {
  local status=$?
  trap - EXIT
  set +e
  adb logcat -d -v threadtime -s GuestProcessLab QubeVM QUBE Qube AndroidRuntime libc DEBUG > guest-process-evidence/native-logcat.txt 2>&1
  adb logcat -b crash -d -v threadtime > guest-process-evidence/crash-logcat.txt 2>&1
  adb exec-out run-as com.headswap.desk cat cache/native-loop-lab/native-stdio.log > guest-process-evidence/native-stdio.log 2>guest-process-evidence/native-stdio-read.txt
  adb exec-out run-as com.headswap.desk cat cache/native-loop-lab/native-clean-return.txt > guest-process-evidence/native-clean-return.txt 2>guest-process-evidence/native-clean-return-read.txt
  printf 'Native diagnostics (last 60 lines):\n'
  tail -60 guest-process-evidence/native-stdio.log
  tail -60 guest-process-evidence/crash-logcat.txt
  exit "$status"
}
trap collect_native_diagnostics EXIT
adb shell am instrument -w -r -e probe guest-process com.headswap.desk.test/com.headswap.desk.qa.CompatibilityProbe | tee guest-process-evidence/instrumentation.txt
grep -F 'INSTRUMENTATION_RESULT: outcome=PRIVATE_GUEST_PROCESS_DEATH_AND_RESTART_VERIFIED' guest-process-evidence/instrumentation.txt
grep -F 'INSTRUMENTATION_CODE: -1' guest-process-evidence/instrumentation.txt
if grep -F 'INSTRUMENTATION_RESULT: error=' guest-process-evidence/instrumentation.txt; then exit 1; fi
if [[ "${DB_REQUIRE_NATIVE_LAB:-0}" == 1 ]]; then
  grep -F 'INSTRUMENTATION_RESULT: nativeLoad=PINNED_NATIVE_LIBRARIES_LOADED_NO_VM' guest-process-evidence/instrumentation.txt
  grep -F 'INSTRUMENTATION_RESULT: nativeLoop=QMP_11_1_3_PRELAUNCH_QUIT_VERIFIED' guest-process-evidence/instrumentation.txt
fi
