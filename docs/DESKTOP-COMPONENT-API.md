# RFC. Independent desktop components for HeadSwap Desktop

**Profile API v1 is available in HeadSwap Desktop 0.5.1.** This RFC describes the original 0.5.0 contract and subsequent proposals. To implement a profile, use the [developer guide](../sdk/desktop-panel-v1/DEVELOPER-GUIDE.md). `API_MAJOR=1` identifies the contract version. The CarBridge adapter has its own `versionName` and `versionCode`. Registry publication and declarative cards belong to future stages.

## Version 0.4.1 boundary

An author can release an APK under their own package and signing key. An enabled, exported Activity with `MAIN` and `LAUNCHER` appears in the Android Desktop catalog after installation on the phone. This allows the interface to be tested on the head unit before integrating a profile. [App selection](https://github.com/SadykovIV/headswap_desk/blob/v0.4.1/android/app/src/main/java/com/headswap/desk/desktop/DesktopAppCatalog.kt#L16-L30) · [Activity launch](https://github.com/SadykovIV/headswap_desk/blob/v0.4.1/android/app/src/main/java/com/headswap/desk/desktop/DesktopAppPane.kt#L130-L150)

Version 0.4.1 has three built-in profiles. The main APK updates independently, and the additional APK catalog includes DriveDeck. Even for a local file, the installer verifies the package and HeadSwap signature. The private window service checks the DriveDeck UID and caller signature on every invocation. [Profiles](https://github.com/SadykovIV/headswap_desk/blob/v0.4.1/android/app/src/main/java/com/headswap/desk/dex/DesktopModePolicy.kt#L4-L60) · [Catalog](https://github.com/SadykovIV/headswap_desk/blob/v0.4.1/android/app/src/main/java/com/headswap/desk/update/ComponentCatalog.kt#L6-L41) · [APK verification](https://github.com/SadykovIV/headswap_desk/blob/v0.4.1/android/app/src/main/java/com/headswap/desk/update/ComponentPackages.kt#L47-L92) · [Service authorization](https://github.com/SadykovIV/headswap_desk/blob/v0.4.1/android/app/src/main/java/com/headswap/desk/embed/EmbeddedDisplayService.kt#L12-L32)

## Stage 1. Minimal host in project 0.5.0

**CarBridge is a separate profile in the main list alongside Android Desktop, DriveDeck and Samsung DeX.** Other installed adapters also appear as independent options. CarBridge and third-party profiles share one internal engine: HeadSwap Android Desktop. Its `AndroidDesktopActivity` owns the parent display and manages windows and input. In ordinary mode, the sidebar, catalog, Home and Back belong to HeadSwap. A profile with `PROFILE_CHROME=true`, including CarBridge, draws its own dock, home screen and menu in a **child Activity**. HeadSwap places the application window over it according to the layout state reported by the profile. The host determines window geometry, DPI and lifecycle. CarLife and the phone's system `HOME` retain their existing management. DriveDeck and Samsung DeX use their regular entry points. [Android Desktop root and navigation](https://github.com/SadykovIV/headswap_desk/blob/v0.4.1/android/app/src/main/java/com/headswap/desk/desktop/AndroidDesktopActivity.kt#L144-L173) · [Engine entry points](https://github.com/SadykovIV/headswap_desk/blob/v0.4.1/android/app/src/main/java/com/headswap/desk/dex/DesktopModePolicy.kt#L40-L60)

The author declares an entry point in the APK manifest.

```xml
<activity android:name=".HeadUnitDesktopActivity"
    android:label="CarBridge"
    android:exported="true" android:resizeableActivity="true">
    <intent-filter>
        <action android:name="com.headswap.desk.action.DESKTOP_COMPONENT" />
        <category android:name="android.intent.category.DEFAULT" />
    </intent-filter>
    <meta-data android:name="com.headswap.desk.component.API_MAJOR"
        android:value="1" />
    <meta-data android:name="com.headswap.desk.component.PROFILE"
        android:value="android-desktop" />
    <meta-data android:name="com.headswap.desk.component.MODE_ID"
        android:value="carbridge" />
    <meta-data android:name="com.headswap.desk.component.DASHBOARD"
        android:value="true" />
    <meta-data android:name="com.headswap.desk.component.PROFILE_CHROME"
        android:value="true" />
</activity>
```

Metadata is placed on the Activity. `PROFILE=android-desktop` identifies the supported engine. `MODE_ID=carbridge` associates the entry with the CarBridge profile in the main list. `MODE_ID` is optional for other modules. Functionality and APK releases remain the author's responsibility. Any process can invoke the exported Activity. It must safely handle standalone launches and must not trust incoming extras containing display IDs. The `MAIN`/`LAUNCHER` entry allows the APK to run as a normal app in 0.4.1.

**Host operation**

1. The host declares `<queries>` for `DESKTOP_COMPONENT` and `DEFAULT`. For the current Android user, it checks `enabled`, `exported`, Activity accessibility to the host, `API_MAJOR=1`, `PROFILE=android-desktop`, package and full Activity name. A shared UID, unknown profile or invalid `MODE_ID` excludes a candidate. [Android package visibility](https://developer.android.com/training/package-visibility/declaring)
2. The author supplies the APK and separately provides the public certificate fingerprint. After installation, the user opens the **main profile selector**, selects CarBridge or another author's profile, and verifies the package and fingerprints before confirming. CarBridge cannot be selected without its adapter installed. Candidates with identical names are displayed separately. The host stores the full `ComponentName`, Android user serial number and set of SHA-256 fingerprints of current signers. Selection can be reset. A new certificate requires new confirmation. [SigningInfo](https://developer.android.com/reference/android/content/pm/SigningInfo)
3. The root creates a window via `DesktopAppPane` / `EmbeddedSessionRegistry` and checks the profile, session generation, signer, permissions and display ownership. The target is an explicit `ComponentName`; the display is a child ID distinct from zero and the parent ID. The module does not receive the parent ID. If the module crashes, the host releases its slot and shows the catalog. Home returns there as well; Back operates within the active window. [0.4.1 launch path](https://github.com/SadykovIV/headswap_desk/blob/v0.4.1/android/app/src/main/java/com/headswap/desk/desktop/DesktopAppPane.kt#L130-L150) · [Android launch rules](https://source.android.com/docs/core/display/multi_display/activity-launch)

To verify Activity registration on a test phone, run:

```sh
adb -s "$SERIAL" shell cmd package query-activities --brief --user current \
  -a com.headswap.desk.action.DESKTOP_COMPONENT -c android.intent.category.DEFAULT
```

The command checks the manifest filter. The entry point may use `standard` or `singleTop` with `documentLaunchMode="none"` and `allowTaskReparenting="false"`. Default values are suitable. This lets the adapter open a separate task even if its application is running on the phone. The host sets the child display through `ActivityOptions.setLaunchDisplayId` or the backend equivalent and verifies actual placement. If the display does not match, the host leaves the catalog available without moving or closing the phone task. [ActivityOptions](https://developer.android.com/reference/android/app/ActivityOptions#setLaunchDisplayId(int))

**Launching an app from a panel.** The host places a `Bundle` under `com.headswap.desk.extra.DESKTOP_SESSION` in the selected panel's Intent, containing the temporary Binder `session`. On shortcut selection, the panel invokes `IDesktopPanelSession.requestLaunch(packageName, activityName)` with the package and full class name. The host verifies the selected publisher's UID, trust, active window and availability of a public `MAIN`/`LAUNCHER` Activity. A `true` response means the request was accepted for processing. This API accepts no arbitrary Intents, input or display IDs. Changing panels revokes the previous Binder. Standalone Activity launches do not require the Binder either. [Public panel SDK](../sdk/desktop-panel-v1/README.md)

**Custom shell.** The optional `DASHBOARD=true` and `PROFILE_CHROME=true` together allow an author to draw a desktop and dock across their Activity's entire area. HeadSwap places a child navigation window over it with its own input and DPI. `setDashboardLayout` reports music position and visibility, app visibility and measured bottom-dock height. The profile can open its own menu and then restore the already-open map. A regular panel uses one window. [Layout contract](../sdk/desktop-panel-v1/BUILDING.md#custom-shell-and-bottom-dock)

**Player access.** The user separately authorizes reading the current track and controlling playback in the selection dialog for a particular panel. Existing APK trust alone does not grant music access. When a local player is available, `ProfileSession.getNowPlaying()` returns the title, artist, state and optional reduced-size artwork. Three commands select the previous track, next track, and toggle play/pause. Each operation requires a visible panel window, valid session, unchanged signature, UID and consent. [Using the Media API](../sdk/desktop-panel-v1/BUILDING.md#active-track-and-playback-control)

## Future catalog and update delivery

The local 0.5.0 test uses only installed APKs. A signed registry is proposed for later component distribution. The author submits the package, Activity name, public certificate fingerprint, compatibility, release address, license and support contact. For each build, the registry records `versionCode`, minimum Android version, URL, size and file SHA-256. The host verifies the index signature using an embedded public key, then compares the downloaded APK against the registry entry. The private key remains with the publisher.

Download ends by handing the verified file to the system installer for user confirmation. An installed APK can also be discovered without downloading it. Unknown signatures, downgrades, incompatible APIs, name mismatches or publisher revocation leave the component inactive. Single-key rotation requires a newly approved entry and an Android-verified signing lineage from the previously pinned certificate. APKs with multiple current signers require verification of the entire set. On package replacement or removal, the host revokes active session permissions and checks the entry again. [Android signer and rotation information](https://developer.android.com/reference/android/content/pm/SigningInfo)

Example future registry entry for the CarBridge adapter.

```json
{
  "schemaVersion": 1,
  "kind": "desktop-ui",
  "profile": "android-desktop",
  "modeId": "carbridge",
  "packageName": "com.example.carbridge.headswap",
  "activity": "com.example.carbridge.headswap.HeadUnitDesktopActivity",
  "apiMajor": 1,
  "capabilities": [],
  "signerSha256": "<publisher certificate SHA-256>",
  "release": {
    "versionCode": 1,
    "minSdk": 33,
    "apkUrl": "<approved HTTPS APK URL>",
    "apkBytes": 123456,
    "apkSha256": "<SHA-256 of this APK>"
  }
}
```

## Stage 2. Actions and cards on the host desktop

A later stage will allow authors to describe their own card sets for placement by HeadSwap. In the current test build, the author draws the dock and manages their own shell, while the host validates requests and places the app window.

For an Open navigation button, the module provides text, an action and a target. HeadSwap places the button, waits for a tap, checks the target's availability to the module itself and launches it in its own slot. Layout and input belong to the host. Permission is limited to the publisher UID, Android user, profile and session generation. Head unit disconnection, profile changes, Binder death or APK replacement revoke it. Window limits, pixel budget and confirmed Surface release remain in force. [Geometry restrictions](https://github.com/SadykovIV/headswap_desk/blob/v0.4.1/android/app/src/main/java/com/headswap/desk/dex/EmbeddedDisplayPolicy.kt#L5-L48) · [Window ownership](https://github.com/SadykovIV/headswap_desk/blob/v0.4.1/android/app/src/main/java/com/headswap/desk/embed/EmbeddedSessionRegistry.kt#L116-L154)

Declarative music cards can use the player access already implemented for an open Activity. The new contract is versioned independently of the private DriveDeck AIDL. [Current DriveDeck interface](https://github.com/SadykovIV/headswap_desk/blob/v0.4.1/android/app/src/main/aidl/com/headswap/desk/embed/IEmbeddedDisplayGateway.aidl#L5-L27)

The SDK separately reserves `CAP_MICROPHONE_INPUT` and `CAP_VOICE_CHANNEL` for microphone and voice-channel access. Neither is available in 0.5.0. User permission, source, stream direction, audio focus and revocation upon locking or disconnection must be agreed first. [Reserved capabilities](../sdk/desktop-panel-v1/BUILDING.md#reserved-microphone-and-voice-channel)

## Acceptance criteria by stage

- **0.5.0 baseline.** Two APKs with the same `MODE_ID=carbridge` but different signing keys are individually selectable. An update with the same certificates retains selection. Trust reset, changed signature, incompatible API and disabled Activity cannot launch the selected panel.
- CarBridge is selected directly in the main profile list. Launching it starts the normal Android Desktop root and then the CarBridge interface in a child area. Selecting ordinary Android Desktop, DriveDeck or Samsung DeX does not start the adapter. A warm Activity on the phone and disappearance of the child window during startup are checked.
- The session survives rotation, head unit DPI changes, shell death, package removal and a new USB session. The phone display retains its previous scale and system `HOME`.
- **Music panel.** Without access consent, after minimizing the panel or after head unit disconnection, reading returns an empty result and player commands are rejected. A test module cannot use another window's ID or a stale Binder, or launch a protected Activity using host privileges.
- Diagnostics display package, API version, stage and reason for returning to the built-in desktop. Music, routes and window content are not included in exported reports.

[Working example for 0.4.1](../examples/component-activity/README.md) · [CarBridge pilot](CARBRIDGE-PILOT.md)
