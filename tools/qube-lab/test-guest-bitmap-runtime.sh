#!/usr/bin/env bash
set -euo pipefail
mkdir -p guest-bitmap-evidence
test "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = 1
test "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" = 37
test "$(adb shell getenforce | tr -d '\r')" = Enforcing
adb install android/app/build/outputs/apk/debug/app-debug.apk
adb install android/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w -r -e probe guest-bitmap-surface com.headswap.desk.test/com.headswap.desk.qa.CompatibilityProbe | tee guest-bitmap-evidence/instrumentation.txt
grep -F 'GUEST_BITMAP_SURFACE_RUNTIME_VERIFIED' guest-bitmap-evidence/instrumentation.txt
grep -F 'INSTRUMENTATION_CODE: -1' guest-bitmap-evidence/instrumentation.txt
if grep -F 'INSTRUMENTATION_RESULT: error=' guest-bitmap-evidence/instrumentation.txt; then exit 1; fi
adb exec-out run-as com.headswap.desk cat files/guest-bitmap-lab.h264 > guest-bitmap-evidence/guest-bitmap-lab.h264
test -s guest-bitmap-evidence/guest-bitmap-lab.h264
python3 tools/qube-lab/verify-bitmap-encoded-content.py guest-bitmap-evidence/guest-bitmap-lab.h264 guest-bitmap-evidence/decoded-content.json

