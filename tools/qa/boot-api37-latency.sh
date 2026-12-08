#!/usr/bin/env bash
# Exact catalog-confirmed API37.0 image, disposable AVD. No fallback to another API.
set -euo pipefail
mkdir -p replay-evidence latency-evidence
SDKM=$(ls -d "$ANDROID_HOME"/cmdline-tools/*/bin/sdkmanager | sort -V | tail -1)
AVDM="$(dirname "$SDKM")/avdmanager"
PLATFORM='platforms;android-37.0'
IMAGE='system-images;android-37.0;google_apis;x86_64'
AVD=db-p02-api37
export ANDROID_AVD_HOME="$RUNNER_TEMP/db-p02-avds"
mkdir -p "$ANDROID_AVD_HOME"
export PATH="$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"
printf '%s\n' "$PLATFORM" "$IMAGE" > replay-evidence/selected-sdk.txt
"$SDKM" --list --channel=3 > replay-evidence/sdk-catalog.txt 2>&1
grep -F "$PLATFORM " replay-evidence/sdk-catalog.txt >/dev/null
grep -F "$IMAGE " replay-evidence/sdk-catalog.txt >/dev/null
yes | "$SDKM" --licenses >/dev/null || true
"$SDKM" --install --channel=3 "$PLATFORM" "$IMAGE" emulator platform-tools
printf 'no\n' | "$AVDM" create avd --force --name "$AVD" --package "$IMAGE"
adb start-server
emulator -accel-check
emulator -avd "$AVD" -port 5554 -no-window -gpu swiftshader_indirect -no-snapshot -no-boot-anim -wipe-data -accel on > latency-evidence/emulator.log 2>&1 &
emu_pid=$!
cleanup() {
  timeout -k 2s 10s adb -s emulator-5554 emu kill >/dev/null 2>&1 || true
  kill "$emu_pid" 2>/dev/null || true
  for attempt in 1 2 3 4 5; do
    kill -0 "$emu_pid" 2>/dev/null || break
    sleep 1
  done
  if kill -0 "$emu_pid" 2>/dev/null; then
    kill -KILL "$emu_pid" 2>/dev/null || true
  else
    wait "$emu_pid" 2>/dev/null || true
  fi
}
trap cleanup EXIT
export ANDROID_SERIAL=emulator-5554
timeout 180s adb wait-for-device
deadline=$((SECONDS+420))
while [[ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" != 1 ]]; do
  kill -0 "$emu_pid"
  if (( SECONDS >= deadline )); then echo 'Boot deadline exceeded' >&2; exit 1; fi
  sleep 5
done
adb shell getprop ro.build.version.sdk | tr -d '\r' | tee replay-evidence/runtime-api.txt
grep -Fx 37 replay-evidence/runtime-api.txt
adb shell getprop ro.build.fingerprint > replay-evidence/runtime-fingerprint.txt
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
bash tools/qa/db-p02-vdm-latency.sh
