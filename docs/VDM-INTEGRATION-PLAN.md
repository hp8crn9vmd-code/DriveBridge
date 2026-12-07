# VirtualDevice integration plan for HeadSwap Desktop

Date: 2026-11-09. The original plan was prepared before local checkpoint `a3438e6` (main33/input17). **Update: the owner-preserving VDM host and integration have been implemented in source; private protocol18 was compiled and verified by unit tests. Production runtime main40 on API37 confirmed parent/child membership in the same group, a real PIN, continued frames/touches, child creation while locked, and resize/release. Other profile-specific and failure regressions are still in progress.** The earlier main33 matrix does not demonstrate the new backend's operation. The token pool below remains research-only and is not used.

The goal is one standard `VirtualDevice` per active desktop session: parent, both tiles, and fullscreen child belong to the same device and group. DriveDeck, the public component SDK, Surface transfer, current DPI, IME, and Back/rotary fixes are preserved. An authorized way to obtain VirtualDevice is evaluated separately; synthetic CDM association, modifying other applications' policies, and disabling keyguard are outside this plan.

## Findings from the original source

Reviewed snapshot `8ab72c8846e7777ac355ae6260ab1ce78cba0af4`: `VdmHostMain`, `VdmDesktop`, `OwnedDisplay`, `DelegatedDesktopRuntime`, `DelegatedInputGateway`, `IVdmHost`, ADR0033. According to the primary agent, these mechanisms have not changed in current upstream4.1.1.

- `OwnedDisplay` is a small `display / resize / release` interface. `LocalDisplay` wraps a local VirtualDisplay; `GatewayDisplay` wraps a display ID with operations through the app gateway. This is a suitable minimal seam: our `DexUserService` already uses almost exclusively these three operations.
- `VdmHostMain` runs under the real shell UID, holds one `device` and a map of its VirtualDisplays. It passes a Binder to the app, validates the client UID, and observes app-lifetime Binder death.
- `newDevice()` sets `LOCK_STATE_ALWAYS_UNLOCKED`; `VdmDesktop.hostFlags()` removes OWN_DISPLAY_GROUP/ALWAYS_UNLOCKED from the display request and adds DEVICE_DISPLAY_GROUP. The original reads the actual group separately.
- **Do not copy literally:** the original creates a shell CDM association using a synthetic restored-payload/associate. This is not a standard user association.
- The original attempts VDM separately for every display and creates a regular VD on failure. That does not satisfy our requirement: parent could be in VirtualDevice while child belongs to the phone group. Select one backend for the whole session.
- The original shell host dies during certain USB/adbd transitions. ADR0033 describes restarting via wireless ADB and a separate Samsung `tcpip:5555` path. This does not demonstrate independence from Wi-Fi/ADB and is not equivalent to preserving activation across USB reconnection. Automatically opening TCP5555 or introducing a manufacturer exception is not proposed for the new implementation.

Sources: [OwnedDisplay](https://github.com/YegorkaPomidorka/headswap/blob/8ab72c8846e7777ac355ae6260ab1ce78cba0af4/android/app/src/main/java/com/yegorkapomidorka/headswap/dex/OwnedDisplay.kt), [VdmHostMain](https://github.com/YegorkaPomidorka/headswap/blob/8ab72c8846e7777ac355ae6260ab1ce78cba0af4/android/app/src/main/java/com/yegorkapomidorka/headswap/dex/VdmHostMain.kt), [ADR0033](https://github.com/YegorkaPomidorka/headswap/blob/8ab72c8846e7777ac355ae6260ab1ce78cba0af4/docs/adr/0033-android17-vdm-shell-host.md).

## Architecture selection

Keep `DexUserService` as the sole engine for sessions, children, input, and teardown. Add a display creation backend, not a second launcher or registry.

```text
CarLife / codec Surface                  DriveDeck / component Surface
          │                                         │
          └──────── DexUserService Session ──────────┘
                    parent + ChildSession tokens
                    input protocol17 / DPI / limits
                              │
                        OwnedDisplay family
                  ┌───────────┴───────────┐
             LOCAL backend           VDM backend
           local VirtualDisplay     one VirtualDevice
                                    parent + all children
```

Recommended minimal design:

1. `OwnedDisplay` exposes `display`, `resize`, acknowledged `release`, family metadata, and **native producer lifetime**. Metadata includes backend, generation/family token, owner UID, native device ID, and host-instance association; Android display IDs alone are not authorization.
2. `DesktopRuntimeAccess.createDisplay(...)` accepts lifetime/session information, creates the parent and immutable family. `createChildDisplay(parent: OwnedDisplay, ...)` derives the backend **from the parent** rather than selecting it again. This changes only two creation points; the factory does not hide mutable global current-device state in reusable RuntimeAccess.
3. `Session.display` and `ChildSession.display` change type from VirtualDisplay to OwnedDisplay. Preserve geometry checks, trusted flag, pixel limits, displayId>0, and distinct parent/child IDs.
4. LOCAL backend uses a thin wrapper around existing VirtualDisplay; Android13–16 behavior remains unchanged. VDM backend creates parent, both tiles, and an additional fullscreen child in one family/device. Current maximum is parent + 2 tiles + 1 fullscreen.
5. Failure to create a VDM child is a request error with proper rollback, **not** implicit creation outside VDM. Switching to compatible LOCAL mode closes the entire session, creates a new generation, and explicitly changes independent-lock capability.

Android Desktop, DriveDeck, and Android Desktop components share this policy. Samsung DeX remains a standard vendor profile: moving its special eligibility/windowing requirements to VirtualDevice is not assumed without separate evidence. VDM selection is not based solely on manufacturer string; it requires a working factory and verified session-specific capability.

## Obtaining VirtualDevice: separate mandatory gate

`VirtualDeviceFactory` must return a device with verified authorization. It isolates the current research outcome: a permitted no-association API, a genuine user CDM flow, or standard OEM/system integration. At the plan update, a separate API37 shell prototype successfully performed standard association creation via `cmd companiondevice associate` without restored payload and created one VDM display: real PIN/keyguard, phone OFF, VD in group1 ON, continued frames/PTS/CRC and touch. This demonstrates independent operation of one display, **not** completed parent/children integration, transfer of ownership to app, or resilience after shell death. Exact runtime evidence and prototype parameters are retained by the primary agent.

If the device can belong to the activated app process itself, OwnedDisplay is still necessary, but a shell host and extra IPC are not. If the authorized path requires shell UID, use a separate native host with a restricted Binder contract. `CREATE_VIRTUAL_DEVICE` alone is not evidence of permissible attribution/association/role.

Record the actual UID, Android user, policy, deviceId, and acquisition method for each factory result. Do not automatically equate the app user to `Process.myUid()/100000` in the shell host: shell is usually UID2000, while the app may be in another profile. An unsupported profile must receive an explicit rejection, not launch in the primary user.

## Option without a persistent shell host: capability transfer boundaries

**Status: SOURCE-CHECKED, NOT IMPLEMENTED, delegation runtime validation pending.** Exact sources from `android17-release`, frameworks/base commit `94b4c163b7dfe5ce3607f7bb8456f9573f7de57d`, were checked. This is distinct from evidence of a particular OEM's behavior or a stable public Android SDK ABI.

Passing only `IVirtualDevice` and an app-owned lifetime Binder to the app is insufficient for subsequent display creation. `VirtualDeviceManagerService.createVirtualDevice` checks `AttributionSource.enforceCallingUid()` and package ownership by the calling UID; `VirtualDeviceImpl.mOwnerUid` comes from that attribution. A lifetime token determines lifetime, not ownership. `VirtualDeviceImpl.createVirtualDisplay()` calls `checkCallerIsDeviceOwner()`: only owner UID or SYSTEM_UID1000 is accepted, with no permission override in this check. Temporary CREATE_VIRTUAL_DEVICE/ADD_TRUSTED_DISPLAY/ADD_ALWAYS_UNLOCKED_DISPLAY permissions do not turn the app UID into shell. Ordinary `IDisplayManager.createVirtualDisplay` does not offer an alternative attachment mechanism: it passes `virtualDevice=null` into the private internal factory. [VDM service](https://android.googlesource.com/platform/frameworks/base/+/94b4c163b7dfe5ce3607f7bb8456f9573f7de57d/services/companion/java/com/android/server/companion/virtual/VirtualDeviceManagerService.java), [device owner checks](https://android.googlesource.com/platform/frameworks/base/+/94b4c163b7dfe5ce3607f7bb8456f9573f7de57d/services/companion/java/com/android/server/companion/virtual/VirtualDeviceImpl.java).

A narrower option is feasible according to these sources: shell creates a limited set of VDs **in advance**, with `IVirtualDisplayCallback` Binders owned by the app/producer and a device with app-owned lifetime. The app then resizes, changes Surface, or releases an existing VD through `IDisplayManager`, presenting the exact callback token. In this version, `resizeVirtualDisplay`, `setVirtualDisplaySurface`, and `releaseVirtualDisplay` clear calling identity and access `VirtualDisplayAdapter` by callback Binder; there are no additional UID checks on these three paths. DMS `linkToDeath` is tied to the supplied callback, not the calling shell command's PID. `IVirtualDevice.close()` also does not invoke the owner gate in the reviewed version. These exceptions must not be generalized to other device methods. [DMS](https://android.googlesource.com/platform/frameworks/base/+/94b4c163b7dfe5ce3607f7bb8456f9573f7de57d/services/core/java/com/android/server/display/DisplayManagerService.java), [VirtualDisplayAdapter](https://android.googlesource.com/platform/frameworks/base/+/94b4c163b7dfe5ce3607f7bb8456f9573f7de57d/services/core/java/com/android/server/display/VirtualDisplayAdapter.java).

This is currently a candidate for a **native slot pool**, not a ready replacement for create/release. Our maximum requires parent + two tiles + fullscreen, while app-generation leases remain separate from persistent slots. Important blockers before selecting this backend:

- The surviving process itself must supply lifetime/callback tokens; a callback created by shell and merely forwarded to the app will still die with shell. A separate test-only bridge is needed, without a production provider or delivery of a callable device Binder to third-party components.
- Calling `releaseVirtualDisplay` permanently destroys the slot; the app UID cannot recreate it after shell exits. Ordinary session/child close must therefore park the slot, while End access must actually destroy the family. This contract change cannot be hidden inside the previous `release()`.
- `setSurface(null)` makes the VD STATE_OFF but does not destroy its tasks. Our current close uses `DESTROY_CONTENT_ON_REMOVAL`, so without explicit, acknowledged removal of only that slot's tasks, the old app, audio, and IME could survive the lease and reach the next component. Delegated activation currently has no separate REMOVE_TASKS permission; do not add it without justification and tests.
- `setSurface(null)` returns after changing the server-side reference and scheduling traversal; this is **not** a proven fence for complete native producer disconnection from the previous Surface. Disposal ACK, absence of stale frames after consumer changes, and timeout/death require separate evidence. Waiting a fixed delay cannot replace this contract.
- IME/device policies and creation of new virtual input objects remain owner-gated; immutable parameters must be set before shell exits, with input/IME subsequently handled by our existing verified gateway. Correct actual owner UID and membership proof are required.
- `IDisplayManager.aidl` still describes these operations as same-UID despite the reviewed implementation. In another reviewed VDA revision, the release ownerUid argument is used for quota accounting rather than access checking; the argument's presence alone does not prove the path is closed. Nevertheless, a successful API37 probe does not promise a universal cross-process API; determine capability from the actual platform, not SDK_INT alone.

Minimal experiment: one app-owned device token and callback → transient shell create → shell demonstrably exits → app attaches Surface/resizes → new frames/touches under PIN lock → detach → attach another Surface with new image → release → confirmed disappearance of display/device after app death. Then test four slots and repeated leases/tasks/IME separately. A negative create call from app UID must confirm the owner gate. Until these stages pass, the choice between host and pool remains open; automatically enabling TCP5555 is unnecessary for the experiment or as a hidden fallback.

## Shell Binder and surfaces

For the shell option, retain the chain `:delegated DexUserService → same-UID DelegatedInputGateway → authenticated VDM host`. Host Binder is not passed to components. The Shizuku backend may create VirtualDevice in its own shell process after the same factory gate; a separate host is then unnecessary.

Proposed private contract: typed family capability:

- authenticated `openFamily(producerLifetime, sessionLifetime, generation, desktopMode)`;
- `createParent(family, displayLease, Surface, validatedSpec)`;
- `createChild(family, parentLease, childLease, Surface, validatedSpec)`;
- `resize(family, displayLease, validatedSpec)`;
- `release(family, displayLease)` and `closeFamily(family)` with acknowledgment of completed native release;
- metadata and an empty native-producer lifetime Binder.

These are contract sketches, not finished AIDL methods. Private AIDL changes require the next protocol version and startup gate; component SDK v1 and the previously verified semantics of `routeHostBack` protocol17 are preserved.

The host checks expected app UID/user, current activation/session capability, and specific lease tokens. Handoff must be bound to the current single-use activation challenge so an old host cannot replace a new generation. Display ID, display name, TRUSTED, or ownerUid=2000 alone does not authorize operations on arbitrary shell displays.

Our policy defines flags and ranges; arbitrary flags/name/dimensions from external components are not forwarded to the host. PUBLIC/TRUSTED, geometry, and Display availability in the app process are checked before registration. All parent/children must have one verified deviceId and a nonzero device display group; requested flags alone are insufficient.

Surface is passed using a standard Binder parcel without copying the video stream. Each process has its own received Surface reference. The host stores it alongside the native VirtualDisplay and releases it **after** VirtualDisplay.release; the gateway releases only its intermediate parcel reference, not the owner's Surface. Failure/loss of response after create must close precisely the created lease, even if the displayId never reached the client. A fault test is required at this boundary.

## Critical boundary: producer lifetime and ACK

Currently `terminateStuckService()` and `childProducerLifetime()` rely on the fact that killing DexUserService also destroys its native VirtualDisplay. With a remote VDM host this assumption is false. Killing `:delegated` does not prove that the separate host has stopped writing to the Surface.

Therefore a straightforward GatewayDisplay port is **insufficient**. All of the following are required:

1. The host binds the family to the producer process's own Binder and app/session lifetime. Session.token alone is insufficient: it may belong to a main process still alive after producer death.
2. Normal `releaseChild/stop` returns ACK only after remote native release. Preserve ordering: disallow new operations → cancel input → revoke input/IME lease → native VD release → Surface release → unlink.
3. `childProducerLifetime()` returns to the component an empty Binder of the **process that actually owns the native VD**, not a callable VDM interface or an intermediate producer's Binder. LOCAL backend continues returning the existing producer lifetime.
4. If the intermediate producer dies or stalls with unacknowledged release, the host must reliably close the associated family. The failure path requires a separately verified mechanism to terminate the native host itself if ACK cannot be obtained, so that its lifetime death genuinely permits Surface disposal by the consumer. An ordinary death callback queued behind stalled create/release does not provide that guarantee.
5. With one native host, only one session family may be active. Normal closure can retain the host for the next connection; late death of an old producer after unlink must not terminate the new session. If a separate host per family is required for a reliable guarantee, that is a separate launch/recovery decision rather than a hidden wrapper detail.

This gate blocks production integration until fault-injection tests pass. Do not substitute a delay, polling that suggests closure, or Surface disposal after timeout without proven producer removal for ACK.

## Registry, IME, input, and geometry

`EmbeddedSessionRegistry` remains the sole public arbiter: component UID, opaque handle, parent owner, token, and close future are retained. DriveDeck receives neither an Android display ID as capability nor host access. DexUserService retains current children, hardwareTarget/token pinning, double-Back, and task-revision checks.

`DelegatedInputGateway` registers a VDM display only through verified family/lease, not generic TRUSTED. Existing coordinate, contact count, action/source, and generation checks are preserved. Input retains the current INJECT_EVENTS path to a registered displayId; a switch to VirtualTouchscreen/VirtualKeyboard is unnecessary for the first port and does not conceal unverified compatibility.

There is a specific IME ownership mismatch: `ShellDisplayIme.enable/isVisible` currently checks the expected app owner UID. A shell-owned VDM display has another owner. Supply actual owner **from the live family capability**, after verifying membership/token/deviceId, or perform these two restricted operations in the native host. Do not simply allow arbitrary UID2000 or all displays named HeadSwap. Register LOCAL before Activity launch; retry and revoke operate on lease identity. Keyboard, its Back, and callback17 then pass existing checks without a second input system.

`resizeChildDisplay` preserves the current order: cancel gesture → native resize of the same lease → verify result → update geometry/input registry. ID/device/family remain unchanged. Public renderConfig and dynamic DPI remain unchanged; map buffer correction retains the existing shared mechanism. Fullscreen child and both tiles must stay in the VDM family during rearrangement/resize and return to Home.

`DesktopDisplayIsolation` and wake lock must read **actual** display group/flags, verify family device membership and demonstrated lock-state behavior. Do not set `independent=true` merely because the factory returned VirtualDevice or setLockState was called. If a particular VDM framework expresses unlock capability differently, introduce a new interpretation only after runtime evidence. Wake lock must not hold phone group0.

## Activity and Settings launch

Reuse current explicit/exported/launcher checks, phone-task migration protection, and `isActivityStartAllowedOnDisplay`. Before moving to a shell-owned display, check background launch separately: the original ADR identifies START_ACTIVITIES_FROM_BACKGROUND. Do not add a broad shell `start-any-component` API as a workaround. If standard app launch genuinely needs an additional temporary permission, define it as a separate activation capability with a clear explanation.

`android:canDisplayOnRemoteDevices=false` is a separate application opt-out. In the reviewed AOSP GenericWindowPolicyController, the missing corresponding flag in ActivityInfo blocks remote Activity **before** default activity policy/exemptions; an activity exemption does not bypass this restriction. [AOSP verification](https://android.googlesource.com/platform/frameworks/base/+/1ed460e656efeceb4f6203316a36c8667da6aef0/services/companion/java/com/android/server/companion/virtual/GenericWindowPolicyController.java), [manifest contract, default=true](https://developer.android.com/guide/topics/manifest/activity-element#canDisplayOnRemoteDevices).

The original does not solve this: VdmHostMain does not override this policy, and ADR0033 describes Settings as an assumption not yet tested by its author. Do not conclude that all Settings are prohibited: the reviewed AOSP Settings main manifest has no such opt-out, while OEMs and nested Activities may differ. [AOSP Settings manifest](https://android.googlesource.com/platform/packages/apps/Settings/+/refs/heads/main/AndroidManifest.xml).

Our UI needs separate outcomes `LAUNCHED`, `REMOTE_DISPLAY_DISALLOWED`, `BACKGROUND_START_DENIED`, `SESSION_LOST`. Check actual ActivityInfo and framework rejection, including transitions to internal Activities after successful Settings launch. A prohibited window is not opened silently on the phone or assigned a child outside VDM. Offer an explicit action to open it on the phone, or switch the **whole** session to compatible LOCAL mode with a warning about loss of independent locking. Modifying Settings APK, app flag, or system policy controller is not proposed.

## Host death and connection recovery

A host death event immediately invalidates the family, input/IME registrations, child handles, and independent-lock capability. An old host callback checks host instance + generation and does not affect its replacement. Producer and consumer receive proper termination through the native lifetime/ACK described above; existing connector recovery can then create a new generation.

Recovery is possible only after obtaining a new authorized host/factory capability. If a USB/adbd restart kills the only shell host and there is no way to relaunch it without Wi-Fi, this is an **unresolved limitation** of the selected deployment. It must not be concealed by an ordinary fallback VD that retains the Independent locking label. Testing actual USB transitions is mandatory, even if ordinary stop/start and emulator `kill` pass.

Media, navigation, and component lifecycle also require renewed verification: VirtualDevice changes the device context, and audio/permissions/IME/recents policies may differ from an ordinary VD. The first port does not create a VirtualAudioDevice or replace our registered playback mix. However, preservation of USB audio, media metadata, navigation location, and app switching must be demonstrated by tests; a picture on a locked phone alone does not establish this.

## Minimum change areas: after the proof gate

| File/area | Planned change | Status |
|---|---|---|
| New OwnedDisplay / DisplayFamily | LOCAL wrapper, VDM proxy, backend identity and native lifetime | NOT IMPLEMENTED |
| DesktopRuntimeAccess | Return OwnedDisplay; child factory receives parent family | NOT IMPLEMENTED |
| DexUserService | Session/ChildSession types, family validation, native lifetime/ACK; retain input17 | NOT IMPLEMENTED |
| DelegatedDesktopRuntime / RuntimeAccess | Select parent backend; all children use its family exclusively | NOT IMPLEMENTED |
| DelegatedInputGateway + private AIDL | Narrow family broker, token-bound registration and IME ownership | NOT IMPLEMENTED |
| Native host + authenticated handoff | Proven factory only; native process/lifetime and fault handling | NOT IMPLEMENTED |
| DesktopDisplayIsolation / connector recovery | Actual capability status; atomic retire/recreate family | NOT IMPLEMENTED |
| EmbeddedSessionRegistry | Preserve SDK/handles; native producer lifetime for existing ACK contract | NOT IMPLEMENTED |
| UI/status/activation | Explicit VDM support/rejection and additional permissions only when proven necessary | NOT IMPLEMENTED |

There is no need to rewrite CarLife video transport, the DriveDeck compositor, DPI management, or semantic navigation. If runtime evidence requires new audio/launch policies, specify them separately rather than introducing them silently in this port.

## Work sequence and acceptance criteria

1. **Factory proof:** genuine authorized invocation on target Android17, without fabricated association. Record API signature, caller identity, permissions, and policy; distinguish public API from authorized system API.
2. **Minimal family prototype:** parent + two children + fullscreen in one device/group; actual PIN keyguard and internal panel OFF, all output displays ON with ongoing frames. Repeat with a new child created after locking.
3. **OwnedDisplay LOCAL refactor:** establish equivalence to the existing 13–17 matrix before enabling VDM. Use a separate commit/stage so type changes are not mixed with new system policy.
4. **VDM lease/ACK:** child resize/release, owner death, producer kill, host kill, late create reply, release timeout, concurrent USB detach/create, and old callback after a new generation. No orphan VD/Surface or action on display0.
5. **Functional profiles:** Android Desktop and DriveDeck, two tiles + fullscreen + Home, touch/IME/Back/rotary, profile component Binder, DPI; test an allowed application and an opt-out fixture. Test Settings as a specific Activity, including navigation into its sections.
6. **Media/recovery:** USB/TCP6, playback mix and A/V timestamps, music/pause/resume, HUD metadata, navigation/location, actual USB/adbd restart. Preserved activation does not count as a surviving VDM host without observation.
7. **Regression:** the completed input17 matrix remains the baseline; the new matrix records LOCAL/VDM separately and the native backend hash. Firmware without the capability receives a clear status, not a false independence PASS.

Until these gates are satisfied, do not publish the code as a completed Android17 independent-locking solution. The NOT IMPLEMENTED rows above record the original plan; the current port status is listed below.

## Port status after the checkpoint

- `OwnedDesktopDisplay`, LOCAL wrapper, and `VdmDisplayFamily` are implemented: selection occurs once for the parent, children use its family, group0/mixed backends are not allowed. Android13–16 retains LOCAL; API37+ Android Desktop/DriveDeck requires VDM; Samsung DeX retains a separate backend.
- `DelegatedInputGateway.openVdmSession` grants capability only to the current parent token before display registration. Before the first Surface transfer, the connector receives an empty Binder of the actual native host. Input/IME for UID2000 is permitted only for the exact authenticated session and its display membership; actual owner/group are verified. Stable IME names are unchanged.
- `DexUserService` preserves existing Back/rotary/geometry/child limits and returns native lifetime to child clients. Shizuku opens VDM inside its own shell process. The new private protocol18 protects the gateway ABI; Back17 semantics are unchanged.
- `EmbeddedSessionRegistry.close` no longer treats intermediate service death as permission to release the consumer. The connector receives native-host death independently of service death; `AaBridge` retains the encoder until genuine ACK. Unit scenarios cover intermediate death and normal release with a live reusable host.
- The host performs native release before Surface disposal. An unknown create outcome or failed native release terminates the actual host. Producer death starts a watchdog outside the native lock, preventing a stalled Binder from producing a false ACK. These fault paths require runtime verification.
- `VdmHostProvider` accepts bootstrap only from Shell. The live activated main process issues a single-use nonce valid for 30 seconds; handoff checks nonce, main PID, actual host Binder PID, build version, and protocol. A new host does not replace a live one. Ending activation or canceling the specific request invalidates the challenge; an old death callback compares the owner Binder and does not clear the next host.
- `IVdmDesktopHost` grants a separate `IVdmDesktopSession` to only one producer. External components receive an empty death-only Binder rather than a callable session capability. The native host also checks UID and current session. Host/main/producer death and explicit shutdown have bounded termination with an independent two-second watchdog: a stalled native close does not retain the owner indefinitely.
- CDM bootstrap uses its own MAC `02:48:53:44:45:53`, distinct from original HeadSwap, exact Shell/profile/ID matching, and a process file lock. Command selection is based not on help output or an unstable generated aconfig class name but on a safe parser probe: both branches reject a deliberately invalid MAC before creating an association. A nonzero exit, exact MacAddress exception, and unchanged association-list fingerprint are required. Blind syntax alternation, synthetic backup, another application's role, and TCP5555 are not used. Stable individual display names are preserved for IME; the VirtualDevice name is `headswap-desk`.
- Recovery uses a cancelable Request before creating the parent and its own saved ADB pairing; TCP5555 is not enabled. Verified isolation history is stored separately from resettable UI status and used for recovery under actual keyguard.

Production main40 verification on API37 passed through the actual authenticated host/bootstrap and `DelegatedDesktopRuntime`: parent and child share one nonzero group, PIN/keyguard remains locked, the physical panel is OFF, the picture changes, and touches are accepted; the second child was created under PIN, resize/release were acknowledged, and no displays remained. The first main40 test was launched without the `--no-hidden-api-checks` flag required for the activated process: the framework rejected the DisplayInfo constructor, and strict group verification correctly stopped creation. The QA launch was fixed; production ManualAccessPolicy already supplied the flag. Owner or group checks were not weakened. Evidence is in workspace `artifacts/runtime-qa/0.6.0-vdm`; the primary agent's overall report identifies the exact successful run.

LOCAL after refactor is checked separately on pinned main38: API33–36 passed hardware input, actual Android Desktop, and PIN isolation (phone OFF, projection ON, group1). Fullscreen Settings in DriveDeck on API33–36 revealed an empty frame during loading/transition; failed results and images before teardown were retained, and the cause is under separate investigation. This is not declared passed or concealed with a weaker pixel assertion.

Not claimed complete: all parent+two-tile profiles under PIN lock, IME/Back after locking, producer/host crashes with Surface ACK verification, actual USB/adbd transitions, and fullscreen profile in LOCAL13–16 regression. On main42 API37, RegisteredPlaybackMix passed from a separate test-UID app on a VDM child specifically: media/navigation/assistant produced a recognizable synthetic tone, while the alarm negative control produced zeros; the physical panel remained OFF in all measurements (QA43). QA44 verified LOCAL IME via WM and Insets while the phone was OFF, letter entry, and dismissal with one Back without closing the field. A separate compositor-frame gate was added before visual screenshot verification: an early screenshot after Insets changed could still contain a frame from before the keyboard animation. These scenarios do not demonstrate arbitrary OEM keyboard behavior or audibility on a real head unit. Unit mocks with empty asBinder were replaced with genuine live Binder fakes; the production non-null native-lifetime contract was preserved.
