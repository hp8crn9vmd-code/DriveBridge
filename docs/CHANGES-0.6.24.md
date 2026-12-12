# DriveBridge 0.6.24 — signed field-test candidate

Version code 67; package com.headswap.desk. Prior released source: 7378f4b9076d46e66aab8dbb7646f63773ce5532 (v0.6.23). Fix source: 3707935a5391b6ea35064e21de39da6cdb6a535b (PR #103, debug build and application unit tests passed in workflow 48951447034). Both histories are preserved. No changes to signing keys, protocol credentials or shared Launcher SDK.

## Changes
- Restart operational ADB listener discovery after pairing.
- Accept an explicit main debugging port for local authenticated recovery without requiring a new pairing code; reject the pairing port and invalid ports.
- Keep the manual endpoint independent of discovery visibility and retain normal shell and installation ownership checks.
- Add diagnostic messages and regression coverage for manual endpoint selection.
- Normalize scientific notation in engineering documentation without changing measurement values.

## Verification and limitations
Signed candidate CI requires strict dependency verification, app and SDK unit tests, exact source and Launcher SDK parity, English inventory, production certificate, v0.6.23 APK hash and matching signer, companion verification, source archive and checksums. Runtime and paired integration remain deferred under EV-234; no new field or vehicle tests are claimed. The reported Xiaomi Android 16 problem remains open until a real activation reaches READY. Existing activation-compatible release policy retains debuggable=true for authorized local run-as. No automatic publication and no stable-release claim. Rollback reference v0.6.23; downgrading may require uninstall and lose data.

## Field acceptance
On the affected phone, keep USB and wireless debugging enabled for activation; use the main wireless debugging port only if automatic discovery fails. Capture a new diagnostic log and require READY before claiming the defect is resolved.
