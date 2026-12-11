# DB-P03 Application Manager — preflight

Status: IN_PROGRESS (2026-12-11). Tracking: [DriveBridge #5](https://github.com/hp8crn9vmd-code/DriveBridge/issues/5). Source of scope: [MASTER_PLAN](MASTER_PLAN.md) revision 1.0, section 05. The withdrawn revision 1.1 direction (section 05A, independent runtime and guest/VM) is not part of this phase.

## Scope (master plan section 05)

- Observe real app and task identity and state: not running, launching, visible, background, suspended (where supported), failed, recovered.
- Keep per-app lifecycle, instance and task management, compatibility, warm start, priority, continuity, recovery and performance profiling.
- Measure request, task placement, first rendered frame and usable interaction as separate stages.
- Keep navigation, media and calls running when switching apps.
- Treat Gemini as an ordinary installed app and an approved assistant/voice entry point. Do not intercept private functions or assume a background microphone that is always listening.
- Where Android or the app does not support multiple independent instances, internal app state or process suspension, report it as unsupported.

Acceptance (issue #5):
- Cold and warm launch tests, and switching tests.
- Same-task continuity where it is supported.
- No unsupported process control.
- Exact commits, test runs, measured results and limitations are recorded.

## Existing pieces (inventory, not completion)

| Area | Code | Observed today |
| --- | --- | --- |
| App catalog | `desktop/DesktopAppCatalog.kt` | Enabled, exported launcher entries; own package excluded |
| Launch into a pane or child display | `desktop/DesktopAppPane.kt`, `embed/EmbeddedSessionRegistry.kt`, `dex/DexUserService.launchChildApp` | Explicit-component launch on an owned display; placement watched until a deadline |
| Task identity | `dex/FrameworkTaskIdentityPolicy.kt`, `FrameworkTaskIdentityReader.kt` | Display, user and task id from the framework prefix only; anything else is unknown |
| Voice entry | `dex/DesktopAssistant.kt` | Step 1 below |
| Timing | DB-P02 telemetry `APP_*` metrics | Wired for panes (EV-178) |

## Steps

1. **Generic voice entry (EV-176).** The voice button no longer names any vendor.
   - It starts the Activity that Android resolves by default for `ACTION_VOICE_COMMAND`, then `ACTION_ASSIST`: whichever app the user chose, for example Gemini.
   - The platform chooser, this app, and disabled or permission-protected entries are never started. With no default, the user is told to choose one, and nothing is guessed.
   - The existing task-reuse and display-ownership rules are unchanged.
   - The four hardcoded Yandex packages and the Alice message are removed (AGENTS.md owner scope).
2. **App state model (EV-177, `desktop/AppLifecycle.kt`).** A pure lifecycle state machine per app on an owned display, fed only by observable events (launch request, task placement on the owned display, first frame, task removed or moved to a foreign display, failure). It has unit tests for every transition and for an unknown identity.
3. **Stage timing (EV-178).** `desktop/PaneLifecycleFeed.kt` feeds each desktop pane's lifecycle from the existing paths.
   - Request: the start of a pane launch. A retry of the same launch is ignored.
   - Placement: the app's task is observed on the pane's owned display. This is watched only by the dashboard, notification and component paths.
   - First frame: the first frame on the pane's surface after placement. Earlier frames (previous content or an empty surface) never count.
   - Failures: start rejected, placement timeout, or placement lost.
   - Close: home, close, or the child display released.

   Ended launches are recorded behind the off-by-default switch as `APP_FIRST_FRAME` (cold), `APP_FIRST_FRAME_WARM`, `APP_TASK_PLACEMENT` and `APP_LAUNCH_FAILED` (0/1 per ended launch). Unmeasured by design:
   - the panel and plain launch paths, which have no placement watch;
   - launches abandoned by the user;
   - child displays outside panes.

   A warm relaunch of an app that is still drawing reports its next frame.
4. **Switching continuity.** Show that navigation, media and calls continue when switching between five apps (B03) and with two live apps (B04), on the emulator and then on a device.

   Emulator part (EV-179):
   - Media continued and a steady app kept its task across 30 switches in three runs, five apps each opened twice.
   - Return switches needed a second request in 4 of 15 cases: either the previous app stayed in front, or another app's sign-in page came forward. The pane does not repeat such a request yet; this is the next step.
   - Still open: navigation, calls, first frames, two apps that both produce output (B04), and device runs.
   - EV-180: a dashboard pane now repeats a held-back start once when the app's task is on its display but not in front. A start that creates a new task each time is never repeated. The effect on the dashboard path is not yet observed.
   - EV-186: the paired regression due for EV-181 passed. Switching with profiles and first frames passed in 12 more runs; no dashboard return needed a retry.
   - EV-181: a dashboard-path switching probe found that a pane timed out and closed an app whose own task was in front with another package's page on top. Placement now accepts the app's own task in front; every other consumer and the SDK see the old values. Six emulator runs passed, and one dashboard repeat was observed and resolved. The paired regression for this change is due at the next emulator checkpoint.
5. **Acceptance review** against issue #5.

## Emulator runs deferred (owner decision, 2026-12-11)

No further emulator runs until the first stable release candidate. The open runtime items below stay open. They are due as one batch before the DB-P14 release gate, as recorded in the [roadmap](ROADMAP.md).

## Interim acceptance review (2026-12-11, EV-182)

Not a completion claim. The phase stays IN_PROGRESS.

| Issue #5 criterion | Status | Evidence | Open |
| --- | --- | --- | --- |
| Reviewed against the canonical plan | Partial | This table; scope section above | Owner review |
| Cold and warm launch tests | Partial | Lifecycle and telemetry tests (EV-177, EV-178); cold and return placement on the emulator (EV-179, EV-181); first frame after placement on the emulator, every placement framed within 3 s (EV-186) | Device timings; usable interaction |
| Switching tests | Partial | Five apps, both start paths, media and steady task kept (EV-179, EV-181, EV-186); paired regression after EV-181 passed (EV-186) | Navigation, calls, two apps that both produce output (B04), device runs |
| Same-task continuity where supported | Partial | Steady task id kept on every switch; returns reuse the app's task (EV-179, EV-181) | Device runs |
| No unsupported process control | Met so far | No process suspension or kill: `AppLifecycle.SUSPENSION_SUPPORTED=false`, and `SUSPENDED` is never entered (EV-177) | Recheck at completion |
| Commits, runs, results and limitations recorded | Met so far | EV-176 to EV-182 | Launcher repository tracker (DriveBridge-Launcher#2) |

Plan items not yet addressed:
- Usable interaction is not measured. There is no observable signal for it yet, and it is reported as unmeasured.
- Per-app compatibility, priority and recovery profiling: an in-memory model is in place (EV-185). Emulator verdicts on real apps were observed through the switching probe (EV-186). Device verdicts and any use of priority under resource pressure (DB-P06) are still open.
- Multiple independent instances: reported as unsupported unless the app's own launch attributes allow an isolated task (`DesktopComponentPolicy.supportsIsolatedTask`).

Owner scope (AGENTS.md) findings:
- Fixed in EV-182:
  - the desktop rail no longer seeds Yandex Navigator and Yandex Music as default pins (it prefers Google Maps);
  - the unused Yandex search package queries left from the removed voice entry are gone from the manifest.
- Removed at the owner's direction (EV-183):
  - instrument-cluster guidance from Yandex notifications and from reading the navigator's screen, with its helper protocol, the service transactions and the privileged task-assist permission request;
  - the Maps-to-Navigator hand-off rule in task state;
  - the Navigator package in the guidance adapter and in the manifest;
  - the vendor display names in DPI correction;
  - the default DPI correction selection of the two Yandex map apps.
- Removed from the DriveDeck companion sources (EV-184): the Yandex setup fallback, the legacy two-package DPI rule and the Navigator relaunch. A rebuilt companion release is still needed to deliver it.
