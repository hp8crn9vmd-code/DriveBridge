# DB-P12 Power & Recovery — acceptance review

Phase issue: [DriveBridge #11](https://github.com/hp8crn9vmd-code/DriveBridge/issues/11). Reviewed on host main `3032892` (published v0.6.24 history merged) and Launcher main `d57722f`. Ledger: EV-245.

**Result: code-level scope complete; phase stays IN_PROGRESS.** Most runtime criteria are deferred under owner exception EV-234. This review does not close DB-P12.

## Scope items

| Scope item (issue #11) | Implementation | Evidence |
| --- | --- | --- |
| Preserve security through screen-off | No keyguard dismissal; `setShowWhenLocked` only on registered secondary displays; panel blanking refused while locked | EV-239 |
| Preserve projection through screen-off where supported | Session wake lock renewed hourly while owned and released on destroy (`SessionWakePolicy`) | EV-239 |
| Deterministic reconnect | 8 s grace, adoption, single teardown and previous-host closure wait in `BridgeHost`; per-session state reset in `AaBridgeCore.attach` | EV-240 |
| App/session restoration | Launcher short-reconnect split resume (observed pair, 5 min freshness) and user-owned workspaces; restore messages state that each app restores its own content | EV-238 |
| Update | Host self-update verified against release SHA256SUMS, package, signer and version before Android's installer (`SelfUpdate`); Launcher already verified | EV-241; v0.6.23 SHA256SUMS format checked in EV-243 |
| Cleanup | Owned-resource teardown checks; wake lock release on destroy | EV-237 inventory, EV-239 |
| Coordinate Launcher persistence | Host stores no task records; Launcher owns resume and workspace records | EV-238 |

## Acceptance criteria

| Criterion | Status | Evidence / reason |
| --- | --- | --- |
| Implementation reviewed against the canonical plan | MET (code level) | Preflight `DB-P12_POWER_RECOVERY_PREFLIGHT.md` (EV-237) and steps EV-238–EV-241 |
| 50 reconnects | PARTIAL | Unit: `BridgeHostReconnectCycleTest`, 50 short and 50 mixed cycles (EV-240). Emulator: Launcher B12 run [48813744541](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48813744541) completed SUCCESS with 50 observed projection scene restarts on QA head 087e51d, using a temporary host QA patch on an earlier host build. That is emulator projection recovery, not physical USB reconnection, and it predates the current main |
| Lock/unlock | PARTIAL | Code review only (EV-239). Not run |
| Interruption, restart | OPEN | Not run on the current build. Earlier runtime evidence (EV-093, EV-095, EV-105, EV-129) is from older builds |
| 2 h and 8 h soak | OPEN | Deferred until after the first stable release by the owner (DB-P13 evidence, release sequencing). B13 run 48814202455 was cancelled; B14 was never started |
| Distinguish app-internal state from restored tasks | MET | EV-238: messages and records only claim task restore |
| Record exact commits, test runs, measured results, limitations | MET | EV-237–EV-243 with PRs and local test counts (host 1,549/0 on a06cbd9). No soak or power measurement exists, and none is claimed |
| Update both trackers and ledgers | MET | EV-245 and both ROADMAP rows |

## Unresolved limitations

- No current-build device, emulator or vehicle run (EV-234).
- No battery, thermal or screen-off duration measurement.
- The Launcher resume record is not bound to a specific head unit.
- The in-app self-update path has not been executed end to end.

## To close DB-P12

Run, on the current release build: 50 reconnects on the emulator and at least one physical USB head unit, lock/unlock and screen-off during projection, process kill and phone restart, the 2 h soak, and the 8 h soak on a suitable runner. Record results, then ask the owner for closure.
