# Building and integrating HeadSwap Profile SDK v1

This separate Android profile library targets **HeadSwap Desktop 0.5.1** and is compatible with host preview 0.5.0. The AAR includes `ProfileContract`, `ProfileSession`, `ProfileNowPlaying` and the generated Binder interface. The library adds no permissions, Activities or services to the developer's manifest. The profile author signs the APK.

## Building the AAR

JDK 17 and Android SDK Platform 37 are required. Set `JAVA_HOME` to the JDK and `ANDROID_HOME` to the SDK. From the repository root run:

```sh
./android/gradlew -p sdk/desktop-panel-v1 assembleRelease testDebugUnitTest
```

On Windows use `android\gradlew.bat`. Output: `sdk/desktop-panel-v1/build/outputs/aar/headswap-profile-sdk-release.aar`. For offline builds add `--offline` if Gradle, Android Gradle Plugin 9.4.1 and test dependencies are already downloaded. Building the SDK independently requires no HeadSwap APK, signing keys, phone or AVD.

**Prebuilt AAR.** Copy the file from the ZIP into the profile project's `app/libs/`. If you built the AAR yourself, rename it to `headswap-desktop-profile-sdk-v1-dev.aar` for the following example. Add to `app/build.gradle.kts`:

```kotlin
dependencies { implementation(files("libs/headswap-desktop-profile-sdk-v1-dev.aar")) }
```

**Gradle source module.** Specify `com.android.library` version `9.4.1` in your project's plugin settings, include the module in `settings.gradle.kts` and add the application dependency. Here `../headswap_desk` is your local repository copy.

In `settings.gradle.kts`:

```kotlin
include(":desktop-panel-sdk")
project(":desktop-panel-sdk").projectDir = file("../headswap_desk/sdk/desktop-panel-v1")
```

In `app/build.gradle.kts`:

```kotlin
dependencies { implementation(project(":desktop-panel-sdk")) }
```

Use one dependency option. AIDL stubs are already in `classes.jar`. If you previously copied `IDesktopPanelSession.aidl` into the application, remove that copy before adding the library. Minimum Android version is API 33.

## Obtaining the session

Declare the profile Activity as described in the [SDK guide](README.md). Obtain the current session in `onCreate`. Replace it completely in `onNewIntent`, including standalone launches.

```java
private ProfileSession session;

@Override protected void onCreate(Bundle state) {
    super.onCreate(state);
    session = ProfileSession.from(getIntent());
}

@Override protected void onNewIntent(Intent intent) {
    super.onNewIntent(intent);
    setIntent(intent);
    session = ProfileSession.from(intent);
}
```

Import `com.headswap.desk.component.api.ProfileSession`. Public named constants are in `ProfileContract` in the same package. After a normal system launcher start, `from` returns `null`. The standalone UI and profile settings may continue working.

When a user taps a shortcut, call `session.requestLaunch(componentName)` with the exact public `MAIN`/`LAUNCHER` Activity, or `session.openCatalog()` to open the HeadSwap catalog. Before showing buttons, check `session != null` and `canLaunchApps()` / `canOpenCatalog()`. A result of `true` means the host accepted the request for processing. A result of `false` is possible after session revocation, for an unsuitable target or on Binder loss. The host rechecks signer, UID, target component and current window. Do not save the Binder across launches or pass it to other processes. An ordinary Intent can originate from any application and does not establish sender identity.

## Custom shell and bottom dock

A profile can draw its own desktop, dock, favorites and menu in an ordinary Android Activity. To place a separate maps window managed by HeadSwap over it, add **both** boolean flags to the Activity.

```xml
<meta-data android:name="com.headswap.desk.component.DASHBOARD" android:value="true" />
<meta-data android:name="com.headswap.desk.component.PROFILE_CHROME" android:value="true" />
```

When `session.canUseProfileChrome()` is available, submit interface state in a single `setDashboardLayout(musicVisible, musicOnRight, targetVisible, dockHeightPx)` call. The first two arguments determine music area visibility and side. When visible, it occupies 30% of the width. HeadSwap places an application, such as a navigator, over the remaining area. The last argument supplies the measured custom dock height in Activity display pixels. The host starts at 39 dp, accepts zero for auto-hide and limits the occupied space to the smaller of 96 dp and 20% of height. Use a worker thread and send only changed state. If the call returns `false` during opening, retry the **latest** state after the window appears.

For your home screen, favorites list, notification shade or input fields, submit `targetVisible=false`. The author's Activity receives the full area again. Then submit `true` to restore the already open application. Android IME handles focus and input in the author's fields. Commands `sendDashboardAction(ProfileContract.DASH_BACK)`, `DASH_NAVIGATION` and `DASH_PHONE_TOGGLE` are intended for taps on the visible dock. HeadSwap checks the active session and chooses the controlled window itself. Arbitrary key codes, text for other windows and display identifiers cannot be passed to these methods. When opening your home screen, preserve the desired state through `setDashboardLayout`. The `openCatalog()` call opens HeadSwap's own catalog.

The profile author stores the navigation application choice. When the user taps an item in your list, call `requestLaunch(componentName)` with the exact exported `MAIN/LAUNCHER` Activity or its public alias. A custom shell may request a `singleTask` application. If Android may move an already open phone window, the user decides in a HeadSwap dialog. Ordinary single-window panels still use applications with independent tasks. Without a specified target, `DASH_NAVIGATION` opens the general catalog. When the author's panel is completely covered by an application, control commands are blocked. Use `setDashboardLayout` to reveal your UI again.

## Active track and playback control

A music panel declares media capability access with the following element inside **its own Activity**. If already enabled for the custom shell, do not duplicate it.

```xml
<meta-data android:name="com.headswap.desk.component.DASHBOARD" android:value="true" />
```

When selecting a profile, the user separately decides whether to share current track information and enable player buttons. Neither a fresh installation nor existing trust in the signature grants this capability by itself. HeadSwap must have system media session access, for example through its previously configured notification access. The panel APK requires no Android permissions.

In the visible music area, poll the SDK on a worker thread, for example every two seconds. Dispatch UI updates to the main thread. Stop the timer and clear the track when hiding the area, ending the Activity or receiving `null`. Artwork is optional even when a track is available.

```java
if (session != null && session.canUseMedia()) {
    ProfileNowPlaying track = session.getNowPlaying();
    // Show an empty state if track == null. Otherwise use
    // getTitle(), getArtist(), isPlaying() and getArtwork().
}
// Execute when tapped in the panel, also on a worker thread.
boolean sent = session != null && session.sendMediaCommand(ProfileContract.MEDIA_PLAY_PAUSE);
```

`MEDIA_PREVIOUS`, `MEDIA_PLAY_PAUSE` and `MEDIA_NEXT` apply only to supported actions of the current local player. A result of `false` means the command was not sent. The host verifies UID, signature, selected profile, consent and music area visibility at each call. Artwork is returned as a reduced copy up to 192 × 192 pixels. The image and labels are intended for the current frame. For a live navigator, HeadSwap positions its window in a separate projection area.

## Reserved microphone and voice channel

`CAP_MICROPHONE_INPUT` and `CAP_VOICE_CHANNEL` identify two separate potential features. The current SDK has no commands for them. `canUseMicrophone()` and `canUseVoiceChannel()` return `false`. `supports(bit)` accepts one implemented bit. Zero, combinations of bits, unknown and reserved bits return `false`, even when the sender included them in its mask.

Future implementation requires separate user consent for a specific session and audio source. Before transmission, the host negotiates stream direction, format, microphone owner, audio focus and priority of the current voice operation. On locking, head unit disconnection or permission revocation, the host stops capture, closes the channel and invalidates granted access. Audio content is not written to reports. Navigation guidance and media player metadata remain separate capabilities. Declaring a bit does not enable recording or audio transmission.

[Build your own APK from the extracted SDK](DEVELOPER-GUIDE.md). The kit also contains library sources: `./gradlew -p sdk-source assembleRelease testDebugUnitTest`.
