# Engineering roadmap — DriveBridge

Active joint program DB-P01–DB-P14. The [canonical master plan](https://github.com/hp8crn9vmd-code/DriveBridge/blob/main/docs/engineering/MASTER_PLAN.md) and phase issues govern all development. [Host master tracker](https://github.com/hp8crn9vmd-code/DriveBridge/issues/2) · [Launcher master tracker](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/issues/2).

| ID | Phase | Tracking issue | Status snapshot (2026-12-08) |
|---|---|---|---|
| DB-P01 | Verified Baseline | [DriveBridge #3](https://github.com/hp8crn9vmd-code/DriveBridge/issues/3) | IN_PROGRESS — emulator/strict build evidence passed; final review branches prepared; provenance and approval open |
| DB-P02 | Diagnostics & Benchmark | [DriveBridge #4](https://github.com/hp8crn9vmd-code/DriveBridge/issues/4) | IN_PROGRESS — signed 0.6.22 draft/API36 upgrade and API37 raw input stress verified; candidate API37 native-owner IME/audio passed (EV-098); API33–36 matrix 24/28 passed, offline IME unavailable on all four (EV-101); activated functional text entry verified API33–37 (EV-108), local helper reconnect 4/4 (EV-105), repeated API34 audio 17/20 with isolated repeat pending (EV-109); 50 local TCP reconnects verified, physical USB/state recovery, matched HSD benchmark and acceptance review remain open |
| DB-P03 | Application Manager | [DriveBridge #5](https://github.com/hp8crn9vmd-code/DriveBridge/issues/5) | Planned |
| DB-P04 | Memory & Resources | [DriveBridge #6](https://github.com/hp8crn9vmd-code/DriveBridge/issues/6) | Planned |
| DB-P05 | Display & Compatibility | [DriveBridge #7](https://github.com/hp8crn9vmd-code/DriveBridge/issues/7) | Partial historical evidence; new scope planned |
| DB-P06 | Video Performance | [DriveBridge #8](https://github.com/hp8crn9vmd-code/DriveBridge/issues/8) | Baseline only |
| DB-P07 | Input Performance | [DriveBridge #9](https://github.com/hp8crn9vmd-code/DriveBridge/issues/9) | Partial emulator evidence |
| DB-P08 | Audio & Calls | [DriveBridge #10](https://github.com/hp8crn9vmd-code/DriveBridge/issues/10) | Planned; non-silent validation pending |
| DB-P09 | Smart Workspace | [DriveBridge-Launcher #3](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/issues/3) | Partial runtime evidence; not complete |
| DB-P10 | Advanced Widgets | [DriveBridge-Launcher #4](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/issues/4) | Partial unit/build evidence |
| DB-P11 | Premium UX | [DriveBridge-Launcher #5](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/issues/5) | Partial implementation; UX validation pending |
| DB-P12 | Power & Recovery | [DriveBridge #11](https://github.com/hp8crn9vmd-code/DriveBridge/issues/11) | Partial emulator evidence |
| DB-P13 | Competitive Testing | [DriveBridge #12](https://github.com/hp8crn9vmd-code/DriveBridge/issues/12) | Planned |
| DB-P14 | Stable Release | [DriveBridge #13](https://github.com/hp8crn9vmd-code/DriveBridge/issues/13) | Planned |

Read [Governance](GOVERNANCE.md), [canonical evidence ledger](https://github.com/hp8crn9vmd-code/DriveBridge/blob/main/docs/engineering/EVIDENCE.md), and the issue for the next task. This table is a dated snapshot; issues hold live status. No phase is accepted yet. Complete DB-P01 provenance and approval; DB-P02 runtime evidence remains scoped to the tested fixtures; no operational integration or comparative performance acceptance.

Approved 2026-12-11 (master plan rev 1.6): [Protocol and Competitive Parity Program PX-01–PX-10](PARITY_PROGRAM.md), mapped onto the phases above. PX-01 IN_PROGRESS — [provenance audit](PX-01_PROVENANCE_AUDIT.md). PX-02 IN_PROGRESS — [field protocol](PX-02_FIELD_PROTOCOL.md).

Host owns connection, protocol, display, video, input, audio, application placement, resources, power and recovery.
