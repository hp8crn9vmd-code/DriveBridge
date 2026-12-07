# DriveBridge production build

The release workflow requires private DriveBridge signing secrets and verifies continuity against the preceding signed release. Keep the application ID and signature-protected display API unchanged. For authorized local DriveDeck adaptation, use the pinned source build or verify and re-sign the exact upstream adapted APK with `tools/drivedeck-companion/resign_verified.py`. Both APKs must have the same signing certificate. Do not distribute third-party binaries without appropriate rights.

The historical upstream instructions follow.

---

# Building HeadSwap Desktop

The current release is **HeadSwap Desktop 0.6.13, versionCode 56**, with adapted **DriveDeck 0.6.9 code334**. [Release changes](docs/CHANGES-0.6.13.md) · [Test results](docs/TESTING-0.6.13.md).

Building the APK requires JDK 17 and Android SDK with API 37 and Build Tools 36.0.0. Set the JDK path in `JAVA_HOME` and the SDK path in `ANDROID_HOME`. Gradle downloads dependencies on the first run. The repository includes Gradle Wrapper 9.8.0.

From the project root on Linux or macOS, run:

```sh
cd android
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

On Windows, use the same commands, replacing `./gradlew` with `.\gradlew.bat`. The installable file is `android/app/build/outputs/apk/debug/app-debug.apk`. To verify the signature, run `apksigner verify --print-certs app-debug.apk` from the APK directory. The apksigner utility is part of Android Build Tools.

Gradle signs the debug APK with a local key. Android allows an installed package to be updated only with a compatible signature. Keep your key for subsequent updates.

To verify USB audio and the panel on a separate Android 13–17 emulator, also run `./gradlew :app:assembleDebugAndroidTest` in the `android` directory. Install the regular and test APKs on that emulator. Replace `emulator-5554` with its identifier from `adb devices`.

```sh
adb -s emulator-5554 install -r app/build/outputs/apk/debug/app-debug.apk
adb -s emulator-5554 install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb -s emulator-5554 shell am instrument --no-hidden-api-checks -w -e probe audio com.headswap.desk.test/com.headswap.desk.qa.CompatibilityProbe
python3 ../tools/qa/panel_probe.py --serial emulator-5554
```

The `probe audio` test verifies music and navigation tones from another UID and exclusion of alarm audio. The panel script measures the internal display transition ON → OFF → ON. It also verifies display recovery after connection loss and when the timer is not renewed. The code `INSTRUMENTATION_CODE: -1` indicates a successful test. The test APK is not part of the driver build.

## Additional DriveDeck profile

Ready-made phone APKs and the activation procedure are described in the [installation guide](INSTALL.md).

The Android Desktop profile requires only the HeadSwap APK. The DriveDeck profile uses a separate package, `ru.drivedeck.headswap`. It accesses the secondary display service through a signature-level permission. If building this pair yourself, sign both APKs with the same key. A companion signed with your local key cannot connect to HeadSwap signed by another developer.

The current release is built from original DriveDeck 0.6.9, **code331**. Download the APK from the author's release. `profiles.py` pins the input SHA-256; `build.py` verifies it, selects the `patch_069.py` adapter, and builds **code334**. Unknown original APKs are rejected before patching. This requires Python 3, JDK 17, an SDK with `platforms/android-37.0` and `build-tools/36.0.0`, Apktool 3.0.3, and the same standard debug keystore used to sign HeadSwap. The `--work` destination must be a separate output directory. [Original DriveDeck release](https://github.com/RotkivKiv/DriveDeck-Updates/releases/tag/stable-code331) · [Build command, options and checksums](tools/drivedeck-companion/README.md#%D0%BF%D0%B5%D1%80%D0%B5%D1%81%D0%B1%D0%BE%D1%80%D0%BA%D0%B0)

## Component updates

Each supported package is explicitly listed in `DesktopComponent`. For DriveDeck, publish a file named like `DriveDeck-HeadSwap-0.6.9-code334.apk` in the HeadSwap repository's GitHub Releases. It can be in a regular `vX.Y.Z` release or a separate `component-drivedeck-334` release. The catalog selects the highest compatible build number independently of the HeadSwap version, including published prereleases. The APK must have the HeadSwap signature and the versionName and versionCode corresponding to its filename. GitHub provides size and SHA-256 digest; the catalog does not display files missing these fields, drafts or third-party links.

After installing both APKs and the test APK on a disposable emulator, run `adb -s emulator-5554 shell am instrument -w -e probe components com.headswap.desk.test/com.headswap.desk.qa.CompatibilityProbe`. This test verifies rejection of a foreign package, repeated version and file with an invalid checksum. For an end-to-end check, update an earlier DriveDeck from Components using the Android system installer and verify that application selections are preserved.

Both APKs compile the window scaling formula and touch buffer from shared sources in `tools/drivedeck-companion/shared`. `MotionDispatchBuffer` coalesces outdated movements while preserving gesture boundaries and command order. Transactions `desktopRenderConfig()` (11) and `appRenderConfig()` (12) convey the current display and selected application's parameters; older hosts use the previous compatible calculation. In HeadSwap Desktop 0.6.3, the head unit notification shade is temporarily disabled by a global flag: the presence of notification methods in the companion does not enable it. Phone pairing notifications and instrument cluster data transmission operate independently.

## Components and licenses

The base is HeadSwap revision `77dc69c`. Android application source code is distributed under GPL-3.0. Licenses for scrcpy, Kadb and Shizuku are in `android/app/src/main/assets/dex/`; licenses for Golos Text and JetBrains Mono are in `android/app/src/main/assets/licenses/`. Rights to the original DriveDeck application remain with its rights holder. [HeadSwap license](LICENSE) · [Original HeadSwap revision](https://github.com/YegorkaPomidorka/headswap/commit/77dc69c)
