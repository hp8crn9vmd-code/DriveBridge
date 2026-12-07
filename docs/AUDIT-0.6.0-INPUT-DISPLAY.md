# Input and locking audit 0.6.0

Date: 2026-11-09. Items 4–7 of the original plan were checked. Audit baseline: `511f74a`; original HeadSwap: `8ab72c8846e7777ac355ae6260ab1ce78cba0af4`. Subsequent upstream changes through `5c2b66778a650f1b612846e91f98b31aceb7bd06` concern music slots rather than these mechanisms.

This is a repeat audit: previously passing tests do not establish that all requirements have been implemented.

## Gaps identified

| Item | Finding before correction | Action |
|---|---|---|
| 4, locking | On tested API33–36, parent and child displays are independent; API37 returns group 0, and physical locking also turns projection off. | Retained accurate capability status and panel blanking without locking. Universal power-button behavior is not claimed. |
| 5, double Back | The voice command was handled outside the service and therefore did not reset the previous Back. Direct child touch also failed to reset the sequence. | Added explicit `resetHardwareInput`, internal protocol 16; reset on local actions, Home and child touch. |
| 6, Alice | `ASSIST`/`VOICE_COMMAND` is not equivalent to the Alice button inside Navigator. Voice conversation and input from the car microphone were not verified. | **PARTIAL**. The hidden 1×1 display, moving/closing Yandex tasks and inspecting its internal transitions were not ported. |
| 7, rotary controller | Rotation in the native catalog used DPAD_UP/DOWN: navigation by row rather than by individual app. NAVI was lost, and MUSIC could reach system key handling. | Native semantic focus, scrolling, directional tilts, OK, visible focus outline and sidebar controls. Existing DPAD behavior retained in third-party windows. |
| 7, key destination | The new API37 runtime returned the parent from getTasks(1) after a real child touch. Multi-display focus is not equivalent to task-list ordering. | Removed the global task-order reader. The service retains its own live token for the last successful launch/touch; Home, child closure and a new generation invalidate it. |
| Wireless profile | `AndroidDesktopActivity` retained two wireless restrictions on component dashboard launch and panel requests. | Removed only those restrictions; a current live parent/session and user consent remain mandatory. |

## 4. What the display policy actually guarantees

`DesktopModePolicy`, `DesktopDisplayIsolation`, `DelegatedDesktopRuntime` and `DexUserService` request an independent group and ALWAYS_UNLOCKED only when the appropriate temporary permission is available. The actual group is checked, not merely successful Surface creation or permission availability. The wake lock is tied to the verified group of the app's own display. There is no removal of the phone password, keyguard unlocking or global disabling of locking.

Previously preserved instrumentation evidence is in `artifacts/runtime-qa/0.6.0-input-matrix` in the adjacent workspace. `api33..36-display-isolation.txt` records genuine PIN keyguard, internal panel OFF and projection ON. `api37-display-isolation.txt` records group 0 and both panels OFF. Successful completion of the probe itself does not establish independence support: inspect `independent`, the group and display states.

This cannot be generalized to every Android17 firmware. The current public AOSP main branch implements normal OWN_DISPLAY_GROUP handling in `LogicalDisplayMapper` and `VirtualDisplayAdapter`; the original separately documents `separate_timeouts`, while the API37 available to us actually returns group 0. The specific implementation of this branch is not confirmed by the inspected public main branch. The app therefore uses observed display capability rather than the Android version number.

Samsung DeX uses Samsung's separate standard path and its own flags. This is a meaningful vendor profile, but its new physical-lock independence was not tested on a real Samsung in this audit. An application that stops working when the user locks the device or prohibits protected projection is also not required to continue displaying merely because the display is ALWAYS_UNLOCKED.

### Is a proper VirtualDevice possible without a fabricated CDM association?

In the inspected AOSP, `VirtualDeviceManagerService.createVirtualDevice()` requires CREATE_VIRTUAL_DEVICE, association ownership by the calling UID/package and, with `persistentDeviceIdApi`, an APP_STREAMING, AUTOMOTIVE_PROJECTION or NEARBY_DEVICE_STREAMING profile. An ordinary Bluetooth association with `profile=null` does not pass this profile filter. `AssociationRequestsProcessor` obtains the corresponding role before saving a profiled association. Streaming roles have `systemOnly=true`; automotive also has `static=true`. Streaming-profile request permissions are signature|privileged. Temporary CREATE_VIRTUAL_DEVICE alone or user confirmation of a real Bluetooth device is insufficient for a user-installed APK.

The original `VdmHostMain` creates an association for `com.android.shell` using a synthetic restore payload and a fallback shell command. This is not the ordinary user CDM process and was not ported.

A less categorical alternative was examined separately: the system Shell package does declare streaming-profile permissions. A genuine, user-confirmed association on behalf of Shell could **theoretically** be used by a separate Shell host. It is not an association of our APK, and our main process cannot use it under its own UID. Such an architecture would require separate research into privileged-host lifecycle during adbd/USB restart, actual CDM UX and a physical head unit. It is not implemented or presented as a universal solution. OEM/system integration remains the standard means of granting the role; the current installation supports blanking the HeadSwap panel without keyguard.

The existing model-specific exception `PhonePanelPolicy.needsPhoneCurtain(HONOR, ABR-LX1)` is retained. It selects dimming rather than hardware blanking on a device where projection shutdown was previously observed. This is a specific exception, not a universal capability check. Removing it without retesting that phone could cause a regression; its existence is explicitly acknowledged.

## 5. Back and routing

The first Back is not delayed while waiting for a second; priority is retained for the app's own child with an open IME. A second completed press within 500 ms returns to the selected desktop. Repeated DOWN from a single press does not count as a second press. DOWN/UP retain one live display token; closing the child does not redirect UP to another window.

The new explicit sequence reset is required for local semantic input and voice commands that do not pass through `injectKey`. It is a service method with the same `enforceClient` and serialization, not a fabricated KEYCODE_UNKNOWN. `showDesktop` and direct child touch also reset the preceding Back. In the fallback Samsung ADB connector, any other key already reset the sequence; raw NAVI/MUSIC keys are now also not injected.

A repeated `HardwareInputProbe` on API37 (`api37-hardware-input-build24.txt`) exposed an error: the first RunningTask pointed to the parent after child touch. The earlier PASS with one child did not establish reliable task ordering. `DesktopFocusReader`, its gateway API and runtime query were removed. The destination now comes from the token of the last successful launch/touch of the app's own window; both halves of the key gesture remain bound to one token. Home switches to the parent, child removal immediately invalidates its selection, and a new Session does not inherit the old selection. The assistant passes the ID of its own actually launched display through a validated private API. IME priority for Back is retained separately.

The new regression switches between two real children by touch and checks the received key events in each test window's log rather than the unreliable getTasks value. This verifies producer/input routing; it is not presented as an independent verification of two-tile compositor geometry. In build26 this scenario passed on API34, but API37 exposed a separate early-input issue: the second Task is already registered while a touchable window is still absent. In the preserved logcat, `interceptKeyBeforeQueueing` took 4950 ms due to a WindowManager transition; the input service deadline is 2000 ms. Injection is already ASYNC. New QA waits for an actual frame of its own test window and a focus callback, then sends exactly one touch and verifies delivery before the key. This is neither retrying until success nor increasing the production timeout.

**Unpassed edge case:** a hardware key immediately after child launch, before its window is ready, can still encounter slow system transition policy. Correcting selection of the app's own token is not claimed to fix this race. A separate production readiness solution before the first window is not implemented; test guarantees apply to ready windows.

## 6. Why a standard Intent does not mean Alice behaves as in the original

`DesktopAssistant` checks actual exported ASSIST/VOICE_COMMAND Activities and does not move tasks from the phone. A STANDARD entry can obtain a separate task; a singleton is allowed only with a verified task on its own display and full access to the task list. This is a safe placement restriction, not a Yandex contract for opening embedded Alice in the current Navigator window.

The original `PhoneAssistant`, `LauncherActions` and ADR0034 use the separate Yandex with Alice app, its AssistantActivity/MainActivity, a hidden child display and task observation. The ADR explicitly describes moving a phone window during the first seconds, closing excess Navigator tasks and an instance of a remaining window intercepting gestures. These dependencies on Yandex internals conflict with the requirement for a universal solution and were not ported.

Official Navigator help describes the Alice button inside the app, microphone permission and voice activation; no universal external Intent for this button was published in the documentation inspected. Guessing Activity/URI cannot substitute for such a contract.

The CarLife microphone in `AaBridge` is routed to `AaPeer.sendMicPcm`. Desktop implementations do not implement this method; Android Auto `AapSession` does. Consequently, capturing USAGE_ASSISTANT for response playback and launching an Activity do not establish voice input through the car microphone. Item 6 is accurately **PARTIAL**, without claiming Navigator/head-unit microphone compatibility.

## 7. Corrected rotary controller contract

`DesktopHardwareUi` registers only its own live Activity for a particular secondary display. The connector rechecks generation and ID after switching to the main thread. The catalog intercepts rotation/directional tilts/OK only when the catalog itself is displayed; third-party apps retain the DPAD fallback. Native elements are identified by the Activity model, without Accessibility, UIAutomator or reading third-party app windows.

`DesktopKnobFocus` operates on stable app and control IDs, including rows not yet visible. Rotation moves by one item, directional tilts follow geometry. Selection scrolls the list and draws an outline inside the card. The first movement or OK after touch only reveals the outline; a hidden target is not activated. The catalog, pinned apps, Back, Home and the selected component button participate in traversal.

NAVI/MUSIC in the native Android Desktop use only standard MAIN+APP_MAPS/APP_MUSIC category handlers. If multiple candidates exist without a default, the user chooses; if none exist, the catalog explains the absence of a supported handler. Packages are not guessed. DriveDeck/DeX do not receive fabricated NAVI=65538 or Android MUSIC that the system could process on the phone: these launcher actions are not declared there. Rotation/directions/OK for another app's window require DPAD support by that app.

Added `DesktopKnobFocusTest`, `DesktopKnobProbe` (real catalog, offscreen scroll, outline pixels, touch/reveal, OK→child, Home) and new `HardwareInputProbe` checks. The new `wireless-dashboard` uses an external test-APK provider with genuine Binder v1 and checks that Settings appears in a child and the panel confirmation dialog appears with wireless=true. Transport session readiness is supplied by the harness; physical Wi-Fi and power are not verified by this probe. The API37 repeat with production build26 and QA build27 passed on the first attempt: `hardware-input` confirmed both children in turn, Back and sequence reset; `desktop-knob` confirmed 210 actual outline pixels, offscreen scroll, touch/reveal, OK→child and Home; `wireless-dashboard` confirmed genuine external Binder, Settings in a child window and panel dialog. The main APK did not change between failed QA26 and successful QA27. Files `api37-*-build27.txt` and failed `*-build24.txt` / `*-build26.txt` are preserved in workspace `artifacts/runtime-qa/0.6.0-audit`.

Individual harness failure causes are not concealed by repeats: (1) TaskInfo appeared before a ready window and caused early input — now await the app's own frame/focus and delivery of exactly one touch; (2) the ImageReader callback read a buffer after reader closure — now detach and drain first; (3) provider broadcast was not synchronized with registerReceiver — now the first and only request follows the external process's ready marker; (4) API35 confirmed NoSuchMethodError for test Files.writeString — QA28 uses compatible FileOutputStream/UTF-8. The last correction affects only the test APK and external fixture readiness log. Result checks (actual key, pixels, child task, dialog) are retained. Main build26 passed this targeted matrix on API33–37: seven probes each (hardware-input, desktop-knob, wireless-dashboard, pairing-ui, wireless-opt-out, media-artwork, surface-timing). API33/35/36 and the API34 provider repeat use QA28 with FileOutputStream; API37 uses QA27. API34 hardware-input was additionally repeated with QA28 and strict window readiness. All original failures are preserved; the main APK was unchanged in these repeats.

### Additional case identified: native modal dialog

After this matrix, a read-only review found a functional gap: `hardwareAvailable=false` during three native AlertDialogs sent DPAD/OK to the underlying child. A child IME could also divert Back from the modal window. The correction is not concealed by the initial PASS results: it required new build29 and a separate check.

A visible dialog of the app's own live parent now receives a completed DOWN/UP pair on one captured instance. Navigation is performed only inside its decor; even an unhandled key at an edge is consumed. For a list, the rotary controller uses DPAD; for a row of buttons it uses standard sequential focus. If closure occurs on DOWN, UP is not redirected to another window. This does not read third-party app windows.

Back remains in the single service `DesktopBackSequence`: private protocol16 `injectModalBack(parentDisplayId)` validates the current parent and sends one pair to the parent without querying the child app's IME. UP uses the previously bound token; the second ordinary Back retains the return to Home. No new public component SDK is introduced. The startup gate rejects an old private service before invoking the new method and requests reactivation.

Runtime regression `wireless-dashboard` checks genuine external Binder → dialog, rotary/DPAD → Cancel → OK, no panel change, reopening, ignoring a stale ID and closure via service Back. `hardware-input` checks modal Back → ordinary Back → Home on a real parent. On API34 and API36, both new checks passed on main/test build29 on the first run. API33 passed the shared Back sequence and rotary/OK check but stopped before sending modal Back at `hasWindowFocus`: global focus is not input-window readiness on a separate parent. QA30 attempted to identify the InputDispatcher window by a title changed after show; live dumpsys on API37 confirmed that the input channel retains the original Activity name. This is a second harness readiness error before sending Back. Instead of global focus/name, QA31 waits for OnDraw of the exact native decor and completion of its traversal, checks parent ID, isShown and layout, then sends exactly one Back and requires actual closure. InputDispatcher state is retained only for diagnostics. Main build29 is unchanged; the result of remaining modal checks is added after execution. The pinning PopupMenu is not extended by this path and remains a separate touch-opened menu.

## APK provenance in repeat checks

- Baseline targeted matrix after audit: main build26, SHA-256 `011d4f4782b98e4f214b341653d75f1398f4d7155e4abbcbbdfcc281f9e4b4be`; QA27/28 changed only readiness conditions and test APK compatibility.
- Additional native modal window correction: main build29, SHA-256 `dc4e0b7960b1274de52b89a774600f6222c16cae4d980181decafd4acf46b05e`; the separate `wireless-dashboard` and `hardware-input` repeat covers the modified paths. Media/transport/activation main components were unchanged after the baseline matrix.
- Failed runs are preserved separately with a build suffix; final files without a suffix denote the latest check, not deletion of history.

## Primary sources

- [VirtualDeviceManager and system-role restrictions](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/core/java/android/companion/virtual/VirtualDeviceManager.java).
- [VDM: UID, package, association and allowed profile](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/services/companion/java/com/android/server/companion/virtual/VirtualDeviceManagerService.java).
- [Role assignment before association persistence](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/services/companion/java/com/android/server/companion/association/AssociationRequestsProcessor.java).
- [PermissionController roles](https://android.googlesource.com/platform/packages/modules/Permission/+/refs/heads/main/PermissionController/res/xml/roles.xml).
- [System Shell permissions](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/packages/Shell/AndroidManifest.xml).
- [Virtual display flags and groups](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/services/core/java/com/android/server/display/VirtualDisplayAdapter.java).
- [Official Alice help in Navigator](https://yandex.ru/support/navigator/ru/alice).
