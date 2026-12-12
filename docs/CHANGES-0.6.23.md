# DriveBridge 0.6.23 — signed release candidate

Source baseline: main 2c1fd096fe09916bc9f08d1dec9f5be5c9edad1f (PR #101). Version code 66, package com.headswap.desk. Launcher 0.2.3 source 254201d4df56ab2e9a901cafc80f95283441016e: seven SDK main source blobs identical at preparation. Runtime compatibility is not established by source equality.

## Changes included from main
- DB-P02: diagnostics and bounded measurement.
- DB-P03: application lifecycle, compatibility and switching.
- DB-P04: memory pressure, resource reclamation and encoder limits.
- DB-P05: geometry, portrait/square and touch mapping; receiver allocation remains unverified.
- DB-P06–P08: video/input/audio telemetry, navigation audio, call handling and microphone selection.
- DB-P12: session wake lock lifecycle, 50-cycle reconnect unit tests, verified self-update.

## Verification and limitations
Strict dependency verification, application and SDK unit tests, exact source and SDK parity, English inventory, production signing, prior v0.6.20 APK hash and signer identity, legacy companion verification, exact source archive and checksums are required by candidate CI. No automatic publication. Security and distribution review remain required. Under EV-234, emulator, paired integration, device/vehicle and competitive runtime validation are deferred. No Honda full-screen, road, performance or superiority claim. Actual installed upgrade remains unverified. Existing activation-compatible release policy retains debuggable=true for authorized local run-as; trusted ADB hosts only. v0.6.20 remains rollback reference; downgrading may require uninstall and lose data. No changes to protocol credentials, package identity, signing keys or shared SDK. No phase closed.
