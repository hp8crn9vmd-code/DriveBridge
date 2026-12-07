# Review of the new original HeadSwap 4.1.1

Reviewed on November 9, 2026 through the GitHub API. This was a read-only audit: no merge, HeadSwap Desktop version change or publication was performed.

**HeadSwap Desktop activation from the phone over Wi-Fi and six-digit entry through a notification are implemented in 0.6.0.** The absence of particular upstream internal mechanisms below does not mean this feature is absent. We have our own `PhonePairingService`, RemoteInput, port discovery, pairing and activated access startup; upstream fixes are assessed for applicability to this path.

## Exact release contents

- Latest release at review time: [HeadSwap 4.1.1](https://github.com/YegorkaPomidorka/headswap/releases/tag/v4.1.1), published `2026-11-09T09:53:49Z`.
- Tag `v4.1.1` and reviewed `main` point to commit [`43c32c6a00f7bbfe99f5db12a60abbd40484a26b`](https://github.com/YegorkaPomidorka/headswap/commit/43c32c6a00f7bbfe99f5db12a60abbd40484a26b), versionCode 73.
- Since previous review `5c2b66778a650f1b612846e91f98b31aceb7bd06`, **only `android/app/build.gradle.kts`** changed: version 4.1.0/code72 → 4.1.1/code73. [Comparison](https://github.com/YegorkaPomidorka/headswap/compare/5c2b66778a650f1b612846e91f98b31aceb7bd06...43c32c6a00f7bbfe99f5db12a60abbd40484a26b).
- Since saved research baseline `8ab72c8846e7777ac355ae6260ab1ce78cba0af4`, five files in the upstream launcher and a test changed to allow any player in both slots. Apart from this, only the version number changed. [Full baseline comparison](https://github.com/YegorkaPomidorka/headswap/compare/8ab72c8846e7777ac355ae6260ab1ce78cba0af4...43c32c6a00f7bbfe99f5db12a60abbd40484a26b).

Release notes describe the entire transition **from tag 4.1.0**, not just commits since our snapshot. Therefore the Pixel/Samsung and notification shade fixes mentioned there are not missed new changes: they were already present in `8ab72c8`. This was verified by a separate [tag comparison 4.1.0 → 4.1.1](https://github.com/YegorkaPomidorka/headswap/compare/v4.1.0...v4.1.1).

## Applicability to HeadSwap Desktop

| Upstream change | Source and behavior | Decision for our 0.6.0 |
|---|---|---|
| Android 17 Pixel: do not block activation when USB debugging is read as disabled | [`38f3597`](https://github.com/YegorkaPomidorka/headswap/commit/38f35973e527a05a559502838e2feae7914f6202), `VdmDesktop.usbDebugMissing`: restricts the `Settings.Global.ADB_ENABLED` check to Samsung. `PhoneActivationBlock` adds diagnostic fields. | Our `PhonePairingService` and `DexSetupActivity` path has no such USB debugging gate or dependency on `ADB_ENABLED`. Pairing notification checks its own permissions/channel. The logic does not reproduce this fault; full self-pairing confirmed on API37. No new fix needed. |
| Samsung: recover external shell VDM host without Wi-Fi after adbd restart | [`1b25f0d`](https://github.com/YegorkaPomidorka/headswap/commit/1b25f0d15483d07a62ead7ad9d08d236ebe7ceb3), [`3a851b3`](https://github.com/YegorkaPomidorka/headswap/commit/3a851b3662ba2ad0a871f4ae87e47ab8432d4c2f). After successful Wi-Fi restart, `VdmHostRestart` requests `tcpip:5555` from adbd and then uses that port on loopback. [ADR 0033](https://github.com/YegorkaPomidorka/headswap/blob/43c32c6a00f7bbfe99f5db12a60abbd40484a26b/docs/adr/0033-android17-vdm-shell-host.md) describes lifetime and limitations. | We have no `VdmHostMain/VdmHostRestart`: the main producer is the non-exported application service `:delegated`, with a separate Shizuku backend. Our helper recovery is implemented in `BridgeService` and checks current live USB/TCP6 output. This restart makes sense with the VDM backend; copying `tcpip:5555` separately would change phone debugging mode without creating isolation. Following user clarification, VDM adaptation is now mandatory, and startup/recovery methods are tested with it. Until that work is complete, physical Android17 locking in our APK remains an open requirement. |
| Notification shade handle position, avoiding status bar text, wide-screen width and compactness at 1280×480 | [`7115082`](https://github.com/YegorkaPomidorka/headswap/commit/7115082bd02afdce8053efead7bc3dce4441d9cf), [`d419892`](https://github.com/YegorkaPomidorka/headswap/commit/d419892fe3f5024a874d29a1d10fb4ce801b5f45), [`2ea60f9`](https://github.com/YegorkaPomidorka/headswap/commit/2ea60f96e2c27cca8644821edbbb8e3c5769c56b). Changes to Compose layout and tile coordinates in the original launcher. | Our `HuNotificationShade` is a separate window on our own display, also for DriveDeck/external components, without that tile grid. Expanded width is already bounded by the screen and is 60%; original `LauncherRoot/LauncherSpec` are absent here. Direct patch is inapplicable. Equivalent UX across all external launchers and 1280×480 is not claimed. |
| Any player in either of two music slots | [`f74ebea`](https://github.com/YegorkaPomidorka/headswap/commit/f74ebea82fe957d4e5cea27219f19d550d22f060): `PlayerChip.Kind.APP`, all-player lists, removal of duplicate slots, selection and icon updates. | Our architecture has no `PlayerChip` or two slots of the original Compose launcher. Our catalog permits any published app; `DesktopMusicPlayback` uses the local MediaSession selected by Android without an allowlist of music packages. DriveDeck owns its music card. This change is not transferred as a transport or autoplay fix. |

## Transport, media, input and locking review

The **8ab72c8 → 4.1.1** diff contains no changes to `CarLifeSession`, TCP/USB transport, encoder/GL, audio capture, timestamps, hardware input or display independence policies. No new upstream fixes for these mechanisms were found since the reviewed baseline.

In the **4.1.0 → 4.1.1** diff, desktop changes concern activation checking and shell VDM host restart as described above. This release adds no universal API for Alice, A/V synchronization or independent locking across all Android devices. Nor does it remove the legacy ADB DeX limitation in our own architecture.

Delta review conclusion: the new upstream version was considered; no additional transport/media/input fixes exist since the research baseline. This does not mean every user requirement is complete: VDM already exists upstream but has not yet been transferred to HeadSwap Desktop. Following further user clarification, adaptation and verification of real Android17 locking are mandatory before 0.6.0 readiness; see the continuation of the main plan. Our own input and lifecycle defects are verified independently.

GitHub API responses (`tag.json`, `delta.json`, `full.json`, `release-delta.json`) were saved outside Git in `../artifacts/upstream-review-4.1.1/`. This permits repeat verification of release contents without relying solely on the description.

## Component recheck

At `2026-11-09T10:24:42Z`, release metadata was reread; APKs were not downloaded. Versions, sizes and GitHub SHA-256 values match previously verified sources:

| Component | Reviewed release | APK / size / SHA-256 |
|---|---|---|
| DriveDeck | [stable-code331](https://github.com/RotkivKiv/DriveDeck-Updates/releases/tag/stable-code331), 0.6.9, published November 7, 2026 | `DriveDeck-0.6.9-code331.apk`, 838817 bytes, `e32ac90ed66d7d325653ed475cd3623d41d7737aeb321813991aedab7b06a003` |
| CarBridge | [v0.52-headswap.2](https://github.com/kukulkanod-source/CarBridge-0.52-HeadSwap-profile/releases/tag/v0.52-headswap.2), published November 4, 2026, prerelease | `CarBridge-0.52-HeadSwap-profile-v2-debug.apk`, 4345554 bytes, `a7a0181fe236a6507ca060cf11cf7fc276c74bbe5ebc5223e47be0715df2e54b` |

For CarBridge, the full published release list was reviewed: GitHub `/releases/latest` excludes prereleases and returns 404, so that endpoint alone is unsuitable for this check. No newer release appears in the list. Full HeadSwap commit, review time and assets for all three projects are recorded in `../artifacts/upstream-review-4.1.1/sources.json`.
