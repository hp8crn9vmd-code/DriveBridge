# HeadSwap Display example

A small Android application with separate package `com.example.headswap.displayinfo`. It can be opened on the phone or from the **Android Desktop** application list in HeadSwap Desktop 0.4.1 and later. It shows the display ID, density from Activity resources in DPI, and its current window size in pixels. The button counts taps and preserves the result across Activity recreation.

The application has one standard `MAIN/LAUNCHER` entry point. This APK opens in a separate desktop window. To create a launcher appearing in the HeadSwap Desktop 0.5.1 Profile menu, use the [Profile API v1 example](../android-desktop-panel/README.md).

## Build and install

JDK 17, Android SDK Platform API 37 and Build Tools 36.0.0 are required. Set the JDK path in `JAVA_HOME` and SDK path in `ANDROID_HOME`. Run the command from this example directory.

```sh
../../android/gradlew -p . :app:assembleDebug
```

On Windows, use the command-line wrapper.

```bat
..\..\android\gradlew.bat -p . :app:assembleDebug
```

The output file is `app/build/outputs/apk/debug/app-debug.apk`. Gradle signs it with the developer's debug key. To publish your own app, specify a unique `applicationId` and use your own permanent release key.

```sh
adb devices -l
adb -s SERIAL install -r app/build/outputs/apk/debug/app-debug.apk
```

Replace `SERIAL` with the test device identifier from the first command.

## Verify in HeadSwap

1. Launch HeadSwap Display from the phone application list. The primary display has ID 0. Select Test tap.
2. In HeadSwap, select **Android Desktop**, activate access and connect to CarLife. Open the head unit application list and select HeadSwap Display.
3. The head unit window should show a secondary display ID other than 0. Tapping in this window must change its counter. The numerical ID may change after disconnection and restart.
4. To verify a DPI change, stop the session, select another value in **Settings → Video settings**, and reconnect. To verify base DPI, leave this example outside **Correct application DPI**. Android may report increased internal buffer density for an application on that list.

The tested Activity uses its own context and attached window. It requires no USB, ADB, input or phone display permissions. [HeadSwap connection instructions](../../INSTALL.md)

## Verification run result

On a separate Android 17 / API 37 emulator, the example was built with a certificate different from published HeadSwap 0.4.1 (code 35). During a normal Android Desktop session, the test CarLife client transmitted a sidebar shortcut tap. `DisplayInfoActivity` became active on child display 4 at 128 DPI. Parent display 3 had 1280 × 720 and 128 DPI, and 92 video frames were received. The primary display stayed at 420 DPI before startup, during the session and after disconnection. The check used TCP on a test bench. Display IDs apply only to this run.
