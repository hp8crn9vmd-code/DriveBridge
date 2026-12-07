# HeadSwap Desktop 0.6.3

Changes since 0.6.0:

- **Simpler activation and recovery.** Wi-Fi, Shizuku and computer options are grouped on one screen. Preparation for desktop recovery after USB reconnection without an external Wi-Fi network on Android 17 was added, with separate consent during activation.
- **Improved touch response.** Android Desktop and DriveDeck coalesce outdated movements so they do not accumulate in the queue.
- **Clearer first launch.** Sequential steps: components → permissions → activation. A clean installation selects DriveDeck and offers to install the required component.
- **Easier Wi-Fi pairing.** The code can be entered immediately in the application or notification; both methods belong to the same attempt. Port discovery and reactivation with saved pairing were improved.
- **Updated menus and statuses.** Activation moved into settings; application and component versions are visible on the home screen. Connection buttons reflect session state, the false Desktop not ready status was fixed, and the redundant permanent ADB button was removed.
- **DriveDeck updated to build 334.** Added a separate permissions screen for track title and artwork in its music widget.
- **Phone display control is disabled by default.** Your previous selection is preserved on update.

**Reactivate HeadSwap after updating.** There is no need to uninstall applications or remove settings. For the music widget, grant notification access specifically to DriveDeck · HeadSwap.

The release contains both APKs, instructions for Android 13+, Windows and macOS activation commands, and DriveDeck patches. [Installation and activation](https://github.com/SadykovIV/headswap_desk/blob/v0.6.3/INSTALL.md).
