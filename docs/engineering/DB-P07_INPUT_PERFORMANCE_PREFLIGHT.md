# DB-P07 Input Performance — preflight

Status: IN_PROGRESS (2026-12-11). Tracking: [DriveBridge #9](https://github.com/hp8crn9vmd-code/DriveBridge/issues/9). Source of scope: [MASTER_PLAN](MASTER_PLAN.md) revision 1.0, section 07 (input engine) and benchmark B07.

## Scope

Optimize the following, with independent timing for each stage:
- touch routing;
- multi-touch and drag;
- key mapping;
- IME;
- end-to-end response.

The plan also asks to measure ingress, queue, injection, app rendering and video egress independently, and to distinguish touch-to-wire from touch-to-photon.

Acceptance (issue #9):
- A 1,000-event regression with correct target pane and coordinates.
- Touch-to-wire measured, and receiver display latency measured separately.
- Exact commits, runs, results and limitations recorded.

Emulator runs are deferred to the release-candidate batch (owner decision, 2026-12-11). Receiver display latency needs a real head unit.

## Existing pieces (inventory, not completion)

| Area | Code | Evidence today |
| --- | --- | --- |
| Receiver touch parsing and multi-touch | `CarlifeTouch`, `CarLifeSession.onTouch` | Two fingers through `x,y` and `px,py` |
| MOVE decimation and batch pacing | `aa/TouchDecimator.kt`, `aa/TouchPacer.kt` | Unit tests; pacing only for the VW CNS2 Delphi receiver |
| Coordinate mapping | `VideoGeometry.mapTouch` | Matrix tests on both paths in every orientation (DB-P05, EV-192 to EV-196) |
| Desktop injection | `dex/ShizukuDexConnector.kt`, `dex/DelegatedDexConnector.kt`, `DesktopTouchState`, `DexMouseState` | Bounded worker with MOVE coalescing |
| IME and hardware keys | `DelegatedImeRoutes`, `DesktopImePolicy`, `DesktopHardwareInput` | Unit tests; IME on API33–37 emulators (EV-098 to EV-108) |
| 1,000 events | QA local input stress | EV-091: signed 0.6.22 on an API37 emulator, 1,000 verified DOWN/UP (500 tap pairs), zero CANCEL. Local injection, not CarLife transport |
| Telemetry | `diag/telemetry` | Input queue wait, injection, errors and touch to next video write (DB-P02); ingress from EV-202 |

## Steps

1. **Ingress stage (EV-202).**
   - Receiver message handled → desktop input task queued. This was the one input stage the plan names that had no measurement.
   - The receipt time travels with the synchronous handling on the receiving thread (`InputIngress`).
   - A MOVE held by decimation keeps its own receipt time.
   - Input that batch pacing may defer is not measured.
2. **1,000-event regression.**
   - **Through the app's own code (EV-203):** receiver bytes, parser, the session's forwarding rule, the bridge, the connectors' shared contact conversion, then the injection worker's contact state.
     - Every event arrives in order with exact coordinates in four orientations.
     - Decimation drops only intermediate single-finger MOVEs and keeps the last point before release.
     - No contact is left down.
   - **Pane identity inside Android:** needs the emulator batch.
3. **Receiver display latency.** Needs a real head unit.
4. **Acceptance review** against issue #9: interim review below (EV-204).

## Interim acceptance review (2026-12-11, EV-204)

This is not a completion claim. The phase stays IN_PROGRESS, and no latency value has been measured in this phase.

| Issue #9 criterion | Status | Evidence | Open |
| --- | --- | --- | --- |
| Reviewed against the canonical plan | Partial | Scope section above; plan items mapped below | Owner review |
| 1,000-event regression: correct coordinates | Met in unit tests | 1,000 receiver messages through the app's own input path in four orientations, with and without decimation (EV-203) | Runtime confirmation in the release-candidate batch |
| 1,000-event regression: correct target pane | Partial | 1,000 verified local events on an API37 emulator for signed 0.6.22 (EV-091). Not repeated for this build | Pane identity through CarLife touch handling, in the emulator batch |
| Touch-to-wire measured | Instrumented, not measured | Touch to next video write (DB-P02); ingress, queue wait and injection as separate stages (EV-202) | Values from runs |
| Receiver display latency measured separately | Not run | Telemetry never pools write and display (schema rule) | Needs a real head unit |
| Commits, runs, results and limitations recorded | Met so far | EV-202 to EV-204 | Launcher tracker at the next sync |

Plan items for the input engine (section 07):

| Plan item | State |
| --- | --- |
| Multi-touch, gestures, drag | Two contacts with pointer down and up; the contact state rejects invented contacts. Covered by EV-203 and `DesktopTouchStateTest` |
| Accurate coordinate transforms across viewports | Matrix tests on both paths in every orientation (DB-P05) and through the input path (EV-203) |
| Wheel and hard keys | Steering-wheel keys and rotary are mapped. The ingress stage covers hard keys (EV-202) |
| Explicit IME ownership, accessible keyboard, safe focus routing | Existing IME routes and policy with unit tests; IME on API33–37 emulators (EV-098 to EV-108). No new work in this phase |
| Drag and drop between panes | Not covered |
| Measure ingress, queue, injection, app rendering and video egress independently | Ingress, queue and injection are separate (EV-202). Egress is the video write (DB-P06 stages). App rendering is not measured |
| Touch-to-wire distinguished from touch-to-photon | Yes by definition. Touch-to-photon needs the receiver |

Not measured anywhere yet: any input latency value for this build, app rendering time, and receiver display time.
