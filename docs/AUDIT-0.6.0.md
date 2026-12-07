# Verification of 19 requirements — HeadSwap Desktop 0.6.0

Date: November 9, 2026. The release uses verified build58, versionCode43, private protocol18. Main APK SHA-256: `5e98b5962acbda1c31b43a379c89733322a52688c96df09ccc6c09e47a00386a`. This review compared current code, primary test results and recent official releases. The APK was not modified. Additional settings and notification-opening scenarios not previously tested on Android15 were performed; both passed. GitHub was not updated.

**The complete list is not closed.** Implementation does not substitute for reproducing the original Honda fault. "Resolved" below refers to the explicitly stated working scenario; "Partial" identifies a missing part or unconfirmed end result; "Unresolved" means the requested scenario or proven symptom resolution is absent.

## Individual requirements

| No. | Requirement | Status | Evidence and remaining work |
|---|---|---|---|
| 1 | ADB name `headswap-desk` | **Resolved** | A separate name is specified; the key is stored in our package data. Actual Android17 pairing confirmed the name. An old phone entry may retain its previous name until re-pairing. |
| 2 | Wireless CarLife | **Partial** | Bluetooth/Wi-Fi Direct, TCP6, USB/Wi-Fi/AUTO, cancellation of waiting and USB priority are implemented. Protocol and lifecycle checks passed. Actual radio connection and USB↔Wi-Fi switching on a supporting head unit remain to be tested. |
| 3 | Pairing code in notification | **Resolved** | Six-digit entry in the notification or application is scoped to one attempt. Cancellation, errors and disabled channel are handled. Actual pairing was confirmed on Android17/Samsung; notification states were tested on Android13–17. |
| 4 | Head unit operation after phone locking | **Resolved for Android Desktop and DriveDeck** | The isolated display continues rendering and accepting touch under real PIN/keyguard on Android13–17 and using the Samsung side button. This is not verification of native Samsung DeX. Separate limitation: recovery after VDM service death during USB reset may require saved Wi-Fi ADB; autonomous recovery without an available listener is unconfirmed. |
| 5 | Double Back returns home | **Resolved in active session** | Common Back/Home sequence, keyboard and current profile tested on Android13–17. New fullscreen notification Back tested on Android13–17. A known edge case of input before window readiness on Android17 remains under development and is not declared fixed by this review. |
| 6 | Navigator Alice via voice button | **Unresolved as requested** | Only the published voice entry via ACTION_ASSIST/ACTION_VOICE_COMMAND is available. This does not guarantee invocation of Navigator's built-in Alice. Full voice session and route transfer as in upstream are absent; CarLife microphone is not connected to a third-party app. A supported Yandex contract, microphone routing and actual voice scenario verification are required. |
| 7 | Rotary controller | **Resolved for supported input** | Selection, scrolling, directions, OK, modal windows and routing to the selected window tested on Android13–17. Third-party app must handle standard DPAD. The physical controller of the specific Honda has not been tested separately. |
| 8 | Dynamic FPS and Mbps selection | **Partial** | Native desktop stream adapts FPS to head unit limits, queue, latency and temperature; bitrate is set in Mbps. Fallback DeX via built-in ADB still uses the previous stream. Load testing on Honda has not been performed. |
| 9 | Remove battery restrictions | **Partial** | Initial setup includes the standard Android optimization exemption request and result status. Separate OEM restrictions, including autostart and sleeping apps, are not automatically removed. A general mechanism is not implemented; users change them in system settings if necessary. |
| 10 | Short initial setup with components | **Resolved** | Permissions/background, components and activation via Wi-Fi or computer are available on first launch; the section disappears after activation and can be repeated from settings. Transitions and persistence tested. Re-granting permissions is separate from completed initial setup; the permissions path hint was updated. |
| 11 | Notification shade via DriveDeck icons and opening the app | **Unresolved; temporarily disabled** | After manual review the user found the interface inconvenient. Build58 disables the shade through a common gate, including DriveDeck entry and previously saved enabled state. Earlier checks of individual actions do not establish usability. A new implementation and manual acceptance are needed. Activation notifications and HUD listener remain. |
| 12 | Automatic music playback | **Partial** | In HeadSwap access mode the setting resumes an existing paused media session after video and audio readiness; pauses on disconnection. Tested with external player on Android13–17. Shizuku and cold player startup without a media session are unsupported. |
| 13 | Eliminate audio/video desynchronization | **Partial; original symptom not closed** | Queues, expired PCM and timestamps corrected. Packet units checked against Baidu implementation, not just upstream. These fixes do not prove synchronization on Honda. End-to-end measurement from player through encoder and CarLife to image/speakers is required, including tile switching and reconnection. |
| 14 | Update DriveDeck | **Resolved** | GitHub API at review time confirms official stable-code331 / 0.6.9. Adapted to our code333 with previous modifications retained; notification entry is currently disabled on HeadSwap side. APK signed, binary patch reproduces it byte for byte, and updated functions were tested. Our build belongs to release 0.6.0; publication was authorized by the user. |
| 15 | CarBridge in components with download and update | **Resolved for catalog and updater** | Component uses a separate official repository, verifies version, size, SHA-256, package and author's signature. Download/update actions exist. Release v0.52-headswap.2 was actually downloaded and size and SHA matched; APK previously passed Android validation and installation. Full HTTP-to-installer scenario via Android UI was not separately recorded; all CarBridge internal functions are not claimed verified. |
| 16 | Music artwork on instrument cluster | **Partial** | Media session bitmap artwork is converted to bounded JPEG and sent via MEDIA_INFO; change/clear and USB/TCP6 verified by receiver. URI-only source not covered. Real Honda artwork display unconfirmed; source support and instrument cluster verification required. |
| 17 | Honda guidance regression relative to 0.5.1 | **Partial** | Navigation source loss after VDM migration fixed: display ownership, Assist request and PIN operation. On Samsung, real Yandex sends changing direction and distance to CarLife emulator. NAVI protocol compared with 0.5.1. Honda was unavailable after the fix, so restoration of its cluster/HUD is not declared confirmed. |
| 18 | Increasing lag after locking | **Unresolved** | Diagnostics added, but original symptom's cause and resolution are unproven. No growth in individual VDM tests; Samsung recorded temporary queue growth under different load. Long end-to-end measurement after locking is needed, separating input, application, encoder, USB and head unit latency. |
| 19 | Custom bitrate and resolution | **Resolved for native desktop stream** | Manual 1–20 Mbps and width/height input, validation, persistence and application are available. Works in Android Desktop, components and native DeX/Shizuku. Fallback DeX/ADB does not support these parameters and shows an explanation. |

## Refactoring and universality requirement

**Full project refactoring is incomplete.** Connection policies, LOCAL/VDM display ownership, input routing, media clocks, bounded queues, component updating and settings navigation were extracted. Regression tests cover these changes.

However, `AaBridge` (3257 lines), `DexSetupActivity` (2013), `CarLifeSession` (1753), `SettingsScreen` (1505) and `BridgeService` (1431) still have several responsibilities. Line count itself is not a defect, but these responsibilities are not yet fully separated. Compatibility exceptions for individual head units and the existing HONOR ABR-LX1 panel blanking protection remain. Claiming that everything is universal, without special cases, and fully optimized would be incorrect.

Removing known OEM protection without testing is not a fix either. Next work is to separate device compatibility from core behavior, verify available capabilities and measure end-to-end results. A single undocumented voice entry for all Yandex versions or autonomous recovery of a dead privileged process without an available activation method cannot be promised.

## Evidence and limitations

- Full build55 succeeded. Application tests: 1247 total, 1220 passed and 27 pre-existing AA skips; SDK: seven passed. Lint: zero errors, 156 warnings. This is not proof of absence of Honda hardware issues.
- Supported APK range is Android13+ (`minSdk=33`). Android10–12 are unsupported.
- Main Android13–17 matrix is recorded in [TESTING-0.6.0.md](TESTING-0.6.0.md). New notification card path separately tested across Android13–17. Android15: main55/QA56, both scenarios passed, hardware Back recorded via legacy KeyEvent.
- Samsung42 confirmed physical locking and USB reconnection with available Wi-Fi ADB; Samsung46 confirmed actual changing HUD source rather than static packet repetition. Personal logs are excluded from the public kit.
- Lag analysis early sample: 471 events, mean queue 0.30 ms; late sample: 56 events, 10.82 ms, maximum 49.01 ms. Input intensity differed. These numbers prove neither progressive accumulation nor resolution of the original lag.
- Official component verification is saved in local `artifacts/0.6.0-local/component-release-audit-20261109.json`; actual CarBridge download in `carbridge-download-audit/verified.json`. SHA-256 `a7a0181fe236a6507ca060cf11cf7fc276c74bbe5ebc5223e47be0715df2e54b`, size 4345554 bytes.
- Our current DriveDeck0.6.9/code333: SHA-256 `fcb5e530386a8d9bb40de5fec8906d633366bd0c103466d31c09e6b48eef6dec`. [Official base](https://github.com/RotkivKiv/DriveDeck-Updates/releases/tag/stable-code331), [official CarBridge](https://github.com/kukulkanod-source/CarBridge-0.52-HeadSwap-profile/releases/tag/v0.52-headswap.2).
- Last reviewed upstream is [HeadSwap4.1.1](https://github.com/YegorkaPomidorka/headswap/releases/tag/v4.1.1), commit43c32c6. Its claimed features do not automatically become our project status.

## Remaining work by priority

1. Reproduce and measure items 13/17/18 on real Honda: desynchronization, HUD and latency after prolonged locking.
2. Design complete Yandex voice scenario and microphone routing instead of general fallback.
3. Address notification restrictions, Shizuku automatic resumption and URI artwork with verifiable contracts.
4. Test radio connection and AUTO on a compatible wireless head unit; separately investigate VDM recovery without available Wi-Fi after host death.
5. Continue separating transport, media and interface; extract and explicitly verify remaining device compatibility rules.

Publication remains deferred pending manual acceptance. Successful tests of individual mechanisms do not close the listed incomplete requirements.
