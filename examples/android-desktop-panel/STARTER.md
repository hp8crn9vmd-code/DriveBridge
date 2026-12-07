# Full-screen Android Desktop profile

The `starter` variant shows a minimal desktop with its own bottom button row. The project has two parts. `PanelActivity.java` connects to HeadSwap through the public SDK and manages its lifecycle. `StarterScreen.java` builds the UI and obtains available application shortcuts through Android. The example was independently developed for HeadSwap.

### Build and install

From the extracted SDK kit root with JDK 17, Android SDK Platform 37 and Build Tools 36.0.0, run the command for your operating system.

```sh
./gradlew :app:assembleStarterDebug
```

```bat
gradlew.bat :app:assembleStarterDebug
```

Install `app/build/outputs/apk/starter/debug/app-starter-debug.apk` in the same Android user profile as [HeadSwap Desktop 0.5.1](https://github.com/SadykovIV/headswap_desk/releases/download/v0.5.1/HeadSwap-Desktop-0.5.1.apk). Open **Profile → Starter Desktop**, verify the publisher and confirm selection. Grant separate music consent for track testing. Open the head unit session. In the source repository use `./android/gradlew -p examples/android-desktop-panel :app:assembleStarterDebug` instead of the command above.

| Identifier | Value |
|---|---|
| APK | `com.example.headswap.panel.starter` |
| Activity | `com.example.headswap.panel.PanelActivity` |
| MODE_ID | `open-dashboard-starter` |
| SDK client class | `com.headswap.desk.component.api.ProfileSession` |

### Verify on the head unit

1. On the home screen, select an installed application by name and package. HeadSwap opens its window beside the panel. For a single-window Android application, the host may request confirmation of transfer from the phone.
2. Select **Home**. The profile's own list appears. **Head unit catalog** opens the standard HeadSwap catalog. **Back** forwards a request to the active window.
3. Select **Music** to hide or restore the card, and **Side** to switch sides. With music consent and an active player, the card shows the actual track. **Play / pause** sends a request to the player.
4. End the session and reconnect. The Activity receives a new `ProfileSession` object. If the session is unavailable, an explanation appears. **Home** repeats the check after connection recovery.

### Adapt

The `app/src/starter` directory contains the Activity, UI and additional `DASHBOARD` and `PROFILE_CHROME` metadata. The main action, category and API version are declared in `app/src/main/AndroidManifest.xml`. When creating your own app, specify a unique `applicationId`, `MODE_ID` and display name. Record the Activity name and preserve your signing key for updates.

After the Activity appears on the child display, call `setDashboardLayout(musicVisible, musicOnRight, targetVisible, dockHeightPx)`. The example reports the measured dock height in physical pixels of the current window. When `targetVisible = false`, HeadSwap expands the author's interface while retaining the launched task. Before the first frame appears, the host may reject the request. The example retries the current layout several times and offers a manual retry.

To launch an Activity, pass the exact `ComponentName` from the `MAIN/LAUNCHER` query results. Returned `true` means the request was queued. The host confirms application placement. All calls run on a worker thread. After `onStop`, the application stops polling the player and discards old request results.

Availability of each operation is checked separately through `canUseProfileChrome()`, `canLaunchApps()`, `canOpenCatalog()` and `canUseMedia()`. The music card requires only user consent in HeadSwap. The profile does not request Android permissions or add virtual displays, USB handlers or background services.
