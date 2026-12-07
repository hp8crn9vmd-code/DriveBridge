# Connecting your application to HeadSwap Desktop

To display a separate head unit window, release a regular Android application, sign it with your own key, and open it from the Android Desktop catalog. Users see the interface on the head unit and can pin it to the sidebar. This supports a custom player, diagnostics screen or Android Desktop panel prototype.

**HeadSwap owns the component platform.** In HeadSwap Desktop 0.5.1 an independent developer can declare an Activity as a profile. The user opens Profile on the home screen and sees built-in HeadSwap modes, CarBridge and other installed panels. The host retains the parent display, buttons and input; a launcher may implement its own grid, favorites and panels, and request that the host open a selected application. CarBridge uses only our Android Desktop engine. DriveDeck and Samsung DeX profiles retain their own startup paths. [SDK v1 and integration steps](../sdk/desktop-panel-v1/README.md) · [Download SDK v1](https://github.com/SadykovIV/headswap_desk/releases/download/v0.5.1/HeadSwap-Profile-SDK-v1-dev.zip) · [CarBridge plan](CARBRIDGE-PILOT.md).

| Developer goal | Available support |
| --- | --- |
| Display a custom Activity on the head unit | Supported in Android Desktop from 0.4.1. Installation uses the system installer. |
| Add an application to DPI correction | Already supported. Users add its package through Correct application DPI. Output configuration is separate from installation. |
| Release a custom launcher profile | SDK v1. Select the profile on the home screen. The host verifies package and certificate and opens the panel inside its own desktop. |
| Open an installed application or standard catalog from a custom launcher | SDK v1 exposes requestLaunch and openCatalog, checking caller UID and current window. |
| Position another navigator beside a custom widget | Next stage. The host needs a layout and embedded window management contract. |

## Interface and session ownership

| System part | Owner and responsibility |
| --- | --- |
| HeadSwap core | CarLife negotiation, session creation and teardown, encoder, virtual display dimensions and density, audio, touch, keyboard and cluster subscriptions. |
| HeadSwap Android Desktop host | Parent Activity, system Home and Back buttons, catalog, publisher verification and component launch. If the panel is removed or crashes, show the built-in catalog within the same session. |
| CarBridge profile | Independent author APK. Through API v1 the launcher requests an eligible Activity. It can already arrange its own elements 70/30. Live navigator and host music-card layout require the next stage. |
| DriveDeck and Samsung DeX profiles | Selection, launch and permissions remain independent. The Android Desktop component is not activated for them. |

## Launch the first Android Desktop screen

1. **Use the minimal example** from `main`, or create an Android project with one Activity. The example has no HeadSwap dependency, background service or USB permission. It was added after 0.4.1 and works with that public APK. [Sources and build commands](../examples/component-activity/README.md).
2. **Choose your own identifier and signature.** For distribution, specify a stable `applicationId`, retain the publisher key and increment `versionCode` on updates. The author's package installs alongside HeadSwap and DriveDeck. A debug build suffices for local example verification. [Android app signing](https://developer.android.com/studio/publish/app-signing).
3. **Expose the entry point.** Export one enabled Activity with `android.intent.action.MAIN` and `android.intent.category.LAUNCHER`, and allow resizing with `android:resizeableActivity="true"`. Do not require a private permission at this entry point. HeadSwap discovers launchable Activities and rechecks export status, permissions and package ownership before launching. [Discovery in 0.4.1](https://github.com/SadykovIV/headswap_desk/blob/v0.4.1/android/app/src/main/java/com/headswap/desk/desktop/AndroidDesktopActivity.kt#L254-L274) · [Entry point validation](https://github.com/SadykovIV/headswap_desk/blob/v0.4.1/android/app/src/main/java/com/headswap/desk/desktop/DesktopAppPane.kt#L130-L155).
4. **Install and verify through the head unit.** On Android 13 or later, install HeadSwap Desktop 0.5.1 and your APK. Select Android Desktop, activate access normally and connect to the CarLife head unit or USB emulator. Open the head unit catalog, then your application. The example displays the display ID and window density. The head unit launch must use a positive ID. Tap the example button, press Back and reopen it through the catalog. [Installation and activation](../INSTALL.md).
5. **Verify lifecycle.** During projection, switch applications and return. Reconnect USB. The application should restore its own state. Display IDs may change between sessions. After changing HeadSwap resolution or DPI, start a new session and compare window details. Read UI dimensions from the head unit Activity context. The phone's original system DPI must remain unchanged. [Android multiple displays](https://developer.android.com/develop/ui/compose/layouts/adaptive/support-connected-displays).

To diagnose from a workstation, check whether the entry point is registered. Substitute the test device serial and your package name. The following uses the example package.

```sh
adb -s "$SERIAL" shell cmd package resolve-activity --brief \
  -a android.intent.action.MAIN -c android.intent.category.LAUNCHER com.example.headswap.displayinfo
```

The command should return `com.example.headswap.displayinfo/.DisplayInfoActivity`. Verify actual launch by tapping in the HeadSwap catalog. Launching with `adb shell am start` would test the shell user's different privileges. If the icon is missing, check the package installed for the current Android user, Activity filter and state. If the phone interface is shown, check the launch origin and whether a separate phone task using `singleTask` is being reused. [Multi-display activity launch rules](https://source.android.com/docs/core/display/multi_display/activity-launch).

## Component updates and removal

In **Settings → HeadSwap Desktop components**, the main application, DriveDeck and every installed profile have a card with name and version. Independent profiles offer Update from APK and Remove component. The publisher must use the same package and signing key for updates. HeadSwap's certificate is required for compatible DriveDeck; publishers sign their own profiles independently. [Installing and updating a profile](../sdk/desktop-panel-v1/DEVELOPER-GUIDE.md).

## Information for maintainers of a first Android Desktop component

For pilot discussions, prepare the package and entry Activity class, public test release link, APK SHA-256, SHA-256 fingerprint of the publisher's **public** certificate, minimum Android version and requested capabilities. Separately provide head unit test results: where the window opened, Back and reconnection behavior, and display DPI. The private key remains with the publisher. Local integration only requires installing the signed APK and selecting its profile on the home screen. Future centralized distribution requires a separate admission process. [Admission and implementation plan](DESKTOP-COMPONENT-API.md).
