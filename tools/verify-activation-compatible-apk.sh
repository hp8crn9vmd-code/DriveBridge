#!/usr/bin/env bash
set -euo pipefail
# Use a fresh, ordinary non-root emulator. No private phone data or real activation tokens.
pkg=com.headswap.desk
previous=$1
candidate=$2
adb wait-for-device
test "$(adb shell id -u | tr -d '\r')" = 2000
adb install "$previous"
set +e
old=$(adb shell run-as "$pkg" id -u 2>&1)
old_rc=$?
set -e
test "$old_rc" -ne 0
printf '%s\n' "$old" | grep -qi 'not debuggable'
echo 'BASELINE_RUN_AS_REJECTED=PASS'
adb install -r "$candidate"
uid=$(adb shell cmd package list packages -U "$pkg" | tr -d '\r' | sed -n 's/^package:com\.headswap\.desk uid:\([0-9][0-9]*\)$/\1/p')
test -n "$uid"
test "$uid" -ge 10000
test "$(adb shell run-as "$pkg" id -u | tr -d '\r')" = "$uid"
echo 'UPGRADE_AND_RUN_AS_UID=PASS'
# Exercise a harmless synthetic private-file round trip, then clean it up.
adb shell "run-as $pkg sh -c 'umask 077; printf %s drivebridge-ci-proof > activation-ci-probe.tmp'"
test "$(adb shell run-as "$pkg" cat activation-ci-probe.tmp | tr -d '\r')" = drivebridge-ci-proof
adb shell run-as "$pkg" rm -f activation-ci-probe.tmp
echo 'PRIVATE_FILE_ROUNDTRIP=PASS'
adb shell am start -W -n "$pkg/com.headswap.desk.dex.DexSetupActivity" | tee /tmp/drivebridge-launch.txt
grep -q '^Status: ok' /tmp/drivebridge-launch.txt
echo 'SETUP_ACTIVITY_LAUNCH=PASS'
