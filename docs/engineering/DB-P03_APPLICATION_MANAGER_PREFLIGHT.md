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
| Timing | DB-P02 telemetry schema has `APP_FIRST_FRAME` | Not wired |

## Steps

1. **Generic voice entry (EV-176).** The voice button no longer names any vendor.
   - It starts the Activity that Android resolves by default for `ACTION_VOICE_COMMAND`, then `ACTION_ASSIST`: whichever app the user chose, for example Gemini.
   - The platform chooser, this app, and disabled or permission-protected entries are never started. With no default, the user is told to choose one, and nothing is guessed.
   - The existing task-reuse and display-ownership rules are unchanged.
   - The four hardcoded Yandex packages and the Alice message are removed (AGENTS.md owner scope).
2. **App state model (EV-177, `desktop/AppLifecycle.kt`).** A pure lifecycle state machine per app on an owned display, fed only by observable events (launch request, task placement on the owned display, first frame, task removed or moved to a foreign display, failure). It has unit tests for every transition and for an unknown identity.
3. **Stage timing.** Wire `APP_FIRST_FRAME` and the request → placement → first-frame stages into the DB-P02 telemetry, behind the same off-by-default switch.
4. **Switching continuity.** Show that navigation, media and calls continue when switching between five apps (B03) and with two live apps (B04), on the emulator and then on a device.
5. **Acceptance review** against issue #5.
