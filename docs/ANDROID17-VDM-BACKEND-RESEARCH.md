# Android 17: VirtualDeviceManager and independent head unit display locking

Source review and standalone runtime prototype verification: November 9, 2026. This research examines the boundaries of the new backend; it does not claim integration readiness. Checks were performed on a disposable AVD; the user's phone was not modified.

## Conclusion

On Android 17, creating an ordinary `VirtualDisplay` and creating a display through a `VirtualDeviceManager` device are separate paths. The latter has a separate display group and the `LOCK_STATE_ALWAYS_UNLOCKED` policy. This is a suitable mechanism for keeping the head unit desktop active while the phone is locked; it needs verification with child windows, input, keyboard and the USB lifecycle.

Delegating `CREATE_VIRTUAL_DEVICE` to an app is insufficient. VDM requires a Companion association with an allowed profile belonging to the same package and user. All four eligible profiles in Android 17 correspond to system roles. Therefore, an ordinary HeadSwap APK cannot obtain such an association through a user dialog even with temporary permission to create a VDM.

The viable direction is a dedicated shell host, as in the original project, but using the ordinary CDM command to create an association, verifying the actual display group and explicitly managing the lifecycle. Restoring a synthetic backup is not a required AOSP step: the standard `associate` command goes through the same processor and role grant. The command syntax changed in Android 17; the original positional invocation does not match the new `cmdOptions`.

## Primary sources

Snapshots of the `android17-release` branch:

- frameworks/base: `94b4c163b7dfe5ce3607f7bb8456f9573f7de57d`.
- packages/modules/Permission: `1093eca7407576c72e51b1a88550ee0667a6e5dc`.
- Local sources and SHA-256: `../artifacts/0.6.0-local/android17-vdm-research/sources.json` relative to the repository root. This directory is in the workspace outside Git.
- Original HeadSwap: ADR 0033 and `VdmHostMain.kt` from the reviewed snapshot `8ab72c8`; the relevant code was unchanged in release 4.1.1 (`43c32c6a00f7bbfe99f5db12a60abbd40484a26b`).

Main references:

- [VirtualDeviceManager](https://android.googlesource.com/platform/frameworks/base/+/94b4c163b7dfe5ce3607f7bb8456f9573f7de57d/core/java/android/companion/virtual/VirtualDeviceManager.java): `createVirtualDevice(int, VirtualDeviceParams)`, lines 225–250.
- [VirtualDeviceManagerService](https://android.googlesource.com/platform/frameworks/base/+/94b4c163b7dfe5ce3607f7bb8456f9573f7de57d/services/companion/java/com/android/server/companion/virtual/VirtualDeviceManagerService.java): profiles 127–132, Binder method 609–636, owner attribution 652–670, association lookup 891–909.
- [roles.xml](https://android.googlesource.com/platform/packages/modules/Permission/+/1093eca7407576c72e51b1a88550ee0667a6e5dc/PermissionController/res/xml/roles.xml): SYSTEM_SHELL 663–700, APP_STREAMING 1286–1293, NEARBY_DEVICE_STREAMING 1378–1385, VIRTUAL_DEVICE 2083–2100.
- [Role.java](https://android.googlesource.com/platform/packages/modules/Permission/+/1093eca7407576c72e51b1a88550ee0667a6e5dc/PermissionController/role-controller/java/com/android/role/controller/model/Role.java): `FLAG_SYSTEM` check 901–910.
- [CompanionDeviceShellCommand](https://android.googlesource.com/platform/frameworks/base/+/94b4c163b7dfe5ce3607f7bb8456f9573f7de57d/services/companion/java/com/android/server/companion/CompanionDeviceShellCommand.java): both forms of `associate`, 107–179.

## Platform checks

| Path | Required checks | Conclusion |
| --- | --- | --- |
| `VDM.createVirtualDevice(associationId, params)` | `CREATE_VIRTUAL_DEVICE`; association of the same package/user; one of four profiles; attribution UID and package | Temporary permission delegation passes only the first check. |
| `VDM.createVirtualDevice(params)` without an association | No such Binder/public SystemApi overload in Android 17; also confirmed by the API 37 framework.jar inventory | A backend cannot rely on a nonexistent method. |
| Internal `createLocalVirtualDevice` | Private method within system_server, used by a separate computer-control mechanism | Not an API for HeadSwap. |
| Association with `null`, WATCH, COMPUTER or similar profile | Profile is not in the VDM allowlist | Ordinary user CDM pairing is insufficient. |
| APP_STREAMING / NEARBY_DEVICE_STREAMING / VIRTUAL_DEVICE / AUTOMOTIVE for the HeadSwap APK | System role; `Role.isPackageMinimallyQualifiedAsUser` checks `ApplicationInfo.FLAG_SYSTEM` | The consent dialog does not override the system check. |
| APP_STREAMING for `com.android.shell` | Shell is a system package; SYSTEM_SHELL role already grants CREATE_VIRTUAL_DEVICE | Viable direction. |
| Public `CDM.associate()` from Shell | Requires `<uses-feature companion_device_setup>`; Shell does not declare it; exception only for UID 1000 | Even a self-managed request with user consent is blocked by the manifest requirement. |
| `AssociationRequest.setSkipRoleGrant(true)` | TestApi, `ASSOCIATE_COMPANION_DEVICES` and no secure keyguard | Unsuitable for a phone with a PIN; do not use as a fix. |
| `cmd companiondevice associate` from Shell | Standard CDM service path; processor and actual role grant; correct syntax for the version | Preferred bootstrap, to be verified on a PIN-protected AVD. |

`CREATE_VIRTUAL_DEVICE` need not appear in the Shell Manifest: it is granted by the `SYSTEM_SHELL` role. That role also includes `ADD_ALWAYS_UNLOCKED_DISPLAY` and, from API 36, `ASSOCIATE_COMPANION_DEVICES`. Check actual grants and roles, not just the uses-permission list.

`AssociationRequest.setExtraPermissions()` in API 37 offers no alternative: the public list of additional groups contains only nearby-devices. It cannot request CREATE_VIRTUAL_DEVICE.

## CDM: why the original uses restore and what can be improved

The original first invokes `apply-restored-payload`, creating an APP_STREAMING record for `com.android.shell` with a preselected MAC. It then tries the old `associate USER PACKAGE MAC PROFILE` form.

In the Android 17 sources, when `cmdOptions` is enabled, named syntax is required:

```text
cmd companiondevice associate USER com.android.shell --mac-address MAC --profile android.app.role.COMPANION_DEVICE_APP_STREAMING --self-managed false
```

In the tested API 37 AVD, help displays this new form, but the actual parser rejected `--mac-address` as a MAC address, meaning it uses the old positional branch. Help alone is therefore insufficient: select the form based on the result and verify the created association. This does not prove that the original old invocation is broken on every Android 17 firmware.

The command also accepts a self-managed association without a MAC. This may be a more accurate model for USB/Wi-Fi projection than an invented Bluetooth address. It needs separate runtime confirmation; a successful MAC-based probe does not prove this variant.

Both `associate` and restore for an installed package invoke `maybeGrantRoleAndStoreAssociation`. Thus restore neither replaces role granting nor removes the fundamental system-package check. The main difference here is the bootstrap interface and syntax version.

The production implementation must own only its own record: record the created ID, validate package/profile/user, avoid reusing an arbitrary association belonging to the original HeadSwap, and never remove other records. If creation is ambiguous, reporting an error is safer than selecting the first Shell record.

## Minimal backend architecture

1. During explicit activation on API 37, check VDM availability, Shell grants and the supported form of `cmd companiondevice associate`.
2. Create or verify the application's own CDM association; select the actual user ID rather than always using `0`.
3. In the shell host, create a `VirtualDevice` with `LOCK_STATE_ALWAYS_UNLOCKED`. Do not change the phone lock, PIN or system timers.
4. Create **parent and embedded child displays** through this device. Use TRUSTED/OWN_CONTENT_ONLY and DEVICE_DISPLAY_GROUP; do not fall back to an ordinary display in the phone group on failure.
5. Verify actual `displayGroupId > 0`, device ownership and state during a real PIN lock. A successful API call or permission grant alone is not proof.
6. Give the app a restricted Binder interface for its own displays: creation, resize/surface and release. Verify client UID, activation nonce and session generation. Do not expose arbitrary shell execution.
7. On client stop/death, close child displays, parent display and VirtualDevice. On host death, stop or recover the backend with explicit status; do not continue with a silently locked screen.

VDM strictly verifies owner UID in `VirtualDeviceImpl.createVirtualDisplay` (1582) and `checkCallerIsDeviceOwner` (1780). Passing a raw Shell-owned `IVirtualDevice` to an app does not authorize it to create further child displays. The host lifetime therefore covers the entire desktop, not just the initial parent display.

## Remaining evidence requirements

- PIN operation **in the integration**: the main display is actually locked while the dedicated parent/child displays continue rendering and accepting input.
- Home, Back, keyboard, launching ordinary applications and remote-display manifest restrictions. Do not extend access contrary to `canDisplayOnRemoteDevices=false`.
- USB reconnection on a real Samsung. The shell host launched from `app_process` may die with the adbd process group, whereas the current app-UID activation survives. AVD success does not establish independence from the Samsung USB lifecycle.
- Clean shutdown and reactivation without accumulating associations, devices, displays or roles.

The original automatic `tcpip:5555` is a separate ADB lifecycle change, not a requirement of VDM itself. It is not included in this research. Instrumenting `com.android.shell` with our APK is not an alternative either: ActivityManagerService 15357–15379 requires matching signatures on production Android.

## Confirmed API 37 runtime prototype

A separate probe created a Shell association through the ordinary positional `associate` command. `apply-restored-payload` was not used. One VDM display was created through this association and one QA Activity was launched.

With a test PIN configured, `secure=true`, `locked=true`, `phoneState=OFF`, `displayState=ON` and `groupId=1` were recorded simultaneously. The received frame count, timestamps and CRC changed after locking. A touch on that display recorded marker `touches=1` while the phone remained locked. This is positive evidence for the VDM mechanism, but not evidence for HeadSwap parent/child windows or resilience during Samsung USB switching.

Materials outside Git: `../artifacts/runtime-qa/0.6.0-vdm/`:

- `api37-gates.txt`: CREATE/ADD_ALWAYS before and after temporary delegation; sole overload; rejection without an association.
- `api37-cmd-associate-positional.txt`, `api37-after-associate.json`: standard creation of a Shell record.
- `api37-pin-lock-positive.json`, `api37-frames.csv`: simultaneous lock/power/display/frame/touch readings.
- `api37-before-pin.png`, `api37-locked-after-touch.png`, `HeadSwapVdmProbe.java`: images and source code of the isolated probe.

Remove an association only by its own ID. `DisassociationProcessor.disassociate` checks other records with the same profile before revoking the role; if Shell is currently in the foreground, removal may be deferred through the `revoked` state. After closing the host, compare against the original list rather than unconditionally removing all Shell associations.
