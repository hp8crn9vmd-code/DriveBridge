# HeadSwap Desktop 0.6.13 verification

One build of `com.headswap.desk`, `versionCode 56`, with DriveDeck 0.6.9 (334) was tested on five Android 13–17 emulators (API 33–37). All five checks passed on each version: first launch, settings, activation behavior, surface timestamps and media stream synchronization. On Android 13 and 17, actual activation through ADB was also performed: `HEADSWAP_READY` was received, Reactivate appeared on the third page, and Finish setup returned the user to the home screen. No phone or car was used in this verification.

## Measurements

One flash on the Android surface and one PCM pulse are created using a shared monotonic timestamp. The frame passes through EGL, the application's AVC encoder, CarLife transport and the receiver's AVC decoder. The receiver measures the difference between the appearance of the bright frame in the decoder and receipt of the corresponding audio packet. A positive value means audio arrived before video. All numbers below are medians of six pairs, in milliseconds.

In all three runs, 85 ms of delay was added to one video channel. In the first run, audio is sent immediately; in the second, the release's automatic synchronization is active. In the third independent run, the receiver correction measured in the second run is applied. The delay is not given to the automatic mode in advance. The At output column shows the mismatch before decoding in automatic mode. The two right-hand columns show median absolute error.

| Android | Immediate audio | Automatic | At output | With receiver correction |
|---|---:|---:|---:|---:|
| 13 | 180 | 77.5 | 13.5 | 5 |
| 14 | 179.5 | 76 | 11 | 4.5 |
| 15 | 178.5 | 76.5 | 10.5 | 5 |
| 16 | 179.5 | 77.5 | 8.5 | 5 |
| 17 | 177.5 | 79.5 | 10 | 6 |

These measurements exclude physical display rendering time, processing in the car amplifier and Bluetooth audio. The head unit does not report the actual frame presentation time to the application. If CarLife audio on a particular head unit still precedes video after automatic alignment, a measured correction can be set for the model and connection type under **Settings → Audio → Audio synchronization**. The default is zero.

## Additional checks

- Clean launch with DriveDeck: step two displays both applications' permissions and both debugging settings; step three provides activation method selection and actions. Returning to the previous page and recovery after screen recreation are checked.
- Settings: help, audio options, separate phone screen control and Back navigation are checked on narrow screens with enlarged fonts.
- For USB and wireless transport, tests suspend video frame writing for 1.5 seconds. They check stale-frame dropping, resumption from a keyframe and absence of accumulated audio after recovery. Other tests cover a static picture, slow encoder startup, pause and session changes.
- Application unit tests: 1,388 passed, 27 skipped, no failures. All seven component SDK tests passed. Android Lint: zero errors, 159 warnings. The APK signature matches 0.6.3; file checksums are published in the release.

Measurement code: [AvPlayoutProbe.kt](../android/app/src/androidTest/java/com/headswap/desk/qa/AvPlayoutProbe.kt). Queue and clock checks: [TransportTest.kt](../android/app/src/test/java/com/headswap/desk/link/TransportTest.kt) and [DesktopAvTimelineTest.kt](../android/app/src/test/java/com/headswap/desk/link/DesktopAvTimelineTest.kt).

To reproduce on a separate emulator, build `:app:assembleDebug` and `:app:assembleDebugAndroidTest`, then install both APKs and adapted DriveDeck. Run the checks individually; concurrent software encoders on the computer affect measurements. Example command (`SERIAL` is the target emulator identifier):

```sh
adb -s SERIAL shell am instrument --no-hidden-api-checks -w -e probe av-playout com.headswap.desk.test/com.headswap.desk.qa.CompatibilityProbe
```

For UI verification, replace `av-playout` with `first-run`, `settings` or `activation-flow`; for capture timestamp verification, use `surface-timing`.
