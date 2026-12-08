#!/usr/bin/env bash
# Focused authenticated helper reconnect test; disposable emulator only.
set -euo pipefail
test "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" = "$1"
adb shell getprop ro.build.fingerprint > matrix-evidence/fingerprint.txt
adb install matrix-apks/host.apk
adb install -t matrix-apks/test.apk
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
report=matrix-evidence/helper-ime.txt
rc=0
timeout -k 5s 150s adb shell am instrument -w -r -e probe helper-ime com.headswap.desk.test/com.headswap.desk.qa.CompatibilityProbe > "$report" 2>&1 || rc=1
cat "$report"
grep -Eq '^INSTRUMENTATION_CODE: -1[[:space:]]*$' "$report" || rc=1
if grep -Eq '^INSTRUMENTATION_(RESULT: (error|cleanupError|shortMsg)=|FAILED|ABORTED)' "$report"; then rc=1; fi
grep -Fq 'INSTRUMENTATION_RESULT: child2=' "$report" || rc=1
grep -Fq 'INSTRUMENTATION_RESULT: helperReconnectRetainsChildAndRoute=true' "$report" || rc=1
grep -Eq '^INSTRUMENTATION_RESULT: helperReconnectMs=[0-9]+[[:space:]]*$' "$report" || rc=1
test "$rc" -eq 0
