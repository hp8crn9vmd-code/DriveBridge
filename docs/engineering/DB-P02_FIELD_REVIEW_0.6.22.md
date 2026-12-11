# DB-P02 — Signed 0.6.22 field review protocol

Status: PREPARED, NOT EXECUTED. This protocol does not waive any master-plan acceptance gate. Perform vehicle checks only while safely stationary, with normal OEM safety functions available. Stop if a safety-related function or recovery is impaired. Do not change the OEM receiver firmware, authentication or display policy.

## Pin the candidate and environment

- [Draft 0.6.22](https://github.com/hp8crn9vmd-code/DriveBridge/releases/tag/untagged-6edd61aaacaf5d454aad), version code 65; package com.headswap.desk.
- APK SHA-256: 83719a8cfbf40c98528e595669ca2ea560d4bbf1ad1e5e44340782c8a2152d5b.
- Signer SHA-256: 8868f62e6b5a9a6de7702a512c014fb9a0678773770d868f59f097346259db27.
- Source: 9c1e52bb74f528867cba013e885ee170ec171159. Activation-compatible debuggable build, trusted ADB hosts only. Do not distribute QA instrumentation.
- Reference: existing v0.6.20 owner log EV-066 (API34/Honda USB AOA). It is historical, not a matched baseline for Android 17.
- Record device model and Android API/OS build, receiver model and firmware if known, USB cable/port type, host and Launcher version, power mode, thermal state, requested and applied resolution/FPS/codec/bitrate, and scenario IDs. Use a session-local ordinal. No serials, pairing tokens, coordinates, account identifiers or personal content.
- Prefer same phone/vehicle/settings for the published baseline and candidate if a safe compatible baseline is available. Do not downgrade or uninstall a working install solely for comparison. If no comparable baseline, report candidate measurements alone.
- Use the owner's actual Samsung Android 17 device and Honda e:NS1 as separate field environment from the emulator. Check actual OS/receiver rather than assume them. A fresh authorized local activation may be required for the updated helper.

## Field screening matrix

| ID | Action (parked only) | Record / pass condition |
|---|---|---|
| F01 / B01 | Start a fresh USB session three times | Negotiation succeeds; distinguish first wire frame from first usable receiver image; report failures and all elapsed values |
| F02 / B02-B04 | Launch Maps, Phone and other selected apps; switch and split where supported | Correct task/display, visible content, input routing, launch time, state retained; no unauthorized phone-screen interaction |
| F03 / B08 | Play a non-silent test track; select native radio; explicitly return to CarLife while media was playing | Actual audible output after return; no forced playback; record requested source status and observed audio separately |
| F04 / B08 | Repeat native radio/CarLife switch while media is paused | No unintended playback; record source state and actual audible behavior |
| F05 / B11 | With active projection, lock the phone normally for 180 seconds, sample at 0/30/60/120/180 seconds; unlock normally | Separate phone panel state and lock state; child display/session remains usable, no input on phone display; same task/state after unlock |
| F06 / B12 | Perform ten initial USB disconnect/reconnect cycles; later expand to required 50 with safe repeatable setup | One termination per session; reconnect automatically where supported; no stale tasks/duplicate sessions; record actual app/media recovery rather than infer |
| F07 / B09 | Use a controlled test call/notification and navigation prompt with a consenting test contact or local fixture | Correct audio priority and restoration, no message content or numbers in evidence |
| F08 / B18 | In a safe stationary vehicle with brake/parking precautions, observe normal OEM camera/overlay behavior during permitted gear selection; if conditions are unsafe skip | OEM priority preserved, normal camera visible, projection returns without blocking vehicle functions. Do not force full-screen or bypass receiver policy |
| F09 / B06-B07 | Repeat a scripted scroll/tap workload and record actual delivered frames and input outcomes | Distinguish local frame time, transport timing and receiver presentation. External measurement required for physical touch-to-photon |
| F10 / B10/B13-B14/B16 | Collect bounded resource/thermal samples with sustained safe workload | Report interval, duration, memory trend, CPU, thermal; unavailable GPU/energy explicitly marked. Screening is not 2h/8h soak acceptance |

## Evidence and result recording

For each trial record scenario, session ordinal, candidate hash, start/end monotonic interval, outcome PASS/FAIL/UNAVAILABLE, observed display and audio states, errors, and sanitized numeric metrics with units. Never use a successful log message as proof of an audible or visible receiver outcome. Do not expose raw logcat, credentials, personal notifications, phone numbers or navigation addresses; retain private originals locally and export only reviewed sanitized evidence. Capture counterexamples, not only successful trials.

Acceptance: F01-F10 are field screening, not substitutes for all B01-B18 requirements. Keep 0.6.22 draft until the required scoped evidence and review are approved; existing 0.6.20 release remains rollback reference. Physical USB failures require diagnostic evidence, not speculative protocol changes. Do not mark DB-P02 complete or claim HSD superiority on screening alone.
