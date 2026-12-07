# DriveBridge installation and migration

Install from the [DriveBridge release page](https://github.com/hp8crn9vmd-code/DriveBridge/releases) on Android 13 or later. A differently signed upstream or debug host must be removed manually after data backup before installation. Android Desktop works without a companion. Optional DriveDeck must carry the same certificate as the host; back up and remove any differently signed companion before installing the compatible one. Never grant access to an unverified component.

The historical upstream guide below is for protocol and setup reference only.

---

# Installing and activating HeadSwap Desktop

Version **0.6.13, code 56**. Download `HeadSwap-Desktop-0.6.13.apk` and `DriveDeck-HeadSwap-0.6.9-code334.apk` from the [GitHub release](https://github.com/SadykovIV/headswap_desk/releases/tag/v0.6.13). Updating over the previous version preserves settings. Reactivate access after updating. [Changes since 0.6.3](docs/CHANGES-0.6.13.md).

Android 13 or later is required. **Wi-Fi** activation temporarily requires a Wi-Fi network; **From a computer** uses USB debugging. For the head unit connection, select USB CarLife or wireless CarLife if the head unit supports it.

## 1. Install the applications

1. Install `HeadSwap-Desktop-0.6.13.apk` from the release on the phone. If Android asks, allow installation from the browser or file manager used to open the file.
2. On a clean installation, HeadSwap opens the **Components → Permissions → Activation** wizard. The default desktop is **DriveDeck**. On the first step, open **HeadSwap Desktop components** and install the adapted `DriveDeck-HeadSwap-0.6.9-code334.apk` from the package using **Install from file…** in the DriveDeck card. Regular DriveDeck does not replace this build. If the additional APK is not needed, select **Choose desktop → Android Desktop**, which is built in. Updating preserves the previously selected profile.
3. On the second step, permissions for the two applications appear in separate rows. **HeadSwap notifications** allow code entry directly in the phone notification shade. For track title and artwork, select **DriveDeck music data access** and grant notification access specifically to DriveDeck. Location, contacts and Bluetooth are required only for the corresponding features. USB and wireless debugging settings are shown here with explanations.
4. On the third step, select **Wi-Fi**, **Shizuku** or **From a computer** and follow the selected method's instructions. For Wi-Fi, select **Activate** (or **Reactivate** when access is active). When the desktop is ready, select **Finish setup** on the same page.

Repeat the wizard through **Settings → Maintenance → Repeat initial setup**. For normal reactivation, use **Settings → Activation**. DriveDeck permissions are also available through **Settings → HeadSwap Desktop components → Install and update components → DriveDeck permissions**.

DriveDeck track title, artist and artwork come from the player's media session. Android grants access through DriveDeck's notification service; the player must publish these data. Photo, file and accessibility permissions are not required for this artwork. Artwork display in DriveDeck and HeadSwap artwork transmission to the instrument cluster are separate features.

Under **Settings → Audio** and **Settings → Phone screen control**, select audio transmission and panel control. On a fresh installation, audio is enabled and display control is disabled. Updating preserves your previous choice. **Samsung DeX** is available on compatible Samsung devices and uses Shizuku or separate built-in ADB pairing. CarBridge is installed separately with its author's signature; select the profile on the home screen.

**If Google Play Protect blocks installation.** In some regions, Google blocks browser or file-manager installation when an APK declares a notification access service. HeadSwap uses this service for navigation guidance. The accessibility service was removed in version 0.3.4. If a financial fraud risk warning appears, keep protection enabled and report the APK version and exact warning text to the developer. [Google explanation](https://developers.google.com/android/play-protect/warning-dev-guidance#app-blocked-to-protect-your-device)

If building DriveDeck yourself, use the exact original APK specified in the patch kit README. Build commands are provided there. HeadSwap and adapted DriveDeck must be signed with the same key. Adapted **DriveDeck 0.6.9 code334** is based on [official 0.6.9 code331](https://github.com/RotkivKiv/DriveDeck-Updates/releases/tag/stable-code331). CarBridge retains its author's separate signature.

The original release provides adapted DriveDeck **0.6.9 code334** in its release and in **HeadSwap Desktop components**. The original DriveDeck updater is not used.

## 2. Activate the application

On first launch, select **Wi-Fi**, **Shizuku** or **From a computer** directly on the third wizard page. After access is granted, select **Finish setup**. Later, activation is available under **Settings → Activation**. While access is unavailable, **Activate** also appears on the home screen.

### Wi-Fi — without a computer

1. Connect the phone to Wi-Fi. In Android settings, enable **Developer options → Wireless debugging**.
2. In HeadSwap, select **Wi-Fi** and select **Activate**. When permissions have already been granted, the button is **Reactivate**. On Android 17, grant local network access if Android requests it.
3. On Android 17, enabling automatic recovery for the first time displays a separate explanation of network debugging. Select **Allow and activate** to prepare recovery together with activation. **Cancel** does not enable this mode or start activation. After prior consent, the same dialog is not repeated.
4. On first pairing, open **Pair device with pairing code** in Wireless debugging. Keep the window open and enter the six digits **in the HeadSwap notification** or **in the application** using split screen. The input is immediately available without waiting for port discovery. Both are part of one attempt; one submission is enough. If notifications are disallowed, continue using application input.
5. Wait for readiness confirmation. On first launch, return to the wizard and select **Finish setup**; on reactivation, select **Home screen**. Saved pairing normally does not require a new code. If Android no longer accepts the key, HeadSwap requests a new code within the same attempt. Before handing startup to Android, stop the attempt using **Cancel activation**, even when notifications are disabled.

If the main debugging port does not respond, this does not mean pairing has been lost. Leave Wi-Fi and **Wireless debugging** enabled: HeadSwap continues searching for the current address and port using the saved key. A new code is optional; enter it if you have opened a new Android pairing window. Do not delete saved pairing because of one connection error.

The application separately shows the working desktop state and recovery readiness for the next connection. Successful service recovery updates access confirmation. The application may offer reactivation to prepare the next connection.

With active permissions, a lost display service recovers automatically through an available debugging transport; permissions need not be granted again. If Android has disabled that transport, recovery requires available debugging and another check. Fully ready access does not require new pairing during **Reactivate**.

On Android 17, recovery preparation uses ordinary network ADB debugging: access is limited to trusted keys, but the connection is not protected by TLS and the port may be accessible on the connected network. After confirmed preparation, USB CarLife can recover the display without an external Wi-Fi network while application access and this debugging mode remain active. The mode persists until ordinary debugging is restored or the phone reboots; these are not permanent permissions or a completely network-free activation method. The option is selected by Android capabilities, not phone brand. It does not disable phone locking, USB protection or battery saving.

To end access, stop CarLife and use **End access and close HeadSwap** on the activation screen. HeadSwap automatically restores ordinary debugging only for its verified own network mode from the same phone boot and debugging process. Foreign or ambiguous modes are not disabled automatically. After a debugging service restart, owner verification may be lost: do not treat application closure as proof that the port is closed. Automatic cleanup is not guaranteed after force-stopping the application.

There is no longer a permanent normal-ADB restoration button. Only incomplete setup or a need to restore the mode displays **Activation setup incomplete → Repair activation setup**. Stop CarLife, open this item and read the **Restore normal ADB mode?** confirmation. **Restore normal mode** closes the additional network mode and may interrupt debugging for computers and other applications; Android's normal TLS-protected **Wireless debugging** setting is preserved. This restores ordinary mode rather than continuing activation. Wait for the result and reactivate HeadSwap if necessary.

If debugging is unavailable, use an authorized computer: `adb -d usb` (PowerShell: `.\adb.exe -d usb`), or reboot the phone. If restoration fails, do not assume the additional port has closed.

Reactivate HeadSwap after a phone reboot, application update or force stop. To add previously ungranted audio or panel permissions, end the previous access and activate with the selected options. USB reconnection alone should not end application access.

### Shizuku

Select **Shizuku**, open it using the instruction button and start its service. Grant HeadSwap permission to use Shizuku. Access lasts while the service runs; restart it after rebooting. Shizuku process recovery is managed by Shizuku itself, not HeadSwap Wi-Fi activation.

### From a computer

Select **From a computer**: the application shows commands for the selected audio and display options. Wi-Fi and computer activation use the same HeadSwap access type, so switching between these two instructions does not terminate access. Windows and macOS commands are provided below.

`HEADSWAP_READY` confirms granted permissions and readiness of the current desktop service. It does not promise autonomous recovery after the service stops on Android 17. Recovery without a computer requires HeadSwap's own saved pairing and an available debugging transport; operation without an external Wi-Fi network also requires prepared network ADB mode. Perform initial preparation using **Wi-Fi** and explicitly approve automatic recovery. Authorizing a computer for ADB does not replace application pairing, and the computer key is not copied into the application.

## 3. Connect the car

The home screen title is followed by the HeadSwap version and actual installed component versions, for example **Version 0.6.13 · DriveDeck 0.6.9 (334)**. The number in parentheses is the component build number. The row refreshes after installation or updating.

Unlock the phone, open **Baidu CarLife** on the head unit and connect the cable. On first connection, authorize HeadSwap access to the USB accessory on the phone. If the session is stopped, select **Connect**. When the desktop appears, tap an application on the head unit.

In **Android Desktop**, your application sidebar is on the left. To add an application, long-press it in the catalog, drag it to the sidebar and release. You can also long-press a card, release it in place and select **Pin to sidebar**. To remove a shortcut, long-press it in the sidebar and select the trash icon. The application remains in the catalog and on the phone. The selection persists across USB disconnection and HeadSwap restart.

**Back** returns to the previous screen of the open application; **Home** opens the head unit catalog. The sidebar is available only in Android Desktop.

Normal cable disconnection preserves application access. Recovery of the separate display service on Android 17 requires available ADB: ordinary wireless debugging or the applied recovery-without-Wi-Fi option described above. Reactivate after a phone reboot, application update or force stop. A code is required only if previous pairing is lost.

## Computer activation over USB

Android Desktop and DriveDeck support computer activation. Install the applications from step 1, enable **USB debugging** on the phone, connect the phone to the computer and authorize it. Extract Android SDK Platform-Tools and open a terminal inside the `platform-tools` directory. [Android SDK Platform-Tools](https://developer.android.com/tools/releases/platform-tools)

Under **Settings → Activation**, **From a computer** shows commands for the selected options. Commands below enable audio transmission and panel control. On Windows, use **PowerShell**. The first command should list the phone with `device` status.

```powershell
.\adb.exe devices -l
.\adb.exe -d shell 'CLASSPATH=$(pm path com.headswap.desk | cut -d: -f2 | head -n 1) app_process / com.headswap.desk.dex.ManualAccessLauncher --audio --screen'
```

On macOS or Linux, keep the single quotes.

```sh
./adb devices -l
./adb -d shell 'CLASSPATH=$(pm path com.headswap.desk | cut -d: -f2 | head -n 1) app_process / com.headswap.desk.dex.ManualAccessLauncher --audio --screen'
```

`--audio` authorizes playback audio transmission to CarLife; `--screen` authorizes panel control and screen activity time reading for the timer. Remove the option for any feature disabled in the application. A command without either option grants basic desktop and player control access. On success, the terminal displays `HEADSWAP_READY`.

## Testing with the emulator on Mac

**HeadSwap Private HU** has a default limit of 180 seconds per test session. When the timer expires, the receiver sends `PAUSE_MEDIA` and `VIDEO_PAUSE` and closes the connection. This also happens while video and touch work. For a ten-minute check, run Private HU with `--session-seconds 600`. For longer testing, use **CarLife HeadUnit Emulator**.

If disconnection occurs earlier and the log reports a USB read or write error, check the data cable and USB port. The Private HU timer only explains normal termination of its test session.

## Settings and updates

Settings are grouped on one scrolling screen. **Activation** and **Application permissions** open on separate pages. In Permissions, a green check means granted access, a red cross means missing access. **Back** returns from permissions to the groups, then to the home screen.

| Group | Settings |
|---|---|
| **Video settings** | Resolution and custom size, DPI, video bitrate and custom bitrate, DPI correction |
| **Phone screen control** | Who controls the screen during connection, blanking method and timer |
| **Audio** | Audio transmission to CarLife and automatic music resumption |
| **Head unit notifications** | Notification shade temporarily disabled pending rework |
| **Instrument cluster and HUD** | Navigation guidance, application notification settings, music data |
| **Application permissions** | Android access, USB and wireless debugging, background operation and component installation |
| **HeadSwap Desktop components** | Installation and updates: consecutive DriveDeck and CarBridge cards |
| **Maintenance** | Repeat initial setup and send log |

Saved settings are not reset. Settings unavailable during the current connection remain visible with explanations. Profile and connection type remain on the home screen. Activation is under **Settings → Activation** and opens separately from the wizard. On the home screen, **Activate** is visible only without access. **Connect** is green; **Disconnect** while the desktop is running and **Stop waiting** before connection are red.

Install HeadSwap over the previous version. After updating, open **Settings → Activation → Wi-Fi → Activate**. If pairing was preserved, no new code is required. HeadSwap checks for updates through **Settings → HeadSwap Desktop components → Install and update components → Check HeadSwap Desktop updates**.

**DriveDeck updates separately:** stop the DriveDeck session, open **Settings → HeadSwap Desktop components → Install and update components**, select **Check component versions** on the DriveDeck card, and choose the offered version. If Android asks, allow installation from HeadSwap and return to the installer. Installing a previously downloaded file does not require internet access. HeadSwap verifies package, signature and build number; for catalog downloads, it also checks size and SHA-256. The regular DriveDeck APK from the author's channel is not compatible here. Do not remove the old version: Android preserves data and settings during an in-place update.

- **Phone screen.** Enable **Phone screen control**, then select **Blanking method**. **Turn off screen** switches off panel power during active CarLife. **Dim screen** shows a black HeadSwap window with minimum brightness. Keep HeadSwap open on the phone for dimming. Double-tap to restore the picture. **Blank after** offers 10 seconds, the system interval and **No timer**. With the timer disabled, the manual button still applies the selected method.
- **If the panel is unavailable.** The desktop continues working without the timer. Computer activation reports `HEADSWAP_PANEL_UNAVAILABLE` before `HEADSWAP_READY`.
- **Audio.** Enable **Send audio over USB (CarLife)** before activation and select **CarLife** as the head unit source. HeadSwap transmits music and navigation guidance. Bluetooth can remain connected for calls.
- **Diagnostics.** To contact support, open **Settings → Maintenance → Send log** and send the ZIP report. New logs are named `HeadSwapDesk-YYYYMMDD-HHMMSS.log` and contain the activation result. Previous `headswap-*.log` files are also available.
- When migrating from versions before 0.2.10, end access in old HeadSwap, install and configure the new package, then disable the old copy after verification.

**HONOR ABR-LX1.** On this model, hardware panel power-off may also blank the head unit display. **Dim screen** is selected by default. An explicit choice of either method is preserved.

Blanking method and timer always appear in **Phone screen control**. If control is disabled, these settings cannot be changed and help explains how to enable them. Selected values are preserved.

## Map scaling and DriveDeck buttons

The selected DPI applies to the head unit's virtual desktop. The phone's primary display keeps its system scaling throughout the session.

First launch selects **1280 × 720, 128 DPI and an 8 Mbps upper bitrate**. Frame rate is dynamic. Updates preserve selected resolution and DPI. The former fixed FPS setting is replaced with automatic regulation. This applies to Android Desktop, components and DeX through Shizuku; fallback DeX using built-in ADB retains the previous video mode and cannot use bitrate adjustment.

To set scaling, stop the session and open **Settings → Video settings → Interface size** in HeadSwap. Choose a specific DPI or Auto. It applies to the head unit display on the next connection. Auto uses video height.

Open **Settings → Video settings → Correct application DPI**. Yandex Maps and Yandex Navigator are already listed. Select **Add application**, search by name or package and select it. The removal button beside a row removes that application from the list. The switch on this screen suspends correction while preserving the list. Changes apply on the next Android Desktop or DriveDeck connection.

For selected applications, HeadSwap increases internal buffer resolution and DPI proportionally, then renders at the original window size. Elements drawn in fixed pixels become smaller; buttons measured in dp retain their size. These modifications are preserved in the bundled DriveDeck. If Maps opens a route in a separate Navigator within the same window, HeadSwap retains Navigator during panel recovery.

To open Android system Settings on the head unit, select its icon from the DriveDeck app menu or System settings in adapted DriveDeck. The HeadSwap Settings screen on the phone is for HeadSwap options.

To launch one dock shortcut full screen, enable **Settings → Home screen → Advanced options → Single dock applications in full screen** in DriveDeck. Opening a pair of applications retains two embedded windows and the regular dock.

In **DriveDeck → Settings → Dock → Dock behavior**, enable **Back in full-screen applications** and **Home in full-screen applications** separately. Open an application full screen from DriveDeck. The application fills the available screen. The round Home button overlays its lower-left corner and returns to DriveDeck on the head unit. If both buttons are enabled, Back appears above Home and returns to the preceding application screen. Both toggles are initially disabled.

These buttons apply to normal application launch from DriveDeck. Links opening a route or file directly and system dialogs are handled normally by Android. In **Samsung DeX**, the selected DPI applies to the external desktop. DeX owns individual native window buffers. Symbol size correction is available in Android Desktop and DriveDeck.

## Keyboard and instrument cluster

**Head unit input.** Tap a search field. The phone's standard keyboard appears in that window even when HeadSwap has blanked the phone panel. Press Back on the head unit once to hide the keyboard and remain in search. Input and Back do not require accessibility access. Reactivate HeadSwap after updating the APK. On the next head unit connection, active HeadSwap routes the keyboard to the display containing the input field; disconnecting from the computer does not require reactivation.

**Song.** Start a player that publishes title and artist through Android. With Wi-Fi or computer activation, data and available artwork come from the active media session. In Shizuku mode, reading media sessions may require HeadSwap notification access. When an active connection is lost after Wi-Fi or computer activation, the application pauses the current local player if it is the only playing media session and Android routes media commands to it. Automatic resumption after desktop and audio readiness is controlled by a separate audio settings switch.

**Next maneuver.** Before activating HeadSwap, enable **Settings → Instrument cluster and HUD → Navigation guidance on instrument cluster and HUD** and grant notification access. Activate HeadSwap, connect Honda over USB and begin guidance in Yandex Navigator or Maps. After reconnecting the cable during a route, HeadSwap retransmits the arrow and distance. The corrected path was verified with Samsung and a USB emulator; presentation on a physical Honda requires manual verification. On Android 16 and later, HeadSwap can read the maneuver directly from the visible navigation window in Android Desktop or DriveDeck. Background guidance and earlier Android versions use navigation notifications. [Yandex Navigator background guidance](https://yandex.ru/support/navigator/ru/route-hints)

**Street name.** Enable **Settings → Instrument cluster and HUD → Show street names**. The street of the next maneuver is transmitted if provided by the source. A missing street name does not disable the arrow. The car selects font and placement.

**If audio leads video.** Select the CarLife source on the head unit. By default, HeadSwap automatically aligns streams. If a test video's clap is heard before it is seen, open **Settings → Audio → Audio synchronization**. Enter the measured difference, for example 1000 ms for one second. The correction is stored for the model and connection type displayed in the dialog; 0 restores automatic mode. Bluetooth audio does not pass through this control.

## Capabilities in 0.6.13

- **Connection type.** Home screen groups appear in order **Connection → Profile → Connection type**. **USB**, **Wi-Fi** and **Automatic** are available. Automatic prefers connected USB, otherwise uses a configured wireless head unit. For Wi-Fi setup, select Wi-Fi and open wireless head unit setup. Select the car from paired Bluetooth devices and grant requested Android permissions. Follow the guidance for the appropriate CarLife mode. A USB-only head unit does not become wireless by changing this setting. Wireless debugging activation and wireless CarLife are separate connections.
- **Video bitrate.** Choose the upper bitrate in Mbps. In Android Desktop, components and DeX through Shizuku, FPS is regulated automatically according to the head unit request, transmission queue and temperature. Fallback DeX through built-in ADB does not support this setting. Resolution and DPI are selected separately. **Custom bitrate…** and **Custom resolution** are available with value validation.
- **Music.** With Wi-Fi or computer activation, the switch automatically resumes the selected paused local media session after connection readiness. First open the player and start a track: cold player launch without a session is not performed. Shizuku activation does not yet support automatic resumption. Loss of an activated HeadSwap connection pauses playback. Available Bitmap artwork is transmitted with the title; display depends on the instrument cluster.
- **Notification shade.** Temporarily disabled pending interface rework. This does not disable phone notification pairing-code entry or instrument cluster navigation guidance.
- **Head unit buttons.** One Back press closes the keyboard or goes back inside an application. Two quick presses return to the selected desktop. In the built-in Android Desktop catalog, the knob sequentially selects apps and buttons, shows a focus outline and scrolls the list; OK opens the selection. Third-party applications use standard directional and OK input and must support DPAD.
- **Voice button.** HeadSwap searches for the standard voice entry point of installed Navigator, Maps or Yandex with Alice. If the application does not declare such an entry, use its Alice button. The car microphone is not transmitted to a third-party application by this method.
- **Locking.** After connection, HeadSwap reports whether firmware supports head unit display independence from phone locking. Android 17 creates a separate virtual device for Android Desktop and components; this was verified with PIN locking and on Samsung using the side button. Android 13–16 verify an independent display group. If isolation is unavailable, the application does not present normal panel power-off as independent locking. The phone password is retained. Samsung DeX remains a separate mode.
- **CarBridge.** The component catalog provides a profile from the [author's repository](https://github.com/kukulkanod-source/CarBridge-0.52-HeadSwap-profile/releases/tag/v0.52-headswap.2). Its APK retains the author's signature. Updates are checked for source, package, version, checksum and certificate.

[0.6.13 changes](docs/CHANGES-0.6.13.md) · [0.6.13 verification and synchronization measurements](docs/TESTING-0.6.13.md).
