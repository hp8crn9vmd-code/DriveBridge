# Android Desktop panel

For a custom launcher, start with the [full-screen starter variant](STARTER.md): it includes its own dock, Android application catalog and music card beside a running application. [Full SDK instructions](../../sdk/desktop-panel-v1/DEVELOPER-GUIDE.md).

Profile example for HeadSwap Desktop **0.5.1**, API v1. It has an independent package `com.example.headswap.panel`, its own version `1.0` and one exported `.PanelActivity`. It displays its window ID and geometry, Activity resource density and tap counter. A note occupies 30% of the window on the right. It can be moved left, hidden and restored; the author's APK draws the layout. This is a local interface example without music or route data. The example declares its own entry point and Android shortcut visibility query. The Open application button shows a local catalog and sends the selected package and Activity through the session Binder. The project uses the public Android SDK v1 library. Microphone and voice channel capabilities are reserved for future use. The panel indicates their unavailability in this host version, does not request microphone permission and does not start recording. It has no permissions, USB filter, background services or dependency on HeadSwap's private interface.

## Build

From the repository root on a machine with JDK 17 and Android SDK Platform 37:

```sh
./android/gradlew -p examples/android-desktop-panel :app:assembleExampleDebug
```

Output: `examples/android-desktop-panel/app/build/outputs/apk/example/debug/app-example-debug.apk`. This APK is for local development. For your own product, choose a unique package, publish under your permanent key and determine compatibility from the API version declared in the manifest. To verify publisher independence, sign the example with a key different from the host key; standard debug keys are often shared by projects built on the same machine.

The `carbridgePreview` variant contains the HeadSwap music panel. Its package is `com.example.headswap.panel.carbridgepreview`, version code 2. Publisher confirmation displays the name HeadSwap Music Panel. The HeadSwap team independently wrote the interface and prepared the graphics. Original CarBridge Offline is distributed separately by its author.

Build the variant using `./android/gradlew -p examples/android-desktop-panel :app:assembleCarbridgePreviewDebug`. The APK appears at `app/build/outputs/apk/carbridgePreview/debug/app-carbridgePreview-debug.apk` in the example directory. Both variants can be installed simultaneously.

The same example can be built using a separate binary AAR instead of the SDK project. Pass an absolute path with `-PdesktopPanelSdkAar=/path/to/sdk.aar` to the same Gradle command.

## Verify

Install [HeadSwap Desktop 0.5.1](https://github.com/SadykovIV/headswap_desk/releases/download/v0.5.1/HeadSwap-Desktop-0.5.1.apk) and the example APK in the same Android profile. On the home screen, open Profile, select Demo Panel, verify the proposed package, Activity and certificate SHA-256, and select Use. It runs on the Android Desktop engine. Connect the head unit. HeadSwap owns the parent display and sidebar. The example window should open inside it with a positive display ID. Select Test touch, move or hide the note. Select Open application, choose an installed shortcut and then return to the standard interface using host controls. Disabling or removing the selected component must leave the built-in desktop available.

For the music panel, install the `carbridgePreview` variant. Select CarBridge in the main profile list, confirm the publisher and decide whether to allow profile music access. Open the navigator in the HeadSwap workspace and start music in a player. Title, artist and artwork come from the active media session. If the player provides no artwork, the panel uses its own background. Previous track, play/pause and next track appear at the bottom. If data are unavailable, the panel displays an explanation. The profile reads only its available snapshot while its Activity is visible and stops polling when it closes. The host controls the navigation window, application selection, panel position and visibility.

The regular example for HeadSwap Desktop 0.4.1 using the Android `MAIN/LAUNCHER` filter is [in a separate project](../component-activity/README.md). [Panel contract](../../docs/DESKTOP-COMPONENT-API.md).

## Create your own mode

1. Specify your permanent `applicationId`, full Activity class name and display name. For the CarBridge author's adapter, this may be CarBridge. Publish under your own key and increase `versionCode` for updates.
2. In the exported, resizable Activity, preserve the action `com.headswap.desk.action.DESKTOP_COMPONENT`, category `android.intent.category.DEFAULT` and metadata `com.headswap.desk.component.API_MAJOR=1`, `com.headswap.desk.component.PROFILE=android-desktop`. Set a stable `com.headswap.desk.component.MODE_ID`: the example uses `example-panel`, while the author's adapter may use `carbridge`. The name determines the user-facing home screen profile label, while the ID identifies the mode within the package.
3. Add [SDK v1](../../sdk/desktop-panel-v1/README.md) and obtain `ProfileSession.from(intent)` in `onCreate` and `onNewIntent`. When `canLaunchApps()` returns true, pass the selected public `MAIN/LAUNCHER` Activity `ComponentName` to `requestLaunch`. To return to the standard catalog, check `canOpenCatalog()` and call `openCatalog()`. If the session is unavailable or a request is rejected, keep the panel UI operational. True confirms acceptance of the request, not placement of the other Activity.
4. Draw your own interface inside the Activity. The component can change its element layout. Application selection is forwarded to the host through the verified session. System Back and Home, selected task launch, display and transport remain the host's responsibility. A custom 70/30 layout does not create a second Android window or grant control over other applications or media sessions.
5. The user installs the APK, verifies package and certificate, and selects it via Profile on the home screen. Release compatible updates with the same package, class, mode ID and certificate.

The demo panel was written specifically for this example. The published standalone CarBridge v0.43 APK does not declare such an adapter. [Plan for the CarBridge author](../../docs/CARBRIDGE-PILOT.md).

The music example and the author's CarBridge profile install separately. Gradle variant name `carbridgePreview` and the previous package are retained for updating existing examples. The CarBridge row on the home screen refers to the package with valid `MODE_ID=carbridge`.
