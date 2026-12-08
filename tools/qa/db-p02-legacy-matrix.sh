#!/usr/bin/env bash
set -euo pipefail
test "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" = "$1"
adb shell getprop ro.build.fingerprint > matrix-evidence/fingerprint.txt
adb install matrix-apks/host.apk
adb install -t matrix-apks/test.apk
report=matrix-evidence/unavailable-ime.txt
rc=0
timeout -k 5s 90s adb shell am instrument -w -r -e probe unavailable-ime com.headswap.desk.test/com.headswap.desk.qa.CompatibilityProbe > "$report" 2>&1 || rc=1
cat "$report"
grep -Eq '^INSTRUMENTATION_CODE: -1[[:space:]]*$' "$report" || rc=1
for marker in unverifiedDisplayRejected registryRemainsEmpty primaryRejected; do
  grep -Fq "$marker=true" "$report" || rc=1
done
grep -Fq 'offlineImeAvailable=false' "$report" || rc=1
if grep -Eq '^INSTRUMENTATION_(RESULT: (error|cleanupError|shortMsg)=|FAILED|ABORTED)' "$report"; then rc=1; fi
test "$rc" -eq 0
