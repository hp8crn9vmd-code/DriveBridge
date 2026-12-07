# DriveBridge

**Engineering:** [Master plan](https://github.com/hp8crn9vmd-code/DriveBridge/blob/main/docs/engineering/MASTER_PLAN.md) | [Roadmap](docs/engineering/ROADMAP.md) | [Live tracker](https://github.com/hp8crn9vmd-code/DriveBridge/issues/2) | [Governance](docs/engineering/GOVERNANCE.md)

Independent English edition of [HeadSwap Desktop](https://github.com/SadykovIV/headswap_desk), retaining the CarLife USB and wireless engines and original author credits.

**[Download DriveBridge releases](https://github.com/hp8crn9vmd-code/DriveBridge/releases)** | Android 13 or later | Application ID `com.headswap.desk`.

DriveBridge uses its own production signing key and update feed. The 0.6.19 activation-compatible release explicitly enables Android app debugging because the existing activation and recovery architecture requires run-as. This allows authorized ADB hosts to inspect app-private data. Use trusted debugging hosts only; see the release notes. A non-debuggable build does not support local run-as activation. Android Desktop is the built-in default; optional DriveDeck requires a companion signed with the same DriveBridge key. Existing profile choices remain unchanged. A differently signed upstream installation cannot be upgraded in place. Back up its data before manually removing it.

The historical upstream reference below is retained for protocol and setup information, not as the DriveBridge host download or update channel. Original authors and licensing notices remain intact.

---

<img src="docs/icon.png" alt="HeadSwap Desktop icon" width="88" align="right">

# HeadSwap Desktop

HeadSwap Desktop has continued as **[HSD](https://github.com/SadykovIV/HSD)**. The new project projects DriveDeck and phone applications to the head unit through Android Auto, Baidu CarLife and wireless CarPlay. [Download HSD](https://github.com/SadykovIV/HSD/releases/latest).

**Version 0.6.13:** CarLife audio and video synchronization, settings without nested menus, and street names for compatible instrument clusters. [What's new](docs/CHANGES-0.6.13.md) · [Test results](docs/TESTING-0.6.13.md).

HeadSwap Desktop projects Android phone applications to a factory head unit with **Baidu CarLife**. A separate desktop appears on the head unit. Touch input is sent back to the phone, and the phone's existing home screen is preserved. USB and wireless connections are supported on compatible head units.

**[HeadSwap Desktop 0.6.13](https://github.com/SadykovIV/headswap_desk/releases/tag/v0.6.13) · Android 13+ · package `com.headswap.desk`.**

In Android Desktop you can customize your sidebar. Long-press an application in the catalog and drag it to the left to pin it. To remove it, long-press its sidebar icon and tap the trash icon. Back and Home are available at the bottom. Under Settings → HeadSwap Desktop components → Install and update components, the main application, DriveDeck and CarBridge are shown in order. Check for updates and install a compatible DriveDeck here.

[Download HeadSwap Desktop 0.6.13](https://github.com/SadykovIV/headswap_desk/releases/download/v0.6.13/HeadSwap-Desktop-0.6.13.apk) · [Download DriveDeck 0.6.9 code334](https://github.com/SadykovIV/headswap_desk/releases/download/v0.6.13/DriveDeck-HeadSwap-0.6.9-code334.apk) · [Installation and startup](INSTALL.md)

In Android Desktop and DriveDeck, the standard keyboard opens in the application window on the head unit, including when the phone's panel is off. The head unit's Back button hides the keyboard. When USB is disconnected, HeadSwap Access immediately sends a pause command to the active player. Playback of the same track may resume after video and audio recover. HeadSwap sends the current song from the Android media session and the next maneuver from a Yandex navigation notification to compatible instrument clusters and HUDs. On Android 16 and later, HeadSwap also reads the arrow and distance from the visible Navigator or Maps card in the projection window. [Keyboard and guidance setup](INSTALL.md#keyboard-and-instrument-cluster)

| Profile | What appears on the head unit | What to install on the phone |
| --- | --- | --- |
| Android Desktop | Desktop with a permanent application and navigation sidebar on the left | HeadSwap Desktop |
| DriveDeck | Automotive launcher with a map and music player; compatible applications can be arranged side by side | HeadSwap Desktop and adapted DriveDeck; release 0.6.9 code334 |
| CarBridge and other v1 profiles | Independent automotive interface on the HeadSwap display | HeadSwap Desktop and a compatible APK from its author |
| Samsung DeX | DeX desktop on a compatible Samsung device | HeadSwap Desktop and Shizuku or built-in ADB |

A fresh installation selects the **DriveDeck** profile, **1280 × 720** resolution and **128 DPI**. The selected profile and settings are preserved during an update. For Android Desktop, components and DeX through Shizuku, the speed settings select the upper bitrate limit (8 Mbps by default), while FPS is adjusted automatically according to head unit capabilities and connection conditions. Fallback DeX using built-in ADB retains the previous video stream.

On first launch, a short **Components → Permissions → Activation** wizard opens. Install the adapted DriveDeck or choose built-in Android Desktop. The wizard shows HeadSwap permissions and separate DriveDeck notification access for track titles and artwork in its music widget. Setup can continue after returning from system screens and completes when the selected desktop and activation are ready.

The home screen contains connection controls, profile and connection type: USB, Wi-Fi or automatic. HeadSwap and installed component versions appear compactly under the title. The green button connects; the red button disconnects the current session or stops waiting. **Settings → Activation** offers Wi-Fi, Shizuku or a computer, each with separate instructions. If access has not yet been granted, Activate also appears on the home screen. The Wi-Fi pairing code can be entered in the application or notification; the ADB pairing entry is named `headswap-desk`. Reactivation uses saved pairing when it remains valid.

Settings remain grouped on one scrolling screen. Phone screen control has its own settings item and is disabled by default; the previous choice is retained. Permissions open through a separate button showing access status. The head unit notification shade is temporarily disabled pending rework; pairing notifications and HUD guidance remain available. Double-pressing Back returns home. The physical knob controls standard Android focus. [Capabilities and limitations](INSTALL.md#capabilities-in-0613).

The selected DPI determines the scale of the head unit desktop. Under **Correct application DPI**, add applications for correction in Android Desktop and DriveDeck. Maps and Navigator are enabled by default. The phone's primary screen retains the system scale. In DriveDeck settings, the Home screen section allows a single dock shortcut to open full screen. In the Dock section, round Back and Home buttons can be enabled separately over the application at the lower left. If both are enabled, Back appears above Home. For two embedded windows, the regular dock remains. [Scaling and button settings](INSTALL.md#map-scaling-and-drivedeck-buttons)

## On the head unit screen

The screenshots show the Android Desktop application catalog and two applications open side by side in DriveDeck.

| Android Desktop home screen | Two applications in DriveDeck |
| --- | --- |
| [![Head unit application catalog](docs/screenshots/08-hu-sidebar.png)](docs/screenshots/08-hu-sidebar.png) | [![HeadSwap audio and Yandex Music test on the head unit](docs/screenshots/06-hu-drivedeck-two-apps.png)](docs/screenshots/06-hu-drivedeck-two-apps.png) |

[Pinning to the sidebar](docs/screenshots/09-hu-pin.png) · [All phone and head unit screenshots](docs/screenshots)

| Yandex Maps full screen in DriveDeck | DriveDeck button settings |
| --- | --- |
| [![Round Back and Home buttons over the map](docs/screenshots/10-hu-drivedeck-fullscreen.png)](docs/screenshots/10-hu-drivedeck-fullscreen.png) | [![Separate Back and Home toggles](docs/screenshots/11-hu-drivedeck-controls.png)](docs/screenshots/11-hu-drivedeck-controls.png) |

## Authors and provenance

- **YegorkaPomidorka** — author of HeadSwap. USB transport and Baidu CarLife protocol support come from this project. The adaptation is based on revision `77dc69c`. [HeadSwap](https://github.com/YegorkaPomidorka/headswap) · [Author profile](https://github.com/YegorkaPomidorka)
- **RotkivKiv** — author of the DriveDeck automotive launcher. Patches for DriveDeck 0.6.8 code300 and 0.6.9 code331 enable operation on a separate HeadSwap display. [DriveDeck updates](https://github.com/RotkivKiv/DriveDeck-Updates) · [Author profile](https://github.com/RotkivKiv)
- **SadykovIV** publishes this independent HeadSwap Desktop adaptation. It adds an Android desktop, the DriveDeck profile and CarLife projection without starting Android Auto. [Adaptation repository](https://github.com/SadykovIV/headswap_desk)

## For component developers

In HeadSwap Desktop 0.5.1, independent launchers appear in the **Profile list on the home screen**. CarBridge is a separate profile in that list. Like other independent v1 profiles, it runs on the Android Desktop engine. The parent display, system navigation, input and CarLife remain owned by HeadSwap. The component author develops and signs their APK separately. [Full guide and quick start](sdk/desktop-panel-v1/DEVELOPER-GUIDE.md) · [SDK reference](sdk/desktop-panel-v1/README.md) · [Compatible SDK v1 kit (0.5.1)](https://github.com/SadykovIV/headswap_desk/releases/download/v0.5.1/HeadSwap-Profile-SDK-v1-dev.zip) · [API boundaries](docs/DESKTOP-COMPONENT-API.md) · [CarBridge pilot](docs/CARBRIDGE-PILOT.md).

## Contact and support

Contact the HeadSwap Desktop author on Telegram: [@sadykovildar](https://t.me/sadykovildar).

**[Support the project through CloudTips](https://pay.cloudtips.ru/p/41f6ecdd)**

## Build and licenses

HeadSwap Desktop source code is distributed under GPL-3.0. DriveDeck modifications are also available as source patches. Rights to the original DriveDeck application and assets belong to their respective rights holders. [Build and third-party components](BUILDING.md) · [License](LICENSE)
