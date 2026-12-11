# Repository instructions — DriveBridge engineering program

Before any implementation, review the canonical [Master Engineering Plan](https://github.com/hp8crn9vmd-code/DriveBridge/blob/main/docs/engineering/MASTER_PLAN.md), the local [engineering index](docs/engineering/ROADMAP.md), the governance rules and the linked phase issue. This applies to all human and automated coding agents (including Codex, Claude and Copilot).

- Always identify the DB-P01–DB-P14 phase and acceptance criteria.
- Start from the current verified evidence; inspect branch heads and CI before further work.
- Preserve stable releases, security, OEM priority, package/signing identity, compatibility, licenses and exact shared SDK.
- Use English only. Do not invent capabilities, settings, metrics or completion.
- Keep the master trackers and evidence ledger updated after every material change; link exact commits, tests, blockers and next actions. Do not mark a phase DONE without evidence.
- Respect the agreed priority order. Batch CI without bypassing required checks. Do not release until applicable gates pass.
- No raw personal logs, secrets or credentials in public files. Explain unsupported or unmeasured behavior.
- Do not substitute a different plan, weaken acceptance gates or claim competitive superiority without owner approval and comparable evidence.

Read [GOVERNANCE.md](docs/engineering/GOVERNANCE.md) for mandatory details.

## Owner-approved scope

Master Engineering Plan revision 1.0 (2026-12-07), DB-P01–DB-P14, is the sole active development plan. Independent Android guest/VM/ROM and PX parity expansion plans are withdrawn. Historical research, evidence, code and branches are retained but do not authorize further work outside the original plan.

## English-only repository policy

All project-authored UI strings, settings labels, documentation, source comments, test descriptions, diagnostics, issue and pull request text, commit messages, and release notes must be in English only. Audit existing non-English content and translate it without changing behavior. Preserve protocol literals, stable identifiers, external app names, user-provided data, and legally required notices. Do not modify historical Git objects. Verify builds and tests after translation.

## Navigation and assistant scope

Do not add dedicated Yandex Maps, Yandex Navigator, or Yandex Alice integrations, dependencies, default selections, or promotional UI. Prefer Google Maps and Gemini through supported Android and SDK interfaces. Keep the general installed-app catalog and user-selected app handling generic; do not interfere with unrelated installed apps or private assistant functions.
