#!/usr/bin/env bash
set -euo pipefail
test "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = 1
test "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" = 37
test "$(adb shell getenforce | tr -d '\r')" = Enforcing
adb install android/app/build/outputs/apk/debug/app-debug.apk
adb install android/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell run-as com.headswap.desk mkdir -p files/qge-replay
for i in 0 1 2; do
  adb shell -T "run-as com.headswap.desk sh -c 'cat > files/qge-replay/input-$i.png'" < "qge-replay-evidence/input-$i.png"
  adb exec-out run-as com.headswap.desk cat "files/qge-replay/input-$i.png" | cmp - "qge-replay-evidence/input-$i.png"
done
adb shell am instrument -w -r -e probe guest-qge-replay com.headswap.desk.test/com.headswap.desk.qa.CompatibilityProbe | tee qge-replay-evidence/instrumentation.txt
grep -F 'INSTRUMENTATION_RESULT: outcome=QGE_REPLAY_ENCODED_REQUIRES_INDEPENDENT_DECODE' qge-replay-evidence/instrumentation.txt
grep -F 'INSTRUMENTATION_CODE: -1' qge-replay-evidence/instrumentation.txt
grep -F 'INSTRUMENTATION_RESULT: binderParcel=PASS 13/13' qge-replay-evidence/instrumentation.txt
if grep -F 'INSTRUMENTATION_RESULT: error=' qge-replay-evidence/instrumentation.txt; then exit 1; fi
adb exec-out run-as com.headswap.desk cat files/qge-replay.h264 > qge-replay-evidence/qge-replay.h264
/usr/bin/python3 tools/qube-lab/verify-native-qge-replay.py native-qge-input qge-replay-evidence qge-replay-evidence/qge-replay.h264
adb exec-out run-as com.headswap.desk cat files/qge-carlife.h264 > qge-replay-evidence/qge-carlife.h264
/usr/bin/python3 tools/qube-lab/verify-native-qge-replay.py native-qge-input qge-replay-evidence/carlife-wire qge-replay-evidence/qge-carlife.h264
