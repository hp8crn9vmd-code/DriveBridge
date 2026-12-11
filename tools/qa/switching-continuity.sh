#!/usr/bin/env bash
# DB-P03 step 4: five-app switching continuity probe on a disposable emulator (B03 scope).
set -euo pipefail
out=continuity-evidence
mkdir -p "$out"
helper_pid=''
panel_token=''
collect() {
  if [ -n "$helper_pid" ]; then kill "$helper_pid" 2>/dev/null || true; fi
  adb logcat -d -b crash > "$out/crash.txt" || true
  adb shell dumpsys activity activities > "$out/activities.txt" || true
  if [ -n "$panel_token" ]; then
    find "$out" -type f -name '*.txt' -exec sed -i "s/$panel_token/[REDACTED]/g" {} +
  fi
}
trap collect EXIT
adb shell getprop ro.build.version.sdk | tr -d '\r' | tee "$out/api.txt"
adb install android/app/build/outputs/apk/debug/app-debug.apk
adb install -t android/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
adb shell getprop ro.build.fingerprint > "$out/fingerprint.txt"
# Same ephemeral, read-only owner helper as tools/qa/catalog-integration.sh; the token never enters evidence.
# The helper ends with its activation, so each run gets its own helper and token.
host_apk=$(adb shell pm path com.headswap.desk | tr -d '\r' | sed -n 's/^package://p' | head -1)
host_uid=$(adb shell pm list packages -U com.headswap.desk | tr -d '\r' | sed -n 's/^package:com\.headswap\.desk uid:\([0-9]*\)$/\1/p')
test -n "$host_apk" && test -n "$host_uid"
runs=${CONTINUITY_RUNS:-3}
# shell: the service's explicit child launch. dashboard: the dashboard pane's start and placement decisions.
for probe in switching-continuity-dashboard switching-continuity; do
for run in $(seq 1 "$runs"); do
  panel_token=$(openssl rand -hex 16)
  [[ "$panel_token" =~ ^[0-9a-f]{32}$ ]]
  echo "::add-mask::$panel_token"
  adb shell "CLASSPATH=$host_apk app_process / com.headswap.desk.dex.ShellPanelHelper $host_uid $panel_token ime" >/dev/null 2>&1 &
  helper_pid=$!
  log="$out/$probe-run-$run.txt"
  timeout 600s adb shell am instrument -w -r -e panel_token "$panel_token" -e probe "$probe" \
    com.headswap.desk.test/com.headswap.desk.qa.CompatibilityProbe 2>&1 | tr -d '\r' | tee "$log"
  grep -q 'INSTRUMENTATION_CODE: -1' "$log"
  grep -q 'mediaContinuedEverySwitch=true' "$log"
  grep -q 'steadyTaskKeptEverySwitch=true' "$log"
  adb shell am force-stop com.headswap.desk.test || true
  kill "$helper_pid" 2>/dev/null || true
  wait "$helper_pid" 2>/dev/null || true
  helper_pid=''
done
done
