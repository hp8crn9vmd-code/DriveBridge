# DB-P02 — Diagnostics preflight inventory

Status: PREPARATION ONLY. Reviewed host candidate 85691bd2561162abb8bb7123cadcb982f8e5fce9 while DB-P01 strict run 47905255680 is executing. Do not integrate new instrumentation into that candidate. This inventory is source inspection, not measured performance or proof of exhaustive call-site coverage.

| Existing source | Reusable evidence | Gap for DB-P02 |
|---|---|---|
| AppLog.kt | Synchronized file/logcat output, 200-line UI ring | File writes flush synchronously; no rotation bound in this class; free-form messages and exception text must not be used as a privacy-safe telemetry contract |
| ProtocolLogPolicy.kt | No raw fallback for malformed/unknown packets; selected HUD text suppressed | Other known STR fields can still be emitted; typed allowlist required before export |
| link/diag/WLog.kt | Monotonic connection-attempt timings | Global attempt clock and arbitrary key/value strings; explicit per-session generation and field allowlist needed |
| dex/DesktopInputDiagnostics.kt | Five-second numeric aggregation of count/errors, mean/max queue and injection time, max queue depth | No percentiles, final partial window, or touch-to-wire/photon measurement; generation change discards prior partial window |
| aa/VideoPacing.kt | EWMA drain rate and queue frame/byte counters | Zero is used for unmeasured rate/backlog; preserve unknown explicitly; busy-write rate is not end-to-end FPS |
| dex/DesktopVideoDelivery.kt | Actual completed video writes, heartbeat cannot establish first picture, session identity guard | No receiver decode/presentation proof; first-wire time and first usable frame must be distinct |
| dex/DesktopPowerDiagnostics.kt | Session power, lock, thermal and display state observations; 15-second polling plus broadcasts | State-change log is not fixed-rate sampling; no energy, CPU, GPU or memory measurement |
| AudioDiag.kt | Output route and player usage/content classification | Device product name is free-form; routing metadata is not proof of non-silent playback or A/V sync |
| dex/DexAccessDiagnostics.kt | Enumerated stage/reason; omits raw cause | Preserve this typed failure model in new diagnostics |
| diag/LogDiag.kt | Existing rule-based diagnosis and shared fixture strategy | Probable causes are not measurements; do not reclassify inferred failures as observed facts |
| ui/LogShare.kt | User-invoked Android share flow; existing bounded export constants | No automated upload introduced; raw logs remain separate from structured telemetry; inspect provider/export paths before expanding scope |

## Version-1 measurement contract

Use monotonic elapsed nanoseconds within a single session; explicit schema version, scenario ID, event enum, ephemeral session ordinal, stage, status, sample count, numeric value and unit. A metric with no permitted observation uses UNAVAILABLE and a typed reason; zero is a measured value only. Do not send package names, raw input coordinates, payloads, route names, SSIDs, addresses, pairing secrets, personal app content, free-form exception strings or stable device identifiers. Per-app measurements use session-local slots. Keep raw troubleshooting logs distinct. No automatic remote export without a separately reviewed user-controlled mechanism.

First deliverable after DB-P01: typed schema and pure aggregation tests (missing vs zero, session replacement, bounded memory, percentile definition, partial-window flush, invalid time order and privacy rejection). Follow with an opt-in local export fixture; then integrate at observed event boundaries and measure overhead against unchanged baseline. Preserve HSD comparison context and units in MASTER_PLAN; do not compare touch-to-wire against touch-to-photon, or idle FPS against active motion. B01–B15 remain acceptance scenarios, not completed tests. Physical vehicle and Android 12 scope deferred per plan.

## Implementation status (2026-12-11, EV-170)

Step 1 is implemented as pure code in `android/app/src/main/java/com/headswap/desk/diag/telemetry/`, not yet called from any runtime path:

- `TelemetrySchema.kt`: schema version 1, scenarios B01–B18, metrics with one fixed unit and stage each, typed unavailable reasons, and `MetricSummary`, which has no text-typed field.
- `TelemetrySession.kt`: per-session windows keyed by metric and session-local slot (0–7); monotonic nanosecond time; out-of-order and negative samples rejected and counted; partial windows reported on close and on session replacement (`TelemetryRecorder`), never inherited; at most 1,024 retained samples per window, with exact count/sum/min/max beyond that and percentiles reported as `OVER_CAPACITY`; nearest-rank percentiles (rank = ceil(q·n/100)); p95 only with at least 20 samples.
- `TelemetryCodec.kt`: one JSON object per summary with fixed keys, enum names and numbers only. No file, network or upload path.

Step 2 (EV-171): `TelemetryFileSink.kt` writes codec lines as JSON lines only when the caller enables it, re-checks every line against a fixed format, rotates at 256 KiB with at most two files by default, offers `clear()`, and stores files under `noBackupFilesDir/telemetry`, excluded from cloud backup and device transfer. It has no network, upload or automatic share path and no caller yet; a user-facing switch belongs to the integration step.

Step 3, integration (EV-172), off by default: Settings → Help → "Local performance measurements" stores the choice in app-private preferences; turning it off discards the open session and deletes the files. `TelemetryCollector.kt` is thread-safe; while off, each hook returns after one volatile read. `TelemetryRuntime.kt` appends completed windows on one background daemon thread and drops a batch on an I/O error. Hooks and their exact definitions:

- `CarLifeSession.start()` and `close()` open and close a session with scenario `FIELD` (an ordinary user session, never a benchmark result). A stale session object cannot feed or end a newer one. Turning the switch on mid-session starts measuring at the next session start.
- `FIRST_VIDEO_WRITE_FROM_SESSION_START` (renamed from `FIRST_VIDEO_WRITE_FROM_LINK`, which no runtime path ever used): `CarLifeSession.start()` (the transport is already connected) to the first completed write of non-empty VIDEO_DATA. It is not USB link start and not a decoded or displayed picture. A session without such a write reports it as `UNAVAILABLE`/`NOT_OBSERVED`.
- `VIDEO_WRITE_INTERVAL`: between consecutive completed non-empty VIDEO_DATA writes. On receivers whose frames are split into several packets (Mazda 20622111), each packet counts as a write, so intervals there are per packet, not per frame.
- `INPUT_QUEUE_WAIT`, `INPUT_INJECTION`, `INPUT_ERRORS` (0/1 per event): from the timestamps `DesktopInputDiagnostics` already receives for the delegated, Shizuku and child-pane input paths; recorded at the finish time, so events completing out of order across workers are rejected and counted.
- Added in EV-174:
  - `TOUCH_TO_NEXT_WRITE` pairs each receiver touch (hard keys excluded) with the next completed non-empty VIDEO_DATA write; at most 64 touches wait for one write.
  - `VIDEO_FRAMES_DROPPED` records one 0/1 observation per encoded frame at the existing drop sites and when a frame is handed to the transport.
  - `PROCESS_PSS`/`PROCESS_RSS` are sampled for the whole process every 5 s on the writer thread while a session is open; nothing is scheduled while the switch is off.
- Not wired yet, reported nowhere rather than estimated: frame age, the link-start origin (both need the definitions in [DB-P02_MATCHED_SCENARIOS.md](DB-P02_MATCHED_SCENARIOS.md)), CPU time and app first frame.

Overhead (EV-173):
- Measured on an API 36 emulator by the `telemetry-overhead` probe, over 3 runs.
- Switched off, the cost is within run-to-run noise of the baseline loop (−10 to +20 ns per video-write plus input event pair).
- Switched on, it costs 1.1–2.6 microseconds per event pair.
- No budget is defined, so none is claimed.

Remaining steps: the same probe on a physical device; matched scenarios. DB-P01 was completed on 2026-12-11 (EV-169).
