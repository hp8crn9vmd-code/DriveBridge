# DB-P02 matched HSD comparison scenarios

Status: specification, 2026-12-11. Phase DB-P02 ([DriveBridge #4](https://github.com/hp8crn9vmd-code/DriveBridge/issues/4)). Sources: [MASTER_PLAN](MASTER_PLAN.md) sections 12–14; [DB-P02_DIAGNOSTICS_PREFLIGHT](DB-P02_DIAGNOSTICS_PREFLIGHT.md); EV-170 to EV-173. Nothing in this file has been run yet. It contains no performance claim.

## Purpose

Master plan section 12 gives a limited HSD reference taken from one user-supplied log. This specification defines how DriveBridge is measured so that each figure can be paired with that reference under the same definition. Where the definitions differ, it says why the pair cannot be compared yet.

## Pinned configuration (from master plan section 12)

| Item | Value |
| --- | --- |
| Competitor | HSD 0.8.5 (238); DriveDeck 0.7.5 (392) |
| Phone | Xiaomi/Redmi phone, Android 16 (API 36); the exact model and build fingerprint are recorded per run |
| Link | USB AOA to the Stream HU emulator |
| Video | 1280x688, 30 FPS requested, 8 Mbps target |
| DriveBridge | The exact host commit and Launcher commit, recorded per run; telemetry switch on (EV-172) |

Version note:
- The hsd-ref analysis covers HSD 0.8.2 (104) and DriveDeck 0.7.0 (357) / 0.7.8 (399), not the pinned versions above.
- It is not used as the comparison build.
- A run against any other competitor version is a different comparison and has to be labelled that way.

## Metric pairs

| HSD reference (section 12) | DriveBridge metric (schema v1) | Same definition? | Status |
| --- | --- | --- | --- |
| First video 963 ms from link start | `FIRST_VIDEO_WRITE_FROM_SESSION_START` | No. Our origin is the CarLife session start, after the transport is connected; the HSD origin is "link start". | Not comparable until a link-start origin is defined and recorded identically for both apps |
| Mean reported FPS 14.64 (29 samples, 4–26.1) | Derived from `VIDEO_WRITE_INTERVAL` | Partly. We count completed writes, which are packets on split receivers (EV-172). FPS also depends on content. | Comparable only on the Stream HU emulator (no packet splitting) with the same active-motion workload (B06) |
| Mean reported frame age 35.7 ms | `FRAME_AGE_AT_WRITE` | Unknown until the HSD definition of "frame age" is specified | Not wired |
| Observed max touch-to-next-wire-frame 165 ms | `TOUCH_TO_NEXT_WRITE` | Yes, if both measure from receiver input arrival to the next completed video write | Wired (EV-174): each receiver touch message, hard keys excluded, is paired with the next completed non-empty VIDEO_DATA write; at most 64 touches wait for one write. The pair is reported as max against max and p95 against p95, never HSD max against our p95 |
| Zero drops/errors in observed windows | `VIDEO_FRAMES_DROPPED`, `INPUT_ERRORS` | Count definitions are to be specified, with exposure (events, duration) | Both wired (EV-174). Drops: one 0/1 observation per encoded frame, so count is the exposure; frames rejected by the desktop A/V timeline are excluded, as in the existing video log |
| Exit-only PSS 114 MB / RSS 226 MB | `PROCESS_PSS`, `PROCESS_RSS` | No. The HSD values are taken at exit, not during the session | Wired (EV-174): whole-process samples every 5 s during an open session, so app UI memory is included; no exit value. Only a paired in-session baseline is planned (master plan: "not session memory") |
| CPU, GPU, energy | `PROCESS_CPU_TIME` | No reference exists | Not wired; HSD side unknown |

## Scenarios covered first

| Scenario | Workload | Runs | Reported |
| --- | --- | --- | --- |
| B01 | Cold start of the projection app, then USB attach to the Stream HU emulator; no other app in the foreground | ≥10, cold and warm kept separate | first-video p50/p95/max under the agreed origin |
| B06 | Fixed active-motion scroll loop on the desktop, 60 s after the first video | ≥5 | write-interval p50/p95/max, derived FPS, frame age |
| B07 | 1,000 scripted touch events at a fixed rate on the receiver side | ≥5 | touch-to-next-write p50/p95/max, input wait/injection p50/p95, error count / 1,000 |
| B10 | B06 workload, sampled every 5 s | ≥5 | PSS/RSS p50/max during the session and at exit |

For each pair, run both apps on the same phone, receiver, cable, power state and resolution. Alternate the app order between runs. Static (idle) and active-motion windows are never pooled (master plan section 13).

## Rules

- A missing value is reported as unavailable with its reason, never as zero and never estimated.
- The HSD side is recorded from HSD's own diagnostics on the pinned build; values are transcribed only as sanitized aggregates (master plan section 14). Raw HSD logs are not committed.
- Clean room ([CLEAN_ROOM.md](CLEAN_ROOM.md)): this specification uses only measured performance and observable timings. The DriveBridge metrics above are DriveBridge's own instrumentation of its own code paths.
- Emulator runs can check the procedure, but they cannot replace the phone and receiver pairing.

## Run procedure (DriveBridge side)

1. Install the exact build under test, then record its commit, the phone model and the build fingerprint.
2. Settings → Help → turn on "Local performance measurements". Turning it off first deletes earlier data.
3. On the receiver, select the agreed resolution. The plan pins 1280x688; the Stream HU emulator offers 1104×800 and 1280×720, so the owner decides before the first paired run. Then start the connection.
4. Run one scenario per CarLife session: B01 is the connection itself; B06, B07 and B10 run inside the session. Record the order of the sessions, because each new session gets the next session number in the file (numbering restarts when the app process restarts).
5. Settings → Help → "Share performance measurements", and save the file off the phone.
6. `python3 tools/qa/db-p02-summarize.py --sessions <numbers> <file>` prints the table. Percentiles are per window (5 s): the table shows the median window p50 and the max window p95, never a merged percentile.
7. Commit only the summary table and the run metadata. The shared file stays private unless the owner reviews it.

## Open items before the first paired run

1. Owner: define "link start" and "frame age" as the HSD log reports them (observable meaning only), so that both origins match.
2. Implement in DriveBridge, in its own code: a link-start origin and `FRAME_AGE_AT_WRITE`, both waiting for item 1. `TOUCH_TO_NEXT_WRITE`, `VIDEO_FRAMES_DROPPED` and in-session PSS/RSS were done in EV-174.
3. Owner: provide the pinned HSD 0.8.5 (238) build and the phone, and confirm the Stream HU emulator version.
4. Scripted receiver-side workloads for B06/B07 (scroll loop, 1,000 touches). The receiver-side app is not part of this repository. The result format and the summary tool are done (EV-175).
