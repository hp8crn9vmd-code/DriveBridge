#!/usr/bin/env bash
set -euo pipefail
mkdir -p runtime-evidence
helper_pid=''
panel_token=''
collect() {
  if [ -n "$helper_pid" ]; then kill "$helper_pid" 2>/dev/null || true; fi
  adb logcat -d -t 5000 > runtime-evidence/logcat.txt || true
  adb logcat -d -s DriveBridgeSplit:I > runtime-evidence/split-stages.txt || true
  adb shell dumpsys activity activities > runtime-evidence/activities.txt || true
  adb shell dumpsys display > runtime-evidence/displays.txt || true
  for scene in initial reconnect; do
    adb exec-out run-as com.headswap.desk cat "files/qa-launcher-$scene.png" > "runtime-evidence/$scene.png" || true
    test -s "runtime-evidence/$scene.png" || rm -f "runtime-evidence/$scene.png"
    adb exec-out run-as com.headswap.desk cat "files/qa-launcher-$scene-display-failure.txt" > "runtime-evidence/$scene-display-failure.txt" || true
    test -s "runtime-evidence/$scene-display-failure.txt" || rm -f "runtime-evidence/$scene-display-failure.txt"
    adb exec-out run-as com.headswap.desk cat "files/qa-launcher-$scene-activity-failure.txt" > "runtime-evidence/$scene-activity-failure.txt" || true
    test -s "runtime-evidence/$scene-activity-failure.txt" || rm -f "runtime-evidence/$scene-activity-failure.txt"
    adb exec-out run-as com.headswap.desk cat "files/qa-launcher-$scene-failure.png" > "runtime-evidence/$scene-failure.png" || true
    test -s "runtime-evidence/$scene-failure.png" || rm -f "runtime-evidence/$scene-failure.png"
  done
  # CI masking only covers console output; sanitize diagnostic files separately.
  if [ -n "$panel_token" ]; then
    find runtime-evidence -type f -name '*.txt' -exec sed -i "s/$panel_token/[REDACTED]/g" {} +
  fi
}
trap collect EXIT
adb shell getprop ro.build.version.sdk | tr -d '\r' | tee runtime-evidence/api.txt
test "$(cat runtime-evidence/api.txt)" = 36
adb install android/app/build/outputs/apk/debug/app-debug.apk
adb install -t android/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb install independent-launcher/app/build/outputs/apk/debug/app-debug.apk
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
adb logcat -G 16M || true
adb logcat -c

# Gather independent ownership evidence without relaxing the integration assertions.
# The diagnostic has its own result; even a MATCH cannot count as a split pass.
set +e
timeout 90s adb shell am instrument -w -r -e probe display-owner-diagnostic com.headswap.desk.test/com.headswap.desk.qa.CompatibilityProbe 2>&1 | tee runtime-evidence/owner-diagnostic.txt
diagnostic_exit=${PIPESTATUS[0]}
set -e
printf '%s\n' "$diagnostic_exit" > runtime-evidence/owner-diagnostic-exit.txt
adb exec-out run-as com.headswap.desk cat files/qa-display-owner-diagnostic.txt > runtime-evidence/owner-diagnostic-displays.txt || true
test -s runtime-evidence/owner-diagnostic-displays.txt || rm -f runtime-evidence/owner-diagnostic-displays.txt
adb shell am force-stop com.headswap.desk
adb shell am force-stop com.headswap.desk.test

# Prepare only the disposable debug application's initial record from the runner.
# UiAutomation.executeShellCommand does not reliably interpret nested shell quoting.
settings=$(adb shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER com.android.settings | tr -d '\r' | tail -1)
case "$settings" in
  com.android.settings/.*) settings="com.android.settings/com.android.settings.${settings#*/.}" ;;
  com.android.settings/com.android.settings.*) ;;
  *) echo "Unexpected Settings component: $settings"; exit 1 ;;
esac
seed_time=$(( $(adb shell date +%s | tr -d '\r') * 1000 ))
cat > runtime-evidence/initial-seed.xml <<XML
<?xml version="1.0" encoding="utf-8" standalone="yes"?>
<map>
    <boolean name="auto_map" value="false" />
    <string name="resume_first">$settings</string>
    <string name="resume_second">com.headswap.desk.test/com.headswap.desk.qa.LauncherSplitFixture</string>
    <int name="resume_ratio" value="500" />
    <long name="resume_observed_at" value="$seed_time" />
</map>
XML
adb shell am force-stop com.drivebridge.launcher
adb shell run-as com.drivebridge.launcher mkdir -p shared_prefs
adb shell -T "run-as com.drivebridge.launcher sh -c 'cat > shared_prefs/launcher.xml'" < runtime-evidence/initial-seed.xml
adb exec-out run-as com.drivebridge.launcher cat shared_prefs/launcher.xml > runtime-evidence/seed-readback.xml
cmp runtime-evidence/initial-seed.xml runtime-evidence/seed-readback.xml
echo "Exact initial fixture readback verified"
# Use the existing authenticated, read-only activation helper on the disposable emulator.
# Token is ephemeral and must not enter uploaded evidence.
panel_token=$(openssl rand -hex 16)
[[ "$panel_token" =~ ^[0-9a-f]{32}$ ]]
echo "::add-mask::$panel_token"
host_apk=$(adb shell pm path com.headswap.desk | tr -d '\r' | sed -n 's/^package://p' | head -1)
host_uid=$(adb shell pm list packages -U com.headswap.desk | tr -d '\r' | sed -n 's/^package:com\.headswap\.desk uid:\([0-9]*\)$/\1/p')
test -n "$host_apk" && test -n "$host_uid"
adb shell "CLASSPATH=$host_apk app_process / com.headswap.desk.dex.ShellPanelHelper $host_uid $panel_token ime" >/dev/null 2>&1 &
helper_pid=$!
timeout 300s adb shell am instrument -w -r -e panel_token "$panel_token" -e probe launcher-split-integration com.headswap.desk.test/com.headswap.desk.qa.CompatibilityProbe 2>&1 | tee runtime-evidence/instrumentation.txt
grep -Eq '^INSTRUMENTATION_CODE: -1[[:space:]]*$' runtime-evidence/instrumentation.txt
grep -q 'reconnectUsesObservedRecord=true' runtime-evidence/instrumentation.txt
grep -q 'initial_parentOwnershipVerified=true' runtime-evidence/instrumentation.txt
grep -q 'reconnect_parentOwnershipVerified=true' runtime-evidence/instrumentation.txt
grep -q 'ownershipNegativeControlsPassed=true' runtime-evidence/instrumentation.txt
for scene in initial reconnect; do
  grep -q "${scene}_childOwnershipVerified=true" runtime-evidence/instrumentation.txt
  grep -q "${scene}_fixtureRendered=true" runtime-evidence/instrumentation.txt
  grep -q "${scene}_parentTouchReachedFixture=true" runtime-evidence/instrumentation.txt
  grep -q "${scene}_firstPaneRetainedAfterTouch=true" runtime-evidence/instrumentation.txt
done
! grep -Eq '^INSTRUMENTATION_(RESULT: (error|shortMsg)=|FAILED|ABORTED)' runtime-evidence/instrumentation.txt
