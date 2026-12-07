#!/usr/bin/env bash
set -euo pipefail
# Disposable emulator; no user data. Verify upgrade from the actual published 0.6.19.
pkg=com.headswap.desk
previous=$1
candidate=$2
adb wait-for-device
test "$(adb shell id -u | tr -d '\r')" = 2000
adb install "$previous"
old_uid=$(adb shell run-as "$pkg" id -u | tr -d '\r')
test "$old_uid" -ge 10000
adb shell "run-as $pkg sh -c 'umask 077; printf %s drivebridge-ci-upgrade > upgrade-ci-probe.tmp'"
adb install -r "$candidate"
new_uid=$(adb shell run-as "$pkg" id -u | tr -d '\r')
test "$new_uid" = "$old_uid"
test "$(adb shell run-as "$pkg" cat upgrade-ci-probe.tmp | tr -d '\r')" = drivebridge-ci-upgrade
adb shell run-as "$pkg" rm -f upgrade-ci-probe.tmp
adb shell dumpsys package "$pkg" | grep -F 'versionCode=63 '
adb shell dumpsys package "$pkg" | grep -F 'versionName=0.6.20'
adb shell am start -W -n "$pkg/com.headswap.desk.dex.DexSetupActivity" | tee /tmp/drivebridge-launch.txt
grep -q '^Status: ok' /tmp/drivebridge-launch.txt
echo 'SIGNED_UPGRADE_UID_PRIVATE_DATA_AND_SETUP=PASS'
