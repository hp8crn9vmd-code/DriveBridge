# Independent repeat audit of transport and media 0.6.0

Requirements 2 (wireless CarLife), 8 (dynamic FPS / Mbps) and 13 (audio and video) were checked. The audit examined source code, failure scenarios and existing tests, not just implementation reports. Changes after identifying defects were coordinated with the respective area owners. No publication was performed.

Comparison baseline: original HeadSwap `8ab72c8846e7777ac355ae6260ab1ce78cba0af4`. `CarNetwork`, `P2pJoin`, `CarlifeBtProbe` and `HotspotBeacon` match it after namespace substitution. This confirms the implementation's provenance, not operation of a particular head unit's radio link.

## Defects identified

| Requirement | Location before correction | Reproducible scenario | Audit result |
|---|---|---|---|
| 13 | `aa/GlRelay.kt`, `onFrame()` and `draw()`; formerly line 322 | A new virtual-display buffer is delayed by 200 ms in GL. PCM retains capture time, but video receives the time it is sent to the encoder. | Confirmed by code inspection. The correction preserves source PTS for native Surface. AA with its own media timeline is unchanged. |
| 8 | `CarLifeSession.kt`, `onFrameRateChange()`, formerly line 669 | INIT 30 FPS, then the head unit requests 3/5/9 FPS. DONE acknowledges the request, but target frequency is forcibly raised to 10. | Confirmed. The native path honors lower requests; the previous AA minimum is retained. |
| 8 | `CarLifeSession.kt`, early Mobis return and `onVideoInit()` | Native Mobis requests a rate below 20. The compatibility maximum acted as a forced 20 FPS. | Confirmed. Native maximum 20 is retained, lower requests apply; legacy AA retains its previous special branch. |
| 2 | `link/car/WirelessSetupActivity.kt:43`, `WirelessPrefs.enabled`, `BridgeService.onSessionClosed()` | Start waiting directly on the Wi-Fi page, then turn its switch off. Prefs changes, but existing listener / BT / P2P and renewed waiting continue. | Added centralized cancellation for wireless transport only; a separate runtime regression checks disabling while waiting. |
| 2 | `dex/DexSetupActivity.kt`, early wireless branch of `beginConnect()` | Select Wi-Fi and Shizuku, start Shizuku without granting HeadSwap permission, then tap Connect. The branch does not reach `beginShizuku()` and the permission request. | Corrected by the activation owner: common backend flow before transport selection, process-local readiness of the exact verified LEGACY_ADB endpoint. The separate page uses the same check. |

Additional findings:

- `Tcp6Listener.await/onAccept`: a partial channel set, including one DATA channel, retained `peer` until the overall ten-minute deadline. A new attempt was rejected when the head unit address changed. Correction: 15 seconds to assemble after the first channel, atomic closure of the entire incomplete epoch, and renewed waiting. Completed transport and the overall discovery deadline are unaffected. Three real socket regressions verify complete reassembly, DATA-only/cancellation and preservation of handed-off transport.
- `BridgeService.kt` creation of `desktopVideo` and `DexConnector.kt` scrcpy command: the LEGACY_ADB Samsung DeX backend still uses fixed source max_fps=30 and the old AA quality policy. New native Mbps / dynamic FPS cannot be claimed to operate in every backend. The setting is unavailable in the fallback ADB backend UI, which explicitly states the limitation; Shizuku is suggested for native DeX. The legacy pipeline itself has not been renamed native.

The main agent additionally identified desktop recovery restricted to USB; the input agent identified USB-only guards on component launching and panel control. These fixes are verified separately by their owners.

## Native Surface timing model

`SurfaceFrameClock` preserves the timestamp of the last new buffer through the FPS gate. A static repeat receives the current monotonic time. If a new frame arrives after a synthetic repeat, only its PTS is clamped to at least the previous PTS + 1 microsecond; a persistent offset does not accumulate. Coalesced callbacks for one buffer retain pending PTS and repeat eligibility. A buffer with a backward timestamp is not emitted again on an idle tick. Zero or clearly unrelated timebases have an explicit arrival-time fallback and a diagnostic counter.

The policy is enabled only for the direct virtual display. [SurfaceTexture documentation](https://developer.android.com/reference/android/graphics/SurfaceTexture#getTimestamp()) warns that the timebase depends on the producer. [AOSP VirtualDisplaySurface](https://android.googlesource.com/platform/frameworks/native/+/refs/heads/main/services/surfaceflinger/DisplayHardware/VirtualDisplaySurface.cpp) uses monotonic time for the virtual display queue. A runtime probe additionally measures this on each tested version.

Added boundary unit scenarios and `probe=surface-timing`: real EGL → production GlRelay → MediaCodec with source PTS 200 ms before submission; a fresh frame delayed by the FPS gate; monotonic idle repeat. A separate private virtual display checks the producer timestamp timebase via ImageReader. This check does not capture user windows, require activation or replace a physical head unit speaker/display synchronization test.

## Requirements coverage

| Item | Implemented | Verified | Remaining partial coverage |
|---|---|---|---|
| 2 | UDP discovery, RFCOMM / Wi-Fi Direct, head unit network, TCP6, selected vehicle, transport recovery | Protocol/queues, incomplete TCP6 reset, opt-out and separate integration scenarios after corrections; see overall matrix | Bluetooth/P2P and automatic connection to a real head unit require physical verification. |
| 8 | Native backends: configurable upper bitrate of 1–20 Mbps; input-rate control; transport pressure, HU and thermal caps | Unit policies and existing encoder checks; lower requests added to regression | Legacy ADB DeX still uses old AA quality policy. Actual FPS on each head unit requires hardware measurements. The declared MediaCodec bitrate is a target, not the absolute size of every frame. |
| 13 | Common internal PCM/video timebase, separate CarLife wire units, PCM capture timestamp, bounded PCM queue, deadline, video queue/incomplete write, session generation | Category capture and queue; source PTS retention through real EGL/MediaCodec on API 33–37 | Perfect synchronization on physical head units is not proven. The receiver may ignore PTS; its decoder and sound buffer, Bluetooth and internal player are not controlled by HeadSwap. |

## CarLife time unit: checking the primary Baidu APK

Changing native VIDEO to milliseconds proved unjustified. In addition to comparing with original HeadSwap, the mobile `com.baidu.carlife` version 8.8.2 / code 271 was examined from a local APK. APK SHA256: `04d5089ce4954aa6cd1d4cf6c67052ce1ce8c63c5bccd5bf40e16da4c37a8454`. Signature verification passed; certificate CN=Baidu Carlife, SHA256 `509e03e376b676b25adc41c3dbda6dfa5d0ff12dba1c8c0ca32ad110eea78667`.

- `Recorder.sendVideoData` takes wall-clock milliseconds, divides by 1000 and writes the low 32 bits to VIDEO header bytes 4–7. Heartbeat uses the same unit.
- `MusicAudioHelper.sendMusicPCMData` sets type 0x30006, calls `PCMPackageHead.setPCMPackageHeadTimeStamp()` and sends the resulting packet via `MediaChannelSend.writeAudioData`. The timestamp method writes milliseconds without division to bytes 4–7.
- Therefore `DesktopMediaClock` now has separate `wireVideoSeconds` and `wireAudioMillis`. Precise source PTS is retained internally; serialization follows observed Baidu behavior. Tests check units in the 12-byte header, capture delay, u32 wrap and actual `CarLifeSession.sendVideoAt/sendAudioAt` calls.

Primary local evidence is preserved outside Git in `../artifacts/0.6.0-local/re-audit/carlife882-timing-evidence.json`, together with decompilation of the three named classes. The APK itself is not distributed. Its signature and contents establish the implementation of a particular Baidu release; this is not substituted for a claim about a public normative specification covering every CarLife generation.

Third-party [CarProjection, Utils.exportVideoMsg](https://github.com/aa112901/CarProjection/blob/master/app/src/main/java/com/projection/car/Utils.java#L134-L154) does write VIDEO milliseconds, but that is not normative evidence of Baidu behavior. In the Baidu-authored 2018 SDK [CTranRecvPackageProcess](https://github.com/milesking/apollo-DuerOS/blob/master/CarLife-Vehicle-Lib/LibSource/core/CTranRecvPackageProcess.cpp#L1465-L1498), the timestamp is read, but video and PCM callbacks receive only data and len. Archived SDK 2.2.x [FrameDecoder](https://github.com/fgrcwp/apollo-DuerOS/blob/fddb0be12a24b501bee435a56be3f564a158fd39/CarLife-Android-Vehicle-V2.0/carlife-sdk/src/main/java/com/baidu/carlife/sdk/receiver/display/FrameDecoder.kt) likewise does not use the sender timestamp when feeding the decoder. The V2 archive is preserved by a third-party mirror; it is that release's implementation, not a current normative CarLife+ specification.

This means a shared internal timebase does not make both wire units milliseconds and does not itself guarantee synchronization of physical speakers and display. Sender-side corrections address lost capture PTS, invisible backlog and unbounded queues. If the receiver ignores timestamps, its own delays require separate measurement; no arbitrary fixed audio delay is introduced.

## Remaining boundaries not concealed by tests

- TCP6 retains the first-socket-wins policy within one 15-second assembly attempt. The protocol has no epoch identifier: after all old sockets close, a new attempt is defined by a new set of TCP connections and renewed address verification. A real head unit radio link has not been verified separately.
- The 150 ms deadline applies to PCM before writing and to the application queue. It neither cancels a partially written packet nor removes bytes from kernel or head unit buffers. A small `SO_SNDBUF` is set for VIDEO; no separate kernel budget is claimed for MEDIA/TTS.
- Removing expired PCM prevents playback of a multi-second tail from the application queue but is not automatic calibration of end-to-end A/V delay.

## Post-audit checks

Overall build 26: both APKs, 1217 unit tests (27 skipped, failures/errors 0), lint 0 errors. Includes `SurfaceFrameClockTest` 7/7, `DesktopFrameBudgetTest` 5/5, `TransportTest` 31/31 with real socket connections and actually serialized CarLife packets. After correcting only the TTS literal in the test, `DesktopFrameBudgetTest` was repeated separately — 5/5 PASS.

Main APK build 26 for these transport/media checks: SHA256 `011d4f4782b98e4f214b341653d75f1398f4d7155e4abbcbbdfcc281f9e4b4be`. Subsequent QA 27/28 changed only test fixtures.

| Android / API | Real EGL→GlRelay→MediaCodec | Private VD clock |
|---|---|---|
| 13 / 33 | PASS: capture delay 200 ms, pending FPS gate, monotonic repeat | MONOTONIC, age 2 ms |
| 14 / 34 | PASS | MONOTONIC, age 17 ms |
| 15 / 35 | PASS | MONOTONIC, age 1 ms |
| 16 / 36 | PASS | MONOTONIC, age 18 ms |
| 17 / 37 | PASS | MONOTONIC, age 1 ms |

On API 35, all seven targeted scenarios passed: source timing, MediaSession→JPEG→USB/TCP6 MEDIA_INFO with artwork removal, actual cancellation of TCP6 listener/accepted socket without restarting, hardware-key routing between two child displays, semantic rotary controller and highlight pixels, RemoteInput/nonce/notification-channel gates, real external dashboard provider/Binder. The last scenario used test APK 28; main remained unchanged. API 37 input/provider/pairing were reconfirmed by their check owner after correcting test window readiness.

Initial failed runs were preserved rather than overwritten: build 24 incorrectly configured the test encoder at 320×192; build 26 input fixture tapped before the input window appeared, and the image callback raced with ImageReader closure; the channel test reflected the old API 37 signature; build 27 provider fixture used `Files.writeString`, unavailable on API 35. The corresponding fixtures were corrected; production guards were not weakened for the tests.

The final repeat read-only review covered `BridgeService.cancelWirelessWaiting/onWirelessDisabled/canRecoverDesktop`, late TCP6 hand-off and hardware-input lifetime. No new blockers were identified: cancellation first clears mode/rearm flags, then closes startup resources and invalidates `linkEpoch`; a late listener result is closed. Disabling Wi-Fi ends active TCP6 via the shared Stop and does not stop active USB. Recovery checks the exact session instance and output state and rechecks conditions after the delay. Hardware DOWN remembers the Binder lease, and UP is not redirected to a replacement window; Home, child closure and session replacement reset the target. This is a review of code and preserved regressions, not a new physical head unit test.

Runtime evidence is outside Git: `../artifacts/runtime-qa/0.6.0-audit/`. `surface-timing` establishes the sender timestamp chain but does not measure physical synchronization of the head unit's unknown decoder and speakers. Radio connection to a real head unit and hardware flash/beep remain separate manual checks.

## Additional acceptance checks for hardware Back and dialogs

After input corrections, final main 33 with SHA256 `e6e5b32dff72354005486f74e995a472502c4d559e14da44e6a627fdb704e021` was checked separately. Three affected scenarios passed on API35 and API37: `desktop-knob`, `wireless-dashboard`, `hardware-input`. Checks covered single Back in a visible child app without IME, rejection of an old callback after Home, closing a native dialog, rotary/DPAD/OK within it, rejection of an old modal callback and the shared double-Back sequence. Other transport scenarios whose code was unchanged were not rerun merely because of the new build number.

For API37, provider/hardware used QA33, while `desktop-knob` used QA34; on API35 all three used QA34. QA34 SHA256: `1277e22c45664a42058d33466c8e85915f7cf8362971bf4230fe5467d8cc939f`. Latest result files: `api37-{wireless-dashboard,hardware-input}-build33.txt`, `api37-desktop-knob-build34.txt`, `api35-{desktop-knob,wireless-dashboard,hardware-input}-build34.txt`.

Two additionally diagnosed test errors are preserved: API37 QA30 expected a new InputDispatcher name after `setTitle` on an already displayed window, although the channel retained its original name; in QA33 the Back marker was written only from `onKeyUp`, while Android17 actually closed the correct task via predictive Back. Live dumpsys/logcat confirmed both causes. QA34 registers the published `OnBackInvokedCallback`; production behavior was not changed for the marker. These findings specifically concern API37 observations and do not automatically apply to other versions.
