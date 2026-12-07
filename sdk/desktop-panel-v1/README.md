# SDK v1 for independent HeadSwap profiles

**Profile API v1 · [HeadSwap Desktop 0.5.1](https://github.com/SadykovIV/headswap_desk/releases/tag/v0.5.1) · Android 13+.** The author supplies their own APK, signs it with their own key and defines the launcher interface, settings and features. The user selects it through **Profile on the home screen**. **CarBridge** refers to a separate entry in this list. All independent v1 profiles use the Android Desktop engine. HeadSwap manages the parent display, input, application placement, CarLife and HUD. A full-screen profile draws its own dock and home screen.

**Start here:** [Independent project from scratch, full API, installation, signing, updates and diagnostics](DEVELOPER-GUIDE.md). [Working full-screen example](../../examples/android-desktop-panel/STARTER.md).

## 1. Register a launcher

Specify your own stable package name and a separate exported Activity. The class name forms part of the profile identity. For CarBridge, the author declares `MODE_ID=carbridge`; other authors choose their own values. Lowercase Latin letters, digits, periods, hyphens and underscores are allowed, up to 64 characters total. Identical mode names in two APKs do not combine their signatures. If two CarBridge adapters are installed, the user selects the exact component. Application name and icon alone do not establish publisher identity.

```xml
<manifest xmlns:android="http://schemas.android.com/apk/res/android">
    <!-- Required only if the launcher lists installed applications. -->
    <queries>
        <intent>
            <action android:name="android.intent.action.MAIN" />
            <category android:name="android.intent.category.LAUNCHER" />
        </intent>
    </queries>
    <application android:label="My launcher">
        <activity android:name=".PanelActivity" android:label="My desktop"
            android:exported="true" android:resizeableActivity="true"
            android:launchMode="standard">
            <intent-filter>
                <action android:name="com.headswap.desk.action.DESKTOP_COMPONENT" />
                <category android:name="android.intent.category.DEFAULT" />
            </intent-filter>
            <meta-data android:name="com.headswap.desk.component.API_MAJOR" android:value="1" />
            <meta-data android:name="com.headswap.desk.component.PROFILE" android:value="android-desktop" />
            <meta-data android:name="com.headswap.desk.component.MODE_ID" android:value="routeboard" />
        </activity>
    </application>
</manifest>
```

The panel entry point supports `standard` or `singleTop`. Keep ordinary document mode and disable task reparenting. If the author also releases a standalone phone product, use a separate panel Activity or install a separate APK. The specified filter is sufficient for profile operation; registration as system `HOME` or USB handler is unnecessary.

## 2. Integrate the contract

The quickest approach is to copy the supplied **`headswap-desktop-profile-sdk-v1-dev.aar`** into `app/libs/` in your Android project and add the dependency in `app/build.gradle.kts`. There is no need to install the SDK as a separate phone application.

```kotlin
dependencies {
    implementation(files("libs/headswap-desktop-profile-sdk-v1-dev.aar"))
}
```

To obtain a completely independent project, use the local SDK ZIP. [Build the library and integrate the AAR](BUILDING.md). When developing inside the repository, use the Gradle library project instead of the AAR if desired. Choose one option to avoid duplicate classes in the APK. [Profile source and Gradle settings](../../examples/android-desktop-panel/README.md) · [Original AIDL v1](src/main/aidl/com/headswap/desk/component/api/IDesktopPanelSession.aidl).

HeadSwap creates a child window, opens the selected profile Activity in it and passes the current session descriptor. Obtain the client from the Activity Intent. On a new Intent, use a new client; do not retain the Binder between launches. Below, `target` is the exact `ComponentName` from the `MAIN/LAUNCHER` query for the user-selected shortcut.

```kotlin
// Activity field. Close the executor in onDestroy().
private val worker = java.util.concurrent.Executors.newSingleThreadExecutor()

// In the current Activity handlers, session is the client from ProfileSession.from(intent).
openAppButton.setOnClickListener {
    val current = session ?: return@setOnClickListener
    worker.execute {
        if (!current.requestLaunch(target)) runOnUiThread {
            showStatus("Reopen the profile or choose another application")
        }
    }
}
allAppsButton.setOnClickListener {
    val current = session ?: return@setOnClickListener
    worker.execute { current.openCatalog() }
}
```

`true` means the request was accepted for subsequent open-window verification. The host checks UID, current session, signer and target Activity availability. The target needs an exported MAIN/LAUNCHER entry point without a special permission. Ordinary panels use targets with `standard` or `singleTop` launch mode, ordinary document mode and no Activity reparenting between tasks. A full-screen profile with `PROFILE_CHROME=true` may request a public `singleTask` Activity. If Android may transfer it from the phone, the user decides in a HeadSwap dialog. Leaving the panel or closing the USB session revokes the descriptor. The author can draw the interface and implement its functions using ordinary Android facilities within its own Activity.

### Microphone and voice channel

The SDK separately reserves `CAP_MICROPHONE_INPUT` and `CAP_VOICE_CHANNEL`. In Profile API v1, `canUseMicrophone()` and `canUseVoiceChannel()` return `false`. Separate flags are needed because obtaining microphone audio and having a head unit voice route are different conditions. SDK v1 declares no recording permission, records no audio and opens no audio stream. A profile may show its own voice actions only when the capability is available in future versions. Separate consent, source and direction selection, audio focus, revocation at session end and call policy must be defined before adding audio methods.

## 3. Install and select a profile

Install the author's APK through the Android system installer. While the head unit connection is stopped, select **Profile** on the HeadSwap home screen, choose the desired name and check package, Activity, version and certificate SHA-256. Select **Use**. Then connect to CarLife. HeadSwap saves the selection for the current Android user. For an ordinary panel, Home returns to the HeadSwap catalog. A full-screen profile can reveal its own home screen while retaining the navigator window.

If the list shows **CarBridge · not installed**, install an APK implementing the contract above. Standalone CarBridge Offline v0.43 does not declare this entry point. The SDK includes independent examples of a full-screen profile, ordinary panel and HeadSwap music panel, each with its own package and identifiers. [Example sources and verification](../../examples/android-desktop-panel/README.md).

## 4. Release updates independently

Open **HeadSwap Desktop components** on the phone. Each installed package has a card with component name, version, and **Update from APK…** and **Remove component…** actions. For an APK containing one profile, the card title comes from the Activity's localized `android:label`. If one APK exports multiple profiles, the shared card uses the application name. The application's `android:description` can identify the publisher and adapter purpose. Android confirms replacement or removal of the entire APK, including all profiles.

The author may add optional `ProfileContract.META_UPDATE_PAGE` metadata to the Activity and specify an HTTPS update page for that component.

```xml
<meta-data android:name="com.headswap.desk.component.UPDATE_PAGE"
    android:value="https://publisher.example/headunit/releases" />
```

Replace the example address with the publisher's page. **Developer update page** opens it when selected. The user downloads the publisher APK and selects the file on the card. Without an address, file-based updates remain available. HeadSwap checks package, current signing certificates, increasing `versionCode`, Android version and compatible Activity. Stop projection before replacing or removing an active component.

Retain `applicationId`, Activity name, `MODE_ID` and publisher key. Increase `versionCode`, release the APK through your own channel and install updates over the previous version. New screens, grid, favorites and panels within your Activity can ship without updating HeadSwap. A signer or profile identity change requires a new explicit selection. Never share the private key. The prototype detects installed APKs. An integrated version downloader for third-party profiles and signed publisher registry belong to the next stage.

## 5. Checks before delivering to users

- The profile appears on the home screen, with package and certificate displayed when selecting it. Android Desktop and DriveDeck launch normally without this APK.
- The HeadSwap parent screen and buttons appear, with the author's UI in the working area. Open an application from the author's grid and verify return to the author's home screen or the HeadSwap catalog according to profile type. Profile code requests neither the shared HeadSwap key nor USB or wireless debugging permissions.
- Resize your panel and verify accurate touch targeting. The primary phone screen retains its DPI. After closing the profile, changing packages or disconnecting USB, a request using an old descriptor must not launch an application.
- Panel failure, removal or incompatible update returns the user to the standard catalog. A profile with an unknown API major version is not offered. Active projection must not enter a restart loop.

## Full-screen profile with custom interface

An ordinary panel implements only `DESKTOP_COMPONENT`. To draw a home screen, bottom panel, favorites and other profile elements, additionally declare two boolean metadata entries on the same Activity.

```xml
<meta-data android:name="com.headswap.desk.component.DASHBOARD" android:value="true" />
<meta-data android:name="com.headswap.desk.component.PROFILE_CHROME" android:value="true" />
```

The full-screen window belongs to your APK. HeadSwap displays a separate application window over the portion of the workspace reserved by the profile for navigation. Supply bottom panel height in current **head unit screen** pixels. When opening your own grid, keyboard or shade, return the full screen to the profile, then show the running application again. Set layout state on opening and when the interface changes. Store placement settings in your own APK.

```java
// Left music widget, application on the right, and 39 dp for the custom bottom panel.
int dockHeightPx = Math.round(39 * getResources().getDisplayMetrics().density);
session.setDashboardLayout(true, false, true, dockHeightPx);
// Custom grid or shade is open.
session.setDashboardLayout(true, false, false, dockHeightPx);
```

A worker thread can also invoke `sendDashboardAction(ProfileContract.DASH_BACK)` or `DASH_NAVIGATION`. On `false`, keep the profile interface accessible. The profile selects its own labels, icons, spacing and button functions.

For the music card, the user grants separate permission when selecting a profile. Check `session.canUseMedia()`. `getNowPlaying()` returns title, artist, state and small artwork of an available media session, or `null`. `sendMediaCommand()` accepts `MEDIA_PREVIOUS`, `MEDIA_PLAY_PAUSE` and `MEDIA_NEXT`. Stop polling when the screen closes. The profile does not need access to all notifications. [SDK sources](src/main/java/com/headswap/desk/component/api) · [Component design](../../docs/DESKTOP-COMPONENT-API.md).
