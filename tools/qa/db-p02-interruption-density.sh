#!/usr/bin/env bash
set -euo pipefail
out=interruption-evidence
mkdir -p "$out"
test "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" = 36
adb install android/app/build/outputs/apk/debug/app-debug.apk
adb install -t android/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
rc=0
for probe in usb-music-loss notification-shade density; do
  adb shell am force-stop com.headswap.desk
  adb shell am force-stop com.headswap.desk.test
  adb shell input keyevent KEYCODE_WAKEUP
  adb shell wm dismiss-keyguard
  log="$out/$probe.txt"
  if timeout 120s adb shell am instrument -w -r -e probe "$probe" com.headswap.desk.test/com.headswap.desk.qa.CompatibilityProbe > "$log" 2>&1 &&
     grep -Eq '^INSTRUMENTATION_CODE: -1[[:space:]]*$' "$log" &&
     ! grep -Eq '^INSTRUMENTATION_(RESULT: (error|cleanupError|shortMsg)=|FAILED|ABORTED)' "$log"; then
    case "$probe" in
      usb-music-loss)
        grep -Eq '^INSTRUMENTATION_RESULT: pauseAfterFdLossMs=[0-9]+$' "$log" &&
        grep -Fq 'commands=1 PAUSE, 1 PLAY' "$log" &&
        grep -Fq 'automaticPlayback=waited for audio; selected paused session started; disabled option respected' "$log" || rc=1 ;;
      notification-shade)
        if grep -Fq 'notificationShadeMode=disabled' "$log"; then
          for key in savedOptInAndOwnedDisplay gatewayRejectsShadeAndCardActions noShadeInputWindow notificationModelEmptyAfterRealPost hudListenerStillReceivesSystemNotifications fixtureDesktopRetiredBeforePairing phonePairingInlineActionAvailable; do
            grep -Fq "$key=true" "$log" || rc=1
          done
          grep -Fq 'sharedGatewayCapabilityMask=63' "$log" || rc=1
        elif grep -Fq 'notificationShadeMode=enabled-interaction' "$log"; then
          for key in inputWindowVisible expandedByTouch listenerConnected removedAfterSession; do grep -Fq "$key=true" "$log" || rc=1; done
        else rc=1; fi ;;
      density)
        grep -Fq 'primaryUnchanged=true' "$log" &&
        grep -Fq 'profiles=Android Desktop, DriveDeck' "$log" || rc=1 ;;
    esac
  else
    rc=1
  fi
  cat "$log"
done
exit "$rc"
