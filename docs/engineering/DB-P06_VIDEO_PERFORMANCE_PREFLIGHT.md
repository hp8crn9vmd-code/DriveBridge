# DB-P06 Video Performance — preflight

Status: IN_PROGRESS (2026-12-11). Tracking: [DriveBridge #8](https://github.com/hp8crn9vmd-code/DriveBridge/issues/8). Source of scope: [MASTER_PLAN](MASTER_PLAN.md) revision 1.0, section 04 (video engine) and sections 12–13 (targets and benchmark suite).

## Scope

Profile and improve:
- single hardware encode;
- adaptive frame pacing and bitrate;
- queue and encoder load;
- capture-to-wire latency;
- dynamic idle and active FPS.

Acceptance (issue #8):
- Repeat identical dynamic and static scenarios.
- Report p50, p95 and max, dropped and stale frames, and thermal state.
- Preserve quality and compatibility.
- Record exact commits, test runs, measured results and limitations.

Provisional plan targets (section 12) are engineering goals, not acceptance:
- mean frame age below 25 ms;
- active-motion 28–30 FPS when 30 is negotiated;
- touch-to-wire p95 below 80 ms.

Emulator runs are deferred to the release-candidate batch (owner decision, 2026-12-11). Receiver-side timing needs a real head unit.

## Existing pieces (inventory, not completion)

| Area | Code | Observed today |
| --- | --- | --- |
| Single desktop encode | `aa/DesktopEncoderSupport.kt`, `aa/DesktopVideoQuality.kt` | One AVC Surface encoder per projection, checked against declared capabilities; 8 Mbps ceiling, up to 60 FPS |
| Frame rate control | `aa/DesktopFrameRatePolicy.kt`, `aa/SurfaceFrameClock.kt` | Input-side rate control; an idle redraw is stamped at redraw time, a new buffer keeps its source time |
| Bitrate and frame budget | `aa/DesktopFrameBudget.kt`, bitrate policy in `CarLifeSession` | An access unit over the receiver budget lowers the bitrate ceiling and asks for a fresh IDR |
| Capture-to-wire timeline | `link/DesktopAvTimeline.kt` | Per-frame age budget; stale frames retired until a fresh reference frame; audio held to the video timeline |
| Queues | `aa/FeedQueue.kt` (Android Auto transcoder feed), transport queues, `aa/VideoPacing.kt` (drain meter) | Bounded; overflow drops to the next IDR |
| Thermal and memory caps | `aa/ThermalThrottle.kt` | Frame-rate and bitrate ceilings (DB-P04) |
| Telemetry | `diag/telemetry` | First write, write interval, touch to next write, frames dropped before the transport. Frame age was defined but never recorded until EV-198 |

## Steps

1. **Frame age and stale frames in telemetry (EV-198).**
   - Gap found: `FRAME_AGE_AT_WRITE` was in the schema with no recording site. The timeline's stale-frame retirements were counted only in a log line.
   - Each desktop frame the A/V timeline judges now reports either its capture-to-write age or that it went stale. Telemetry records `FRAME_AGE_AT_WRITE` (p50, p95, max) and a new `VIDEO_FRAMES_STALE` share.
2. **Encoder and queue stage split (EV-199).**
   - Each fresh desktop frame's age is split into three stages that sum to it:
     - `CAPTURE_TO_ENCODED`: capture to the encoded frame reaching the timeline;
     - `VIDEO_QUEUE_WAIT`: from there to the start of the first write;
     - `VIDEO_WRITE_TIME`: write start to the end of the last fragment.
   - Composition and encoding are one stage, because the encoder's input time is not observed.
3. **Applied rate and thermal state in telemetry (EV-200).**
   - Once per telemetry window, the session records:
     - `APPLIED_FPS_CEILING` and `APPLIED_BITRATE_CEILING`: the app's own encoder ceilings after thermal and receiver limits, unavailable in passthrough;
     - `THERMAL_LEVEL`: 0 normal, 1 warm, 2 hot.
   - Latency can then be read against the settings in force.
4. **Matched static and dynamic scenarios.** B06 (continuous motion) and a static home scenario, repeated, in the release-candidate batch.
5. **Acceptance review** against issue #8: interim review below (EV-201).

## Interim acceptance review (2026-12-11, EV-201)

This is not a completion claim. The phase stays IN_PROGRESS, and no performance value has been measured in this phase.

| Issue #8 criterion | Status | Evidence | Open |
| --- | --- | --- | --- |
| Reviewed against the canonical plan | Partial | Scope section above; plan items mapped below | Owner review |
| Repeated identical dynamic and static scenarios | Not run | Measurement sources exist (EV-198 to EV-200) | B06 continuous motion and a static home scenario, repeated, in the release-candidate batch |
| p50, p95 and max; dropped and stale frames; thermal | Instrumented, not measured | Frame age and its capture, queue and write stages with p50, p95 and max (EV-198, EV-199); dropped frames (DB-P02) and stale frames (EV-198); applied ceilings and thermal level (EV-200) | Values from runs |
| Preserve quality and compatibility | Met so far | The changes add measurement only; no encoder, pacing or transport behaviour changed. Telemetry is off by default | Recheck if a later step changes the pipeline |
| Commits, runs, results and limitations recorded | Met so far | EV-198 to EV-201 | Launcher tracker at the next sync |

Plan items for the video engine (section 04):

| Plan item | State |
| --- | --- |
| One final hardware encode where supported | One Surface encoder per desktop projection, checked against declared capabilities. The Android Auto path decodes and re-encodes only when transcoding is on |
| Adaptive FPS and bitrate | Frame rate steps down on transport backlog and back up after 8 s clear (`DesktopFrameRatePolicy`). Bitrate falls on oversize access units and drain. Thermal and memory caps apply (DB-P04) |
| Frame pacing, low-latency queues, bounded backpressure | Age-budgeted timeline that retires stale frames to the next reference frame; bounded queues |
| Frame integrity, no stale frames | Stale frames are never written and are now counted (EV-198) |
| Separate capture, composition, encoding, queue, transport and receiver measurements | Capture to encoded (composition and encoding together), queue and write are separate (EV-199). Composition is not split from encoding. No receiver-side measurement |
| Idle FPS targets (static home 4–10, reading 10–15, motion 25–30) | Not measured. The rate is controlled by congestion, not by content. A virtual display produces frames on change, and idle redraws are repeated, so the delivered idle rate is unknown until measured |

Not measured anywhere yet: any latency or rate value for this build, receiver decode or display time, and energy.
