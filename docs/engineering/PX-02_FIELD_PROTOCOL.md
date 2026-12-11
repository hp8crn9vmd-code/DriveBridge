# PX-02 — Paired field comparison protocol (CarLife, DriveBridge vs HSD)

**Phase:** PX-02 (DB-P02, DB-P13) · **Status:** IN_PROGRESS — tooling ready; no field runs yet. Owner decision 2026-12-11: the competitor baseline is taken in the field over CarLife, the only protocol both applications ship. A software-receiver comparison waits for counsel's review of the CarLife exception (see [PARITY_PROGRAM.md](PARITY_PROGRAM.md) rule 3).

## Fixed context (record before the first run; any change starts a new comparison)

- Vehicle and head unit: owner's car, stationary and parked, OEM CarLife over USB. Record make, model, year and head-unit software version.
- Phone: one phone for both arms. Record model and Android build, keep it above 50 % battery and not charging-limited, and use the same USB cable and port.
- Applications: HSD 0.8.5 (238), APK SHA-256 `ee7aa72479f997375c79b34da64abf7f168f9eefdf1a4ee44d9aa8c369d17e68`, and one pinned DriveBridge build (record its SHA-256 and commit). Only one of them is installed and connected at a time, with identical desktop settings: automatic resolution, default bitrate, same launcher, same apps.
- Phone conditions: same brightness, Do Not Disturb on, same network state, and 5 minutes cooled down between arms.

## Order

Alternate arms in ABBA blocks (DriveBridge, HSD, HSD, DriveBridge, …) so that drift in temperature or time affects both equally. Use at least 10 runs per arm per scenario.

## Scenarios

| ID | Scenario | Procedure | Metric source |
|---|---|---|---|
| B01 | Cold connect to first video | App process stopped; plug USB; wait 60 s; unplug. One run per plug. | Log: `first_video_ms` |
| B06 | Continuous motion | Navigation map panning or a fixed scrolling page for 60 s | Log: `fps` windows, `dropped_frames` |
| B07 | Touch-to-photon | Tap a high-contrast test target 20 times per run; record the head-unit screen and fingertip with a 240 fps camera | Camera: frames from first contact to first visible change ÷ 240 |
| B08 | Audio/video sync | Play a fixed clap/flash test video; record sound and screen with the camera | Camera: offset between flash and click |
| B12 | Reconnect | 10 unplug/replug cycles per run; count sessions that reach video | Log: sessions with `first_video_ms` |

The camera measures touch-to-photon and A/V sync because the logs sample video packets rather than recording every frame. The camera stays fixed on a mount; nothing is operated while driving.

## Collection and analysis

1. After each run, export the application log and name it `<arm>-<scenario>-<run>.log`. Keep raw logs off GitHub; they contain device identifiers.
2. Run `python3 tools/bench/field_compare.py compare --a DriveBridge=<logs> --b HSD=<logs> --json result.json`. The tool refuses comparison when the receiver, transport, or requested or applied video differs, or when an arm has fewer than 10 sessions with video. It reports p95 only with at least 20 observations.
3. Record camera measurements as a CSV of `arm,scenario,run,value_ms`.
4. Add only the aggregate JSON, the CSV and the fixed context to the evidence ledger.

## Metric definitions (identical for both applications)

`first_video_ms`: from the log line "session: start" ("сессия: старт" in HSD) to the first `TX VIDEO … VIDEO_DATA` line. This differs from the "963 ms from link start" figure in master plan §12, which used a different start point. Validated on the owner-supplied HSD reference log: 867 ms; 29 FPS windows, mean 14.64 (range 4.0–26.1), matching the master plan's 29 samples and mean of 14.64.

`fps`: Δ sent frames ÷ Δ time between consecutive cumulative counter lines. `capture_to_wire`: application-reported `captureToWireMs`. These are phone-side values, not receiver or photon timings.

## Exit criteria for PX-02

- Fixed context recorded.
- ≥10 runs per arm for B01, B06, B07, B08 and B12, and a comparable report from the tool.
- Camera CSVs for B07 and B08.
- Results, including any metric where HSD is ahead, recorded in EVIDENCE.md.
