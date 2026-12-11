# Protocol integration (PI-1) — compile reconciliation status

Branch `feat/protocol-integration-aa-carplay`, [PR 24](https://github.com/hp8crn9vmd-code/DriveBridge/pull/24). Status: **IN_PROGRESS — app module does not compile.** Nothing here is runtime, head-unit or vehicle evidence.

## Environment of this measurement (2026-12-11)

Local cloud container, OpenJDK 21.0.13, Gradle wrapper 9.8.0, AGP 9.4.1, Kotlin Gradle plugin 2.4.20, Android SDK command-line tools with compileSdk 37 resolved by AGP. Maven Central was reached through the `repo1.maven.org` host because `repo.maven.apache.org` returned HTTP 429; this was a local init script only and no repository or version in the build was changed. Not a CI result.

## Results

| Target | Result |
|---|---|
| `:aap-transport:testDebugUnitTest` | PASS — 6 test classes, 41 tests, 0 failures, 0 errors, 0 skipped |
| `:app:compileDebugKotlin` | FAIL — 114 Kotlin frontend errors (more may surface after these are fixed) |

## Fixed in this pass

- Removed `app/src/main/.../DebugTransport.kt` added by the port: the `debug` and `release` source sets already define `com.headswap.desk.DebugTransport`, so every variant would fail with a redeclaration. The existing per-variant files are unchanged.
- Added `ProjectionEndpoint` and `BridgeService.endpoint(route)`; the base returns `null`, so native CarLife keeps its lifecycle. Only a subclass returning an endpoint (`AutoService`) delegates `onCreate`/`onStartCommand`/`onDestroy` to it.
- Translated 37 Russian log/exception strings in ported sources (and one test assertion) to English, per repository rules.

## Remaining errors by file (114)

| File (all new in PR 24) | Errors | Main cause |
|---|---|---|
| `AutoProjection.kt` | 29 | Missing `CarLifeState.waitingForUsbVersion/waitingForVideoReceiver`, `DexPrefs.synchronizeAudioVideo`, `DesktopVideoDelivery.frameWritten`, `DesktopResolution.aapId`, encoder access-unit API |
| `AutoService.kt` | 21 | Missing `CarLifeState.waitingForProjectionWifi/setStatus`, `Actions.stopUsbAutoStartForSession/onUsbHandshakeFailed`, `UsbDetachPolicy.USB_STATE/cableConnected`, `UsbAccessoryPolicy.acceptsAndroidAuto`; different `Actions.onUsb*` and `UsbDetachPolicy.confirmedDetached` signatures |
| `DesktopProjectionSource.kt` | 19 | `AaBridgeCore` projection-touch/encoder-geometry API, `DexConnector`/`attach` signatures, `DesktopAudioCapture.hasForwardedAudio`, `DesktopMusicPlayback.outputLost` |
| `carplay/CarPlayMedia.kt` | 13 | Encoder access-unit API (`units`, `start`, `end`) |
| `aa/EncoderAccessUnits.kt` | 12 | `UnitRange` type and `normalize` overload absent |
| `AaVideoLayout.kt` | 10 | `aapModes`, `acceptsProjection`, `density` signature |
| `carplay/LocalBluetoothIdentity.kt` | 4 | `ILocalBluetoothAddress` AIDL interface not ported |
| `DiagnosticNames.kt`, `DesktopTransport.kt` | 4 | `BRAND`, `APP_TITLE` constants |
| `ProjectionRoute.kt`, `CarPlayProjection.kt` | 2 | `Actions.routeChanged`, `frameWritten` |

The earlier PR description stated symbol closure was verified; the compiler shows it was not. Most remaining errors require new or changed members in existing CarLife/desktop core classes (`CarLifeState`, `Actions`, `UsbDetachPolicy`, `AaBridgeCore`, `DexConnector`, `DesktopAudioCapture`, `DesktopVideoDelivery`), which the approved PI-1 scope says to leave untouched. Resolving them needs an owner decision: port the HSD 0.8.2 versions of those members (with CarLife regression evidence), or adapt the ported code to DriveBridge's current APIs. The HSD 0.8.2 source (`1cc8cd3`) was not reachable from this environment.

## Next action

Owner decision on the approach above, then reconcile file by file and rerun `:app:compileDebugKotlin`, `:app:testDebugUnitTest` and the existing CarLife regression suites. `PHONE_PROJECTION` stays `false`.
