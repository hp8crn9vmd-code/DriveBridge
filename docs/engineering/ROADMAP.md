# Engineering roadmap — DriveBridge

Active joint program DB-P01–DB-P14. The [canonical master plan](https://github.com/hp8crn9vmd-code/DriveBridge/blob/main/docs/engineering/MASTER_PLAN.md) and phase issues govern all development. [Host master tracker](https://github.com/hp8crn9vmd-code/DriveBridge/issues/2) · [Launcher master tracker](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/issues/2).

| ID | Phase | Tracking issue | Status snapshot (2026-12-08) |
|---|---|---|---|
| DB-P01 | Verified Baseline | [DriveBridge #3](https://github.com/hp8crn9vmd-code/DriveBridge/issues/3) | DONE (2026-12-11, emulator-verified joint baseline on main: host 12663f0, Launcher 5207f3f; EV-168, EV-169). Distribution source/notice obligations moved to DB-P14 by owner decision |
| DB-P02 | Diagnostics & Benchmark | [DriveBridge #4](https://github.com/hp8crn9vmd-code/DriveBridge/issues/4) | IN_PROGRESS — v1 telemetry schema, aggregation and opt-in local export implemented with 23 tests (EV-170, EV-171); wired into the runtime behind an off-by-default Settings switch with 10 more tests, emulator hook overhead within noise when off and 1.1–2.6 microseconds per event pair when on (EV-172, EV-173); matched HSD scenario specification, touch-to-next-write, frame drops and in-session PSS/RSS wired (EV-174); user-started measurement share and summary tool, four-hook emulator overhead +16–136 ns off (EV-175); signed 0.6.22 draft/API36 upgrade and API37 raw input stress verified; candidate API37 native-owner IME/audio passed (EV-098); API33–36 matrix 24/28 passed, offline IME unavailable on all four (EV-101); activated functional text entry verified API33–37 (EV-108), local helper reconnect 4/4 (EV-105), repeated API34 audio 17/20 with isolated repeat pending (EV-109); 50 local TCP reconnects verified, physical USB/state recovery, matched HSD benchmark and acceptance review remain open |
| DB-P03 | Application Manager | [DriveBridge #5](https://github.com/hp8crn9vmd-code/DriveBridge/issues/5) | IN_PROGRESS — preflight and step 1: voice button uses the phone's default assistant, no vendor named (EV-176); pure app lifecycle model with 9 tests (EV-177); pane launch stages wired to lifecycle and off-by-default telemetry, paired emulator regression passed (EV-178); five-app switching on an emulator keeps media and a steady task, but 4 of 15 return switches needed a repeated request (EV-179); dashboard panes repeat a held-back start once, paired regression passed (EV-180); dashboard-path switching passes, panes accept the app's own task in front (EV-181); interim acceptance review and neutral default pins (EV-182); Yandex integrations removed from the app (EV-183); companion Yandex defaults removed from sources, release pending (EV-184); in-memory per-app compatibility, priority and recovery profile (EV-185); emulator checkpoint: paired regression passed, switching with profiles and first frames passed (EV-186); navigation, calls, B04 and device runs open |
| DB-P04 | Memory & Resources | [DriveBridge #6](https://github.com/hp8crn9vmd-code/DriveBridge/issues/6) | IN_PROGRESS — preflight; memory pressure monitor and owned-resource snapshot, sampled behind the telemetry switch (EV-187); pressure responder releases owned caches on LOW and CRITICAL trim signals, never calls, navigation or media (EV-188); stale leases of ended producers counted and reclaimed by the next session (EV-189); critical memory pressure caps encoder load like a warm phone (EV-190); interim acceptance review (EV-191); runtime acceptance runs deferred to the release-candidate batch |
| DB-P05 | Display & Compatibility | [DriveBridge #7](https://github.com/hp8crn9vmd-code/DriveBridge/issues/7) | IN_PROGRESS — preflight; explicit desktop display fit with fallback reasons, 17-request geometry and touch matrix (EV-192); Android Auto preset and custom geometry and touch matrix (EV-193); fit shown on the home screen and in the shared log (EV-194); desktop portrait and square supported natively (EV-195); Android Auto portrait presets and custom sizes (EV-196), device-unverified; interim acceptance review (EV-197); receiver area evidence needs a device |
| DB-P06 | Video Performance | [DriveBridge #8](https://github.com/hp8crn9vmd-code/DriveBridge/issues/8) | IN_PROGRESS — [preflight](DB-P06_VIDEO_PERFORMANCE_PREFLIGHT.md); frame age and stale frames recorded in telemetry (EV-198); capture, encode, queue and write stages (EV-199); applied FPS and bitrate ceilings and thermal level (EV-200); interim acceptance review (EV-201); no measured values yet |
| DB-P07 | Input Performance | [DriveBridge #9](https://github.com/hp8crn9vmd-code/DriveBridge/issues/9) | IN_PROGRESS — [preflight](DB-P07_INPUT_PERFORMANCE_PREFLIGHT.md); partial emulator evidence (EV-091); input ingress stage in telemetry (EV-202); 1,000-event regression through the app's input path (EV-203); interim acceptance review (EV-204); no measured values yet |
| DB-P08 | Audio & Calls | [DriveBridge #10](https://github.com/hp8crn9vmd-code/DriveBridge/issues/10) | IN_PROGRESS — [preflight](DB-P08_AUDIO_CALLS_PREFLIGHT.md); isolated route evidence (EV-112); desktop audio age, stale and non-silent shares in telemetry (EV-205); audio outages and recovery time (EV-206); no head unit recording request when VOICE_MIC=2 (EV-207); VOICE_MIC semantics decided by the owner: 0 keeps the head unit microphone, 1 opens the phone microphone at once in auto mode (EV-233); interim review (EV-208); opt-in desktop navigation voice on the TTS channel, off by default (EV-209); call-state permission defect fixed and opt-in call controls (EV-210); call state wired and car-screen call overlay (EV-211); Android ducking during separated guidance measured (EV-212); interim update (EV-213); open: RC batch, receiver validation; earlier: no focus/ducking, no call overlay; non-silent receiver validation pending |
| DB-P09 | Smart Workspace | [DriveBridge-Launcher #3](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/issues/3) | IN_PROGRESS — launcher [preflight](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/blob/main/docs/engineering/DB-P09_SMART_WORKSPACE_PREFLIGHT.md); geometry matrix of edges, orientations, scales and 101 ratios, and saved app pairs (EV-214); named mode model with Custom Workspace not implemented (EV-215); interim acceptance review (EV-216); catalog accessibility review with the non-touch slider defect fixed (EV-217); delegated decisions, 48 dp divider band and in-place split resize (EV-218); Custom Workspace save and observed restore (EV-219); unit and build evidence; open: paired runtime in the RC batch, acceptance review; earlier partial runtime evidence |
| DB-P10 | Advanced Widgets | [DriveBridge-Launcher #4](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/issues/4) | IN_PROGRESS — launcher [preflight](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/blob/main/docs/engineering/DB-P10_ADVANCED_WIDGETS_PREFLIGHT.md) (EV-220); versioned layout, drag/drop and undo/reset/cancel/save present (standalone runtime, DB-P01); car-screen editing behind a stated-parked confirmation and a phone editor (EV-221; driving state unknown); editor preview shows live widget content (EV-222); named layout presets (EV-223); phone network in the connectivity widget (EV-224); AppWidget hosting study (EV-225) and prototype with phone-only consent (EV-226; click placement to verify at runtime); finer resize with 1–3 column spans (EV-227); interim acceptance review (EV-228; criteria at code level only); gaps: optional performance widget (needs measurements), runtime validation |
| DB-P11 | Premium UX | [DriveBridge-Launcher #5](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/issues/5) | IN_PROGRESS — launcher [preflight](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/blob/main/docs/engineering/DB-P11_PREMIUM_UX_PREFLIGHT.md) (EV-229); palette, four-edge dock, six favorites, 12-hour default and numeric date present; accessibility, state and duplicate audit with 48 dp targets and a contrast test (EV-230); reduced motion on by default while driving state is unknown (EV-231); first-run checklist on the phone (EV-232); Dark and Night themes with a contrast test for every palette (EV-235); daily update metadata check, no automatic install (EV-236); gaps: runtime visual tests |
| DB-P12 | Power & Recovery | [DriveBridge #11](https://github.com/hp8crn9vmd-code/DriveBridge/issues/11) | IN_PROGRESS — [preflight](DB-P12_POWER_RECOVERY_PREFLIGHT.md) (EV-237); earlier sleep/wake, reconnect and teardown evidence (EV-093, EV-129, EV-189); continuity records reviewed, and restores say that app content comes from each app (EV-238); screen-off and lock review: no keyguard bypass found; the session wake lock now renews past 4 h and is released on destroy (EV-239); 50-cycle reconnect unit test over BridgeHost grace and adoption (EV-240); verified self-update: checksum, package, signer and version checks before Android's installer (EV-241); code steps 1–4 done; open: runtime (deferred, EV-234) and acceptance review |
| DB-P13 | Competitive Testing | [DriveBridge #12](https://github.com/hp8crn9vmd-code/DriveBridge/issues/12) | Planned |
| DB-P14 | Stable Release | [DriveBridge #13](https://github.com/hp8crn9vmd-code/DriveBridge/issues/13) | Planned |

Read [Governance](GOVERNANCE.md), [canonical evidence ledger](https://github.com/hp8crn9vmd-code/DriveBridge/blob/main/docs/engineering/EVIDENCE.md), and the issue for the next task. This table is a dated snapshot; issues hold live status. DB-P01 is DONE (EV-169); no other phase is accepted. Next: DB-P02; DB-P02 runtime evidence remains scoped to the tested fixtures; no operational integration or comparative performance acceptance.

## Owner decision — emulator runs deferred (2026-12-11)

The owner deferred all emulator test runs until the first stable release candidate. Until then, changes are verified with the local strict build and unit tests only.

This is a deferral, not a waiver. Master plan section 16 still requires paired integration and runtime regression before any official APK. Every runtime item marked open in the phase issues stays open. These runs are due as one batch before the DB-P14 release gate:
- DB-P03: navigation, B04, and the switching and paired regressions on the release candidate.
- Any runtime check that later phases add.

Device and vehicle validation remain separate gates.

## Owner decision — scoped release exception for runtime tests (2026-12-12, EV-234)

The owner deferred the runtime test batch until after the first stable release and approved DB-P11, DB-P12 and DB-P14 on that basis. This is the explicitly scoped exception that master plan section 16 allows. It is recorded here.

Scope of the exception (the first official APK only):
- The release may ship without:
  - the emulator runtime batch above;
  - paired integration runs;
  - device and vehicle validation;
  - DB-P13 competitive testing.
- The release notes must state plainly that the build is not runtime-verified. No performance, compatibility or competitive claim may be made.

Still required before that APK (not waived):
- Exact builds of both repositories.
- All unit tests pass and CI is green.
- Security review.
- License and notice obligations.
- Unchanged package and signing identity.
- A retained rollback release.
- Recorded release evidence.

Phase status: DB-P02 to DB-P13 stay IN_PROGRESS. None is marked DONE without its runtime evidence. The deferred runtime batch is the first work after the release.

Recommendation recorded, not required: one short emulator smoke run (connect, open an app, dock) before the release.

Host owns connection, protocol, display, video, input, audio, application placement, resources, power and recovery.
