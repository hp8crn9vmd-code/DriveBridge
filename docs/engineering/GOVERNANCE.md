# Engineering Governance — applies to both repositories

Canonical plan: https://github.com/hp8crn9vmd-code/DriveBridge/blob/main/docs/engineering/MASTER_PLAN.md  
[Host master tracker](https://github.com/hp8crn9vmd-code/DriveBridge/issues/2) · [Launcher master tracker](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/issues/2)

## Before every work session

1. Read the master plan, current local and companion master tracker, relevant phase issue and evidence ledger. Fetch current branch heads and CI results. Do not rely on a previous conversation or assume a stale SHA is current.
2. Choose an existing DB-P01–DB-P14 phase; record scope, acceptance criteria, cross-repository dependencies, safety/compatibility constraints and explicit non-goals. If scope changes, update the canonical plan and issues first.
3. Preserve working releases, package IDs, signatures, author attribution and licenses. Do not overwrite tested refs, remove controls or replace proven engines without evidence. Do not introduce fake controls, fake metrics or unsupported capability claims.

## During implementation

- Work on focused branches; use additive SDK changes, exact shared code and session/UID/parent authorization checks. Pin companion commit in runtime CI. Maintain OEM priority and safe driving restrictions; do not bypass phone security or vehicle restrictions.
- Prefer evidence-led, small reviewable changes and bounded resources; compare performance at equal quality. Distinguish requested/supported/applied/observed/measured/fallback. Mark unsupported/unknown honestly.
- Keep all project content in English. Use documented permissions, preserve licenses. Never commit private logs, tokens, signing material or personal identifiers.
- Batch builds sensibly, avoid duplicate CI runs and never bypass required verification for operational code.

## Before merge, completion or release

- Record exact commit(s), CI URLs, test environment, results, skipped tests/reasons, metrics with units and limitations, regression evidence, unresolved blockers and next action. Build success alone is not runtime or physical-vehicle proof.
- Update phase issue, evidence ledger, both master trackers and local status view. Cross-repo change requires paired evidence. Keep phase open until all acceptance criteria are met; partial success is not completion.
- PR must identify phase(s), scope, acceptance criteria, evidence, limitations and rollback. No phase closure or superiority claim without evidence. If a gate is blocked, state it and do not label work verified.
- Release only reviewed signed APKs with package/signature/upgrade/hash evidence; preserve rollback. Physical road approval is separate from emulator acceptance.
- Never report a fictitious percentage. Status progression: PLANNED → IN_PROGRESS → IMPLEMENTED → VERIFIED (scope stated) → DONE (all acceptance criteria). BLOCKED is explicit and may return to prior state. A phase issue is authoritative for current status; the table is a snapshot and must be refreshed on material change.
- Do not unilaterally rewrite targets or remove mandatory gates; document and obtain owner approval for deviations.

## Tracking and evidence

Use the canonical [master plan](https://github.com/hp8crn9vmd-code/DriveBridge/blob/main/docs/engineering/MASTER_PLAN.md), phase issues, and evidence ledger in DriveBridge as single sources of truth. The Launcher companion index links to them to avoid divergent plans. The PR metadata check validates required fields, not the truth or completeness of technical evidence. Branch protection is a separate repository setting; do not assume a passing metadata check or template prevents a direct push or merge.
