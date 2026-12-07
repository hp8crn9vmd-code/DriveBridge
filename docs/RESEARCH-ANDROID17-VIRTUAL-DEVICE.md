# Android 17: independent display under genuine PIN lock

Date: 2026-11-09. Research conducted on a new disposable AVD `headswap060-vdm-api37`, `emulator-5860`, with separate ADB server `5156`. The user's Samsung was not involved. Production APK unchanged: main33 SHA `e6e5b32dff72354005486f74e995a472502c4d559e14da44e6a627fdb704e021`. QA35 SHA `4c2c1f1094d017110bc460f1c3c05ab336a8ebfbb25c646da2040bac631a2509`.

## Result

**The VirtualDevice mechanism works on the tested Android 17:** the screen of a real Activity with another UID continues updating and accepting touches when the primary screen is off and the phone is genuinely PIN-protected and locked. A retained final frame is not treated as live projection: new timestamps, changing pixels and a response to a separate touch were verified.

The initial experiment below proves one VirtualDevice/VirtualDisplay in a separate shell process. Production integration with parent and child windows is tested in a separate section at the end. Physical USB reconnection, Samsung and the specific head unit require their own tests.

## Verified API boundaries

- The framework.jar of this particular API37 contains only `VirtualDeviceManager.createVirtualDevice(int associationId, VirtualDeviceParams)`. Neither the manager nor the Binder interface has an overload without association. The similarly named AOSP method taking only `params` belongs to `VirtualDeviceManagerInternal.LocalService`, accessible inside `system_server`, not to an app.
- The ordinary HeadSwap UID lacks `CREATE_VIRTUAL_DEVICE` and `ADD_ALWAYS_UNLOCKED_DISPLAY` before activation. Both permissions become available after limited `UiAutomation.adoptShellPermissionIdentity`. Shell obtains them through `SYSTEM_SHELL`; absence from the Shell manifest does not mean absence of a grant.
- Permissions alone are insufficient: `createVirtualDevice(-1, params)` passes the permission check and is rejected with `No association with ID -1`. A CDM entry of the corresponding owner/profile is required.
- Acquiring another party's role or removing the PIN is unnecessary. The prototype uses genuine UID2000, `com.android.shell` AttributionSource and its own experimental CDM entry; the service retains UID validation.

Primary sources: [VirtualDeviceManager](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/core/java/android/companion/virtual/VirtualDeviceManager.java), [VirtualDeviceManagerService](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/services/companion/java/com/android/server/companion/virtual/VirtualDeviceManagerService.java), [limited adoption of Shell permissions](https://developer.android.com/reference/android/app/UiAutomation#adoptShellPermissionIdentity(java.lang.String...)). Results from the specific AVD image take precedence over conclusions from a different AOSP branch.

## Minimal positive experiment

1. Recorded CDM associations, roles and PIN state. Baseline: associations empty, `secure=false`, `locked=false`; helper verifies `uid=2000`, `SDK=37`, `HARDWARE=ranchu/goldfish`.
2. Exactly one entry was created with `cmd companiondevice associate 0 com.android.shell 02:48:53:06:00:37 android.app.role.COMPANION_DEVICE_APP_STREAMING false`. ID1 returned. `apply-restored-payload` was **not used**. The named syntax printed by `help` was not actually supported by the active parser: `--mac-address` was interpreted as a MAC and rejected without changing records. This requires checking results rather than relying on help.
3. The Shell helper created VirtualDevice with `LOCK_STATE_ALWAYS_UNLOCKED`, then a trusted own-content VirtualDisplay at 640×360, 128 DPI. Display2 received separate group1. Only `VirtualDeviceLockFixture` from a separate test APK was launched. It has neither `showWhenLocked` nor `KEEP_SCREEN_ON`; the changing drawing runs only while Activity is resumed.
4. A known test PIN was set on the initially unsecured AVD and `KEYCODE_SLEEP` was executed. Measurements: `secure=true`, `locked=true`, physical display `OFF(1)`, virtual display `ON(2)`.
5. After locking, over 1.5 seconds new frame count increased 483→496, PTS 373549262885→375200986969, and CRC changed. One `input -d 2 tap 120 260` changed marker `touches=0→1` and rectangle color from cyan to magenta. The phone remained secured, locked and off. After the touch, 510 frames had been received.
6. The helper cleanly closed VirtualDevice. Only the verified test association ID1/unique MAC was removed. Only the PIN created by the test was cleared using its known value. Baseline restored: associations empty, secure/locked false, only one physical display remains. Role holders match baseline; only the technical `packages_hash` changed, not role assignment.

The temporary helper initially failed to read KeyguardManager from `app_process`: Android17 requires ApplicationSharedMemory initialization for WindowManagerGlobal. Diagnostic reading was replaced with read-only ITrustManager Binder; no lock bypass or global framework flag changes were used.

## Evidence

Workspace directory `artifacts/runtime-qa/0.6.0-vdm/`:

- `api37-gates.txt`: actual permissions before/after adoption, method list, negative association gate.
- `api37-helper-baseline.txt`, `api37-after-associate.json`: exact baseline/created entry.
- `api37-cmd-associate.txt`, `api37-cmd-associate-positional.txt`: difference between help and active parser.
- `api37-pin-lock-positive.json`, `api37-frames.csv`: secure lock, groups/states, new frames and touch.
- `api37-before-pin.png`, `api37-locked-after-touch.png`: inspected images of real test Activity.
- `api37-after-cleanup.json`, `api37-role-*-cleanup.txt`, `api37-display-after-cleanup.txt`: targeted cleanup.
- `HeadSwapVdmProbe.java`, `helper-dex.zip`: reproducible temporary helper. Production does not depend on it.

The option of preallocating displays through a short-lived shell factory was not selected for production. The implementation retains the genuine owner shell UID in a restricted VDM host; all native create/resize/release operations pass through it without transferring callback tokens between UIDs.

## Production host: build40

Main APK SHA `c33db1b5c32cf4dbc0376ac528cef4884583a5a7f19926deb38163a871160827`, QA SHA `e5e1a618d8a8f5bc1bdbcb3c7dd2ceeca2d50762032f7014be43b940588b8021`. Tested on the same disposable API37, exclusively with `-s emulator-5860`.

`vdm-runtime` uses real `VdmHostBootstrap`, a one-time nonce, provider with UID2000/live PID validation, `DelegatedInputGateway`, delegated producer and shell `VdmHostCore`. Result PASS:

- Parent 1280×720 and child window 640×360 belong to the same nonzero group3.
- Under genuine PIN lock, the physical display remains off; seven further frames with new timestamps were received and a touch changed the marker of a separate test app. PNG inspected: `touch=1` and magenta rectangle visible.
- A second child window was created during PIN lock; the platform confirmed changing the first window to 160 DPI and closing the second.
- Clean stop removes all native displays with ACK, leaving the host usable for the next session. Ending activation causes actual host Binder death.
- After the test, `secure=false`, `locked=false`, associations empty; the test-created PIN and only its own association were removed.

Real `ManualAccessLauncher --audio --screen` was tested separately: new activation and repeating the command within the existing lease return `HEADSWAP_READY`. Heartbeat confirms keyboard, audio route, panel control and independent display. Only the verified PID of the test's own host was terminated; app PID6334 survived. Repeating the manual command restored the host with new PID6548 instead of 6397 and a new authenticated handoff. This verifies recovery through a computer, not self-recovery without accessible ADB.

The history of discovered errors is preserved: build36 failed to launch bootstrap because QA `Runtime.exec` received a shell assignment instead of argv; build38/39 revealed an unstable generated aconfig Flags name in app_process. The production parser is now identified by a negative command with an intentionally invalid MAC before creating an association, verifying that baseline remains unchanged. The first build40 QA run was mistakenly started without process-level `--no-hidden-api-checks`; it was repeated with the same flags as normal activation, without changing the production group guard.

Additional evidence in the same directory:

- `api37-vdm-runtime-build40-hidden-api.txt`, `api37-runtime40-before-lock.png`, `api37-runtime40-locked-touch.png`, `api37-runtime40-pass-cleanup.json`.
- `api37-manual-activation-build40.txt`, `api37-manual-reactivation-build40.txt`, `api37-manual-heartbeat40.json`.
- `api37-manual-host-recovery40.txt`, `api37-manual-host-recovery40.json`.

QA41 SHA `3d168458d9f982e31b04a6999e3269b507cc2ca1361301df1216815fcde2f573` with the same main40 additionally confirmed creating a new parent after full stop while PIN lock remained active (`newParentSessionWhilePinLocked=true`). `hardware-input` and `desktop-knob` also PASS through the real host: focus of two child windows, touch, rotary/OK, double-Back/Home, ordinary Back without IME and rejection of an old host callback. Results: `api37-vdm-runtime-main40-qa41.txt`, `api37-vdm-hardware-input-main40-qa41.txt`, `api37-vdm-desktop-knob-main40-qa41.txt`.

DriveDeck created Settings/Clock child tasks and restored them via Home. Its fullscreen frame was inspected and actually contains Settings and separate Back/Home buttons. However, the old QA histogram yielded a false negative on small gray API37 text (105 dark samples against threshold250), and the split screenshot was taken before child application frames appeared. Therefore screenshot/single Home touch/full split are not declared finally verified in this run: the QA wait is being corrected, and production is not changed based on this result.

At build41, IME display/closure and fully rendered component split through VDM, recovery via its own TLS pairing, physical USB and OEM firmware had not yet been confirmed. These items are not replaced by the result of an isolated host test.

## USB restart boundary without Wi-Fi

An already live host does not continuously use the ADB socket: normal CarLife operation and phone locking do not require repeated pairing. However, `setsid`/`nohup` do not turn a shell process into an Android app process or move it out of the `adbd` service cgroup. AOSP `Service::Reap` and service shutdown terminate its process group; a separate POSIX session does not eliminate this mechanism. [AOSP init/service.cpp](https://android.googlesource.com/platform/system/core/+/refs/heads/main/init/service.cpp)

The original `8ab72c8` explicitly notes this in `dex/VdmHostRestart.kt:16–20`. Its recovery approach without Wi-Fi on Samsung includes changing adbd's own mode: `pinViaAdbd()` sends `tcpip:5555`; later the saved port, 5555, `service.adb.tls.port` and mDNS are considered. Checking `ADB_ENABLED` and selecting Samsung only are additional OEM conditions of the original, not universal Android permissions.

In AOSP, `tcpip:PORT` calls `restart_tcp_service`, and `service.adb.tcp.port` makes adbd listen on TCP/VSOCK. This changes the system debugging listener rather than a private local VPN or ordinary app capability. Our recovery does not apply it silently. [ADB services.cpp](https://android.googlesource.com/platform/packages/modules/adb/+/refs/heads/main/daemon/services.cpp), [ADB main.cpp](https://android.googlesource.com/platform/packages/modules/adb/+/refs/heads/main/daemon/main.cpp)

Current implementation guarantees are limited to these conditions:

- Host alive: Wi-Fi is not needed for display and touch.
- Host terminated, app activation alive and genuine own ADB listener available: bounded recovery is possible using existing keys and a new nonce. Manual recovery has already been tested; TLS verification is separate.
- Host terminated, Wi-Fi/wireless debugging disabled the listener or its port changed and cannot be discovered: automatic recovery without a computer is not currently guaranteed. A saved port alone does not create a listener.

No global adbd mode change or OEM settings checks were added. A physical USB reset on the specific Samsung must separately show whether the host survives and which listener remains available after switching to CarLife.

## Physical Samsung test, build42

A separate physical run confirmed activation from the phone via Wi-Fi and autonomous recovery after USB disconnection under genuine lock. This measurement was performed by the owner of the main task on Samsung; the AVD is not a substitute.

- `artifacts/0.6.0-local/samsung-vdm/phone-activation42-sanitized.txt` and `physical-lock42-summary.json`: the phone activated access itself; physical panel DOZE and keyguard locked, VDM group24 and parent139/child140–141 remain ON, image and touches confirmed by the user.
- `usb-replug42-logcat.txt`: after EIO/cable disconnection, the old TLS port stopped responding. The app retained PID16023, discovered a new listener, restored host18726 and group25 with parent142/child143–144. Music received pause/resume ACK, and new DriveDeck video appeared on the receiver. Additional activation, TCP5555 and computer commands were not used. Wi-Fi and wireless debugging remained enabled.

Read-only discovery of `service.adb.tls.port` was added: only a valid port 1–65535 on 127.0.0.1, then existing ADB keys and verification of the private activation owner. The property is not changed and no listener is created. This added branch requires the next build; physical PASS build42 occurred via the earlier mDNS discovery.

Repeated UI-first-pair on AVD after VDM integration is not yet complete. The script incorrectly tapped instruction text rather than the RemoteInput action and opened Settings; this counts neither as successful pairing nor proof of an app defect. The physical phone activation and saved-TLS recovery tests on Samsung above remain separate positive evidence.
