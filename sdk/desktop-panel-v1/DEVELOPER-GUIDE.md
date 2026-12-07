# Developing and releasing a profile for HeadSwap Desktop

A profile is a separate Android application with its own name, interface, settings and signature. Once installed, it appears in the **Profile list on the HeadSwap home screen**. Users select it just like built-in modes. HeadSwap source code, modifications to its APK, the HeadSwap team's signing key and registration with the host developer are not required.

This guide covers **HeadSwap Desktop 0.5.1, Profile API v1, Android 13+**. V1 profiles also work with the 0.5.0 preview. The API version, HeadSwap version and profile APK version are independent. All external v1 profiles use the Android Desktop engine; they do not replace DriveDeck or Samsung DeX.

## 1. From an empty directory to an installed profile

Download the [Profile SDK v1 kit](https://github.com/SadykovIV/headswap_desk/releases/download/v0.5.1/HeadSwap-Profile-SDK-v1-dev.zip) and [HeadSwap Desktop 0.5.1](https://github.com/SadykovIV/headswap_desk/releases/download/v0.5.1/HeadSwap-Desktop-0.5.1.apk). On the computer, install JDK 17, Android SDK Platform 37 and Platform Tools (`adb`), preferably through Android Studio. Set `JAVA_HOME` to the JDK path and `ANDROID_HOME` to the Android SDK path. The kit includes the Gradle Wrapper. The first build downloads Gradle and the Android Gradle Plugin. The phone requires Android 13 (API 33) or newer.

**Shortest path:** extract the ZIP into `headswap-sdk`, enter that directory and run the commands below. Python 3.8+ is required only for generating a project; the ready-made example builds without Python. Substitute your own unique package, identifier and visible name. Reserve `CarBridge` and `carbridge` for their respective author.

```sh
python3 tools/new_profile.py ../RouteBoard --package org.example.routeboard --mode routeboard --name "My Desktop"
cd ../RouteBoard
./gradlew :app:assembleDebug
adb devices -l
adb -s SERIAL install -r app/build/outputs/apk/debug/app-debug.apk
```

On Windows PowerShell, use `py -3` instead of `python3` and `.\gradlew.bat :app:assembleDebug`. Replace `SERIAL` with a device listed by `adb devices -l`. Install the HeadSwap APK on the same phone if it is not already installed. First installation is also possible through the regular system APK installer. The script creates a **new directory**, keeps your project separate from the SDK and leaves one application variant inside (`debug` and `release` are build types). It does not write a signing key or modify another project's files.

On the phone, stop the active connection and head unit waiting state; in HeadSwap open **Profile → My Desktop**. Compare the package name and certificate fingerprint with your APK, then select **Use**. If necessary, grant access to player information. Activate HeadSwap normally and connect the vehicle or CarLife HeadUnit Emulator. Expected result: the head unit displays the home page and bottom buttons of **your** APK. Open the catalog and select an installed app: its window should accept touches while the dock remains accessible. Disconnect and reconnect the head unit; the profile should start a new session.

**For the example only:** from the extracted ZIP root run `./gradlew :app:assembleStarterDebug`. Output: `app/build/outputs/apk/starter/debug/app-starter-debug.apk`; its profile name is **Starter Desktop** (translated display name). In the same kit, `:app:assembleExampleDebug` builds the minimal panel, and `:app:assembleCarbridgePreviewDebug` builds the HeadSwap music example (historical build name). These are three separate examples. Android Studio can open the ZIP root or generated `RouteBoard` as a normal Gradle project.

## 2. Screen responsibilities

| Your APK | HeadSwap host |
| --- | --- |
| Home screen, catalog, icons, favorites, widgets, animations, themes and settings | Creates the head unit display and manages its lifecycle, video, input, USB/CarLife and instrument cluster |
| Select a public application the user wants to open | Validates the request and places the real application in a separate child window |
| Draw your own dock and report workspace dimensions | Reserves dock space, resizes the application window and retains its task while showing the home page |
| Show artwork, title and player controls with user consent | Reads the currently available media session and sends supported commands |

A small panel can use HeadSwap's built-in navigation. A fullscreen profile draws its own controls and catalog. It remains an ordinary Activity in its APK: this SDK cannot request a display address, inject code into the host or provide access to the microphone, USB, raw input or all notifications.

## 3. Integrating an existing launcher

If a launcher already exists, isolate its screen in a separate resizable Activity or Android flavor. Use a separate `applicationId` if the original application and profile must coexist. Move your views and data model into the profile Activity and route Open app, Back and layout changes through the public SDK. No USB handler, system overlay or custom projection service is needed. A standalone phone Activity can remain separate.

1. Copy `libs/headswap-desktop-profile-sdk-v1-dev.aar` from the ZIP to **`app/libs/`** in your project. Add `implementation(files("libs/headswap-desktop-profile-sdk-v1-dev.aar"))` to the dependencies in `app/build.gradle.kts`. The ZIP sources already include AIDL for inspection; do not compile the same interface again beside the AAR in your app. The built library adds no permissions, Activities or services.
2. Keep `applicationId`, the entry Activity class and `MODE_ID` stable. `MODE_ID` begins with a lowercase Latin letter or digit and matches `[a-z0-9][a-z0-9._-]{0,63}`. The visible name may be localized and changed. For a normal profile, the list entry uses the Activity label; the application name and `android:description` are useful in Components.
3. Declare the profile entry in the manifest. The example below is for a fullscreen profile with its own dock. For a small panel, omit `PROFILE_CHROME`; for a panel without music or separate layout, omit both `DASHBOARD` and `PROFILE_CHROME`.

```xml
<activity android:name=".PanelActivity" android:label="@string/app_name"
    android:exported="true" android:resizeableActivity="true" android:launchMode="standard">
    <intent-filter>
        <action android:name="com.headswap.desk.action.DESKTOP_COMPONENT" />
        <category android:name="android.intent.category.DEFAULT" />
    </intent-filter>
    <meta-data android:name="com.headswap.desk.component.API_MAJOR" android:value="1" />
    <meta-data android:name="com.headswap.desk.component.PROFILE" android:value="android-desktop" />
    <meta-data android:name="com.headswap.desk.component.MODE_ID" android:value="routeboard" />
    <meta-data android:name="com.headswap.desk.component.DASHBOARD" android:value="true" />
    <meta-data android:name="com.headswap.desk.component.PROFILE_CHROME" android:value="true" />
</activity>
```

For the entry Activity, use `standard` or `singleTop`, normal document mode and disabled task reparenting. Do not require a private permission to launch the Activity. To list applications, declare `MAIN`/`LAUNCHER` in `<queries>`, as in the included example. Obtain exact `ComponentName` values from `queryIntentActivities` results; a package name alone is insufficient. `QUERY_ALL_PACKAGES` is unnecessary for this catalog. [Android application visibility](https://developer.android.com/training/package-visibility/declaring).

## 4. Session, lifecycle and application launching

Obtain `ProfileSession.from(intent)` in `onCreate`. In `onNewIntent`, call `setIntent(newIntent)`, replace the reference and discard asynchronous results from the previous session. `null` is normal for standalone Activity launches or incompatible hosts: display Open the profile through HeadSwap and keep local settings operational. Do not persist the Binder to disk or pass it to services or another APK. In `onStop`, stop timers and player polling; release resources in `onDestroy`. Save your favorites and application identifiers, not window handles.

Run session calls on a worker thread and update UI on the main thread. A command returning `true` means the host accepted the request for processing; the application may still fail to open. On `false`, keep the catalog available. The host checks the active profile, UID, signature, visibility and launch eligibility; after USB loss, the old client is invalid. For automatic restoration, first await `onResume` and an accepted `setDashboardLayout`, then send one request. Cancel deferred restoration on manual selection, Home or leaving the screen. Do not loop until `true` is returned.

| `ProfileSession` call | Validation and return value |
| --- | --- |
| `getApiMajor()`, `supports(bit)` | Version and one known capability per call. Use separate checks for multiple bits. |
| `canLaunchApps()` / `requestLaunch(component)` | Opens a selected exported `MAIN/LAUNCHER` Activity without a special permission. A regular profile supports `standard` and `singleTop`. A fullscreen profile also permits `singleTask`; if an already-running app must move from the phone, the user confirms on the head unit. |
| `canOpenCatalog()` / `openCatalog()` | Requests the HeadSwap catalog. Draw a custom grid in your own Activity. |
| `canUseProfileChrome()` / `setDashboardLayout(musicVisible, musicOnRight, targetVisible, dockHeightPx)` | Controls the map area relative to the profile interface. `targetVisible=false` reveals your Activity while retaining the application task. |
| `sendDashboardAction(action)` | `DASH_BACK` requests Back for the target window; `DASH_NAVIGATION` returns the application area to host navigation; `DASH_PHONE_TOGGLE` requests a phone screen action according to its settings and with confirmation. |
| `canUseMedia()` / `getNowPlaying()` | Metadata for a visible music card or `null`. Access does not guarantee that music is currently playing. |
| `sendMediaCommand(command)` | `MEDIA_PREVIOUS`, `MEDIA_PLAY_PAUSE`, `MEDIA_NEXT`. `false` means the command was not sent. |

## 5. Layout, DPI and touch

Read dimensions from `resources.displayMetrics` of the **profile Activity on the head unit** and measure its container after layout. Do not use the phone's physical display metrics or change its `wm density`. Your APK owns the profile screen; the launched app window is drawn above it only within the allocated rectangle. With `musicVisible=true`, the host reserves 30% of the width on the selected side for the card; `false` returns that width to the app. Dock height is specified in head unit display pixels: for example, `round(46 * resources.displayMetrics.density)` for 46 dp. This version caps the reservation at 96 dp and one fifth of screen height, even if the profile requests more.

Use the same calculated size for your panel and `setDashboardLayout`. When opening the catalog, toggle `targetVisible` without restarting the map. Apply a new layout on size changes rather than scaling a finished screen. Keep a comfortable touch area for the dock, center its graphics and scale equally on both axes. Measure clock and battery text; allocate remaining space to indicators. Test a wide head unit and 4:3. [Android Activity support for resizable windows](https://developer.android.com/develop/ui/views/layout/support-multi-window-mode).

## 6. Music, voice and instrument cluster

For a music card, the user separately grants permission in the profile selector. HeadSwap itself must have access to the active media session. When `canUseMedia()` allows it, poll `getNowPlaying()` at a moderate rate only while the panel is visible. Show the title, artist, state and optional artwork (up to 192 × 192 px); clear the information on `null`. Send commands on user interaction. Do not store listening history without a separate feature known to the user.

The microphone and voice channel are reserved independently: in API v1, `canUseMicrophone()` and `canUseVoiceChannel()` return `false`, and there are no recording or audio exchange methods. The profile cannot subscribe to raw notifications through the SDK, replace the HUD channel or intercept system keys. A live navigation app can appear in a child window. HeadSwap manages the vehicle instrument cluster and HUD independently of the profile UI.

## 7. Updates, signing and removal

The user installs the first APK normally. After installation, **Settings → HeadSwap Desktop components** displays a card with the installed component name, version and package. If one APK provides multiple profiles, there is one card per package: Android installation and removal apply to the whole APK.

Create **your own persistent signing key** for distributing Android APKs. A debug signature is sufficient for local trial installation. For a public release, in Android Studio choose **Generate Signed Bundle / APK → APK**, your keystore and release configuration. Keep the private key outside the repository. Provide the certificate SHA-256 through a known channel and the file SHA-256 for download verification. These are different values. To verify the certificate of a built file, use this Android SDK Build Tools command:

```sh
apksigner verify --verbose --print-certs profile-release.apk
```

For updates, retain the package, class, mode ID and certificate, and increase **`versionCode`**. Changing only `versionName` is insufficient. Publish the signed APK and version. To show a link on the card, declare `com.headswap.desk.component.UPDATE_PAGE` on the Activity with the HTTPS page for **that exact APK**. The link is optional and leads to the author's page. It is not an automatic update catalog and does not initiate background installation.

The user stops projection of the selected component, selects **Update from APK…**, chooses the file and confirms installation in Android. HeadSwap checks the package, current signer set and increased version code; on mismatch, it does not open the installer. **Remove component…** invokes a separate system dialog. Cancellation leaves the application installed; removing the entire APK removes its profiles from the list. If the key is lost, the user has no normal route to update the installed instance through this card under a different signature. [Android release signing](https://developer.android.com/studio/publish/app-signing).

## 8. Troubleshooting

| Symptom | Check first |
| --- | --- |
| Profile missing from list | Compatible HeadSwap, same Android user, installed and enabled package; `DEFAULT` filter, Activity metadata, integer major `1` and ID case. Inspect the built APK's **merged manifest**. |
| `ProfileSession.from()` returned `null` | Activity opened directly or with a stale Intent. Open via Profile in HeadSwap and obtain a new client after reconnecting. |
| Blank area after selection | Await container dimensions and accepted layout. Show your own grid until there is a target. Verify the exact launcher component; for a warm `singleTask`, inspect the head unit dialog. |
| Missing track or unresponsive button | Check separate profile consent, HeadSwap media-session access, music panel visibility, active player and support for the specific command. |
| Touch is misplaced or map overlaps dock | Compare actual Activity dimensions, its `density`, `dockHeightPx`, music panel side and `targetVisible`. Do not calculate coordinates from the phone. |
| Update from APK… rejected | Stop active projection, verify `applicationId`, current certificate and increased `versionCode`; if Android requests permission for HeadSwap as an installation source, the user decides. |

Before distributing, test cold and repeated connection, selection among multiple profiles, SDK refusal handling, Home/Back and touch in a live window, two geometries and DPI, missing player, denied music access, updating under the original key and cancellation/confirmation of removal. Verify that ordinary Android Desktop restores its built-in interface after switching profiles and that phone display scale remains unchanged.

## 9. Kit contents and rebuilding the SDK

`libs/` contains the built AAR; `sdk-source/` contains corresponding Android library sources and tests; `api/` contains AIDL for inspection; `app/src/` contains three APK source examples; `tools/new_profile.py` generates a standalone project with your identity. `SHA256SUMS.txt` lists ZIP contents except the checksum file itself. On macOS/Linux, verify using `shasum -a 256 -c SHA256SUMS.txt`. Distribution terms for HeadSwap/SDK sources and examples are in the included `LICENSE` (GPLv3). The SDK does not include CarBridge APK or other authors' resources.

To rebuild the AAR and run its tests from the ZIP, execute `./gradlew -p sdk-source assembleRelease testDebugUnitTest` (Windows: `.\gradlew.bat -p sdk-source assembleRelease testDebugUnitTest`). The library is built in `sdk-source/build/outputs/aar/`. When changing your own panel, rebuild your APK; no host rebuild is necessary.

### Notification entry (optional capability 64)

A visible panel can call `getNotificationStatus(true)` about once per second. The returned Bundle contains `enabled`, `connected`, and `count`; it never contains notification text or PendingIntents. Hide the panel's native entry when `enabled` is false. Call `getNotificationStatus(false)` when the entry is hidden or the Activity pauses. While a native entry refreshes its visibility, HeadSwap hides its duplicate floating handle; a stale visibility lease expires automatically.

Call `openNotifications()` only after a click on that entry. HeadSwap displays its own notification shade on the current HU display. Card actions remain entirely in HeadSwap: only current same-user Activity PendingIntents are accepted, and the target receives a managed fullscreen window with Back/Home controls. Unknown/older hosts return no notification capability, so components must retain their previous UI without attempting the new IPC methods. Installing this SDK does not itself add a notification button to a third-party component; its author wires the native control.
