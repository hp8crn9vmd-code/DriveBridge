# DriveDeck 0.6.9 for HeadSwap Desktop (code334)

The current adaptation is based on [official DriveDeck 0.6.9 code331](https://github.com/RotkivKiv/DriveDeck-Updates/releases/tag/stable-code331). The update retains the separate package `ru.drivedeck.headswap`, dual-window settings, DPI control from HeadSwap and fullscreen application buttons. System launcher selection, the original DriveDeck updater and changes to the phone display remain disabled. Do not replace the adaptation with the author's ordinary APK.

`profiles.py` pins SHA-256 hashes for two supported original APKs. Version 0.6.9 selects `patch_069.py` and `app_update_patch_069.py`; the previous 0.6.8 retains its old adapter. Obfuscated method names are checked before compilation and supplied to helper code through generated `CompanionSymbols`; unknown APKs are not patched. For the current release, specify `DriveDeck-0.6.9-code331.apk` in the [rebuild command](#rebuilding). The output is `DriveDeck-HeadSwap-0.6.9-code334.apk`.

| 0.6.9 input | SHA-256 |
| --- | --- |
| DriveDeck-0.6.9-code331.apk | `e32ac90ed66d7d325653ed475cd3623d41d7737aeb321813991aedab7b06a003` |

After building, `package.py` automatically selects the corresponding version and produces `DriveDeck-0.6.9-code331-to-HeadSwap-code334-patch.zip` and `DriveDeck-0.6.9-source-patches.zip`. Reconstruction from the binary patch must match the SHA-256 of the built APK. A successful build does not replace Android testing: `patch-report.json` contains build results, and application checks are recorded separately in the [HeadSwap 0.6.3 report](../../docs/TESTING-0.6.3.md).

In HeadSwap Desktop 0.6.3, **the head unit notification shade is temporarily disabled** by the common flag `HuNotificationFeature.AVAILABLE = false`. Code334 contains a compatible entry through the connectivity indicators on the left panel, but HeadSwap does not grant notification capability and rejects opening the shade and cards. Therefore this entry does not open notifications in the current release. This does not disable pairing code entry in phone notifications, navigation guidance or instrument cluster music information.

Historical code334 release APK SHA-256: `7cde71424f2d70b505033ee2e246101bc31c66f8de67493e533d5593817aa356`. Checks of earlier builds with the shade enabled are preserved as history in the [integration report](../../docs/NOTIFICATION-SHADE-INTEGRATION.md); they do not describe an available feature of the current release. Checks and limitations for that release are in the [0.6.3 report](../../docs/TESTING-0.6.3.md); baseline scenarios remain in the [0.6.0 matrix](../../docs/TESTING-0.6.0.md). Translated source changes may produce a different APK hash; the historical hash above is not a verification of a new localized build.

The adapted package is `ru.drivedeck.headswap`, Activity `ru.drivedeck.launcher.MainActivity`. It has separate data. Code334 updates a previous adaptation with a lower versionCode and the same signature, retaining its data. To communicate with HeadSwap, both APKs must be signed with **the same key**. Install an update from a file or through **HeadSwap → Settings → HeadSwap Desktop components → Install and update components**.

Working DPI for embedded applications is configured in HeadSwap. When correction is enabled for a particular app, it applies to a split-screen tile and fullscreen launch. Other apps retain normal buffer dimensions. The setting takes effect on the next connection; old hosts without per-package configuration requests retain the previous rules for Maps and Navigator.

**System settings on the head unit.** The DriveDeck shortcut opens an exported Android Settings Activity on the active HeadSwap desktop. If the firmware provides no accessible shortcut, an error is displayed.

DriveDeck's own update checks and downloads are disabled: automatic timer, manual check, APK download and author channel selection. Presets, device information, diagnostics, weather updates and general HTTP/download methods are retained. Phone hotspot startup and DriveDeck connection to a hardware Bluetooth controller are also disabled. HeadSwap manages wireless CarLife.

## Music widget and artwork

In HeadSwap Desktop, open **Initial setup → Permissions → DriveDeck permissions**, or the same button in the components catalog. Grant **DriveDeck · HeadSwap** notification access in the Android system window. HeadSwap displays access status and does not grant it automatically. HeadSwap's instrument cluster permission does not replace DriveDeck's separate permission.

After granting access, open DriveDeck's own music screen using the Music shortcut and start a player. Title, artist and available artwork come from the player's media session. This feature requires neither photo access nor accessibility services. A separate application window, such as Yandex Music, uses its own interface and is not the DriveDeck music widget.

## Fullscreen application buttons

In DriveDeck, open **Settings → Dock → Dock behavior** and enable Back in fullscreen apps or Home in fullscreen apps. Both options are initially off. They take effect the next time an external application opens fullscreen. The application occupies the whole screen. Circular buttons appear over it in the lower-left corner. Home returns to DriveDeck. If both are enabled, Back appears above Home and returns to the previous application screen.

To make a single dock shortcut open its application fullscreen, enable **Settings → Home screen → Additional options → Single apps from dock — fullscreen**. This setting selects how the shortcut opens. **Dock → Dock behavior** controls button visibility in an already open fullscreen application. When displaying two applications side by side, DriveDeck uses the ordinary dock.

In this kit, the buttons are serviced by active HeadSwap Desktop 0.6.3. It accepts ordinary app launches from the catalog or dock on the current DriveDeck display. Embedded windows continue to use their own controls. Intents with data, special links, requests for results and system actions retain their normal route.

On Android 13, touching an embedded application gives it focus for on-screen keyboard input. Touching DriveDeck's own elements, closing a window or leaving the launcher restores launcher focus. HeadSwap Desktop configures the keyboard on the head unit display.

## What the adaptation does

- The home screen combines an embedded map on the right with the music widget, clock and weather on the left. A separate page displays two real apps, such as a navigator and player.
- `TextureView` receives the image from a child display created by the active HeadSwap service. The companion does not receive a shell Binder or request its own Shizuku permission. Access to the limited gateway is protected by signature and UID verification; at most two child displays belong to the current DriveDeck session.
- In code334, touches pass through a buffer shared with HeadSwap: new movements replace outdated pending movements of the same gesture. Gesture start, end, cancellation, multitouch and command order are preserved. This limits latency accumulation under load.
- Touch and Back are routed to the appropriate area. The Surface is retained until producer closure is acknowledged or its separate empty lifetime Binder dies; application state polling occurs off the UI thread. Previous areas close when changing pages.
- Selected apps and custom layouts are preserved. Only an exact match to the old default layout of 0.6.7 or adaptation 0.2.0 is replaced. If selection is empty, setup uses previously saved packages and then installed Yandex Navigator/Yandex Music. It does not scan all applications to select one randomly.
- HOME/LAUNCHER/ASSIST registration, HOME role request, system UID, root commands, autostart, telemetry and changes to global theme/brightness were removed. No overlay permission or `Presentation`. Its own fullscreen launches also remain on the secondary display.

Embedded apps require active HeadSwap access and secondary-display support on the phone. HeadSwap 0.6.3 supports activation from phone or computer; Shizuku is separately available. Access must be reactivated after reboot. This is not a separate Android system: apps use normal data and accounts, and an existing task may move from the phone. Protected surfaces, incompatible apps and firmware behavior can limit display. Configure audio routing separately in HeadSwap.

HeadSwap Desktop sets the active desktop DPI for embedded apps. Splitting the screen and moving the divider change window pixel dimensions while retaining logical DPI. Additional buffer enlargement applies only to apps selected for DPI correction.

When returning to DriveDeck, visible windows receive current desktop parameters again. The client requests them on a service thread using the current display ID. The response applies only to the same connection, window and active generation. The map checks its task placement before restoration. For other apps, DriveDeck updates window size while retaining the open page. Earlier HeadSwap versions use previous code301 rules, including special handling for Navigator.

Touches undergo the existing `render pixels / TextureView pixels` transformation exactly once. Buffer and renderer parameter changes occur on the UI thread; creation/resize occurs in a sequential Binder queue. Input is blocked during unconfirmed resize; a lost response does not confirm the old size. With capability bit 3, maximum single buffer size is 3840×2160, DPI 1280; HeadSwap limits the total child-display budget. Higher resolution increases GPU and memory load. Changes do not affect Navigator APK, its settings or phone display parameters.

Resize uses bounded retries: requests coalesce to the latest geometry; after an error, at most three retries occur after 250, 1000 and 3000 ms. An unchanged layout does not reset this limit; a new size replaces the pending request. App launch waits for confirmed size; input is blocked until ACK. Release transmission retries after 500, 1500 and 5000 ms only to the previous gateway and handle.

Optional capabilities extend existing protocol 1: bit 1 is two pointers (`touchPoints`, transaction 9), bit 2 is an empty Binder for producer-process lifetime (`producerLifetime`, transaction 10). Pointer IDs, action index and coordinates are copied from the already transformed `MotionEvent`; there is no second scaling. Without bit 1, previous single-pointer input remains. The separate lifetime Binder exposes no methods, commands or privileges. After it dies, the consumer can be released; after ordinary release ACK, remove the death listener. Shared gateway death, timeout or unknown create result is not treated as ACK. If create did not return a handle and the lifetime token could not be obtained, the potentially used Surface remains retained until safe process termination.

The HeadSwap Desktop 0.6.3 kit targets Android 13–17. The companion's own minSdk does not extend host support. Successful compilation does not establish compatibility with all firmware; device checks and limitations are stated in the release matrix.

## Rebuilding

Run the following commands from the repository root. Requirements: Python 3, JDK 17, Android SDK with `platforms/android-37.0` and `build-tools/36.0.0`, a standard debug keystore with the same signature as HeadSwap, and [Apktool 3.0.3](https://github.com/iBotPeaches/Apktool/releases/tag/v3.0.3). Place dependencies outside this directory. `--work` is a separate output directory; rebuilding recreates its `decoded`, `generated-aidl` and helper compilation directories.

```sh
python3 tools/drivedeck-companion/build.py \
  --original "/path/DriveDeck-0.6.9-code331.apk" \
  --work "/path/companion-build-output" \
  --jdk "/path/jdk17" \
  --sdk "/path/android-sdk" \
  --apktool "/path/apktool_3.0.3.jar" \
  --keystore "/path/headswap-debug.keystore"
```

A standard debug keystore is supported: alias `androiddebugkey`, standard debug password `android`. The key is neither generated nor downloaded. For another signing scheme, change the signing command in your own script copy; do not add passwords or keys to source.

The script verifies hashes of the original APK and Apktool, selects the pinned profile from `profiles.py`, decodes the original, applies `patch_069.py` for code331, generates Java from AIDL and `CompanionSymbols`, verifies isolation of the original app updater, geometry policy, retry queue, Surface release conditions, packages and touch buffer, then compiles helper classes, adds their DEX, rebuilds and signs the APK. It then checks signature, zipalign and manifest restrictions. Outputs: `DriveDeck-HeadSwap-0.6.9-code334.apk` and `patch-report.json` within `--work`. Status `build: PASS` does not mean successful phone verification. Binary identity across different environments or signatures is not guaranteed.

Pinned inputs whose SHA-256 is checked by `build.py`:

| File | SHA-256 |
| --- | --- |
| Original DriveDeck-0.6.9-code331.apk | `e32ac90ed66d7d325653ed475cd3623d41d7737aeb321813991aedab7b06a003` |
| apktool_3.0.3.jar | `dbf930b076c6b9be08d57c449cacefc3bdd6b71ebd59b3066fc0e1f5b14f9423` |

Additional SDK fingerprints from the environment used, for reproduction comparison:

| SDK file | SHA-256 |
| --- | --- |
| platforms/android-37.0/android.jar | `bf1b4387cc7ca94fc6ef684f040d9d16fbf16248e181819f020736ea2053f177` |
| build-tools/36.0.0/lib/d8.jar | `4097ff9c46c185c6e7214da7fe9b1befb5adeea5cc9ca349270e0249904f9240` |
| build-tools/36.0.0/lib/apksigner.jar | `3716d9311e55d2b0918a2fd9d54ba9e406c5f6abeea700b287f11259bc163dec` |

AIDL in `aidl/com/headswap/desk/embed/IEmbeddedDisplayGateway.aidl` is an exact copy of the HeadSwap interface, gateway version 1 with optional `capabilities()` (8), `touchPoints()` (9), `producerLifetime()` (10), `desktopRenderConfig()` (11), `appRenderConfig()` (12), `notificationStatus()` (13), `showNotifications()` (14) and `openNotification()` (15). Its current SHA-256: `42423112ff89ebd5cdba49fd34462eee677d704a28334737db59822345bf38e2`. If the protocol changes, synchronize both sides before rebuilding the companion.

## Contents and licensing

`profiles.py` selects the adapter by SHA-256: `patch_069.py` for 0.6.9 code331 and `patch.py` for previous 0.6.8 code300. Both adapters check expected smali fragments before changing them. `DisplayOnlyLaunch.java` restricts fullscreen launches to the current secondary display and migrates the default layout. `EmbeddedDisplayClient.java` manages Surfaces, Binder communication, input and initial app selection. `EmbeddedRenderProfile.java` uses the shared DPI policy or previous limits with an old host; `EmbeddedResumeGate.java`, `EmbeddedRetryGate.java`, `EmbeddedSurfaceRelease.java` and `EmbeddedTouchPacket.java` contain testable rules for resume, retries, ACK and input copying; shared `shared/com/headswap/desk/shared/MotionDispatchBuffer.java` manages the touch queue. Standalone tests are in `tests/`. This directory's `build.py` differs from the temporary script in its portable required paths; adaptation logic is retained.

The HeadSwap license is in [LICENSE](../../LICENSE). It does not establish rights to original DriveDeck, its resources or trademark. The original 0.6.9 APK came from the author's stable release. Static analysis identified no licensing/DRM mechanism; the patch adds no bypass of subscriptions, purchases or entitlement checks. The original remains unchanged and is not included in this directory.

### Binary patch

`package.py` packages changes relative to verified original code331. Publishing a patch requires Python 3 with `bsdiff4`. After `build.py` completes, run:

```sh
python3 tools/drivedeck-companion/package.py \
  --original "/path/DriveDeck-0.6.9-code331.apk" \
  --target "/path/companion-build-output/DriveDeck-HeadSwap-0.6.9-code334.apk" \
  --output "/path/companion-release"
```

The binary patch archive includes the reconstruction program and both checksums. After extraction, the user applies `apply_patch.py` to the original APK. The program verifies output SHA-256 before writing the signed file. The source archive contains the adapter and original AIDL.

## Previous 0.6.8 input

A separate profile is retained to reproduce the old adaptation: original [DriveDeck 0.6.8 code300](https://github.com/RotkivKiv/DriveDeck-Updates/releases/tag/stable-code300), SHA-256 `bb67e07ff14a6300082a33fa75be2082ab250e5aec1bd6f75e72b5b034b157c4`, adapter `patch.py`, output `DriveDeck-HeadSwap-0.6.8-code305.apk`. It uses the same `build.py` command with a different `--original`; profile selection is based on contents rather than filename. This is a historical compatibility branch, not the current 0.6.3 release APK. Builds code304 and below remain previous versions and are not outputs of the current command.
