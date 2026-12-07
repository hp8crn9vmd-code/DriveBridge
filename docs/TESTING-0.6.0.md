# Manual verification of HeadSwap Desktop 0.6.0

Publication of version 0.6.0 was authorized by the user after installing and activating the verified build on Samsung. Remaining hardware limitations are listed below. The APK installs over 0.5.1 while retaining settings. Reactivate access after installation. Before testing in a vehicle, stop and park.

## New block-based menu and disabled notification shade — build58

Main APK58: `9fcba210b789d12a48a3841646e1c43a0d78f23e95b5f837533491baa2ebd7c9`. Build, 1254 app tests (1227 passed, 27 existing AA skips), 7 SDK tests, and lint completed without errors; lint reported 156 warnings. QA59 changes only test desktop cleanup before separate activation verification; user APK58 is unchanged.

Android13–17: PASS for flat blocks, persistence of parameters and scroll position after Activity recreation, a single nested permissions page, colored statuses, activation without repeating the wizard, and two successive component cards. A safe test monitor intercepted the system APK picker; component downloading and installation were not performed in this scenario.

On these versions, disabling HU overlay, model, capability, and gateway was separately confirmed even with the enabled preference retained. A real notification reaches the shared HUD listener, and the independent pairing service displays RemoteInput for code entry. This does not verify TLS pairing, an actual HUD maneuver, or music. The initial QA58 failure is retained: it attempted app activation while its own test desktop was active, which was correctly rejected. QA59 releases that display first.

Main APK58 was installed on Samsung, its SHA-256 match confirmed, and reactivation returned `HEADSWAP_READY`. DriveDeck profile, 8 Mbps bitrate, enabled USB audio, and disabled panel control were retained. The appearance of blocks, permissions, and component catalog was checked against actual Android13 screenshots. Earlier notification-shade tests below describe a disabled implementation, not a currently available feature.

The Android13–17 matrix is complete: settings13/16 checked with QA58, settings14/15/17 with QA59, and disabled shade on all five versions with QA59. All use unchanged main APK58. Results are alongside the repository in `artifacts/runtime-qa/0.6.0-notifications` and `0.6.0-notifications-disabled`.

## Current checkpoint: independent display and new interface

Earlier matrices below are retained as history with build numbers. The checkpoint for core mechanisms before settings were split is build47: main SHA-256 `aecee6de83b83ef3c4c610eb911567c7b79cd1cba19f80c95f76706ea8e6f8b8`, QA `9a45e04b7a78809ca64ec0670e1fc88b625fccce12a27a8491cc0491b706740b`. Version 0.6.0 / code43, private protocol18. Main module: 1247 tests, 1220 passed, 27 existing AA skips; SDK: 7 passed. No errors. Lint: 0 errors, 156 warnings.

- Production VDM on Android 17 passed actual PIN locking: frames and touches continue; child windows are created and released, resize works, and a new parent starts while the phone is locked.
- Android 13–16 passed PIN isolation, hardware input, and catalog again on the LOCAL backend. Actual independence is verified; LOCAL windows may have different independent groups. The shared group requirement for a family applies to VDM.
- Gboard on Android 17 is visible on the virtual display while the phone panel is off and accepts letters; Back hides the keyboard and retains the field. Screenshots and verification refer to QA45.
- VDM audio capture was confirmed with PCM signals for music, navigation, and assistant while the panel was off; the ALARM negative control is not captured.
- On Samsung build42 the user confirmed the side button: map and touch continue to work. Actual state: phone keyguard locked, physical group in DOZE, virtual family on.
- On the same Samsung, activation was performed from the phone, followed by physical USB reconnection while locked. App access persisted, the separate host recovered through saved Wi-Fi pairing, and video and music resumed. Wi-Fi was enabled: this does not demonstrate recovery of a dead host without a network. Port 5555 was not enabled.
- On Samsung build46 with DriveDeck code333, actual Yandex Navigator delivered an arrow and distance over USB to the emulator. Guidance persisted and changed: maneuver 3/2000 m changed to 12/2100 m, then distance changed between 2000/2100 m. This confirms a live source and transport; physical Honda has not yet been tested. The receiver also displays the current music title and artist.
- Android 13–16 / main47: the owned fullscreen window actually rendered, the second slot was rejected, and the previous embedded window was retained. A request from a separate APK with a different UID was rejected before allocating resources. Android 13 and 16 verified settings at 320dp/1.3 and 360dp/1.8, shared code entry from app and notification, rejection of stale actions, cancellation, and unavailable channels. The main screen and three initial setup steps were visually checked on Android 13.

The new `Headswap-desk.png` icon was checked on main42: adaptive icon, main screen, and placeholders at 1280×720,1024×768,640×480. The image was not regenerated.

### Build 48: launching apps from notifications

Build48: main SHA-256 `5f6c66e192e0fc66c6af686a1359d9789b1f24b8631cab102cb4b470288b9b25`, QA `2f200caa7066b2baf470d8530a272397759459af6a8fa4100f212b861b948a24`. Full build, 1247 app tests (27 AA skips), 7 SDK tests, and lint finished without errors. Added the explicit Activity PendingIntent sender mode required by Android; it applies only from an owned visible window after verifying the current user tap. Fixed cleanup of unused single-use requests when a notification session ends. The new runtime matrix checks actual Activity launch, not merely card presence.

### Settings sections and hardware Back — build53

Main53 SHA-256 `32d66e62a66afacf885275af5205f2cd8d142c5dc8c40ea8aa94878ecbb1b9dc`. Full build, 1247 app tests (27 existing AA skips), 7 SDK tests, and lint finished without errors; lint reported 156 warnings. All previous settings were moved into seven sections without changing persistence keys. The dimming method and timer remain visible even when the feature is disabled. [Complete item distribution](SETTINGS-UX-0.6.0.md).

Android 13 and 14 with main APK55 and QA55, and Android 16 and 17 with main APK53 and QA54, confirmed all seven pages, actual switches and navigation, persistence of selected values, page restoration after Activity recreation, and hierarchical Back. Geometry was checked at 320 dp / font scale 1.3 and 360 dp / font scale 1.8. Accessible button semantics are verified on the actual row in the window: the initial check of a detached test View was incorrect and fixed only in QA54. The section list, phone screen with control disabled, and HUD were visually verified; text is not clipped. Original results: `artifacts/runtime-qa/0.6.0-notifications/api36-settings-build54.txt`, `api37-settings-main53-qa54.txt`, `api33-settings-build55.txt`, `api34-settings-build55.txt`. On Android 16, actual taps additionally verified HUD → Permissions → Back → HUD → Back → section list.

Notifications on Android 16 and 17 passed the full runtime scenario with main53: actual tap in DriveDeck, card opening in a child window, real app pixels, hardware Back, rejection of a callback after another touch/return Home, restoration of previous tiles, and canceled notification. This separately confirms fullscreen hardware Back; it is not substituted by an on-screen button tap.

### Final build 55: precise permission status

Main APK 0.6.0 / code43: `5e98b5962acbda1c31b43a379c89733322a52688c96df09ccc6c09e47a00386a`. The main change from 53 is permission status and navigation to the disabled pairing channel. Full build, the same 1247 app tests (27 skips), 7 SDK tests, and lint finished without errors; 156 lint warnings remain. Both APK signatures were verified; DriveDeck remains code333, SHA-256 `fcb5e530386a8d9bb40de5fec8906d633366bd0c103466d31c09e6b48eef6dec`.

On Android13, only the system pairing-code entry channel was manually disabled, while app notification permission remained granted. The section list shows that code-entry notification setup is required, the permissions page identifies the disabled channel, and its row opens that exact Android channel. Enabling the channel restores status. Original PNG/XML: `api33-main55-channel-*` and `api33-main55-permissions-*`. The complete section list was captured from the actual app at 360×800 dp (`api33-main55-settings-index-800dp.png`), without image editing.

### Completed notification and Back verification

Final matrix for the new notification path: Android13/14 — main55, QA56; Android16/17 — main53, QA53. All four versions confirmed the standard DriveDeck icon area, an actual card tap, migration of an existing Activity to the managed display, actual app pixels, hardware Back, cancellation of stale Back after touch/Home, restoration of two tiles, and rejection of a canceled notification. Android13/14 used legacy KeyEvent; Android16/17 used predictive callback. The initial 13/14 test incorrectly registered only the predictive callback: the real window closed with standard Back, but the test did not record a marker. The QA56-only fix added the second public handler; production has not changed since55. Details and exact artifacts: [NOTIFICATION-SHADE-INTEGRATION.md](NOTIFICATION-SHADE-INTEGRATION.md). Android15 was not initially included in this rerun. During the subsequent 19-requirement audit, main55/QA56 Settings and drivedeck-notifications ran on Android15: both PASS, hardwareBack `back display=5 via=legacy`. Actual card/pixels/Home and stale actions were checked; evidence: `api35-settings-main55-qa56.txt`, `api35-drivedeck-notifications-main55-qa56.txt`, `api35-main55-qa56-results.json`. The new notification path has now been tested on Android13–17.

### Latency after locking

On a disposable Android17 instance, 72 touches were measured on a test Activity: no increasing latency was detected during 3 minutes of PIN locking. Median time to a new frame before/after locking was 62 ms and 39–53 ms; this is not an end-to-end measurement of actual CarLife and Yandex.

On Samsung build46 the early aggregate contains 471 events: average queue time 0.30 ms (maximum 15.99 ms), injection 1.94 ms, maximum depth 2. The late aggregate approximately 15 minutes later contains 56 events: average queue time 10.82 ms (maximum 49.01 ms), injection 4.63 ms, depth up to 6. No errors. Gesture intensity differed, so these samples cannot be considered evidence of progressively increasing latency; a temporary queue increase was recorded. The receiver continued displaying around 30 fps; video byte queue and transport write time remained zero in the aggregates. Observations do not measure complete Yandex and decoder latency, and the encoder aggregate excludes frames older than two seconds. The user-reported slowdown is not yet declared fixed. Raw data and calculation: `samsung-vdm/input-aggregate46-analysis.json` in local artifacts.

Publication is deferred. Wireless radio transport, output to a physical Honda, and final audio/video synchronization remain subject to manual acceptance.

## Quick walkthrough

1. Activate HeadSwap on the phone over Wi-Fi. For new pairing, leave the Android code window open and enter the code through the HeadSwap notification. Wait for active access. Check the new `headswap-desk` entry in wireless debugging.
2. Check DriveDeck and CarBridge in Components. Install the desired profile, select it on the main screen, and connect USB. Check the home screen, two apps, keyboard, and ordinary touches.
3. Press Back with the keyboard open. Press twice to return Home. Check rotation and OK on the hardware knob. Invoke the voice assistant using the vehicle button if the installed app supports external voice input.
4. Select 2, 4, and 8 Mbps in turn, then a permitted custom bitrate and custom resolution, reconnecting after changes. Compare moving maps and video. Element density and resolution must not change with bitrate.
5. Play music and check title, artwork, and track switching. Disconnect and reconnect USB. Verify automatic pause and resume with autoplay enabled. Repeat with autoplay disabled: music must not start by itself after connection.
6. HU notification shade is temporarily disabled: its switch is inactive, and tapping the DriveDeck icon area does not open the HeadSwap shade. Separately verify that phone pairing notifications and navigation guidance still work.
7. Check panel dimming timer and double tap. Review independent-lock status. If confirmed, press the side button separately and verify that the head-unit desktop remains active. If isolation is unsupported, use HeadSwap panel dimming.
8. If the head unit supports wireless CarLife, select Wi-Fi on the main screen, choose the car, and connect. Check audio, input, stop, reconnection, and transition to USB. This step is not applicable to USB-only head units.

## Synchronization verification

Use a short video with a simultaneous flash and audio signal. Check playback start, pause, seeking, swapping DriveDeck apps, and reconnection. Record the audio output method separately: CarLife or Bluetooth. If latency appears only after a particular action, export the log immediately afterward.

The local kit includes `HeadSwap-AV-Sync-24s.mp4`: a white flash and short tone every two seconds. Open it in the video player used on the HU. Compare fullscreen and DriveDeck window modes, then swap windows and repeat. If necessary, record the HU display and speaker audio using another device, keeping the recording method unchanged between attempts. In the decoded file itself, signal onsets coincide within 0.1 ms; this excludes player, HU, and recording latency. The first pulse may start the audio path, so compare subsequent pulses too.

In the 0.6.0 log, `DESKTOP AV` lines show video write latency, pending video bytes, and overdue audio packets. They help distinguish the HeadSwap queue from player or head-unit latency.

## Automated verification

Separate disposable Android 13–17 emulators were tested. Android 10–12 are outside the supported range: the project's minimum SDK is 33. Main APK for functional build21: `fa2d7b4bd37aabd172a676a9331b77847dcd5494b5e97cefc49219c7fd780272` (SHA-256). Rebuilding instrumentation APK22 refined fullscreen image verification; the main APK was unchanged.

After functional verification, build23 replaced the visual design. Final APK 0.6.0 code43: `23238ab77ebe100de321701bf63f03f50120421b87e977862dd06f0b0d187a3b` (SHA-256). Build succeeded; 1188 unit tests: 1161 passed, 27 skipped because Android Auto certificates were unavailable, 0 errors. Lint: 0 errors, 141 warnings. The complete functional matrix below applies to the specified functional builds; image replacement was checked separately on the final APK.

| Verification | Android 13 / API 33 | Android 14 / API 34 | Android 15 / API 35 | Android 16 / API 36 | Android 17 / API 37 |
|---|---|---|---|---|---|
| Parent and child displays; phone DPI unchanged | Yes | Yes | Yes | Yes | Yes |
| Single/double Back, DPAD and OK on child display | Yes | Yes | Yes | Yes | Yes |
| Local IME policy, recovery after service-channel interruption | Yes | Yes | Yes | Yes | Yes |
| Capture music, navigation and assistant audio categories; ALARM negative control | Yes | Yes | Yes | Yes | Yes |
| Pause on transport loss, resume and disabled autoplay | Yes | Yes | Yes | Yes | Yes |
| Media session artwork and removal | Yes | Yes | Yes | Yes | Yes |
| Settings at two screen sizes and enlarged font | Yes | Yes | Yes | Yes | Yes |
| Notification shade: real notification, one tap, window removed after session | Yes | Yes | Yes | Yes | Yes |
| DriveDeck 0.6.9 code332: two apps, Home retains pair, phone HOME unchanged | Yes | Yes | Yes | Yes | Yes |
| DriveDeck / CarBridge package, signature and integrity verification | Yes | Yes | Yes | Yes | Yes |
| Panel off, restoration on timeout and connection loss | Yes | Yes | Yes | Yes | Yes |
| Isolated display group under actual phone PIN lock | Yes, group 1 | Yes, group 1 | Yes, group 1 | Yes, group 1 | No, group 0 |

PIN-lock verification measures actual display states: the phone is off and protected by the lock, while the separate display remains on. This test does not inspect the content of arbitrary third-party apps. On Android 17 the firmware leaves an ordinary virtual display in group 0; the app reports that independent locking is unavailable and offers HeadSwap panel dimming. PIN bypass and disabling system locking are not used.

DriveDeck was separately tested on Android 14 in fullscreen: the window filled with an image, and one tap of the actual Home button restored the two previously open apps. CarBridge was verified as an installable and verifiable component; this is not a claim that all its features were tested.

Actual pairing with system wireless debugging via the notification reply reached READY on Android 17. Notification actions, retry after an incorrect code, cancellation, and rejection of an old reply were additionally checked. The complete network pairing cycle on Android 13 is not confirmed: the emulator lost ADB during preparation. Previously completed Android 13 desktop checks were unaffected.

The matrix was assembled sequentially: common Android 13/14 checks ran on intermediate builds, with affected scenarios repeated after changes; Android 15 was fully checked on build19 and Android 16 on final build21. Android 17 passed common checks and repeated media, component, and notification shade checks after changes. The new safe assistant launch policy is covered by unit tests; native Samsung DeX, fallback SecondaryLauncher launch via ADB, and voice input for a particular Yandex version require Samsung hardware and installed apps.

Local primary results are in `artifacts/runtime-qa/0.6.0-input-matrix` alongside the repository: one log per version and check, `matrix-status.json`, and SHA-256 hashes of the APKs used. Additional Android 13 component results are in `artifacts/components-20261109/final-qa-api33`.

Emulators do not replace real verification of Bluetooth/Wi-Fi Direct, the vehicle microphone, decoder latency, hardware buttons of a particular head unit, and instrument-cluster artwork. Protected phone system windows may hide non-system overlays, including a shade on another display; when testing the shade, the phone must show an ordinary screen such as Home.

## New visual design

Following the user's latest selection, the resource and documentation image were replaced with the original `Headswap-desk.png` without altering pixels or transparency; SHA-256: `455c1cc851ae90c80f01e3e2e0d36124b22a057b7605c8ecb8f8c50fcd871302`. The icon uses an adaptive frame; status and themed icons use a monochrome image of the head unit and phone. Color images are displayed without tinting. The new PNG was checked on main42; build23 screenshots described below refer to the previous image.

On Android 14 with final build23, the main screen at 360 dp width, first setup step, and expanded code-entry notification were checked. The actual adaptive icon and shared USB/Wi-Fi placeholder rendering path were verified at 1280×720, 1024×768, and 640×480. Image, title, and status are not clipped. The image cache is limited to 512×512 and reused. Screenshots and instrumentation results are in `artifacts/runtime-qa/0.6.0-branding` alongside the repository. The complete functional matrix was not repeated solely for image changes.

## Repeat audit after the request to recheck all requirements

Build26 includes fixes identified by the repeat audit. Main APK: `011d4f4782b98e4f214b341653d75f1398f4d7155e4abbcbbdfcc281f9e4b4be`. Both APKs built successfully; 1217 unit tests, 1190 passed, 27 skipped for the existing AA certificate reason, no errors. Lint: 0 errors and 138 warnings. [Requirement-by-requirement report](AUDIT-0.6.0.md) lists incomplete features and hardware limitations separately.

The new checks use actual notification PendingIntents, owned virtual displays, a separate component APK, MediaCodec, and TCP sockets. For the component callback, wireless transport readiness is supplied by the test harness: this checks window launch and the panel control dialog, not Bluetooth, Wi-Fi Direct, or actual phone power. Artwork verification goes through the real `CarLifeSession` serializer into a recording USB/TCP6 test receiver; it does not verify the image on the instrument cluster.

In `surface-timing`, the EGL producer delivers a frame timestamped 200 ms before submission. The actual MediaCodec output, preservation of the next frame timestamp through the FPS limiter, monotonic static repeats, and the private VirtualDisplay/ImageReader timeline are checked. This verifies capture and encoding timing, not audio measured at the HU speaker.

Primary rerun results are in `artifacts/runtime-qa/0.6.0-audit` alongside the repository. Failed original runs are retained with their build numbers rather than removed from history. The entire previous matrix is not repeated without reason: scenarios affected by new code are rerun.

### Completed checkpoint before VDM adaptation

Main APK build33: `e6e5b32dff72354005486f74e995a472502c4d559e14da44e6a627fdb704e021`. Private protocol17. Full build passed: 1217 unit tests, 1190 passed, 27 existing AA skips, 0 errors; lint: 0 errors, 138 warnings. Subsequent QA build34 (`1277e22c45664a42058d33466c8e85915f7cf8362971bf4230fe5467d8cc939f`) fixes only the Predictive Back test handler; the main APK is unchanged.

| Instrumentation test group | Android 13 | 14 | 15 | 16 | 17 |
|---|---|---|---|---|---|
| Pairing: notification actions, stale attempts, disabled channels | PASS | PASS | PASS | PASS | PASS |
| Surface → GL → MediaCodec: original PTS, delayed frame, FPS gate | PASS | PASS | PASS | PASS | PASS |
| Hardware input: two child windows, rotary/OK, shared Back/Home sequence | PASS | PASS | PASS | PASS | PASS |
| Actual catalog: scrolling, frame, launch, single Back in child window, rejection of stale callback | PASS | PASS | PASS | PASS | PASS |
| External panel: Binder callback, Settings, panel dialog, Back/rotary and stale dialog | PASS | PASS | PASS | PASS | PASS |
| MediaSession → JPEG → MEDIA_INFO for USB/TCP6 | PASS | PASS | PASS | PASS | PASS |
| Disable wireless mode: close listener/channels without restart | PASS | PASS | PASS | PASS | PASS |

Four groups unaffected by subsequent changes were checked on main26. Three input/catalog/panel groups were repeated on main33, QA33–34; the catalog was additionally checked on all five versions with QA34 using the public Predictive Back callback. This represents 35 successful version/group combinations, not confirmation of every vehicle hardware capability. Exact source files and checksums were independently checked in `artifacts/runtime-qa/0.6.0-audit/matrix-main33-qa34.json`.

A separate comparative API33 check showed that after the old raw injection into a non-focusable parent, no Back was recorded in the child Activity within 2500 ms and its task remained alive. The new path through the pinned callback of the owned host reaches the child Activity with the same test handler. The original timeout of the old `onKeyUp` marker alone is not considered proof of a lost event: Android17 uses Predictive Back, which was corrected in QA.

This checkpoint was retained before the new mandatory VDM work. Android17 independent locking is not yet implemented here; its separate verification must confirm phone PIN/keyguard, new frames, and touches on an isolated display. The kit is not considered finally ready for publication.
