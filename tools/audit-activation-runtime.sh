#!/usr/bin/env bash
set -euo pipefail
pkg=com.headswap.desk
adb wait-for-device
test "$(adb shell id -u | tr -d '\r')" = 2000
adb install "$1"
adb shell am start -W -n "$pkg/com.headswap.desk.dex.DexSetupActivity" >/dev/null
echo 'SETUP_LAUNCHED=PASS'
# Use the same explicitly authorized manual activation command as the setup guide.
# No real device, private user data, root, or fabricated activation receipt.
activate() {
  timeout 120 adb shell 'CLASSPATH=$(pm path com.headswap.desk | cut -d: -f2 | head -n 1) app_process / com.headswap.desk.dex.ManualAccessLauncher --audio'
}
activate | tee /tmp/activation-first.txt
grep -qx HEADSWAP_READY /tmp/activation-first.txt
echo 'MANUAL_ACTIVATION_READY=PASS'
adb shell run-as "$pkg" cat files/computer-access-status.json | python3 -c 'import json,sys; d=json.load(sys.stdin); assert d["ready"] is True; assert d["permissionsChecked"] is True; assert d["mediaControl"] is True; assert d["keyboardRouting"] is True; assert d["playbackAudio"] is True; print("LIVE_CAPABILITIES=PASS")'
activate | tee /tmp/activation-repeat.txt
grep -qx HEADSWAP_READY /tmp/activation-repeat.txt
grep -Fq 'Access is working in the current session.' /tmp/activation-repeat.txt
echo 'REPEATED_ACTIVATION=PASS'
