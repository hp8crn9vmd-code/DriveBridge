# Engineering roadmap — DriveBridge

Active joint program DB-P01–DB-P14. The [canonical master plan](https://github.com/hp8crn9vmd-code/DriveBridge/blob/main/docs/engineering/MASTER_PLAN.md) and phase issues govern all development. [Host master tracker](https://github.com/hp8crn9vmd-code/DriveBridge/issues/2) · [Launcher master tracker](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/issues/2).

| ID | Phase | Tracking issue | Status snapshot (2026-12-08) |
|---|---|---|---|
| DB-P01 | Verified Baseline | [DriveBridge #3](https://github.com/hp8crn9vmd-code/DriveBridge/issues/3) | DONE (2026-12-11, emulator-verified joint baseline on main: host 12663f0, Launcher 5207f3f; EV-168, EV-169). Distribution source/notice obligations moved to DB-P14 by owner decision |
| DB-P02 | Diagnostics & Benchmark | [DriveBridge #4](https://github.com/hp8crn9vmd-code/DriveBridge/issues/4) | IN_PROGRESS — v1 telemetry schema, aggregation and opt-in local export implemented with 23 tests (EV-170, EV-171); wired into the runtime behind an off-by-default Settings switch with 10 more tests, emulator hook overhead within noise when off and 1.1–2.6 µs per event pair when on (EV-172, EV-173); matched HSD scenario specification, touch-to-next-write, frame drops and in-session PSS/RSS wired (EV-174); user-started measurement share and summary tool, four-hook emulator overhead +16–136 ns off (EV-175); signed 0.6.22 draft/API36 upgrade and API37 raw input stress verified; candidate API37 native-owner IME/audio passed (EV-098); API33–36 matrix 24/28 passed, offline IME unavailable on all four (EV-101); activated functional text entry verified API33–37 (EV-108), local helper reconnect 4/4 (EV-105), repeated API34 audio 17/20 with isolated repeat pending (EV-109); 50 local TCP reconnects verified, physical USB/state recovery, matched HSD benchmark and acceptance review remain open |
| DB-P03 | Application Manager | [DriveBridge #5](https://github.com/hp8crn9vmd-code/DriveBridge/issues/5) | IN_PROGRESS — preflight and step 1: voice button uses the phone's default assistant, no vendor named (EV-176); pure app lifecycle model with 9 tests (EV-177); pane launch stages wired to lifecycle and off-by-default telemetry, paired emulator regression passed (EV-178); five-app switching on an emulator keeps media and a steady task, but 4 of 15 return switches needed a repeated request (EV-179); dashboard panes repeat a held-back start once, paired regression passed (EV-180); dashboard-path switching passes, panes accept the app's own task in front (EV-181); interim acceptance review and neutral default pins (EV-182); Yandex integrations removed from the app (EV-183); companion Yandex defaults removed from sources, release pending (EV-184); in-memory per-app compatibility, priority and recovery profile (EV-185); emulator checkpoint: paired regression passed, switching with profiles and first frames passed (EV-186); navigation, calls, B04 and device runs open |
| DB-P04 | Memory & Resources | [DriveBridge #6](https://github.com/hp8crn9vmd-code/DriveBridge/issues/6) | IN_PROGRESS — preflight; memory pressure monitor and owned-resource snapshot, sampled behind the telemetry switch (EV-187); pressure responder releases owned caches on LOW and CRITICAL trim signals, never calls, navigation or media (EV-188); stale leases of ended producers counted and reclaimed by the next session (EV-189); critical memory pressure caps encoder load like a warm phone (EV-190); interim acceptance review (EV-191); runtime acceptance runs deferred to the release-candidate batch |
| DB-P05 | Display & Compatibility | [DriveBridge #7](https://github.com/hp8crn9vmd-code/DriveBridge/issues/7) | IN_PROGRESS — preflight; explicit desktop display fit with fallback reasons, 17-request geometry and touch matrix (EV-192); Android Auto preset and custom geometry and touch matrix (EV-193); fit shown on the home screen and in the shared log (EV-194); desktop portrait and square supported natively (EV-195); Android Auto portrait presets and custom sizes (EV-196), device-unverified; interim acceptance review (EV-197); receiver area evidence needs a device |
| DB-P06 | Video Performance | [DriveBridge #8](https://github.com/hp8crn9vmd-code/DriveBridge/issues/8) | IN_PROGRESS — [preflight](DB-P06_VIDEO_PERFORMANCE_PREFLIGHT.md); frame age and stale frames recorded in telemetry (EV-198); no measured values yet |
| DB-P07 | Input Performance | [DriveBridge #9](https://github.com/hp8crn9vmd-code/DriveBridge/issues/9) | Partial emulator evidence |
| DB-P08 | Audio & Calls | [DriveBridge #10](https://github.com/hp8crn9vmd-code/DriveBridge/issues/10) | Planned; non-silent validation pending |
| DB-P09 | Smart Workspace | [DriveBridge-Launcher #3](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/issues/3) | Partial runtime evidence; not complete |
| DB-P10 | Advanced Widgets | [DriveBridge-Launcher #4](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/issues/4) | Partial unit/build evidence |
| DB-P11 | Premium UX | [DriveBridge-Launcher #5](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/issues/5) | Partial implementation; UX validation pending |
| DB-P12 | Power & Recovery | [DriveBridge #11](https://github.com/hp8crn9vmd-code/DriveBridge/issues/11) | Partial emulator evidence |
| DB-P13 | Competitive Testing | [DriveBridge #12](https://github.com/hp8crn9vmd-code/DriveBridge/issues/12) | Planned |
| DB-P14 | Stable Release | [DriveBridge #13](https://github.com/hp8crn9vmd-code/DriveBridge/issues/13) | Planned |

Read [Governance](GOVERNANCE.md), [canonical evidence ledger](https://github.com/hp8crn9vmd-code/DriveBridge/blob/main/docs/engineering/EVIDENCE.md), and the issue for the next task. This table is a dated snapshot; issues hold live status. DB-P01 is DONE (EV-169); no other phase is accepted. Next: DB-P02; DB-P02 runtime evidence remains scoped to the tested fixtures; no operational integration or comparative performance acceptance.

## Owner decision — emulator runs deferred (2026-12-11)

The owner deferred all emulator test runs until the first stable release candidate. Until then, changes are verified with the local strict build and unit tests only.

This is a deferral, not a waiver. Master plan section 16 still requires paired integration and runtime regression before any official APK. Every runtime item marked open in the phase issues stays open. These runs are due as one batch before the DB-P14 release gate:
- DB-P03: navigation, B04, and the switching and paired regressions on the release candidate.
- Any runtime check that later phases add.

Device and vehicle validation remain separate gates.

Host owns connection, protocol, display, video, input, audio, application placement, resources, power and recovery.
