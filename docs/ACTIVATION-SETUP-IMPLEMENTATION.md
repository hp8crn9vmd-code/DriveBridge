# Activation and initial setup

Implementation is based on the current HeadSwap Desktop 0.5.1. Original HeadSwap `8ab72c8846e7777ac355ae6260ab1ce78cba0af4` was compared, specifically `dex/PhoneActivationService.kt`, `dex/PhoneAdb.kt` and `ui/Readiness.kt`.

## Changes

- In the wireless debugging list, new pairing is named `headswap-desk`. Its key remains in private data of `com.headswap.desk`, encrypted with an Android Keystore key. The original application's key is unavailable and unused. Saved pairing is not removed on update. Changing the old Android entry label requires an explicit Pair again operation.
- Pairing and activation run in a separate foreground service, `PhonePairingService`. The system code window stays open. A high-priority notification contains three short steps and an Enter 6 digits button. Pasted spaces are allowed; the code must contain six ASCII digits. Android replies do not universally let applications select a numeric keyboard, so format is validated after input.
- The reply applies only to the current attempt. It uses an explicit mutable PendingIntent targeting a non-exported service and a random attempt identifier. Stale replies and duplicates during verification do not execute new operations. The code is not written to a file, Activity state or log, and the notification does not echo the entered digits.
- Waiting and code entry use separate notifications. Submitting the code immediately clears the SystemUI reply indicator. Errors can be corrected with a new reply. Input is limited to five minutes; port discovery and network connections have independent deadlines. Cancellation closes discovery and stops waiting. Once startup is handed to Android, the result is checked through the existing `PhoneActivationStatus` protocol.
- The activation mechanism is preserved. The service uses `DexAccess`, verifies its own address and the existing local installation using a nonce, and starts the same launcher. The notification does not accept commands, addresses or privilege sets.
- When notification permission is denied, manual entry in split screen remains available. Local network access is requested only when necessary on Android 17+.
- Initial setup consists of three screens. Notifications and battery optimization exemption are requested through separate buttons, followed by components and activation instructions. Steps can be skipped or reopened from settings. Existing pairing does not force the user to repeat setup.
- The home screen adds USB / Wi-Fi CarLife selection and access to wireless head unit setup. ADB activation and CarLife transport remain separate actions.
- Bitrate settings show Mbps instead of fixed frame rate. Independent toggles were added for automatic music resumption and notification shade. The shade is disabled by default.

## Checks

`PairingReplyPolicyTest` unit tests verify code format, stale reply rejection, the one-time input window and public identity. `DesktopPrefsTest` verifies migration and persistence of new settings.

Real-phone verification requires new pairing with system settings open, an invalid code followed by retry, cancellation, notification permission denial, and completion after restarting the activated process. Bluetooth/Wi-Fi Direct availability and OEM battery saving behavior are checked separately from emulator compilation.

## Head unit notification shade

- Displayed in a bounded `TYPE_APPLICATION_OVERLAY` window on the current parent virtual display. It is not created on display 0, does not follow unrelated monitors, and is removed when the live session or permission is lost.
- The user enables Android Display over other apps permission after an explanation. Trusted system flags are not impersonated, accessibility is not used, and other applications' Activities are not intercepted. Permission is not automatically granted to the end user by an ADB command.
- The shade operates independently of the profile Activity, including over DriveDeck and external components. The collapsed tab occupies only its own area. Open it by tapping or swiping down. The expanded shade displays up to 50 current notifications and allows dismissing individual entries or clearing the list.
- Original filtering from `launcher/NotificationsLogic.kt` (GPL-3.0, `8ab72c8`) is retained. Own notifications, ongoing and non-dismissible entries, group summaries, calls and media players are excluded. Only notifications of the current Android user are accepted. Text length is bounded and stored only in active-session memory. The model is cleared on disconnection.
- When the phone is locked, all card text is hidden even if the head unit display is independent of locking. Selecting a card does not launch an opaque PendingIntent on the phone. Sensitive content, keys, senders and text are not logged.
- `HuShadePolicyTest` covers permissions, display ownership, text hiding while locked and list bounds. `NotificationShadeProbe` is intended only for a disposable emulator; it uses an actual system test notification and checks the window's real displayId, NLS delivery, and removal of the window/model after session end.

## Completed 0.6.0 checks

- Full `testDebugUnitTest`, `assembleDebug` and `assembleDebugAndroidTest` build passed on the current code (build9). Subsequent shade and test changes also built successfully (build10–12).
- Android 17 / API 37, disposable AVD: `PhonePairingUiProbe` confirmed the actual RemoteInput button, hiding the code on the lock screen, retry after invalid format, cancellation with notification removal and rejection of stale replies.
- Actual first pairing was performed on the same AVD. Activate on phone was selected in the normal HeadSwap UI; the six-digit code was opened in system wireless debugging and submitted through the notification while Settings remained open. `PhoneActivationStatus.phase=READY`, `computer-access.ready=true`, audio and panel access were verified. The new device in the system list is named `headswap-desk`. Computer activation was not used for this test.
- `NotificationShadeProbe` on API 37: a real test notification was delivered through NotificationListenerService; ordinary touch on the collapsed tab on the virtual display opened the cards; window and model were removed when the session ended. The check uses a real underlying Activity and continuous frame consumer. The screenshot was updated after increasing font sizes.
- Local images are in `../artifacts/0.6.0-local/qa-ui/`: `onboarding-api37.png`, `notification-shade-api37.png`, `adb-headswap-desk-api37.png`. This is disposable emulator verification, not confirmation of a specific vehicle head unit or OEM battery restrictions.

Final acceptance on a real phone still requires OEM notification behavior and reactivation after reboot. CarLife acceptance requires an actual wireless head unit, real shade touches and notification compatibility with the active selected profile.

### Final retest

Final build19 passed unit tests, APK/test APK builds and lint with no errors. On API 37, the shade opened twice consecutively with one real touch after confirming a visible InputDispatcher window; window and model were removed after session end.

Verification identified a system limitation of ordinary overlays: a protected Android screen (particularly the open wireless debugging page) can set `HIDE_NON_SYSTEM_OVERLAY_WINDOWS` and hide the shade even on a secondary display. After leaving that page for the ordinary home screen, the shade works. The application preserves this Android restriction and does not impersonate a system window through flags. Repeatable testing uses a normal phone screen and ADB shell UID 2000 for `cmd notification post`: test adbd running as root attributes the notification to the nonexistent package `root`.

Android 13 / API 33, build19: the shade also passed a real single-touch check with an NLS-delivered notification and cleanup after disconnect. `PhoneCurtainProbe` confirmed the black phone window, restoration and independent continued rendering on the virtual display. Clean screenshot: `../artifacts/0.6.0-local/qa-ui/notification-shade-api33.png`.

Full first pairing on API 33 is not yet confirmed: on the prepared AVD, the developer settings action opened `DevelopmentSettingsDisabledActivity`; when developer mode was enabled normally, the emulator debugging transport disconnected. This is a limitation of the current AVD verification. Real first pairing and activation were confirmed on API 37 with ordinary `adbd` UID 2000, without root; shade and dimming checks on API 33 were completed earlier and saved separately.

### Switching access methods

Active HeadSwap activation owns its service even when the CarLife session is stopped. When selecting Shizuku or fallback ADB, the application first offers explicit termination of activation and closure of HeadSwap; the selected new method and profile are not saved before that. The user reopens the application and repeats the selection after termination. The same gate applies when switching to a profile with a different saved access method, but does not prevent profile changes using the same backend.

Completion of `requestStop` is not treated as resource release acknowledgment: the lease retains the owner until `end`, after native host shutdown. Automatic connection does not start another backend in that interval. This uses existing access termination, without introducing a parallel host or transferring native ownership between processes.

### Manual video parameters

The bitrate chooser now includes Custom bitrate: an integer from 1–20 Mbps. It is saved with the other settings, displayed in the list, and frame rate remains dynamic. Existing Custom resolution is preserved: even dimensions with a long side of 640–1920 and a short side of 480–1080, in any orientation (DB-P05, EV-195); invalid values are not saved. The encoder additionally checks the actual parameter combination at connection time. Default 1280×720 and 128 DPI, as well as previously saved settings, remain unchanged.
