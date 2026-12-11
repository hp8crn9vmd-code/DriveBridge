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
2. **Pane and coordinate regression through the desktop path.** A 1,000-event replay through CarLife touch handling to the target pane, checking pane identity and coordinates. Needs the emulator batch.
3. **Receiver display latency.** Needs a real head unit.
4. **Acceptance review** against issue #9.
