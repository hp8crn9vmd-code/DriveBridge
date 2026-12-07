# HeadSwap Desktop 0.5.0 profile verification

Preview for Android 13+, build 40. HeadSwap installs over 0.4.1 while preserving settings. CarBridge requires a separate profile APK. Regular CarBridge Offline v0.43 runs independently and does not declare an SDK entry point. A separate v0.43 interface adapter was developed for local testing, with its own package and signature.

## On the phone

1. Install the main HeadSwap APK. Updating stops the old process, so reactivate access normally.
2. Install a compatible profile APK. Stop the head unit connection. On the **HeadSwap home screen**, open **Profile → CarBridge**. If multiple adapters are installed, select the exact package and verify the publisher certificate. The local v0.43 adapter package is `com.headswap.local.carbridge.profile`.
3. To verify music, allow current track display and playback control in the profile card. Without access, other panel features remain available. With no active player, the card does not present a test song as real playback.
4. Connect the CarLife head unit. In the profile catalog, select a regular application or navigator. Verify Back, Home, opening and closing the music panel and changing its side. Width changes must preserve the current map task; bottom panel buttons must respond independently of the map. Minimize the map to display the profile menu, then verify returning to the running application.
5. Stop the session, choose regular Android Desktop and reconnect. The existing catalog and sidebar should appear. The phone's primary display density must remain unchanged.

## For developers

Install `HeadSwap-Profile-Example.apk` as a regular external profile example. The separate HeadSwap music panel example uses the identifier `headswap-music-example`. Both examples can be built from the SDK ZIP without host sources. The author's APK independently selects appearance, signature, catalog, buttons and profile content. [SDK](../sdk/desktop-panel-v1/README.md) · [Example project](../examples/android-desktop-panel/README.md).

For a custom full-screen UI, declare the boolean `DASHBOARD` and `PROFILE_CHROME` metadata on the profile Activity. HeadSwap provides a temporary session. The profile can show its own menu above the map, reserve dock space outside the map area and request launch of the selected application. Microphone and voice channel capabilities are reserved separately in API v1.

## Build

JDK 17 and Android SDK 37 are required. Run from the repository root:

```sh
./android/gradlew -p android :app:assembleDebug :app:testDebugUnitTest :app:assembleDebugAndroidTest
./android/gradlew -p sdk/desktop-panel-v1 assembleRelease testDebugUnitTest
```

On Windows use `android\gradlew.bat`. CarBridge sources and the author's key are not required to build the host or SDK.

## USB reconnection verification

The following checks require a separate Android emulator with APKs from `:app:assembleDebug` and `:app:assembleDebugAndroidTest` installed. Substitute its serial number for `<avd>`.

```sh
adb -s <avd> shell am instrument --no-hidden-api-checks -w -e probe offline-ime com.headswap.desk.test/com.headswap.desk.qa.CompatibilityProbe
adb -s <avd> shell am instrument -w -e probe usb-music-loss com.headswap.desk.test/com.headswap.desk.qa.CompatibilityProbe
```

The first test creates a parent display and two successive child displays without the ADB keyboard service. For each display it first routes the keyboard to the phone and verifies that HeadSwap changes it to local. The second test closes the active transport file descriptor, awaits the response from a separate Android player, and only then delivers a delayed detachment notification. Both tests expect `INSTRUMENTATION_CODE: -1`. Music checks also verify latency below one second, one pause command and one resume after video and audio recover.

When verifying through a head unit, retain current activation across two USB sessions. In the second session, open a field in DriveDeck itself and in a newly opened application window. Enter a character by touching the head unit. During navigation, verify arrow recovery and distance updates after reconnection. During music, verify pause on disconnect and absence of a second pause from Android's delayed notification.
