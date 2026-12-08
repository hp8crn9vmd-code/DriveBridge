# Engineering Evidence Ledger

**Recorded:** 2026-12-07. Evidence is scoped to the exact commits, build and environment. All phase issues remain open until full phase acceptance.

| Evidence ID | Host commit | Launcher commit | Result and scope |
|---|---|---|---|
| EV-001 | c7b4acb9c5c624c02c1701147da2f23d0ac47ce1 | — | Published v0.6.20 rollback reference. |
| EV-002 | — | 70352935686b63a408936259f57f3e5ab30c069f | Published v0.2.0 rollback reference. |
| EV-003 | 7e4b98ec845cba623ec6db6e23d44342a34db09f | 4388482be18264218cc8d7bc2fbed721854be905 | [Left-edge runtime](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47887013639): API 36 emulator, 70 stability samples, four touch assertions, two sessions, observed recovery, four visible left-edge confirmations, no recorded fallback. Does not certify every edge or physical receiver. |
| EV-004 | f05214b8665e93c685ba5d58658452507d1321f5 | 52fe124da5460a3efe5faa5cd9d788d88685f27b | [Catalog runtime](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47889200920): API 36 emulator, real parent touch, same task/display, retained fixture state, 20 stability samples. Rendered fixture fractions 0.961736 full, 0.624236 before resize, 0.486806 after. Release-to-apply resize only; no physical CarLife claim. |
| EV-005 | — | f0bb2156c564380f29029f1008784f83d63a5e9e | [Widget editor build](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/47889741428): unit tests/debug APK succeeded, including 1,440 geometry combinations. No runtime gesture proof. |
| EV-006 | — | a8d9dabd01fff6b87515633a87ebad911c35eaaa | [Widget preview build](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/47890135737): unit tests/debug APK succeeded, including 32 drop combinations. No free-form editor or runtime drag proof. |
| EV-007 | External HSD 0.8.5 | External DriveDeck 0.7.5 | Private user-provided log, sanitized aggregate only in MASTER_PLAN section 12. Not a controlled comparison; no raw log published. |

Current gaps: verified joint integration branch; all four edge transitions; widget runtime gesture acceptance; resource measurements; non-silent audio; Android permission/call capabilities; benchmark comparison; physical receiver and OEM priority certification. Previous Android 12 and physical vehicle tests are deferred for this development stage, not silently passed.

## Append-only record format

- Evidence ID, date, phase issue, host/launcher SHAs, SDK version and exact run/artifact URLs.
- Environment, workload, sample count, metric definitions, p50/p95/max where meaningful, units.
- Expected vs observed results, pass/fail/blocked, skipped cases/reasons, scope and limitations.
- Regression, privacy check, next action and owner approval for any exception.

Do not overwrite historical results. Append corrections linked to the original entry.

## EV-008 — DB-P01 candidate reconciliation (2026-12-07)


## DB-P01 progress — 2026-12-07

**IN_PROGRESS — integrated candidate, not accepted.**

- Host: [8d67f86225e83ec85915382f5f47942f1cb274a6](https://github.com/hp8crn9vmd-code/DriveBridge/commit/8d67f86225e83ec85915382f5f47942f1cb274a6)
- Launcher: [65197b8f2e6b1ec1c5ec2a6a815de5be1a076cd6](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/65197b8f2e6b1ec1c5ec2a6a815de5be1a076cd6)
- Both branches: `integration/db-p01-verified-baseline`.
- Reconciled feature history with main governance, zero overlapping changed paths. SDK main: 7/7 identical blobs on feature parents, unchanged by reconciliation. LICENSE/NOTICE unchanged; full dependency licensing audit pending.
- [Joint baseline CI](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47894596669) — in_progress, no conclusion yet. CI pins Launcher commit, checks SDK parity, builds both and runs unit tests, left-edge split/reconnect and catalog resize on clean API 36 emulator instances. No new APK release.
- Blockers: paired result pending; dependency-license audit and runtime widget gesture verification remain open. No physical-vehicle or Android 12 claims. Next: inspect candidate CI and fix any failure, record exact evidence before merging.

This entry records candidate creation and static parity, not a passed runtime test. Append the eventual CI result separately.

## EV-009 — Static dependency and attribution review


## DB-P01 dependency audit — 2026-12-07

**IN_PROGRESS.** Static review of exact pinned candidates found GPL v3 repository licenses, bundled scrcpy/Kadb Apache-2.0 notices, Shizuku MIT notice and two OFL font licenses. Direct dependency and binary inventory documented. Stale SDK attribution corrected on an isolated Launcher audit branch, preserving original copyright and GPL terms; no change to the candidate under test.

- [Audit report](https://github.com/hp8crn9vmd-code/DriveBridge/blob/6d9afb55c8ac83bb1fdd70f15d68c19615a3298f/docs/engineering/DB-P01_DEPENDENCY_AUDIT.md)
- [Pinned runtime dependency audit](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47895278938) — in progress; resolves both releaseRuntimeClasspath graphs, extracts POM declarations and checks the bundled scrcpy checksum. Not a completed legal review.
- [Launcher attribution correction](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/9b1fb545bd6e9554428d0c223bd9d614abf01388) — documentation/comment only, separate branch.
- [Joint baseline](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47894596669) — host build step passed, independent Launcher build in progress at last check; paired runtime result pending.
- Remaining: review resolved transitive licenses, build/test dependencies and asset provenance; supply-chain verification gap (no verification-metadata.xml or wrapper distribution SHA-256 in candidates); verify runtime widget gestures; reconcile audit changes after baseline result. No merge, release or full acceptance. Next: inspect both CI results and resolve failures or missing metadata.

No completed runtime or transitive license result is asserted.

## EV-010 — Resolved runtime inventory and integrity candidates


## DB-P01 resolved dependencies and integrity — 2026-12-07

**IN_PROGRESS.** [Runtime inventory passed](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47895278938); inspected artifact 16094531753: 35 host and 2 Launcher selected Maven modules, zero unresolved edges, zero missing POMs. One host child POM (Guava ListenableFuture 1.0) inherits its license from guava-parent 26.0-android; published parent metadata identifies Apache-2.0, exact Maven Central parent check queued. Bundled scrcpy SHA-256 matched. Runtime declarations are not complete legal approval; review corresponding source, actual packaged notices, assets and build/test dependencies.

- [Resolved runtime review](https://github.com/hp8crn9vmd-code/DriveBridge/blob/3b134bca830fb6eda9c143787c3994271297e5cf/docs/engineering/DB-P01_RUNTIME_REVIEW.md).
- [Host integrity candidate](https://github.com/hp8crn9vmd-code/DriveBridge/commit/3b134bca830fb6eda9c143787c3994271297e5cf); [Launcher integrity candidate](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/72b97e5d5ab8c98a160ab32a09323cbc01697baf). Both pin Gradle 9.8.0 ZIP checksum from the official release; separate audit branches retain tested runtime refs. Wrapper JAR verification and unreviewed dependency metadata generation: [CI](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47896200209) (in_progress). No strict verification completion claimed; independent trust review and strict rerun required.
- [Joint baseline CI](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47894596669): completed, failure, Run split and reconnect on API 36. No new release or merge. Next: examine both runs, review metadata, resolve any failures, reconcile verified changes and complete remaining baseline gates.

## EV-011 — Split regression and integrity retry


## DB-P01 regression correction — 2026-12-07

**IN_PROGRESS; acceptance blocked until retest.** Reviewed failed baseline run 47894596669, artifact 16094013246. Restore record valid, both apps available; restore-request followed by host-layout-reservation-rejected, then confirmed edge=2 split=false visible=false; neither app task observed. Source review identified competing dashboard publication invalidating split workspace tickets as the likely race. No crash; no causal proof until retest.

- [Launcher fix](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/d86cc5e1e9b48afbb25cd9288fc3c16ef39f9401): split transaction takes exclusive layout publication ownership; queued dashboard callbacks invalidated, layout changes deferred while splitPending, normal publication resumes after completion/reset. Existing admission, observed geometry, task and saved-record assertions unchanged.
- [Host pin](https://github.com/hp8crn9vmd-code/DriveBridge/commit/014c5f01a7e1b565e5703685c82b0364508a1325); [DB-P01 pinned joint baseline](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47896934261) (in_progress, pending). Paired split/reconnect and catalog resize repeat without weakening acceptance.
- Integrity run 47896200209 verified both official wrapper JAR hashes and inherited Guava Apache-2.0 license from exact Maven Central parent. Dry-run reported build success but metadata nonempty assertion failed, so no dependency metadata accepted. [Integrity retry](https://github.com/hp8crn9vmd-code/DriveBridge/commit/4184778857bf56d954e73f300e56725833aaa8e8) uses actual build/test dependency resolution and disables configuration cache; [DB-P01 integrity candidate](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47896988058) (in_progress, pending). Generated checksums still require independent review and strict rerun.
- No merge or release. Next: inspect paired runtime and checksum generation results; verify the race correction, review supply-chain evidence, complete baseline gates. Runtime widget gesture, corresponding source/notice review and other baseline gaps remain open.

## EV-012 — Standalone widget runtime harness


## DB-P01 widget acceptance harness — 2026-12-07

**IN_PROGRESS.** Added independent real Android UI gesture and persistence test on QA-only branch `qa/db-p01-widget-runtime`, Launcher commit [9662df0deec9cf012ac4d2fac166e0b445602867](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/9662df0deec9cf012ac4d2fac166e0b445602867) (production-source parent d86cc5e1e9b48afbb25cd9288fc3c16ef39f9401). No operational source changes. Six assertions: real drag reorders draft without persistence, width toggle/undo, exact save, reset/cancel preserves saved data, force-stop/relaunch restores layout, reset/save restores defaults. No synthetic preferences or direct model mutation. Screenshots and result JSON are archived. Standalone API 36 UI scope; projected touch and physical vehicle not covered. [Widget runtime CI](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/47897660367) — in_progress, pending.

Existing retests at this check:
- [Run 47896934261](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47896934261): in_progress, pending (Build independent Launcher).
- [Run 47896988058](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47896988058): in_progress, pending (Generate host verification candidate with actual dependency resolution).

Do not claim widget runtime pass or close the phase before actual results. Next: inspect all three runs; investigate failures and preserve exact evidence. No merge, release or competitive superiority claim.

## EV-013 — Verified joint runtime and fingerprint generation


## DB-P01 joint runtime pass and remaining gates — 2026-12-07

**IN_PROGRESS — paired runtime verified for the tested scope.** [Joint run 47896934261](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47896934261) completed SUCCESS on host 014c5f01a7e1b565e5703685c82b0364508a1325 and Launcher d86cc5e1e9b48afbb25cd9288fc3c16ef39f9401. Both builds and unit tasks passed. API 36 split: 36 initial + 35 reconnect stability samples, distinct observed display IDs, both pane ownership verified by authenticated helper, first pane retained after touch, fixture rendered and actual parent touch delivered, observed resume record used, ownership negative controls passed, four visible edge=2 split confirmations and no fallback. Direct framework owner getter remains unavailable; display group isolation not certified. Catalog: 20 stability samples, same task/display, state retained after resize, real parent touch; fixture fractions 0.961736 full, 0.624236 before and 0.486806 after. This proves the corrected pair passes the previously failing scenario, not that all concurrency cases are solved or physical CarLife is certified.

- [Integrity generation 47896988058](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47896988058) SUCCESS. Artifact 16094913349 inspected: host 241 components / 425 SHA-256, Launcher 200 components / 346 SHA-256, one hash per artifact, metadata verification enabled, signature verification disabled. All hashes generated by Gradle, not yet trusted/committed. [Published repository consistency review](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47898888703) in progress; pinned original artifact, shared-coordinate conflict checks, re-fetch digests/bytes, fail on mismatch/unavailable. This is repository consistency, not maintainer signature approval.
- [Widget run 47897660367](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/47897660367) FAILED before any gesture assertion; build passed, preference XML parse error, artifact 16094952058 shows immersive education overlay. [Harness-only correction bac7f8d](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/bac7f8d41b94f9961e745b6e409fe8ee00cee9cc) distinguishes explicit absent file and actual errors and dismisses only the specific Android SystemUI education prompt. [Retry 47898745929](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/47898745929) in progress. No successful gesture claimed.
- Remaining: review checksum consistency results and provenance, strict rerun on final candidate, runtime widget result, remaining license/source/notice reviews and integration of audit changes. No phase closure, code merge or release. Next: inspect both pending workflows and reconcile final candidate without weakening acceptance.

## EV-014 — Verified widget gestures and targeted checksum review


## DB-P01 widget runtime pass and dependency alias review — 2026-12-07

**IN_PROGRESS — standalone widget runtime verified; dependency consistency 480/481 pending final check.** [Widget retry 47898745929](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/47898745929) SUCCESS on QA commit bac7f8d41b94f9961e745b6e409fe8ee00cee9cc, production parent d86cc5e1e9b48afbb25cd9288fc3c16ef39f9401. Six logged VERIFIED assertions: actual drag reordered draft without persisting; width toggle and undo observed; save persisted exact order and width; reset/cancel preserved saved layout; process restart restored exact layout; reset/save restored defaults. Standalone API 36 emulator only; projected CarLife touch, arbitrary/free-form resizing, driving policy, all aspect ratios and native Android widgets not certified.

[Checksum review 47898888703](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47898888703) FAILED the all-match gate: 480 MATCH, 0 MISMATCH, 1 UNAVAILABLE of 481 unique fingerprints (425 host, 346 Launcher, 290 shared). Artifact 16096096034 report inspected: com.flyfishxu:kadb-android:2.1.5:kadb.aar unavailable using literal logical filename; its module descriptor matched. [Targeted alias correction](https://github.com/hp8crn9vmd-code/DriveBridge/commit/5a0967d984dc92f9e6e085397cc3c45cf43597cf) checks the exact already matched module SHA-256, derives same-directory artifact URL from its metadata, hashes actual bytes and combines with prior 480 results only on exact match. Run not yet visible. Does not repeat successful checks, weaken the gate or assert upstream signature trust. Next: review final alias result, reconcile checksums and notices into final candidate, strict build and paired regression. Published releases unchanged; DB-P01 remains open.


Follow-up: [workflow routing correction](https://github.com/hp8crn9vmd-code/DriveBridge/commit/c746ab39d5c4ec0f705aab1b515183cf6f1b858c) uses the existing checksum workflow for the targeted Kadb alias retry. The initial push registered the original full-check workflow only; the follow-up consolidates to one workflow and enables cancellation of redundant in-progress review runs. The new run was not yet visible at the last check. Alias verification remains pending; no 481/481 claim.


## EV-015 — Complete dependency consistency and strict candidate preflight (2026-12-07)

**IN_PROGRESS — checksum consistency gate passed; final strict candidate running.** [Targeted verification 47904867150](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47904867150) and [manual confirmation 47904937317](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47904937317) both SUCCESS. The exact hash-matched Gradle module descriptor identifies internal `com.flyfishxu:kadb:2.1.5` although the Android publication is `kadb-android`. Logical `kadb.aar` maps to `kadb-android-2.1.5.aar`; actual downloaded 268045 bytes match SHA-256 `2a562bf75c64aff848ed4f6daec523248b8b117f0fc1f53935581a1856382862`. Artifact 16098535174: 481 MATCH, 0 MISMATCH, 0 UNAVAILABLE, with exact report-to-XML correspondence (425 host, 346 Launcher, 290 shared). This is published repository consistency, not maintainer signature approval.

[Strict paired candidate 47905255680](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47905255680), host 85691bd2561162abb8bb7123cadcb982f8e5fce9, Launcher 3cda859d65038176aad6747e3aa6dd3013bd307d: source evidence download, exact pinned metadata/report hashes, wrapper integrity and SDK source equality steps completed successfully; Android SDK 37 installation was in progress at inspection. Build, unit tests, packaged notice checks, split/reconnect, catalog and standalone widget runtime results remain pending. Verification metadata is staged in CI only, not yet permanently approved. See [phase issue evidence](https://github.com/hp8crn9vmd-code/DriveBridge/issues/3#issuecomment-7494244307).

[Official scrcpy v4.1 release](https://github.com/Genymobile/scrcpy/releases/tag/v4.1) asset API reports 733706 bytes and SHA-256 `deacb991ed2509715160ffdc7907e47b4160eb30d1566217e9047fd5b8850cae`, matching previous inventory CI measurement and current candidate asset size; the candidate asset Git blob is `5bc5a06a15eac612894ed9d0b9ff9f173baaba39`. This corroborates upstream distribution provenance, not reproducible source correspondence. Remaining source and notice obligations and build transitives remain under review. No new app release, main source merge, or DB-P01 closure.


## EV-016 — Strict build and paired runtime progress (2026-12-07)

[Strict candidate 47905255680](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47905255680), exact host 85691bd2561162abb8bb7123cadcb982f8e5fce9 and Launcher 3cda859d65038176aad6747e3aa6dd3013bd307d: 23 successful steps at inspection. Both strict Gradle build/unit-test steps passed; both packaged notice checks passed (19 host, 4 Launcher); APK fingerprint generation, split/reconnect and catalog resize on API 36 passed. Standalone widget regression is in progress; final archive not yet published. No final run success or per-test measurement claim until the archived evidence is inspected.

Independent source-tree comparison against previously passing host 014c5f01a7e1b565e5703685c82b0364508a1325 and Launcher d86cc5e1e9b48afbb25cd9288fc3c16ef39f9401: 632 host and 74 Launcher blob paths (all main/test/androidTest source paths excluding assets, plus manifests and wrapper JARs) match exactly; neither tree listing truncated. The full compare shows 27 host changed files, all CI/audit docs/license assets/wrapper distribution pin/QA gate; 9 Launcher changed files, all attribution/license assets/wrapper pin/QA harness plus SDK Gradle comments. No application source, manifest, or wrapper JAR change. This is static equivalence, not signed APK equivalence.

Next: inspect final widget result and complete evidence archive; review outstanding source/license obligations, permanent checksum metadata and merge reconciliation. No production release, approval of unverified metadata, or DB-P01 closure.


## EV-017 — Strict candidate archive verified; isolated widget recovery (2026-12-08)

[Run 47905255680](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47905255680) CANCELLED after the 120-minute job limit. Evidence archive [16109405080](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47905255680/artifacts/16109405080): downloaded 2,632,992 bytes, SHA-256 44c869b8a95cf77e3bda3633119bd84614d8b84e3348257b0bc2fc3478582ab4 matches published digest; ZIP CRC check passed (62 files). Exact host 85691bd2561162abb8bb7123cadcb982f8e5fce9 and Launcher 3cda859d65038176aad6747e3aa6dd3013bd307d. Both metadata XMLs and consistency JSON SHA-256 match original pinned artifacts; 481/481 report-to-metadata consistency. Host and Launcher strict build/unit test and packaged notice checks passed. Split initial/reconnect 35+35 stability samples, real parent touch and retained first pane, independent fixture UID and negative controls verified. Four split confirmations. Catalog 20 stability samples, real parent touch, same task/display and retained state. Framework display owner getter unavailable; display-group isolation not certified. Emulator only, no vehicle test. Two unsigned release APK hashes recorded, not APK artifacts or signed releases.

Widget result FAIL, zero verified assertions. Archived failure UI exact SystemUI immersive_cling_title and id/ok button obscured Edit workspace. Job logs show AssertionError at 20:06:16 UTC, emulator kill command at 20:06:16, cancellation at 21:55:33 UTC; shutdown stall after UI test failure, not proof of a production Launcher defect. Original archive remains immutable.

[Recovery commit 405acd7](https://github.com/hp8crn9vmd-code/DriveBridge/commit/405acd7be6b26e9ad057c32aee90ffe295e0fa79) scopes retries to unchanged pinned Launcher source, strict dependency verification using prior exact archived metadata/report, prior SDK platform and wrapper verification. Harness checks exact SystemUI resource IDs in every UI lookup, restricts selectors to Launcher, removes stale dump before each read, preserves six actual UI assertions, bounds runtime and emulator step. CI validates selector against archived failure XML and negative controls before rebuild. [Recovery run 47956096195](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47956096195) queued; rebuilt APK will be separately fingerprinted, no byte-equivalence or runtime success claim yet. No repeat host build or split/catalog run. DB-P01 open; outstanding license/source review and permanent metadata approval remain. DB-P02 preparation remains separate.


## EV-018 — Cold-cache metadata coverage correction (2026-12-08)

[Recovery run 47956096195](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47956096195) FAILED before emulator execution. Archived overlay selector passed. Gradle classpath verification rejected three metadata files absent from the Launcher XML: guava-parent 33.4.0-jre POM and junit-bom 5.10.2 / 5.11.0-M2 module files. The prior host XML and exact 481-entry published consistency report already contain all three matching coordinates. Independently inspected archive 16109405080 (published ZIP SHA-256 and CRC matched) locally:
- guava-parent-33.4.0-jre.pom: 3a499ed34a0d9ee0f1bcc39230021a1cd4e2f7dd0426ab6844f585465d41dcd7 (refetched 21100 bytes).
- junit-bom-5.10.2.module: de23b114b3e4119a8fe6eb17bed5a3852816698bace67071579d6d927ebb080a (published SHA-256).
- junit-bom-5.11.0-M2.module: 86477abcf490d6ca059aa9973cb108d22a506f49d1a5569bb32cc6cbf43c2cce (published SHA-256).

[Correction adf3fec](https://github.com/hp8crn9vmd-code/DriveBridge/commit/adf3fecdf71b5c5d30d9e3b6c208160f080f9afe) only expands staged Launcher coverage with existing host entries; reviewed union remains 481 (425 host, 349 Launcher, 293 shared). Locally executed exact remote scripts (Git blobs ef6c7721b0ef9b093ca6b5b3b9d12071195613bb and 31949e76cb91912780ce59d972b69d1bc4216faa) against actual archived inputs. Extended XML SHA-256 cbdac3e1561a20abe81330b936e21f90c4bf0a504a97dffa38b0c67f1856745f and extended JSON SHA-256 bf1577e286cab4078f64b3350f453139da5de7226da811a16cc0b9b29612c147. Seven checks passed: exact extension with unchanged report entries/summary; reject modified actual hash, unavailable row, duplicate row, wrong shared count, already-extended inputs, disabled metadata verification. These are offline consistency controls, not new publisher trust or build results.

[Retry 47956443403](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47956443403): expanded preflight and archived overlay selector passed; clean Launcher build started with Gradle cache disabled. Final build/widget result pending unless subsequently recorded. No repeat host build or split/catalog. Permanent approval and remaining provenance/license review still open.


## EV-019 — Candidate metadata pinned; hardware acceleration recovery (2026-12-08)

[Recovery run 47956443403](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47956443403) completed FAILURE at emulator boot, after a successful cold-cache strict Launcher build and overlay selector preflight. No widget assertions executed. Emulator 37.4.2.0 rejected -accel off; the isolated workflow omitted the /dev/kvm preparation used by the original paired workflow. Archive 16122241505 downloaded (53241 bytes; SHA-256 21391accda634737768c43bc0314212fe6ef620186b22a61279be3c9527e1bec matches published; CRC pass). Extended XML/report hash pins matched; rebuilt Launcher debug APK SHA-256 81d6199e73396a0ef7d3c9381cd58311e9d9556ba735c91cc47077048e4b9cb7 differs from original; no APK byte-equivalence claim. [Correction 2910b24](https://github.com/hp8crn9vmd-code/DriveBridge/commit/2910b240a95df5d09f003822637aa57c1e4c42fc) requires usable KVM before rebuild, explicitly enables acceleration and saves the debug APK itself to the evidence archive. [Retry 47957704576](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47957704576) KVM preflight passed; strict Launcher rebuild in progress at inspection.

[Metadata pin run 47957562061](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47957562061) SUCCESS: no Gradle execution; final pinned SHA-256 / XML structure / report consistency gate passed. Compared host audit branch against workflow source commit cce0537123859d8a49f9899517ac3cabdda17f30: exactly one additional commit with exactly three new files. Independently checked all three remote Git blobs against local verified bytes: host XML 94619d29ea6ca482243935fa4731ece80c5b195b, Launcher XML 92820a2a39a49e38bd192b3c05d5e363002ded27, report a92df3b3d0664eea0358e8b7fded3957f37f7ef4. [Host candidate branch](https://github.com/hp8crn9vmd-code/DriveBridge/tree/audit/db-p01-metadata-candidate) contains host Gradle XML and audit copies of Launcher XML/report. [Launcher candidate ff91e6b](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/ff91e6ba5413c92a8bf6b86eeb89680269fdc4cc) adds only exact Launcher XML at Gradle path; verified remote blob matches host audit copy. Both are isolated candidate branches, NOT main approval or release. Reviewed unique fingerprints 481, host 425, Launcher 349, shared 293. Remaining widget runtime, candidate/main reconciliation, publisher/source/license review and phase approval open.


## EV-020 — Standalone widget recovery passed (2026-12-08)

[Recovery run 47957704576](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47957704576) SUCCESS, all 20 job steps successful. KVM preflight, exact pinned metadata checks, cold-cache strict Launcher rebuild, and archived overlay selector passed. Logs show actual dismissal of the SystemUI immersive education at 00:55:43 UTC; all six original widget assertions verified and result.json PASS. Exact Launcher source 3cda859d65038176aad6747e3aa6dd3013bd307d, harness/workflow 2910b240a95df5d09f003822637aa57c1e4c42fc. [Artifact 16122266429](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47957704576/artifacts/16122266429): independently downloaded 1,315,800 bytes, SHA-256 2d4dc7dd47402cf8c434c7349d85c88986b54cdb5c7ca77a58832a1fff0e5030 matches published digest, ZIP CRC pass, 17 entries. Actual archived launcher-debug.apk 2,770,957 bytes, SHA-256 cf257591539efa65f1a56fa8c3263fd7e1b081eb3f0632a79cd90b7e6af4b146 matches rebuilt fingerprint. This APK differs from the earlier paired run's Launcher APK; same pinned source, not byte-equivalent. Six verified behaviors: real drag reorders draft without persisting; width toggle/undo; save exact order/width; reset/cancel preserves saved layout; process restart restores layout; reset/save restores defaults. Three screenshots retained. Scope: standalone Launcher UI on clean API 36 emulator, not projected CarLife touch or vehicle. The earlier paired run remains CANCELLED; this independent recovery closes its widget runtime evidence gap, not retroactively changes its result. Outstanding legal/provenance review, main reconciliation and final phase approval remain. No production release or merge.


## EV-021 — Final review branches reconciled without deployment (2026-12-08)

Prepared `integration/db-p01-final-review` in both repositories. Host [554f9091a10cc552dab7c0fa14cfdc4081f0ab1e](https://github.com/hp8crn9vmd-code/DriveBridge/commit/554f9091a10cc552dab7c0fa14cfdc4081f0ab1e) combines main 5453f2976fe2a1e6646c56b370b2b58392b1c09d and metadata candidate 8cefd78eac76c3dfee6a5936606a6a308bcd0169. Compared complete non-truncated Git trees (846 candidate blobs, 847 reconciled blobs): exactly four differing paths. Preserved three newer main files byte-for-byte (checksum review workflow, DB-P02 diagnostics preflight, evidence ledger); deliberately excluded the temporary audit-only metadata pin workflow with contents-write permission. Merge base 17541094e00a27ba9ef6f47bb86d5b8e5676ed93; zero overlapping changed paths between main and candidate. Launcher [888996c0793be66f737dcdff7d99f19b5a7001c7](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/888996c0793be66f737dcdff7d99f19b5a7001c7) retains exact metadata candidate ff91e6ba5413c92a8bf6b86eeb89680269fdc4cc and replaces the old QA-only widget harness with the successful recovery harness (same Git blob d67a8e49e7ede9904467b1986ff97844b4c0b7a8).

Shared SDK main trees: 7/7 identical relative paths and blobs. Compared to strict-tested Host 85691bd2561162abb8bb7123cadcb982f8e5fce9, 12 changed paths, exclusively documentation, QA tools, audit workflows and pinned metadata. Compared to tested Launcher 3cda859d65038176aad6747e3aa6dd3013bd307d, exactly two changed paths (verification metadata and QA harness). No application source, manifest, SDK, Gradle build configuration, or packaged notice changes relative to these tested revisions. This is static evidence, not a new build or byte-equivalent APK claim. Paired emulator evidence 47905255680 and standalone widget evidence 47957704576 retained. No new CI run requested, no main source merge, no signed release.

Outstanding: exact publication/source linkage (including historical AndroidX and Shizuku, Launcher annotations 13.0), remaining build/test transitive provenance/notice review and applicable distribution obligations; final approval and merge reconciliation. Phase stays IN_PROGRESS. DB-P02 remains on independent prep branches. Rollback: leave existing main and release refs untouched; audit candidates remain intact.


## EV-022 — Published POM and inherited license declaration review (2026-12-08)

[Publication inventory run 47959281592](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47959281592) SUCCESS, 6/6 job steps. [Audit-only source 72f7cb9](https://github.com/hp8crn9vmd-code/DriveBridge/commit/72f7cb9eb0465a56387a243b9e8356db97cf22a2), based on final review Host 554f9091a10cc552dab7c0fa14cfdc4081f0ab1e. No Gradle build, dependency change, production merge or release. Local access to Maven Central failed DNS; isolated read-only CI fetched POMs from the same three repository origins as the pinned report. Downloaded [artifact 16122503731](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47959281592/artifacts/16122503731): 475042 bytes, SHA-256 07097fa1a62395f2d7a3b5571c9112e2f714f4ab7451f2fdf8a590ab9b337df4 matches published digest, ZIP CRC pass, 271 entries. Inventory JSON SHA-256 a1636e02f42cace51118adc97bc401a6b49997db99a60e5ebeca754ab9962105.

All 269 unique component coordinates from the 481-fingerprint report have actual fetched POMs and exact declared coordinates. Independently recomputed all 269 raw POM hashes; 211 POMs present in the original reviewed XML match the pinned hashes, zero mismatches. Remaining 58 POMs are additional publication evidence, not newly trusted Gradle entries. 231 components have direct license declarations; all 36 without a direct declaration but with a parent resolve to a declared license by following exact parent coordinates within the downloaded inventory (no missing parent or cycle; 35 chains entirely pinned, one includes additional POM evidence). Two Sonatype oss-parent versions 7 and 9 have no license declaration and packaging=pom; these are metadata-only parent POMs, not evidence of shipped unlicensed binary. Record the lack of declaration rather than assign a license. Thus 267/269 components have direct or inherited declared license evidence; 2 explicit metadata-only gaps. This is not an analysis of complete effective Maven models, binary contents, distribution obligations or final legal approval.

AGP 9.4.1: actual primary Google Maven POM https://dl.google.com/dl/android/maven2/com/android/tools/build/gradle/9.4.1/gradle-9.4.1.pom (9034 bytes, SHA-256 ee7d29e7d41cb389dc65b02518ffa8c806c522ca565510694eb8ee8dad7f938a), Apache-2.0 declaration; SCM https://android.googlesource.com/platform/tools/base. Not in reviewed XML; exact build-source revision remains unproven.

JetBrains annotations 13.0: exact published Maven source archive https://repo.maven.apache.org/maven2/org/jetbrains/annotations/13.0/annotations-13.0-sources.jar, 17566 bytes, SHA-256 42a5e144b8e81d50d6913d1007b695e62e614705268d8cf9f13dbdc478c2c68e; independent source ZIP CRC pass, all 16 Java files contain copyright and Apache-2.0 license URL headers, no standalone LICENSE/NOTICE path in source archive. Pinned binary and POM remain unchanged. Source archive is publication evidence, not proven exact Git revision or reproducible binary correspondence.

Remaining: historical AndroidX/Shizuku source linkage, artifact-specific notices and applicable distribution obligations, exact final branch integration checks and approval. DB-P01 remains open. See the complete raw POM/source archive for per-coordinate declarations and parent evidence. No duplicate application build.


## EV-023 — Exact runtime publications and historical published source archives (2026-12-08)

[Runtime publication inspection 47959747585](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47959747585), audit-only commit f97481b210c83b8103a1aabfdcd75784225803ce. Uses the prior 37-component resolved runtime inventory with both raw inventory JSON hashes pinned, not a new configuration resolution. Read-only CI downloaded all 32 selected JAR/AAR publications, computed actual SHA-256 and inspected ZIPs including nested AAR JARs. 32/32 MATCH_INSPECTED. The local review independently reconciled all 32 reported actual/expected digests with the pinned 481-entry report; raw binaries were not retained in this audit archive, so this is not independent local binary rehashing.

[Artifact 16121439443](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47959747585/artifacts/16121439443) downloaded: 1007998 bytes, SHA-256 6707125c6b46fe4fe5afbfe812d86d6b5fc4d2e0a411b712c817f488a6a39eb4 matches published digest, ZIP CRC passed, 20 entries. Report SHA-256 c9fb968a767821be4b61d8487c76432f4bd82e89a89272b0cefc55f8084c76a7. All archived source JAR and notice hashes independently recomputed and matched.

Published source archives obtained for 12/12 AndroidX and 4/4 Shizuku runtime coordinates. AndroidX: 405 Java/Kotlin/AIDL/native-source files scanned, 404 contain Apache-2.0 URL and copyright headers; the one exception is core 1.7.0 androidx/core/internal/package-info.java (package annotation, no header). Shizuku: 16 source files across four archives, no matching copyright/MIT permission headers in the first 8000 characters; MIT declaration and prior upstream license remain the supporting evidence. Publication archives improve version-specific evidence but do not establish exact Git revision or reproducible binary correspondence.

Notice scan: 5 filename matches in 4 binaries, including one compiled Bouncy Castle LICENSE.class (not a standalone text license); 28 binaries had no matching filename. Absence by this filename scan is not proof of missing legal notices or compliance. AndroidX documentfile 1.1.0 binary and source LICENSE.txt are identical (SHA-256 809fa1ed21450f59827d1e9aec720bbc4b687434fa22283c6cb5dd82a47ab9c0); Git blob e454a52586f29b8ce8a6799163eac1f875e9ac01 equals candidate bundled ANDROIDX-LICENSE.txt. All three Bouncy Castle 1.86 binary META-INF/LICENSE.md files identical (SHA-256 0e01f1549c9022f406392ac2947d32223b7c2e977d21ea2f8c182fdeb4dae5fd); Git blob 1f0172c5b42e09e809d0c43f4c8393fdd1ade4f5 equals candidate bundled BOUNCY-CASTLE-LICENSE.txt. No notice file replacement needed for these two exact matches.

No new build, application change, dependency trust grant, main source merge or release. Remaining: distribution-specific obligations (including GPL corresponding source), complete license/notice review beyond the filename scan, historical source-to-binary linkage where unproven, final review reconciliation and acceptance. Phase remains IN_PROGRESS.


## EV-024 — Candidate distribution source snapshots (2026-12-08)

[Distribution readiness review](https://github.com/hp8crn9vmd-code/DriveBridge/blob/55b4a5d436f355d36465fe4b60099b4af4d1af4f/docs/engineering/DB-P01_DISTRIBUTION_READINESS.md) identifies GPLv3 sections 1, 5, and 6(d) as relevant to corresponding source and network distribution. Host requires SDK, shared companion geometry code and logdiag rules outside android/; Launcher requires profile-sdk. Existing release workflows check signed binaries but do not explicitly check complete corresponding-source bundles. No release workflow or operational source changed.

Initial source snapshot run 47960221177 FAILED at exact archive blob comparison for android/gradlew.bat; no artifact uploaded. [Correction c44f0df](https://github.com/hp8crn9vmd-code/DriveBridge/commit/c44f0df0d33c04dac8b74e429b582e6ab058f653) uses raw Git blob objects instead of git archive (avoids attribute-driven content transformations), preserves regular/executable modes, rejects unexpected tree entries and known secret filenames, checks every archived file against its Git object hash and checks exact path coverage and ZIP CRC. Not a comprehensive secret scanner.

[Retry 47960314290](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47960314290) SUCCESS, 12/12 steps. [Artifact 16123076787](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47960314290/artifacts/16123076787): downloaded 7,042,068 bytes; independently calculated SHA-256 251b04427dc5fba12f5e434aa46848e2abccc7bc8fb138675c8b5788c1f9f0cd matches published digest. Outer ZIP CRC passed. Independently checked all three nested archive hashes, CRC and file counts against manifest:
- Host 554f9091a10cc552dab7c0fa14cfdc4081f0ab1e: 847 exact tracked blobs, 6,692,153 bytes, SHA-256 f4d4cc6d5983e53d93fa643f6d3c68c3a8d83da6e2857fd49bd73c66bdd1e5c1.
- Launcher 888996c0793be66f737dcdff7d99f19b5a7001c7: 117 exact tracked blobs, 209,975 bytes, SHA-256 d2a1342c9f25b562ab0d9bf9710c1bd40fd28dace433c4bdf04d677f51e1ae3d.
- SPAKE2-Java upstream 809ad7aa731f475c07763b1ad2c165ae192dfb5f: 19 exact tracked blobs, 299,624 bytes, SHA-256 ecd82b1b01e7d6de06b43c0764ae98e913db926541a508108531ef5797a9b217.
Total 983 blobs verified by CI, with independently verified archived checksums and file counts. These are source snapshots only, not complete corresponding-source certification. Manifest explicitly disallows release authorization. Remaining: coverage of linked non-system components, artifact-specific notices and applicable installation information, association of final signed binaries with actual source/build flags, and durable availability of source alongside distributed binaries. No new Gradle build, release, main source merge or phase closure.


## EV-025 — All binary-bearing runtime coordinates have published source evidence (2026-12-08)

[Remaining runtime source audit 47960640026](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47960640026) SUCCESS, 7/7 job steps, audit-only commit [8443c5b](https://github.com/hp8crn9vmd-code/DriveBridge/commit/8443c5bfcfa2e8a1aa328b6c2b181068db1c72a6). [Artifact 16121754132](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47960640026/artifacts/16121754132): downloaded 7952456 bytes, independently computed SHA-256 5f5f29d91e42a5542018cabd7bd7e922d2751fcc0471624c9353dd657608d07b equals published digest; ZIP CRC pass, 19 entries. Report SHA-256 5bbf9a11be160b20ebb941e78ed079d21d5f487008caeb88466b7267a1241e64. All 16 additional source JARs have matching hashes, sizes and ZIP CRC; 5756 recognized source files scanned, all extracted notice hashes matched. No source publication unavailable.

Combined independent local reconciliation of EV-022, EV-023 and EV-025 archives: 33 published source archives (16 earlier AndroidX/Shizuku, annotations 13.0, 16 new). Recomputed each source archive hash and CRC; 6193 source files in recorded scans. Exact coordinate set covers 32/32 earlier binary-bearing runtime coordinates, plus AndroidX annotation 1.8.1 metadata coordinate. No claim that 33 separate binaries ship in the APK, and no new final runtime resolution. Five of the 37 earlier runtime coordinates have no corresponding JAR/AAR fingerprint; one of these also has published source evidence. Metadata-only variants/BOMs are not assumed to contain independently shipped code.

Additional GPLv3 source comparison: compared SPAKE2-Java 1.1.1 published source JAR (SHA-256 d4bc25723647f7b357c4115a3caced4f877e64c068ce9b0eef37676dc7645b45) against the exact EV-024 upstream snapshot commit 809ad7aa731f475c07763b1ad2c165ae192dfb5f. All three published Java files matched byte-for-byte, namely HexUtils.java (a9aae8cb96d1a91a75c844babb188ee085d06f17b8cc4524d13cc16654aa9722), Spake2Context.java (652f0307ddd8128df71da1038b58189866ba038e86b3c362a8f7c35d95b82ea3), Spake2Role.java (60e9e0ad5c2052486b94969e4fa6355aadf5698b72db7d96e881116b9d58b848). Snapshot also retains GPL text, build scripts, tests, and wrapper. Source-to-source equality does not establish reproducible source-to-binary equality.

No new build, dependency version/trust change, operational code modification or release. Remaining: complete applicable distribution/notice and installation-information review; source package availability and association with final signed binaries; final branch reconciliation and approval. Source publication availability gap for earlier runtime binaries is resolved; complete corresponding-source certification is not claimed. DB-P01 remains open.


## EV-026 — Consolidated candidate source and license evidence bundle (2026-12-08)

Locally consolidated six previously collected GitHub Actions artifacts (16094531753, 16122503731, 16121439443, 16121754132, 16123076787, 16122266429), verifying each exact SHA-256, unique ZIP paths and CRC before reading. Reconciled the actual 37-coordinate earlier runtime graph with all 32 binary fingerprint records and the pinned 481-entry consistency report; no missing or mismatched binary evidence. Verified 33 published source archive hashes, sizes and CRC, covering all 32 binary-bearing coordinates plus one metadata coordinate. Verified all 269 raw POM hashes and the 211 pinned POM hashes; resolved declared licenses for 37/37 runtime coordinates, including the inherited Guava ListenableFuture declaration. Verified and deduplicated four extracted notice-filename blobs (including the previously identified compiled LICENSE.class, not a separate text license). Checked all three project/upstream source snapshots against their recorded hashes, sizes, CRC and file counts.

Produced local internal review bundle DB-P01-consolidated-source-evidence.zip, 16,559,728 bytes, 319 entries, SHA-256 `fcd0c1e9bf388c8531a28e8f36c6296246110da97d56eb3b0877786746218f79`. Embedded manifest.json SHA-256 `0cadac7b8598d9750defefbf792b58abf064db82cac7e3e204df1a584a0858f4`. Reopened the generated ZIP and checked exact path coverage, CRC and all 319 file hashes against the assembled bytes. Manifest includes per-coordinate binary, source and POM evidence, declared licenses and inheritance chain, original artifact pins and per-file SHA-256. Five coordinates have no separate binary fingerprint in the earlier resolved inventory: androidx.annotation:annotation:1.8.1, com.flyfishxu:kadb:2.1.5, com.squareup.okio:okio:3.18.2, org.jetbrains.kotlinx:kotlinx-coroutines-bom:1.11.0, org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0. No APKs added to the bundle; exact project snapshots are retained unmodified.

This is a consolidated local review deliverable, not a new GitHub Actions artifact, public distribution package or legal approval. The manifest explicitly sets release_authorized=false. The existing separately recorded scrcpy and font upstream provenance is not replaced by this bundle; upstream source snapshots for those assets are not included. Outstanding: final source ref/runtime graph reconciliation, source-to-binary linkage and complete applicable corresponding-source/notice/installation-information obligations, durable distribution access and signed APK association, owner approval. No application changes, additional CI build, main source merge or release.


## EV-027 — Embedded asset upstream source snapshots (2026-12-08)

[Asset source snapshot run 47966563198](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47966563198), audit-only commit f202fa84cea0c0413b1648ddc52763b12d0696c6. Source verification and upload steps passed. Three exact upstream Git trees inspected without building: scrcpy 2926c06c5dc3064ae6d8db706f1a98a37cfcf3f0 (371 blobs), Golos Text d321a70cd12f84603617d4cf5d0e0321c2291dd9 (7779 blobs), JetBrains Mono 6a005ca77d9202aa12fc277aefa8f5bb4eb7f0cd (86 blobs). CI verified raw blob content and mode, full archive path coverage, and CRC for all 8236 tracked files, and pinned license identities.

[Artifact 16124739535](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47966563198/artifacts/16124739535): locally downloaded 9873660 bytes, SHA-256 b68b7d3e2ede6fe263e3ba69bf02afcdb4b48215dcbc810716afca4853c37831 matches published digest; outer ZIP CRC pass. Independently verified three nested archive SHA-256 values, sizes, unique paths, counts and CRC:
- scrcpy 610942 bytes, 371 files, SHA-256 670a3532624fe00140e82e2e7b2a46f62e1b07233124dfb632a053aec2d0958b.
- Golos Text 6251145 bytes, 7779 files, SHA-256 e1d3040ccfcf56c29678f9f8498d9c10a164bfc9bc2ec6f5a77ed0e3eab6683b.
- JetBrains Mono 4321233 bytes, 86 files, SHA-256 bdd5733c78128fe7557c6647abd0b2843b82274d1c9883d864a32a82389d87e9.
Local extracted license Git blob hashes also match bundled candidate license pins (3325e9f36a470805cf20e3088d63669bf2a527b9, 4db2dc99dd31ec2dd9655d3b71565a9959394ab1, 821a3dac22aff15a1f1c9689a1d79c45bb58ca39). This is upstream source availability, not a reproducible asset build or legal approval.

Final-review branch heads unchanged (Host 554f9091a10cc552dab7c0fa14cfdc4081f0ab1e, Launcher 888996c0793be66f737dcdff7d99f19b5a7001c7). Main changes since their earlier main bases confined to host EVIDENCE.md and ROADMAP.md, Launcher ROADMAP.md, as confirmed by exact Git comparisons. No runtime source changes or additional Gradle build. Remaining final branch reconciliation, applicable distribution obligations and approval; no phase closure or release.


## EV-028 — Paired final-review draft pull requests (2026-12-08)

[Host PR #14](https://github.com/hp8crn9vmd-code/DriveBridge/pull/14) and [Launcher PR #6](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/pull/6) created as drafts, not merged. Both REST PR snapshots report mergeable=true, mergeable_state=clean. Exact candidate heads at opening: Host 4e883a0f27b03498b2ffb139a8e2b995d1ae24ea, Launcher 1e6d858ebc8fbfc0858752e2e2a9e9b585553a47. Reconciled latest main bases 1489edf5e8649f99002edd0fcd74d1163bb03fe4 and 10e6b1177c1c45927a26d55a8ba2330bd3bce94e into existing final-review branches: exactly two host documentation paths (EVIDENCE.md and ROADMAP.md) and one Launcher documentation path (ROADMAP.md) changed, exact blob/mode comparison against both main and previous review head passed.

Compared full, non-truncated trees against strict-tested Host 85691bd2561162abb8bb7123cadcb982f8e5fce9 and Launcher 3cda859d65038176aad6747e3aa6dd3013bd307d. Host 834 unchanged blobs/modes, 13 differences (docs/QA/audit workflows/metadata); Launcher 114 unchanged, three differences (roadmap, metadata, successful QA harness). Exact shared SDK main relative paths, blobs and modes 7/7. No operational source, manifest or build configuration difference. Static comparison, not newly built or signed APK proof. Earlier paired run was cancelled; its successful subtests and independently successful widget recovery remain separately recorded.

Draft PRs document exact evidence, scope, limitations, acceptance and rollback. No release or final distribution approval, no phase closure; no new Gradle build explicitly requested (normal PR CI may trigger). Remaining: final applicable distribution and notice review, source availability with distributed binaries, explicit acceptance and paired integration. No road/Android 12 or source-to-binary reproducibility claim.


## EV-029 — Final candidate runtime coordinate reconciliation (2026-12-08)

[Run 47967269398](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47967269398) SUCCESS, 19/19 job steps, audit workflow commit 6ae5cbb1c8762f063971e6b5a7083c3fac682bd5. Exact checked-out final-review Host 4e883a0f27b03498b2ffb139a8e2b995d1ae24ea and Launcher 1e6d858ebc8fbfc0858752e2e2a9e9b585553a47. Pinned metadata gate, wrapper SHA-256, distribution pin and shared SDK diff passed. JDK 21, compile platform platforms;android-37.0, clean-cache strict Gradle runtime graph resolution; no APK assembly, signing or emulator execution.

Downloaded [artifact 16125234329](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47967269398/artifacts/16125234329), 9736 bytes, independently calculated SHA-256 e7802370f70d5ca272989cce660b4aac5add183ee054499a7104475b82cbd275 matches published digest; ZIP CRC pass, seven entries. Independently loaded both exact earlier license-report.json files from artifact 16094531753, validated their pinned hashes, compared coordinate sets to the new host.json/launcher.json and checked unresolved arrays: Host 35/35, Launcher 2/2, zero added, removed, duplicate or unresolved coordinates. Prior runtime source/publication evidence therefore covers the selected external coordinate sets of both final-review refs. This does not demonstrate equality of packaged DEX, artifact transforms, source-to-binary reproducibility or a final signed release.

Draft PR #14/#6 remain unmerged. Branch protection inspection returned GitHub 403 (integration permission); no assertion that protection is enabled or disabled. No newly requested PR build. Original DB-P01 baseline acceptance and DB-P14 signed distribution gates remain distinct; unresolved applicable distribution review and explicit acceptance are not silently waived. No release or operational main merge.


## EV-030 — DB-P02 first integrated Android build and evidence-path recovery (2026-12-08)

[Run 47971381562](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47971381562), exact integrated candidate c9a6b7a5d9d36fe9f27a49911476986a6975984c. All 62 diagnostic/QA changes from b6328fd, both benchmark contracts, and latest EV-029 ledger integrated over final-review host 4e883a0; zero overlap with common strict baseline. Metadata gate 481 pinned entries and wrapper checks passed. Gradle strict command compiled debug application, fixture and instrumentation APK, executed app and SDK JVM unit tasks; BUILD SUCCESSFUL 2m23s, 133/133 actionable tasks executed. Whole CI conclusion FAILURE because post-build Python report check incorrectly looked under android/desktop-panel-sdk; settings.gradle.kts maps it to sdk/desktop-panel-v1. SDK task succeeded in log but its XML was not archived; no exact SDK test total claimed yet.

Downloaded artifact 16128662038, 9,989,001 bytes, SHA-256 483b033df025e799aed5a7a0f4efca49bfad8e9c1cb0d98e118db9273397a6e3 matches published digest; 193 unique ZIP entries, CRC pass. Independently parsed 183 app JUnit XML reports: 1461 declared, 1433 passed, 28 skipped, 0 failures/errors; DesktopInputDiagnosticsTest 10/10, ResourceObservationTest 7/7, ResourceSamplingLoopTest 6/6. Three actual APKs passed nested ZIP CRC and manifest presence:
- app-debug.apk 20,213,580 bytes SHA-256 a24971bb9db05abe20e05a6b07fd18fe09777b103fe2aa5c8c2e9c343779c300.
- app-debug-androidTest.apk 795,034 bytes SHA-256 733ccbd110276f4bf4829b1c3488a5e1383ae59956c1bbb38ec56afddce47b2e.
- launcher-qa-fixture-debug.apk 2,710,846 bytes SHA-256 fc6de5403a573193f99d4e7e40ed698cdc9b5ae0260c80eda378c6da8aa51df0.

Corrected the SDK report and archive paths on isolated recovery branch audit/db-p02-sdk-evidence-recovery at 2dd2c37a77c9b8c0d9e9e00f873a44b770c5564c; recovery workflow reruns only the SDK test task, uses pinned existing APKs and app reports, no duplicate full app build. No runtime source changes, signed release, main merge, emulator execution, device measurement or DB-P02 acceptance. Existing compiler/deprecation warnings and 28 skipped tests remain to review.
