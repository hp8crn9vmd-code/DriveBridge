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


## EV-031 — SDK evidence recovered; skipped-test scope isolated (2026-12-08)

[Run 47972080491](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47972080491), commit 2dd2c37a77c9b8c0d9e9e00f873a44b770c5564c, SUCCESS 14/14 steps. Compared exact Git revisions against original integration candidate c9a6b7a: only two audit workflow paths changed, no source/test/metadata change. SDK-only strict rerun; pinned original three APKs and app reports preserved. Independently downloaded artifact 16127414434, 7092 bytes, SHA-256 912f7221d42b5ed7db04edb40fccbefcdc55582da4c7c637dc67beac5e1fab13, 10 ZIP entries, CRC pass. Five SDK XML reports independently read: CatalogWorkspaceSessionTest 2, EdgeWorkspaceSessionTest 3, ProfileSessionTest 7, SplitProfileSessionTest 2, WorkspaceBoundsTest 4; 18/18 passed, zero skipped/failure/error. Combined original app and recovered SDK reports: 1479 declared, 1451 passed, 28 skipped, zero failures/errors. Original integration run's CI conclusion remains failure due report path, despite successful Gradle task execution; recovery success is separate.

Reviewed exact skipped test case elements of original artifact 16128662038: 27 AA certificate fixture assumptions (AaBridgeIntegrationTest 3, AaConnectorLoopTest 3, AaServerCheckTest 3, AapSessionTest 9, AapTlsTest 8, BridgeGraceIntegrationTest 1); one DriveDeckPreparationTest published-companion reconstruction test missing tools/.companion-ci directory. No claim that skipped cases passed. Existing synthetic reconstruction cases are separate from published companion proof.

Created isolated test-only branch audit/db-p02-synthetic-tls-tests, commit 4f9c7660a0494bef409797904b9babe7ae8d0946; compared exact changes: AapTlsTest.kt fixture opener and one read-only workflow. Explicit DB_TEST_TLS_FIXTURES mode generates temporary self-signed RSA fixtures outside repository, permits only four test paths, fails if opted-in fixtures are missing; default original fixture behavior unchanged. No production asset, vendor key, trust/authentication policy, companion APK or signing change. Ephemeral test keys excluded from artifact and cleaned up. [Run 47972568742](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47972568742) in progress when inspected; six existing local test classes targeted. Synthetic results cannot establish actual vendor certificate parsing quirks, production authentication, or hardware compatibility. Original 27 fixture-dependent cases remain unverified in their original credential context; published companion case unresolved. No release or main source merge.


## EV-032 — Synthetic TLS regression and pinned-APK runtime replay (2026-12-08)

[Run 47972568742](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47972568742), commit 4f9c7660a0494bef409797904b9babe7ae8d0946: SUCCESS, all 14 job steps. Downloaded artifact 16129145863: 8029 bytes, SHA-256 8f8450ff50d0bd40ed61dc9c40dbe6b7792c2c38c56210fa2945d848e1ab2ed9 equals published digest; 9 ZIP entries, CRC pass, six XML test reports, 42 passed, zero skipped/failures/errors. Independently compared exact (classname,testcase name) sets with original artifact 16128662038: all 42 match, including the 27 previously skipped fixture-dependent cases and 15 repeated passed cases. AaBridgeIntegrationTest 3, AaConnectorLoopTest 3, AaServerCheckTest 18, AapSessionTest 9, AapTlsTest 8, BridgeGraceIntegrationTest 1. TLS self-test logs confirm both synthetic sets complete TLS 1.2 ECDHE_RSA AES-256-GCM and automatic TLS 1.3 AES-256-GCM, plus bidirectional test exchange. These are local self-signed test fixtures and JSSE mechanics; not vendor credential interoperability, production authentication or real vehicle compatibility. No fixture private keys in the nine archive entries. Original combined app/SDK evidence remains 1451 passed, 28 skipped of 1479. The 27 additionally covered synthetic cases are separately scoped; do not count the 15 repeated cases again or mark original vendor-context skips passed. One published companion fixture case remains unresolved.

[Runtime replay 47973933559](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47973933559), isolated audit/db-p02-runtime-replay commit ae53924613c83f2c860a996a0da34da18d8fe8b0, in progress at inspection. No new Gradle build: exact original c9a6b7a app/test/fixture APKs from run 47971381562 plus existing Launcher 3cda859 artifact 16122266429 (locally confirmed archive SHA-256 2d4dc7dd47402cf8c434c7349d85c88986b54cdb5c7ca77a58832a1fff0e5030, CRC pass, launcher APK SHA-256 cf257591539efa65f1a56fa8c3263fd7e1b081eb3f0632a79cd90b7e6af4b146). Workflow verifies all four APK digests and provenance files before installation, KVM preflight, existing API36 split/reconnect assertions and diagnostic marker presence inventory. The independently built Launcher is an earlier tested revision, not a new candidate build; no assumption that separate debug signers interoperate until test evidence. This is a regression replay of the existing fixture, not device/CarLife receiver benchmark or proof of all telemetry paths. No release, production signing, phase acceptance or operational main merge.


## EV-033 — Published companion fixture recovery prepared (2026-12-08)

At inspection of [runtime replay 47973933559](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47973933559), six initial job steps completed successfully, including all four pinned APK hashes and KVM preflight. Split/reconnect replay was in progress; no evidence artifact yet and no functional pass claimed.

Reviewed the exact remaining skipped test, publishedPatchReconstructsExactCompanionWhenFixturesPresent, on c9a6b7a5d9d36fe9f27a49911476986a6975984c. It requires tools/.companion-ci/source.apk and signature-patch.json. GitHub release asset metadata for [original v0.6.13](https://github.com/SadykovIV/headswap_desk/releases/tag/v0.6.13) and [existing component-drivedeck-334](https://github.com/hp8crn9vmd-code/DriveBridge/releases/tag/component-drivedeck-334) exactly matches both pinned input SHA-256 values and sizes (875854 and 89976 bytes). Metadata equality is not independent verification of downloaded bytes.

Created isolated branch audit/db-p02-published-companion at [59651ac](https://github.com/hp8crn9vmd-code/DriveBridge/commit/59651ac2f9239f24cc1bec86fa03d9963278791b), based on c9a6b7a with only a new read-only audit workflow. It downloads existing public fixtures with strict size and hash gates, reruns only DriveDeckPreparationTest under strict dependency verification, requires all four named cases with zero skips, checks exact output hash and ZIP integrity, and verifies the existing output APK signature. No signing or new patch generation, no APK publication; fixture binaries removed before evidence upload. Workflow run not yet visible when inspected. No test pass claimed until CI and artifact review. This is legacy companion reconstruction, not independent Launcher runtime parity or vehicle compatibility. DB-P02 remains open; no operational source, production authentication, or release changes.


## EV-034 — Pinned APK split/reconnect replay passed; diagnostic coverage remains partial (2026-12-08)

[Runtime replay 47973933559](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47973933559), exact audit commit ae53924613c83f2c860a996a0da34da18d8fe8b0: completed SUCCESS, all 11 reported job steps successful including Complete job. Reviewed actual job 147166567894 logs. All four pinned APKs verified; API36 emulator; 35 initial and 36 reconnect stability samples, distinct observed display IDs (Launcher/Settings/fixture initial 4/5/6, reconnect 8/9/10), authenticated helper, child and parent ownership, independent fixture UID, real parent touch, first pane retained, continuous split, rendered fixture, negative controls and observed-record reconnect all verified. Direct framework ownership getter unavailable; group isolation not certified. No fallback in captured workspace log. Marker inventory reported exactly four dashboard_task_placement events, log present; no evidence of other marker scopes or metric correctness. Two optional PNG magic-header checks raised AssertionError; capture_evidence deliberately discards invalid images and returns success, so visual evidence completeness is not established. This is not an instrumentation assertion failure. [Artifact 16128483601](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47973933559/artifacts/16128483601), 1353765 bytes, published SHA-256 f3b1ee30a089cf2307fb5aa0ac295673629e838775881ecdb92769fbbb0d9747; metadata and logs reviewed, archive bytes not independently verified in this inspection.

[Published companion recovery 47974334795](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47974334795), audit-only 59651ac: first six steps succeeded, including actual downloaded fixture size and hash gates; SDK installation in progress at inspection. No reconstruction or signature pass yet. Next: inspect companion report, diagnose optional image capture and verify diagnostic scope coverage and repeatable paired HSD benchmark; no physical link claim, no main operational merge or release. DB-P02 remains IN_PROGRESS.


## EV-035 — Published companion recovery and independent runtime archive review (2026-12-08)

[Run 47974334795](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47974334795), exact audit commit 59651ac2f9239f24cc1bec86fa03d9963278791b, SUCCESS all 16 reported steps. Downloaded artifact 16129433789 (13471 bytes); independently computed SHA-256 19536e788b7b133def12c21f60a6aa71e48394ff8ead09cbbc139b93c4697e99 matches published digest, nine unique ZIP entries, CRC pass. Independently parsed original test XML: four named tests passed, zero skips/failures/errors, including publishedPatchReconstructsExactCompanionWhenFixturesPresent. Actual pinned inputs passed size/hash checks; output 879950 bytes, SHA-256 7dd473a02eba308c9ba6476b51a0af31206f8bcf08adb8034d309d0af545aba7, ZIP integrity passed in CI, apksigner v2 and v3 verified, one signer, certificate SHA-256 8868f62e6b5a9a6de7702a512c014fb9a0678773770d868f59f097346259db27. No APK output published; no new signing. This resolves the previously skipped published reconstruction case, not production companion installation/runtime or independent Launcher parity. Original 1479-test report remains 1451 passed/28 skipped; separate 27 synthetic TLS cases and one actual companion case now cover the 28 skipped test identities in their stated contexts. Do not rewrite original results or double-count repeated tests; vendor production credentials not verified.

Independently downloaded runtime artifact 16128483601 (1353765 bytes), SHA-256 f3b1ee30a089cf2307fb5aa0ac295673629e838775881ecdb92769fbbb0d9747 matches published digest, 26 unique entries, CRC pass. Both initial.png and reconnect.png exist and decode as valid 1280x720 PNGs (Pillow verify). No failure PNGs present; previous two optional capture errors are consistent with absence of failure screenshots on a passing run, not lost success images. Empty crash.txt. Actual instrumentation report confirms EV-034 results. Full log independent scan found exactly four DB v1 events, all APP/dashboard_task_placement, SUBMITTED_CONFIRMED/FOREGROUND, submissionToObservationMs 74, 88, 24, 99 (mean 71.25 ms, min 24, max 99; no p95 claim, n=4). This measures submission to task observation, not app launch-to-first-frame or touch latency. No resource/session/video/audio event observed; local probe bypasses real BridgeService/transport, so unavailable metrics are not zero and no HSD comparison is valid. DB-P02 still open, no release or operational main merge.


## EV-036 — Runtime evidence collection gate (2026-12-08)

Isolated QA-only branch audit/db-p02-runtime-evidence-gate, based on ae53924613c83f2c860a996a0da34da18d8fe8b0, [head 44fac3d](https://github.com/hp8crn9vmd-code/DriveBridge/commit/44fac3d2355f5d2be5c5a0031c726751446a4ea6). Capture helper checks existence before reading optional failure-only files, distinguishes read/invalid PNG errors without Python assertion tracebacks, and requires valid PNG headers for both successful scenes before returning success. Cleanup preserves already captured successful images; optional failure evidence remains best effort. Workflow retains all previous functional gates and exact four APK hashes, broadens marker inventory to all uppercase DB v1 categories including RESOURCE, and uses no new APK build. [Run 47975793108](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47975793108) status in_progress. No claim of new runtime pass, full PNG decode validation by the workflow, or real transport/resource measurements. EV-035 independently verified full images in prior archive. Next: verify new replay, develop a real transport/BridgeService measurement scenario and comparable HSD baseline; do not treat local task observation as touch/first-frame latency. No production source, main operational merge or release.


## EV-037 — Evidence gate passed; repeated task placement variability (2026-12-08)

[Run 47975793108](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47975793108), audit 44fac3d2355f5d2be5c5a0031c726751446a4ea6, SUCCESS 11/11 reported job steps. Downloaded artifact 16131190086 (1464761 bytes), independently computed SHA-256 2142ef50a16fb42c0a60dfa5b98116199098f3d8815c30540e59e6655f1df86b matches published digest, 26 unique entries, ZIP CRC pass, both required 1280x720 PNGs independently verified with Pillow. Crash log empty. Six missing optional failure-only captures reported unavailable without prior PNG AssertionError. Exact pinned APKs 4/4 and all original functional assertions passed; 35 initial + 34 reconnect samples (69), no fallback, authenticated ownership and actual parent touch verified. Across EV-034 and this run 140 stability samples; not 140 independent reconnect trials. Direct framework owner getter and group isolation remain unavailable/not certified.

Independent full log scan: four APP/dashboard_task_placement events, all SUBMITTED_CONFIRMED/FOREGROUND, submissionToObservationMs 327, 662, 57, 240, mean 321.5, min 57, max 662. Prior EV-035 74,88,24,99 ms mean 71.25; both use the same four APKs, distinct uncontrolled CI emulator instances, different audit capture harness. 4.5123x mean variation is descriptive only, n=4 per run; no matched load, p95, causal attribution, app first-frame latency or HSD comparison. Other DB v1 marker categories not observed. This is a functional replay, not controlled comparative benchmark.

## EV-038 — External resource observation prepared (2026-12-08)

Created isolated QA branch audit/db-p02-resource-observation at [14f4594](https://github.com/hp8crn9vmd-code/DriveBridge/commit/14f459416b22cb112cbeadba63208e5e72a192c4), based on 44fac3d, two QA-only files changed. Python observer samples only host and Launcher processes during existing pinned-APK local split/reconnect fixture; reads explicit PSS/RSS KiB totals using dumpsys meminfo, checks same PID before/after, attempts /proc stat CPU tick deltas only when CLK_TCK and stable process start time are observed, records unavailable as null with typed status; elapsed, collection duration and actual CPU window recorded. Five-second delay between collection rounds (not guaranteed fixed-rate sampling); six parser assertions are required before emulator launch. The functional script remains unchanged; resource observation gate also requires at least one actual PSS reading for each process. No APK build or new production instrumentation. [Run 47976568144](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47976568144) in_progress. External observer adds unmeasured overhead and is not the BridgeService resource telemetry test or comparable HSD benchmark. No runtime resource results claimed until CI and evidence inspection. Next: verify observer results, measure overhead and establish matched repeated workloads and actual transport telemetry separately. DB-P02 open; no release or operational main merge.


## EV-039 — External process resource observations passed (2026-12-08)

[Run 47976568144](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47976568144), audit 14f459416b22cb112cbeadba63208e5e72a192c4, SUCCESS 11/11 reported job steps. Downloaded artifact 16130811304 (1503043 bytes), independently computed SHA-256 14ed01591b6c2c073fd94777f92c8c4950357bbadad06ff630a3cf9d7c387327 matches published digest; 27 unique ZIP entries, CRC pass, both 1280x720 PNGs verified with Pillow, crash.txt empty. Six parser assertions and existing pinned APK split/reconnect gates passed, 33 initial +34 reconnect stability samples. Across EV-034, EV-037 and this run: 207 stability samples, not independent reconnect trials.

Independently parsed resource-observations.json: 34 rows, 17 per slot. Host: 12 PSS/RSS readings, 11 CPU deltas, four process unavailable and one process changed. Launcher: 10 PSS/RSS readings, eight CPU deltas, seven process unavailable. CLK_TCK=100. Missing values excluded, never zero-filled. Host PSS KiB min/mean/median/max 33691/61035.33/64670.5/81109, RSS 141408/168586.33/161938/219640; CPU percent of one core 2.592/8.0909/6.01/23.327 (unweighted sample mean). Launcher PSS 32953/52064.6/37358/120278, RSS 129948/163762/139756/266016; CPU 0.359/1.953875/0.58/9.394. CPU sample windows host 5786–8485 ms, Launcher 5248–9474 ms. Host collection duration median 1121 ms, max 3751 ms; Launcher median 283 ms, max 1854 ms (all 17 attempted rows each). Collection duration is not measured application overhead; observer adds uncontrolled load. Launcher first measured samples after initial/restart 120278 and 107379 KiB PSS, subsequent readings 32953–39260 KiB. Mixed lifecycle observations, not steady-state means or a leak test. No whole-device, GPU, energy, per-app or real transport measurement.

Four APP/dashboard_task_placement timings 116,315,317,427 ms (mean 293.75), no other DB v1 categories. Cannot compare three uncontrolled emulator runs to attribute overhead or superiority. Historical HSD exit-only memory is incomparable. Next: isolate repeatable phase-aligned observations and a bounded monitor overhead control, then actual transport measurement. No release or main operational merge; DB-P02 open.


## EV-040 — Preliminary same-runner observer control pair prepared (2026-12-08)

QA-only branch audit/db-p02-observer-overhead, based on 14f4594, head [10445c6](https://github.com/hp8crn9vmd-code/DriveBridge/commit/10445c6928a8ccb9815804749cc1d43351f055e8). Two QA files changed. Same GitHub runner, two fresh API36 emulator instances (forced recreation and wipe-data), identical emulator options and four pinned APKs; control first, resource observer second. Existing functional assertions retained. Each trial keeps separate archive paths, exit status, script wall time, runner load before/after, observed placement timings and resource report presence. Comparison requires both trials pass and distinguishes missing measurements. No APK build. [Run 47978682493](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47978682493) in_progress. One ordered pair only: order and transient load confounding remain, script elapsed includes setup and evidence collection, no app-latency or causal overhead claim. A repeated balanced experiment is required for overhead estimation; not HSD comparison, real transport telemetry or phase acceptance. No production changes, main operational merge or release.


## EV-041 — Passive debug transport service telemetry test prepared (2026-12-08)

Reviewed c9a6b7a: the existing debug-only TCP transport uses BridgeService and actual CarLifeSession/ResourceSessionMonitor; the local split fixture bypasses them. DriveBridge-Emulator main contains only README.md; a full receiver implementation is not available there. Created isolated QA branch audit/db-p02-local-transport, [97984ae](https://github.com/hp8crn9vmd-code/DriveBridge/commit/97984ae251fd20ce2d6c5c9706ed996389bbcb5a), based on 14f4594. Existing pinned app APK, disposable API36 emulator, host-local TCP peer and adb reverse, no peer protocol/authentication messages or payload export. Uses normal activity launch and attempts service start under the debuggable application's own UID; non-exported manifest, production access controls and APK unchanged. If activation/start is refused, test must fail rather than bypass it. Requires actual TCP acceptance, service assignment TCP_DEBUG, two numeric PSS observations during passive hold, terminal transport-start marker after peer close, and zero accepted protocol/first nonempty video writes. Report only typed numeric/enum diagnostic lines and scoped status, clean up reverse mapping and app process. [Run 47979039867](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47979039867) in_progress. No pass claimed yet; this is passive local TCP lifecycle only, not a complete HU, USB AOA, production authentication, media performance or comparison. Observer control pair 47978682493 still executing first replay at inspection; no comparative result. No operational source change, new build, release or phase acceptance.


## EV-042 — Preliminary same-runner observer control pair completed (2026-12-08)

[Run 47978682493](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47978682493), audit 10445c6928a8ccb9815804749cc1d43351f055e8, SUCCESS 12/12 reported steps. Downloaded artifact 16132200432 (2847774 bytes), independently computed SHA-256 e69105277c442543b4ee8b688e04de71b4b224b8f7f1917c9396d2a7d8fd828e matches published digest; 50 unique entries, ZIP CRC pass, four 1280x720 PNGs verified independently with Pillow, both crash logs empty. Same runner, sequential fresh API36 AVDs; both existing split/reconnect checks passed, 35+36 and 36+35 stability samples, 142 total (349 cumulative across five replay sessions counted as runs, not independent reconnects). Exact four APKs reused.

Independently reconciled placement samples with both raw lab logcat files: control 92,153,252,83 ms (mean 145); observed 82,398,87,349 ms (mean 229), difference +84 ms (+57.93%). Script wall times 85746.151008 and 90807.876877 ms, +5061.725869 ms (+5.90%). Runner one-minute load before/after control 1.9048/3.5244, observed 3.0010/4.5425. Fixed control-first order, distinct fresh emulators, differing load, n=1 pair and n=4 placements per arm; neither difference is causal observer overhead or app latency. Observed arm resource report independently parsed: 30 attempted rows; host 11 PSS/RSS, 10 CPU deltas, Launcher 10 PSS/RSS, 8 CPU deltas. Mean PSS host 65124.6364 KiB, Launcher 49484.3 KiB; unweighted mean CPU % of one core 7.2739/2.285625. Mixed lifecycle, not steady state; no resource observations in control by design. Reverse order and additional matched trials needed; no HSD comparison or release claim.

## EV-043 — Passive TCP service invocation failure isolated (2026-12-08)

[Run 47979039867](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47979039867), audit 97984ae, FAILURE in actual-service step; staging and KVM preflight passed. Downloaded artifact 16130009967 (1804 bytes), independently computed SHA-256 b0b8783e09bb3425059b81c0d7f65f15af08bb4e4791abc0ee87f567e2e067a5 matches published digest, six unique entries, CRC pass. Android API36, start command exit 255, SecurityException from ActivityManager UserController: default user -2 requested by am while invoking from app UID; cross-user permission denied. No accepted socket, assignment, resource samples or terminal marker; no protocol/authentication result. Corrected QA invocation to verify disposable current user 0 and explicitly pass --user 0, preserving non-exported service and all production permissions. [Audit head e8ebd23](https://github.com/hp8crn9vmd-code/DriveBridge/commit/e8ebd23afac2be94d3f51f3182e2bfe9171a6797), two QA-only changes since failed run; [Run 47980544272](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47980544272) in_progress. Further platform refusal remains possible and must be recorded, not bypassed. No APK rebuild, main operational merge, production change or release. DB-P02 open.


## EV-044 — Reverse-order observer control pair prepared (2026-12-08)

Previous EV-042 pair had fixed control-first order and increased runner load in the observed arm. Created isolated QA branch audit/db-p02-observer-reverse from 10445c6, [head a60209e](https://github.com/hp8crn9vmd-code/DriveBridge/commit/a60209e4b2cf30fa3c346f00c507b5c596654f40), two QA-only files changed. Reuses the exact four pinned APKs, same runner within the pair, two fresh API36 AVDs with identical configuration, and unchanged split/reconnect gates. Observer runs first, control second; comparison records actual start order from monotonic timestamps rather than a hard-coded label. [Run 47980804766](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47980804766) in_progress. Two opposite-order pairs on distinct runners, once completed, remain exploratory; load and emulator scheduling are not controlled, no statistical or causal overhead claim. Passive TCP owner-user retry 47980544272 still in progress at inspection; no transport result or additional stability samples claimed. No APK rebuild, operational source changes, main merge, release or phase acceptance.


## EV-045 — Passive actual-service TCP lifecycle verified (2026-12-08)

[Run 47980544272](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47980544272), e8ebd23afac2be94d3f51f3182e2bfe9171a6797, SUCCESS 10/10 steps. Downloaded artifact 16131268739 (2488 bytes), independent SHA-256 2d1c181750b35474df766c14ce8e759d3481ea34c410b06f970ee0270e1423d5 matches published digest; six unique entries, ZIP CRC pass. Actual app-owned service invocation with explicit user 0 succeeded; TCP accepted, assignment ordinal 1 TCP_DEBUG, terminal observed. Transport-start invocation offset 7 ms from session milestone clock start, terminal elapsed 23692 ms, invalid clock samples 0. Two internal host process resource readings PSS 69691/52445 KiB, RSS 200300/161788 KiB, probe duration 41043584/14329334 ns, CPU first unavailable then 1.07% of one core over 15015 ms. Four periodic milestone snapshots and one terminal, four video queue snapshots with rateStatus UNAVAILABLE and empty backlog, four PCM timeline snapshots with no submissions, 15 audio lane snapshots with zero packets/payload; no observed media throughput, decoded picture, audio playback or synchronization. Peer received zero bytes, no protocol or auth messages. These are actual idle debug transport observations, not USB or HSD comparison. EV-043 failure resolved for this test only; no APK rebuild or production permissions changed.

## EV-046 — Pre-auth version exchange regression prepared (2026-12-08)

Isolated QA branch audit/db-p02-protocol-greeting at [b9a96c5](https://github.com/hp8crn9vmd-code/DriveBridge/commit/b9a96c57ab4f9c6737da2673046a31014cf0b0a7), based on e8ebd23. Uses existing pinned APKs and owner-user debug TCP invocation. Sends malformed version (missing minor), valid version 2.0, repeated 2.0 and conflicting 2.1; checks framed version match, foreground, optional screen-on and MD_INFO response command types; requires accepted=1, repeated=1, rejected=2 and no auth-result or first nonempty video writes in terminal marker. No response body or device identity retained, no authentication messages, credentials or production modifications. [Run 47981091091](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47981091091) queued at inspection, no pass claimed. Reverse-order observer pair 47980804766 still in progress. Not a complete handshake, receiver, physical USB or media test. DB-P02 open; no release or main operational merge.


## EV-047 — Actual pre-auth version negotiation passed (2026-12-08)

[Run 47981091091](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47981091091), b9a96c57ab4f9c6737da2673046a31014cf0b0a7, SUCCESS 10/10 steps. Downloaded artifact 16133410346 (2373 bytes), independent SHA-256 75f33d3ed88cbb9cfacedd61308a1f502ad7511f4ccd7fcd2441413a51c24af2 matches published digest; six unique ZIP entries, CRC pass. Actual TCP acceptance, service assignment and terminal marker observed. Valid initial and repeated greeting reply types both 0x10002/0x1001b/0x10018/0x10004; match status body validated by the test. Terminal marker elapsedMs=5702, transport start offset=105 ms, first reject=202 ms, accepted=227 ms, repeated=403 ms, counts accepted=1 repeated=1 rejected=2, invalidClockSamples=0. Offsets are session-relative, not round-trip latencies. One internal PSS/RSS reading 66408/197540 KiB, CPU unavailable, probe duration 178594947 ns. No auth results or video start/nonempty video writes; zero audio packets during this short pre-auth session, no measured media quality. Not complete authentication, USB or HSD benchmark. No raw device identity payload persisted.

## EV-048 — Pinned media component runtime probes prepared (2026-12-08)

Isolated QA branch audit/db-p02-media-runtime at [e4e5a4b](https://github.com/hp8crn9vmd-code/DriveBridge/commit/e4e5a4baf5c7c5db27f62115b7b6ff8637f87882), based on e8ebd23. Existing API36 instrumentation APK and app APK, unchanged hashes, KVM emulator. Runs existing surface-timing (real EGL/GL relay/MediaCodec and VD source clock), audio (separate UID synthetic tones, alarm excluded, media/navigation/assistant capture), and av-playout (synthetic flashes/PCM pulses through actual multiplexed StreamTransport writer and software AVC decoder, six markers per arm). Requires instrumentation success and expected report fields for each; preserves failed probe logs and continues remaining probes. No new build or production changes. [Run 47981373087](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47981373087) queued at inspection. No new pass claimed. Existing av-playout fixture uses synthetic delay and independent calibration; not physical display/speaker or live authenticated session. Reverse-order observer pair 47980804766 first arm passed, second pending at inspection. DB-P02 remains open.


## EV-049 — Reverse-order observer control pair completed (2026-12-08)

[Run 47980804766](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47980804766), audit a60209e4b2cf30fa3c346f00c507b5c596654f40, SUCCESS 12/12 reported steps. Downloaded artifact 16132376948 (3020119 bytes), independently computed SHA-256 b4acf7f4d315dc7b83ceff4b2d626c605588112cae73159e2e47f8ddce022c3c matches published digest, 50 entries, ZIP CRC pass, four 1280x720 PNGs independently verified with Pillow, both crash logs empty. Both arms passed, 35+35 stability samples each, 140 additional (489 cumulative; not independent reconnect trials). Actual monotonic order observed then control. Control placement 193,485,94,154 ms (mean 231.5); observed 262,452,28,200 ms (mean 235.5); delta +4 ms (+1.73%). Wall time control 87224.848138 ms, observed 89872.698982 ms; delta +2647.850844 ms (+3.04%). Prior EV-042 delta +84 ms and +5061.725869 ms (+57.93% and +5.90%). Two opposite-order pairs, distinct CI runners and uncontrolled load, exploratory only. No causal overhead, p95 or HSD comparison claim. Media run 47981373087 still running at initial inspection. No APK rebuild, production change, operational merge, release or phase acceptance.


## EV-050 — Pinned media component runtime tests passed (2026-12-08)

[Run 47981373087](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47981373087), audit e4e5a4baf5c7c5db27f62115b7b6ff8637f87882, SUCCESS 10/10 reported steps and 3/3 instrumentation probes. Downloaded artifact 16133310578 (2186 bytes), independently computed SHA-256 5c06e3cea026b7c68feaa1b02298770b99bed73556ccab612650a630b3f4222b matches published digest; seven entries, ZIP CRC pass. Original probe reports independently inspected, all INSTRUMENTATION_CODE -1. Pinned APKs unchanged. Surface-timing passed actual EGL/GL/MediaCodec with 200 ms synthetic capture delay, gated source PTS preserved and monotonic idle repeats; private VD clock reported age 1 ms (single observation, not display latency). Audio separate-UID synthetic tones: media 162752 frames/peak 12000/154 matching windows; navigation 159744/12000/149; assistant 159744/12000/151; excluded alarm 162560/0/0. Not speaker output or live CarLife media.

AV fixture uses actual multiplexed StreamTransport writer and AVC encode/decode with synthetic delay/pulses. Six decoded offsets per arm: unpaced 199,207,256,204,197,185 ms; paced 40,56,59,26,86,104; calibrated 94,46,31,6,8,8. Probe integer-truncated absolute medians 201/57/19 ms; max absolute 256/104/94; within 45 ms 0/2/4 of 6. Receiver trim 57 ms from paced arm, validated in a separate calibrated measurement. Wire absolute medians 105/42/67 ms; signed medians 105/-42/-67; max abs 207/83/129; within 45 ms 0/4/1. Gate passes median criteria; two calibrated decoded samples exceed 45 ms and wire alignment is worse after receiver trim, as expected for fixture compensation. No perfect synchronization, physical output, p95, HSD superiority, or new optimization claim. Existing implementation tested, not new production change. No authenticated media session or USB vehicle test. DB-P02 remains open.

Consolidated two observer-pair archives independently reconciled against raw placement logs and retained in [machine-readable paired evidence](https://github.com/hp8crn9vmd-code/DriveBridge/blob/8662e120117740187598bd75ab3f441e29a38657/docs/engineering/evidence/db-p02-observer-pairs-v1.json), status INSUFFICIENT_REPEATED_EVIDENCE. No new CI run required for documentation. No APK rebuild, operational main merge or release.


## EV-051 — Pinned raw input latency and secure-lock measurement prepared (2026-12-08)

Isolated QA branch audit/db-p02-vdm-latency based on e4e5a4b, head [e0d679e](https://github.com/hp8crn9vmd-code/DriveBridge/commit/e0d679e955b7a60069170eb1dfe70d060c2eaa7d). Uses existing app and instrumentation APKs from c9a6b7a, no rebuild, requires disposable API37 KVM emulator and existing production authenticated VDM bootstrap. Existing vdm-latency instrumentation refuses existing secure credentials, sets and removes its own disposable emulator credential, checks screen-off/child-on states for three minutes and measures 12 synthetic DOWN/UP interactions per phase (awake, locked0/30/60/120/180 seconds; 72 planned, not observed yet). New summary validator checks exact phase sequence, display states, event sequence, finite nonnegative timings and raw frame observation after RPC completion; reports separate RPC, raw frame and framework dispatch age statistics, no phase p95 below 20, no pooling of different states; ten synthetic parser assertions required. Retains instrumentation and available partial JSON on failure. No H264, CarLife, touch-to-wire, touch-to-photon or HSD comparison. [Run 47982063585](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47982063585) completed. API37 image availability and VDM runtime capability are unverified gates. Not B07 1000-event acceptance; DB-P02 open, no production code change or release.


## EV-052 — API37 emulator provisioning blocker isolated (2026-12-08)

[Run 47982063585](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47982063585), audit e0d679e, FAILURE at emulator provisioning before instrumentation. All six preparation steps passed, including four APK hashes, shell syntax and ten summary parser assertions. Job log shows the emulator action invokes sdkmanager --install with literal platforms;android-37; SDK manager reports Failed to find package 'platforms;android-37'. Emulator never started, subsequent adb kill failure is cleanup, not app failure. Zero new input samples. Existing strict build selected a catalog-discovered platform identifier rather than hard-coding this literal; compile SDK availability does not establish a matching emulator image. New separate catalog inventory workflow [a117ebc](https://github.com/hp8crn9vmd-code/DriveBridge/commit/a117ebc0310110acbb18d6c2b11d62018a9a7b8e) enumerates actual platforms and system-image identifiers on canary channel without APK rebuild or emulator boot. [Run 47982189276](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47982189276) in_progress. Do not substitute API36 for the existing API37-only VDM fixture or weaken security gates. Actual runtime remains blocked until an appropriate image can boot. No new production change or release; DB-P02 remains open.


## EV-053 — Exact API37.0 SDK and emulator image discovered (2026-12-08)

[Run 47982189276](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47982189276), a117ebc, SUCCESS 6/6 reported steps. Downloaded artifact 16133401728 (10625 bytes), independently computed SHA-256 3d5dc131a8d1b7fa07b63945423e252bf1b6b2129983f874b76164b0d284a098 matches published digest; three unique ZIP entries, CRC pass. Independently parsed report.json: 52 platform identifiers, 384 system image identifiers; six API37-named platforms and 44 API37-named images. Exact platforms;android-37.0 and system-images;android-37.0;google_apis;x86_64 present. Literal platforms;android-37 used by failed emulator action is not the selected package. Catalog availability does not certify installation, boot or runtime API.

Corrected QA-only branch audit/db-p02-vdm-latency at [3a4b681](https://github.com/hp8crn9vmd-code/DriveBridge/commit/3a4b6811d718cb6140921e5a671208683dc8f439) to install exact catalog-confirmed package identifiers and create a disposable x86_64 AVD directly rather than using the numeric emulator action. Requires KVM, bounded boot, exact runtime SDK readback 37, original probe/credential/cleanup gates, preserved logs and teardown. Same pinned four APK hashes; no APK rebuild, no API downgrade, no production permission changes. [Run 47982422760](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47982422760) in_progress. Zero additional input observations at preparation; boot and 72-interaction test results remain unverified. DB-P02 open, no release or operational merge.


## EV-054 — Repeated actual local TCP session lifecycle prepared (2026-12-08)

Isolated QA branch audit/db-p02-tcp-reconnect from b9a96c5, head [b7cb02a](https://github.com/hp8crn9vmd-code/DriveBridge/commit/b7cb02a32e8135096aae2725b28b1f77e759c537). New test runs ten sequential debug TCP sessions (one initial and nine subsequent connections planned) on one disposable API36 emulator, using existing pinned APKs and already verified pre-auth greeting codec. Each cycle requires actual socket acceptance, validated version response, one service assignment, one terminal marker with exact counters and no auth or video writes, same host process throughout, and records host monotonic service invocation-to-accept, greeting batch round trip and peer close-to-terminal observation times. Captures typed assignment ordinal, previous transport and host reservation reuse as observed, not assumed; no raw identity payload retained. Explicit new service invocation after peer close and a one-second cleanup interval; not autonomous recovery, USB detach, preserved app/video state, B12 50-cycle acceptance or HSD benchmark. No force stop between cycles; cleanup at end. [Run 47982707692](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47982707692) in_progress. API37.0 retry 47982422760 still running at inspection. No additional successful observations claimed, production permissions or code changed, APK rebuilt or release issued. DB-P02 open.


## EV-055 — Phase status and benchmark coverage reconciled (2026-12-08)

Discovered stale status text in phase issue #4 and MASTER_PLAN.md (Planned), and ROADMAP.md (Android verification pending), despite the existing scoped runtime evidence. Updated snapshots without changing acceptance criteria, closing the issue or modifying requirements. Added [B01–B15 coverage and HSD comparability matrix](https://github.com/hp8crn9vmd-code/DriveBridge/blob/3b1ae1455a2d107c518dcdc92d1936434b205d8b/docs/engineering/BENCHMARK_COVERAGE.md), explicitly identifying partial evidence, missing scenarios and incompatible metrics; no full matched scenario acceptance claimed. Both runtime jobs 47982422760 and 47982707692 remain in progress with six successful preparatory steps and no published artifact at inspection. No additional samples or results claimed. Documentation only; no additional CI workflow or build triggered intentionally. DB-P02 open.


## EV-056 — Ten actual local pre-auth TCP sessions passed (2026-12-08)

[Run 47982707692](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47982707692), b7cb02a32e8135096aae2725b28b1f77e759c537, SUCCESS 10/10 steps. Downloaded artifact 16132919490 (3500 bytes); independently verified SHA-256 6d8d6a929b29e79afdc0fd3dea34160df2c17f366c289b5321ca1dcbdbc8a6df and six entries with ZIP CRC pass. Parsed result.json: ten initial/renewed sessions, nine subsequent explicit connections, all PASS, same host process gate passed. Each session received the four expected version greeting command types and terminal counters accepted=1, repeated/rejected=0, no auth or video writes, invalidClockSamples=0. All ten service assignment ordinals were 1, previous transport/close-to-assignment unavailable, and hostReservationReused=false. Thus no service-level continuity or warm source reuse demonstrated; same process alone does not establish retained service or display. Pre-auth idle connection closes before an active media source is established; no production regression inferred.

Independent statistics (ms, n=10 each; min/median/mean/max): service invocation to TCP accept 115.212/176.264/206.276/342.658; version greeting batch round trip 16.262/31.393/45.643/92.710; peer close to observed terminal log 22.511/75.145/131.253/597.625. Last includes ADB and polling delay, not intrinsic shutdown time. No p95 because sample count below 20. Explicit local re-invocation, not autonomous recovery or physical USB; no restored apps, authentication, video/audio or HSD superiority. B12 fifty-cycle requirement remains open. API37 retry still running at last inspection. No APK rebuild, production changes or release.


## EV-057 — Interruption and display density runtime suite prepared (2026-12-08)

Isolated QA branch audit/db-p02-interruption-density at [1611b3c](https://github.com/hp8crn9vmd-code/DriveBridge/commit/1611b3ca0f4fc0aa3188856fbcd797b3a9723d02), based on e4e5a4b. Reuses exact pinned APKs on API36 KVM. Existing usb-music-loss probe uses real Android MediaSession commands with a local socket-pair EOF representing USB transport loss, delayed detach and video/audio readiness controls. Requires one PAUSE and one PLAY, pause latency observation, and opt-out negative control. Notification-shade probe preserves the existing feature gate, validates either explicitly disabled privacy/gateway behavior or enabled owned-display interaction based on actual reported mode; no enabled feature assumed. Density probe exercises two local virtual display profiles, child resize and unchanged primary display density. Runs all three independently, preserves logs, requires explicit instrumentation success and expected result fields, no production changes or APK rebuild. [Run 47983333433](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47983333433) queued at inspection. API37 exact-image retry 47982422760 still in progress. No new runtime pass claimed, no physical USB or actual non-silent media restoration, no full B05/B09/B12/B15 acceptance, no HSD comparison or release. DB-P02 open.


## EV-058 — Interruption, notification suspension and density probes passed (2026-12-08)

[Run 47983333433](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47983333433), 1611b3ca0f4fc0aa3188856fbcd797b3a9723d02, SUCCESS 10/10 steps and 3/3 existing instrumentation probes. Downloaded artifact 16132614353 (2092 bytes), independently computed SHA-256 61d9468090d7e004e43df355e71067faea881daf37a92a4b5447430d3c3ad69f matches published digest, seven unique entries, ZIP CRC pass. Independently inspected three reports: all INSTRUMENTATION_CODE -1. Music pause after local fd EOF 191 ms; simulated late detach after 2134 ms; one PAUSE and one PLAY; audio readiness gate and disabled autoplay respected. Real Android MediaSession control of a silent synthetic player, not physical USB, audible output or resume-position fidelity. Notification mode explicitly disabled: seven Boolean gates true (saved opt-in/owned display, action rejection, no shade window, empty model after actual post, listener receives notification, fixture retired before pairing, phone inline action available); shared gateway capability mask 63. No enabled-shade interaction, actual pairing or call test. Density profiles Android Desktop and DriveDeck, primary DPI 160 unchanged through virtual child resize; native Samsung DeX not covered. No B05/B09/B12/B15 full acceptance. Existing APKs, no production changes, rebuild or release. API37 exact-image run 47982422760 remained in progress at inspection.


## EV-059 — Pinned actual catalog resize regression prepared (2026-12-08)

Isolated QA branch audit/db-p02-catalog-resize at [b60b50b](https://github.com/hp8crn9vmd-code/DriveBridge/commit/b60b50bf0eed3543993ba5ed366f42d4e7702ae9), based on e4e5a4b. Reuses all four pinned APKs and existing catalog-integration.sh and CatalogWorkspaceIntegrationProbe on disposable API36 KVM. Existing probe checks authenticated helper, independent UIDs, owned parent/children, actual app and Launcher task identity, parent touch while catalog visible, one real divider drag and confirmed ratio, rendered fraction change, app state and task/display identity retained, touch after resize, no workspace fallback, and 20 stability observations. Captures initial/resized PNGs where available and diagnostic logs. [Run 47984091799](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47984091799) in_progress. No new result or samples claimed. One real divider drag does not meet B05 100-resize acceptance; this is local landscape fixture, not physical vehicle or HSD comparison. API37 exact-image run 47982422760 remains in progress at inspection with no artifact. No new build, production change, release or phase acceptance.


## EV-060 — Owner-requested signed 0.6.21 review candidate (2026-12-08)

Owner requested a release build before entering DB-P03. Previous published v0.6.20 APK digest is a57b00a6e9a7ade94935c93583866a9e840990b0c58092f97d8e0b673dd1db9c per release asset metadata. Created release-candidate/0.6.21 from tested operational source c9a6b7a5d9d36fe9f27a49911476986a6975984c; package unchanged, versionCode 64/name 0.6.21, no operational engine modifications. Version bump 7cf89ea, notes 5e81771, signed upgrade script 21b5e24, release workflow a6b95e8. Initial workflow run 47984491125 failed validation before any job because a YAML newline was missing at the new draft job boundary; fixed at [256c8ac](https://github.com/hp8crn9vmd-code/DriveBridge/commit/256c8aca6d54b5e5c5662aa8722fcadb2e0de720). [Signed candidate run 47984543246](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47984543246) in progress at inspection. Gates: existing production signing secrets, English inventory, strict dependency verification, app and SDK reports from their actual project paths, release metadata/signature and published v0.6.20 certificate continuity, existing companion verification, signed upgrade with UID/private marker retention and setup launch on API36. Draft prerelease creation only after both jobs pass; no automatic public publication, stable claim or acceptance. Existing activation-compatible run-as policy remains; trusted ADB hosts only. Independent Launcher not rebuilt. Catalog resize run 47984091799 reports success, detailed artifact reconciliation pending; API37 input run still in progress. No APK or release asset yet confirmed for 0.6.21. DB-P01/02 acceptance and distribution review remain open; do not enter DB-P03 or claim full certification.


## EV-061 — Signed v0.6.21 APK built; catalog resize evidence verified (2026-12-08)

[Release run 47984543246](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47984543246), commit 256c8aca6d54b5e5c5662aa8722fcadb2e0de720: build job SUCCESS (13/13 reported steps). Downloaded artifact 16134565991 (8586371 bytes); independently computed ZIP SHA-256 e467bb18647b5ea3415960a4ffc0b49244bfa1448e385155acb833e3a4a38ad0 matches GitHub digest, ZIP CRC passed and 11/11 manifest hashes matched. APK ZIP CRC passed. DriveBridge-0.6.21.apk 20042588 bytes, SHA-256 a6b7c4774c4a03b1f6731f45686525432bba6864334c1bf2bb8fc21dc932b5bd. Build reports: package com.headswap.desk, versionCode 64, minSDK33, target/compileSDK37; production v2 signature verified in CI, one RSA3072 signer, certificate SHA-256 8868f62e6b5a9a6de7702a512c014fb9a0678773770d868f59f097346259db27; previous v0.6.20 certificate continuity gate passed. App 1461 tests including 28 skipped; SDK 18 tests, zero errors/failures (1451 passed, 28 skipped total). English source inventory empty. Companion report identical payload/same signer; companion runtime not tested. APK label remains HeadSwap Desktop; debuggable activation-compatible release, trusted ADB hosts only. Local review independently verified hashes/CRC, not cryptographic signing beyond CI report. Signed upgrade job in progress at inspection; no completed draft or public release claimed. DB-P03 not started.

[Catalog resize run 47984091799](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47984091799) SUCCESS 10/10 steps, b60b50bf0eed3543993ba5ed366f42d4e7702ae9. Downloaded artifact 16134750092, 940773 bytes, SHA-256 468d3bff9f27934d946bc143730b61d174963764e380048f41aa271dd14298af independently matched; 25 entries, ZIP CRC passed, both 1280x720 PNGs decoded/verified, empty crash.txt. Instrumentation code -1, real parent touch, same task/display and state retained after resize all true; fixture full/before/after rendered fractions 0.9617361/0.6242361/0.3733333. 20 new scoped stability observations (509 cumulative across mixed fixtures, not independent trials). Direct owner diagnostic unavailable (NoSuchMethodException), not overridden; existing authenticated helper checks remain. One local landscape divider drag, not 100-resize acceptance or physical projection. No new operational code change. API37 exact-image input run and release upgrade gates remain open.


## EV-062 — Signed v0.6.21 upgrade and draft release completed (2026-12-08)

[Release run 47984543246](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47984543246), exact source 256c8aca6d54b5e5c5662aa8722fcadb2e0de720: all three jobs SUCCESS (27/27 reported steps). Signed activation-runtime job 147203699152 verified installation of published v0.6.20 and upgrade to v0.6.21, retained application UID and private marker, run-as and setup activity launch. Log records versionCode 64/name 0.6.21, minSDK33/targetSDK37, cold setup launch TotalTime 3234 ms (single observation, not a comparative benchmark), SIGNED_UPGRADE_UID_PRIVATE_DATA_AND_SETUP=PASS. Downloaded upgrade artifact 16133499288 (399 bytes); independently computed ZIP SHA-256 52d4dc7ea5a26994b1e2f65bed24bd874b9d0e05706abdd035d81cc58d7ec1e1 matched API digest, CRC pass; signed-upgrade.txt SHA-256 4727753434e1af92f58b0b25b95fc08bc9a3ef9dfa58f8638f37c233d2dd8b02 matched release asset. Local extracted APK independently rehashed, 20042588 bytes, SHA-256 a6b7c4774c4a03b1f6731f45686525432bba6864334c1bf2bb8fc21dc932b5bd, matches draft asset. [Draft prerelease v0.6.21](https://github.com/hp8crn9vmd-code/DriveBridge/releases/tag/untagged-33acffb4e21d7c85e630), release ID 473229425, target exact source above, 13 assets; GitHub API confirms draft=true, prerelease=true. Owner-requested build completed; not publicly published or designated stable. Existing activation-compatible debuggable release policy remains; trusted ADB hosts only. No main merge, Launcher rebuild, DB-P01/P02 full acceptance, physical projection or HSD comparison implied. API37 raw-input job still in progress at inspection. DB-P03 remains unstarted pending acceptance review.


## EV-063 — API37 raw-input rejection isolated; diagnostic replay prepared (2026-12-08)

[Run 47982422760](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47982422760) cancelled at 35-minute job limit, but instrumentation returned code 0 with error before cancellation. Exact Google API37.0 x86_64 image booted (runtime SDK 37, Android 17 build CE2A.260420.051.A3/16571990), KVM usable and pinned APKs installed successfully. Downloaded artifact 16134577502 (14956 bytes), independently computed SHA-256 feea082779f6a082dbacbfef7d2753f40bfc52418e67580a61522799c1dfa052 matched published digest; all 12 ZIP entries passed CRC. Failure java.lang.IllegalStateException: Independent display group changed during IDexUserService.startDesktopSized -> VdmFunctionalProbe.Scene.start -> VdmLatencyProbe.run; measurements=[]; zero latency observations. In pinned host c9a6b7a, DelegatedInputGateway.displayOwnerUid requires authenticated live VDM family, owned display and positive family group matching local DesktopDisplayIsolation.groupId. The existing error conflates unavailable local reflective group read with a real mismatch or nonpositive family group; root cause not yet established. Do not relax ownership, group or secure-lock gates. QA-only branch audit/db-p02-vdm-latency changes fb6122a (bounded display topology sampling and adb commands), efba8b3 (bounded emulator shutdown), cdd2354 (diagnostic replay trigger and 20-minute job limit); same previously built APKs, no operational changes. No successful API37 input or secure-lock test, no physical-device conclusion. v0.6.21 remains a signed draft prerelease; no public stable publication or DB-P03 transition.


## EV-064 — API37 framework group observed; precise reader diagnosis in progress (2026-12-08)

[Diagnostic replay 47990426815](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47990426815), cdd2354ca1b2e69316afdccf6b50fcce445185f7, failed the actual VDM startup check; bounded cleanup and artifact upload completed without job timeout. Artifact 16136683152: independently verified 17835 bytes, SHA-256 5f13ea01c7717ffa8796030ddd36d1b2b11b19236b10612e448acb0c0aaa47b4, 13 ZIP entries, CRC pass. At 04:59:08Z shell display topology reports built-in display 0/group 0 and HeadSwap Android Desktop display 2/group 1 with FLAG_TRUSTED and FLAG_ALWAYS_UNLOCKED. This establishes creation of an independently grouped virtual display in the emulator, not a matching local app-side read at validation time. The same group rejection occurred and no latency samples were collected. Source diagnosis commits fba945d and 8459b81 on audit/db-p02-vdm-latency expose host group, local group or unavailable reader reason; existing fail-closed positive-group equality and ownership checks are unchanged. Workflow d6884474c7cfe46091fcf22f12598f1af0dac150 builds diagnostic host and instrumentation with strict dependency verification and both module unit tests, records exact APK hashes, then replays on API37.0. [Run 47994289984](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47994289984) in progress at inspection; no fix or runtime pass claimed. Signed v0.6.21 draft unchanged, no DB-P03 transition.


## EV-065 — API37 direct group read unavailable; fail-closed secondary reader candidate (2026-12-08)

[Diagnostic run 47994289984](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47994289984), d6884474c7cfe46091fcf22f12598f1af0dac150, strict build succeeded; runtime failed. Independently verified artifact 16139265649: 21192 bytes, SHA-256 8998bcb702f59cac07c48f75cf28445c6b6d7fdb89812fa650413bd609f06b92, 14 entries, CRC pass. Parsed app 1461 tests/28 skipped, SDK 18 tests/0 skipped, 1451 passed total, 0 errors/failures. Debug APK SHA-256 379a4f0f845027e76a70c44915df5f9a7e9940589a3da6f5072ac44d8c202240; instrumentation e5fbcfad925e2b4c5423cc6a0bfd5b68ffde73ee1fa5ddfb83568546f6ea599d. Instrumentation code 0: Independent display group changed: id=2 host=1 local=null source=NoSuchMethodException. No latency measurements. Android 17 AOSP Display.java declares getDisplayInfo as hidden and UnsupportedAppUsage(maxTargetSdk=P): https://android.googlesource.com/platform/frameworks/base/+/refs/heads/android17-release/core/java/android/view/Display.java . This is consistent with restricted app-side access; the diagnostic does not identify the exact missing reflected member. Candidate c1766bd uses a secondary read-only DisplayManagerGlobal.getDisplayInfo path only when the original group read is unavailable, confirms the exact display ID and liveness, and optionally reads real owner UID when other owner readers are unavailable. An observed numeric group (including zero or negative) is never overridden; the existing positive host-group equality, live authenticated family, trusted-display and actual owner UID checks remain. No hidden API restriction settings or privileges changed. Secondary path is itself non-public and may also be unavailable; not a confirmed fix. Three unit cases added at 757c033; workflow 72009d0 starts strict build/unit tests and API37 replay. [Run 48016788419](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48016788419) in_progress. v0.6.21 draft unchanged; no phase acceptance, signed rebuild, public release or DB-P03 transition.


## EV-066 — Sanitized field log review and session-clock correction (2026-12-08)

Owner-supplied 0.6.20/code 63 field log, Android 14/API34, HONOR/MediaTek platform, USB AOA to CarLife 2.0. Local file 271912 bytes, 3398 lines, SHA-256 2c8fb44d8980810adb587d312451125a434686c55b386e5ebc08a213fd836707. Raw log retained outside public repository; no device identifiers, coordinates or navigation contents reproduced. Four sessions: EIO at 637 ms before negotiation completion; physical detach at 2076 ms with no received bytes; user stop at 226 ms with no received bytes; fourth session continued until log ends (~593 s, no terminal summary). Warm source reuse occurred during two early retries, but source was not video-ready. Fourth session HU_INFO reports Linux, feature FOCUS_UI=0, requests 1024x768/30; app advertises 1280x720/30, actual native encoder geometry confirmed. First logged video 1264 ms from link start is placeholder, not receiver-visible desktop; first source IDR at 2157 ms from link begin. Existing DesktopVideoSelection AUTO supports 1024x768 and fixed default 1280x720 is intentional; no forced default change or OEM full-screen claim. A/B native geometry on same receiver recommended. No evidence of HU authentication challenge/result in initial failed sessions; subsequent MD_AUTHEN_RESULT sent, video negotiation progressed; no broader authentication claim.

117 reported output FPS windows min/mean/median/max 5.2/22.6256/20.7/31.3; 22 windows >=29 FPS; unweighted window mean age 64.8701 ms, min/median/max 35.5/48.6/494.9 ms. Cumulative encoder/gate drop counters reached 241/0; separate transport summary drop counter reached 1, not equivalent. Last observed sender summary 13359 video frames, 455 keyframes, 75120794 bytes, not receiver-rendered count. 399 incoming touch messages (150 DOWN, 175 MOVE, 74 UP); 75 adjacent identical DOWN pairs, not automatically proof of duplicated injection. Delegated input: 28 windows, 368 reported operations, 0 errors, event-count-weighted means queue/inject 5.8265/15.6323 ms, maxima 65.37/91.90 ms. Child-pane: 12 windows, 204 operations, 0 errors, weighted means 12.5682/22.7828 ms, maxima 156.35/128.59 ms. Layers may overlap; no end-to-end latency or 1000-event acceptance. Audio: HU requested MUSIC=0 then two MUSIC=1 requests with reply 0; capture later reported 79 non-silent buffers while HU-source pause drops continued. Need actual media-source state and selected-route evidence; do not override OEM priority. Last observed PCM bytes 113336064. Phone power logs show awake/unlocked; no secure-lock continuity evidence. Previous process exit-only PSS/RSS 114/201 MB is not a session resource trend. No full HSD comparison or candidate performance claim; field version differs from 0.6.21 and physical workload differs from emulator.

Confirmed telemetry defect: first legacy video summary says +29 over 324891 s, because CarLifeSession.lastStatsAt initialized to 0 rather than session monotonic t0. Isolated audit/db-p02-field-log from tested c9a6b7a; commit e52c618 anchors lastStatsAt to t0; no protocol, display policy, touch or media behavior changes. Workflow a4e7d71 runs strict build and unit tests with correct SDK report location; [Run 48018177290](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48018177290) in_progress. New API37 secondary-reader run 48016788419 strict build succeeded, but startup still rejected: primary NoSuchMethodException, alternate NoSuchFieldException, local=null, host=1. No runtime fix or latency measurements. Preserve security gates; investigate supported framework verification route, not hidden API restriction bypass. Draft v0.6.21 unchanged, DB-P02 open, DB-P03 not started.


## EV-067 — Field timer build verified; touch-repeat observation added (2026-12-08)

[Run 48018177290](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48018177290), a4e7d718de51fb5992ca2ff3555aeea6c5f05d30: strict build SUCCESS, 13/13 steps, app 1461 tests/28 skipped, SDK 18 tests/0 skipped; 1451 passed, no errors/failures. Downloaded artifact 16148472343 (9995342 bytes); independently verified archive SHA-256 11e74e3770bf6313886c34ec544ded9fb7dbcd09f07d199318ffef187b1c8f40, 201 ZIP entries and CRC. No runtime or signed release test. Historical field-log adjacent identical decoded DOWN pairs (75): host log time gaps 8–59 ms, median 13 ms; 66 at most 30 ms, 73 at most 50 ms. These are log-time observations, not proof of duplicate Android injection. Do not globally discard DOWN or infer valid gesture boundaries from timing alone. Added per-session TouchRepeatObservation c223cc6, wired periodic/terminal aggregate diagnostics in 1c9747e, four targeted unit tests dd6d985, workflow eaa8e90. The new observer counts byte-identical adjacent valid single-contact raw DOWN packets and two timing bands (30/60 ms); resets adjacency on non-DOWN, invalid input, hard key or video start/pause; no coordinates or payloads written by the observer. Dispatch unchanged, no suppression. Thresholds selected as diagnostic bands only. [Run 48026780382](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48026780382) in_progress. API37 group verification remains blocked; early USB disconnect and audio-source recovery not fixed. v0.6.21 draft unchanged; no DB-P03 transition.


## EV-068 — Distinguish USB host reservation from desktop video readiness (2026-12-08)

Source inspection: BridgeHost.reserveSession cancels the grace timer and checks terminal source state; it does not prove a ready encoder or desktop. AaBridge.closeCarlife retires the transcoder asynchronously, invalidates its desktop generation and resets readiness/configuration/first-frame flags. Retaining the host for 8 seconds preserves the lifecycle reservation, not necessarily a live desktop or old encoder. Added pre-retirement aggregate DB RECOVERY v1 observation under the existing core monitor (0653ec3): video START, pause, backend, generation, verified codec configuration, surface readiness, queued source IDR and pending encoder retirement. Queued IDR is not a transport write or displayed frame. Existing stale-owner gate remains before the observation. Clarified host reservation and reconnect log descriptions (098d66b, 8ae6cc1). Two tests added (475d2e3) for pre-negotiation close and stale close. Workflow c90e5ee: [run 48027365459](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48027365459) in_progress. No change to 8-second grace, teardown ACK, activation, automatic retries, transport or audio policy. Touch repeat run 48026780382 status at inspection: completed, conclusion success. No new runtime success or USB root-cause claim; v0.6.21 draft unchanged and DB-P03 not started.


## EV-069 — Scoped Honda desktop media-source return candidate (2026-12-08)

[Recovery observation build 48027365459](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48027365459), c90e5ee, SUCCESS 13/13 reported steps. CI report app 1467 tests/28 skipped, SDK 18/0 skipped: 1457 passed, zero errors/failures. Artifact 16151774648, API-reported size 9998968 bytes and SHA-256 4908a360eb9c43cb3d116ac0808fda51cdb6dd361ac2e7a4e97bf217f0ec1d63; not independently downloaded in this review. No runtime or signed build result. Re-read owner field log EV-066: MUSIC=0 at 07:32:58.208, replies MUSIC=0 to MUSIC=1 at 07:33:16.509 and 07:33:17.802; first non-silent PCM at 07:34:03.978, subsequent HU-source gate drops. Current AaBridgeCore only releases its source-selection pause directly on MUSIC=1 for Desay G6S and eligible prior player pause; desktop AudioRecord capture can continue without new MEDIA START. Candidate 9fff73a adds an explicit return branch limited to the observed receiver firmware channel 20772115, Honda, desktop input, enabled USB audio, non-air, started and not video-paused, HU pause active and no call-induced pause. It reopens only the existing media gate, sends no automatic PLAY, does not synthesize active MUSIC status, and retains the existing voice/TTS and PCM paths. Other receiver profiles unchanged. This is a scoped hypothesis based on one field log, not proof of the receiver's actual source selection or speaker output. Four unit tests d00f1d1 cover local media INIT/DATA after request, duplicate request, unrelated receiver/non-desktop, paused/disabled output and fresh session. Workflow 9241393: [run 48032425257](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48032425257) in_progress. No public release, signed rebuild, physical audio verification, API37 fix, or DB-P03 transition. Raw field log remains outside repository.


## EV-070 — Honda media candidate CI success and source-switch stress regression (2026-12-08)

[Run 48032425257](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48032425257), exact source 9241393e2a25159e470ede0802d920b20605085b, verify job 147360565646 SUCCESS (13/13 reported steps, strict debug build and both module unit tests). Owner reports 1461 passed, 28 skipped, zero failures, including four new audio tests; exact count not independently reconciled from XML in this review. Artifact 16155801004, API size 9999494 bytes, SHA-256 85260394558472c48718ca2e7fd67dd06279dae292cb8874e4f8a78aed35a010 matches workflow upload log; archive not independently downloaded. Added two regression tests at [fbbf762](https://github.com/hp8crn9vmd-code/DriveBridge/commit/fbbf76236c2e0dd6893ca7e0190b31e26284a558) on audit/db-p02-field-log: 20 repeated explicit source-switch cycles, including duplicate return requests and blocked PCM while HU owns media; absent/unknown control values cannot release pause. No production changes; new tests not yet verified.

Physical acceptance remains open. With vehicle stationary, compare baseline and exact candidate on the same receiver: select OEM radio during playback, confirm silence of CarLife media and continued radio; explicitly return to CarLife with active player, verify audible output, MEDIA INIT/DATA and no synthetic PLAY; repeat with player manually paused (no forced playback); verify navigation prompts and incoming call/OEM interruptions and repeat USB disconnect/reconnect. Record session-relative timestamps, receiver channel, requested and observed music state, media-gate transitions, first PCM and audible output separately. Do not infer speaker output from successful transport writes. Existing v0.6.21 draft does not contain these later fixes. API37 group-verification blocker and physical tests remain open; no DB-P03 transition or public release.

## EV-071 — Source-switch CI trigger corrected; API37 public API review (2026-12-08)

The fbbf762 test-only push did not start CI because the workflow path filter matched only its own YAML. Corrected the filter to include HondaDesktopMusicSourceTest.kt in [7182f2d](https://github.com/hp8crn9vmd-code/DriveBridge/commit/7182f2dad5dd8ea646246dc301635611a43823d4). [Run 48043479829](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48043479829) confirmed in progress. Strict dependency verification and both module test tasks unchanged. No new test result claimed.

API37 review: AOSP android17-release Display.getDisplayInfo is non-public and annotated UnsupportedAppUsage(maxTargetSdk=P): https://android.googlesource.com/platform/frameworks/base/+/refs/heads/android17-release/core/java/android/view/Display.java . Public Display.getDisplayId and isValid identify a logical display and its liveness, not its group or ownership. Public VirtualDevice.getDisplayIds (API35) identifies virtual-device membership, not independently the numeric display group: https://developer.android.com/reference/android/companion/virtual/VirtualDevice . Neither is a drop-in substitute for the current positive group equality check. No security relaxation, hidden API bypass, or API37 runtime fix. Preserve fail-closed behavior until a supported, independently verifiable group proof is available. Physical Honda audio validation, signed candidate rebuild and DB-P03 remain open.

## EV-072 — Exact API37 group-reader failure-stage instrumentation (2026-12-08)

Reviewed DelegatedInputGateway, VdmHostLink and ShellPanelClient on audit/db-p02-vdm-latency. Existing helper ownership command is restricted to the local app-owner route; it is not independent VDM-group proof. Public Display/DisplayManager and VirtualDevice.getDisplayIds do not provide the required numeric group equality. Added stage-specific group-reader diagnostics [5c62957](https://github.com/hp8crn9vmd-code/DriveBridge/commit/5c62957f6911a56b8a60f55b62cbb4261720afd6), preserving actual numeric values, liveness/identity checks and the original fallback policy. Three unit cases [283806e](https://github.com/hp8crn9vmd-code/DriveBridge/commit/283806e1c30e6ea0127f0c9157fc4afc72b41cff) cover stage-specific exception, zero/positive value preservation and unavailable result. Exact API37.0 strict build and runtime replay workflow updated in 38dcf61. [Run 48043985360](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48043985360) status at inspection: in_progress. No new test result or compatibility fix claimed. No owner/group/security policy changes. Honda audio stress run 48043479829 was still in progress during review. DB-P02 remains open and release draft unchanged.

## EV-073 — Honda audio stress CI passed; exact API37 failure stage confirmed (2026-12-08)

[Run 48043479829](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48043479829), exact source 7182f2dad5dd8ea646246dc301635611a43823d4, SUCCESS 13/13 reported steps. CI JSON: app 1473 tests/28 skipped, SDK 18/0 skipped, 1463 passed total, zero failures/errors. Artifact 16159993900, 10001256 bytes, SHA-256 67088ef55c062ed20eafc4c7bb96505d0d3d2a3e063beecacbc489ce86594d18 matches upload log; archive not independently downloaded. Aggregate count increased by two with skip count unchanged; exact named test XML not independently examined. Added explicit required-test-name evidence gate in [f34b2b10](https://github.com/hp8crn9vmd-code/DriveBridge/commit/f34b2b103ef34c79097a95e033406f2c0d8a4460), requiring all six Honda regressions to be present and not skipped or failed; no engine change. [Run 48048589520](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48048589520) status in_progress.

[API37 diagnostic run 48043985360](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48043985360), exact source 38dcf61168be5e3d5ec24f2c33f889543a7d6af2: strict build and unit test gate succeeded, runtime failed. Instrumentation code 0, id=2 host=1 local=null; primary DisplayInfo.displayGroupId:constructor:NoSuchMethodException; alternate DisplayManagerGlobal.displayGroupId:identity:NoSuchFieldException. No latency samples. Artifact 16161420168, 21742 bytes, SHA-256 a02f4ad0af348291fbaa796f0de93595f3cab19c09c67c59e78c444e1ec10d10 matches upload log; archive not independently downloaded. The alternate reader reaches the identity stage, not the group-field stage; do not remove identity verification or infer group from flags. No API37 compatibility pass, physical audio pass, signed rebuild or DB-P03 transition.

## EV-074 — Named Honda audio gates passed; early USB startup race candidate (2026-12-08)

[Run 48048589520](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48048589520), job 147416114158: all 13 reported steps succeeded. CI explicitly reported all six named Honda source-switch tests true; 1463 passed, 28 skipped, zero failures/errors across both modules. Archive upload log SHA-256 8639f25c78ba37236d57fffeed02b2c9d1a41f145100cbf034d88f468eb7f64e; not independently downloaded. Source review of StreamTransport and CarLifeSession identified a potential race: the reader can signal EOF before transport.start returns, while startup subsequently installs scheduled tasks and a call listener. Candidate c621b7c, refined in [2e638ba](https://github.com/hp8crn9vmd-code/DriveBridge/commit/2e638ba2302ef0f08dc8f3d689b218b4336d4d08), serializes post-transport task installation and retirement and checks the existing atomic closed state. Three direct helper tests in [243209f](https://github.com/hp8crn9vmd-code/DriveBridge/commit/243209f8b21b443c6ed205e8cca2e7d917eacd65) cover preclosed, concurrent close and normal ordering. Workflow afcdff7 triggers on relevant production/test paths; [run 48049569858](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48049569858) in progress. No claim that this is the root cause of observed physical disconnects; no physical USB pass, no API37 runtime fix, no new release. Public Display ID and VirtualDevice membership do not provide independent numeric group proof. DB-P02 remains open.

## EV-075 — USB lifecycle build blocked by Maven Central rate limit (2026-12-08)

[Run 48049569858](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48049569858), job 147419455815: metadata/wrapper, Java, Gradle setup and SDK installation succeeded. Gradle failed during root-project classpath resolution before source compilation: Maven Central GET kotlin-gradle-plugin 2.4.20 POM returned HTTP 429 Too Many Requests; 52 other failures had the same cause. Unit tests and APK verification were not executed. Artifact 16161383472 (9528 bytes, upload SHA-256 bc184457573323432f92fdd9d00658ab7a07c25e9421c47cfddf8db3efeb843b) contains partial evidence, not a new APK. [c91aa94](https://github.com/hp8crn9vmd-code/DriveBridge/commit/c91aa94c3987c700f1adea0d19e0d408840f16fe) adds bounded retry (maximum three attempts, 60/120s delays) only for matching Maven classpath 429 failures, serializes runs of this workflow, preserves strict dependency verification, versions, sources and cache policy, and requires all three named USB lifecycle tests to pass in XML in addition to six Honda tests. [Run 48050023552](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48050023552) status in_progress. No new compile/test pass, physical USB diagnosis, API37 fix or release claim.

## EV-076 — USB startup lifecycle gates passed; stream terminal deduplication candidate (2026-12-08)

[Run 48050023552](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48050023552), job 147421064104, all 13 reported steps SUCCESS. Strict build and named evidence JSON: app 1476 tests/28 skipped, SDK 18/0 skipped, 1466 passed, zero errors/failures; all six Honda audio and three USB startup cases explicitly true. Build completed on first attempt; bounded retry not exercised. Debug APK 20223548 bytes, SHA-256 b46f8f08db0ea8e2e860c0613d5ac07b5c2729ab1d533b86c7a69f5f2f1e3539. Artifact 16162873847, 10006284 bytes, upload SHA-256 0369574b00fe469cb2d52b2504e4304f571f96522ef8fc6cc089242be33feb2b; not independently downloaded. StreamTransport source review shows read and write workers independently invoke the same terminal callback, whereas the CarTransport contract promises at most one notification. Session close already guards teardown with an atomic flag. Candidate [eec808f](https://github.com/hp8crn9vmd-code/DriveBridge/commit/eec808f86198348046cb6de311fb01379ddd2d05) shares a per-start atomic notification gate; explicit close suppresses new claims, already claimed callbacks may race with close so session idempotence retained. No change to endpoint-loss classification, USB protocol, retry timing, or audio. Tests [fb4ead0](https://github.com/hp8crn9vmd-code/DriveBridge/commit/fb4ead0d0df4baf6e7add927405d896cbd5bf6ad) cover 50 paired concurrent reports, explicit close and callback exception. CI 4f32ad4 adds named gates. [Run 48051988869](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48051988869) status in_progress. No new candidate test result, physical USB recovery or API37 pass, or signed release claim. DB-P02 remains open.

## EV-077 — Persistent Maven rate limit; strict cached-dependency verification (2026-12-08)

[Run 48051988869](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48051988869), job 147427775981: metadata/wrapper and SDK gates passed; all three Gradle attempts failed before compilation on the same Maven Central Kotlin 2.4.20 POM HTTP 429 (52 additional failures with identical cause). Retry policy executed with 60/120s waits and stopped at its limit. No test or APK result for the stream terminal candidate. [363ac2f](https://github.com/hp8crn9vmd-code/DriveBridge/commit/363ac2fa250c09c2a752402919a176acbc8ecc0f) enables Gradle dependency cache reuse for this regression workflow, with cache cleanup on success, --no-build-cache --rerun-tasks and strict dependency verification retained. No repository, version, metadata, wrapper pin or production code changed. Cached dependency verification is not a new cold-cache provenance audit; fresh task execution remains mandatory. [Run 48052978157](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48052978157) status in_progress. Last verified result remains 1466 passed, 28 skipped, zero failures; no physical USB or API37 pass and no signed release.

## EV-078 — Actual stream worker and session lifecycle integration candidates (2026-12-08)

Previous strict cached-dependency run 48052978157 was in_progress at inspection. Added two JVM integration fixtures in [106d28b](https://github.com/hp8crn9vmd-code/DriveBridge/commit/106d28b05b79905599cb6244cf9ae7cb6e138679), with explicit Unit return types in dcca45a. First exercises the actual StreamTransport read/write workers with two barrier-synchronized simulated IOException failures and waits for both worker threads to terminate; asserts one terminal callback and USB endpoint-loss flag. Second drives actual CarLifeSession with synchronous transport EOF before start returns and verifies no call listener registration, exactly one retirement/output-loss/close notification and idempotent repeat close. No production code change in this batch. [89058bb](https://github.com/hp8crn9vmd-code/DriveBridge/commit/89058bb0d5037429ac109d07caa358aca75514bf) adds required named XML evidence for both tests while preserving all existing named gates and strict verification. [Run 48053535653](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48053535653) status pending. No pass claimed for new fixtures; simulated I/O is not physical USB evidence. API37 runtime and release remain open.

## EV-079 — Stream terminal and transport integration gates passed (2026-12-08)

[Run 48052978157](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48052978157), job 147431159546, SUCCESS all 13 reported steps. App 1479 tests including 28 skipped; SDK 18 tests, zero skips; 1469 total passed, zero errors/failures. All six Honda, three startup and three terminal-notification cases explicitly true. Artifact 16164026673, 10008586 bytes, upload SHA-256 6c9e0c03f189d690729603b33c16bdac4ca9467ee9220ad150ba3315732077a9. [Run 48053535653](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48053535653), job 147433556535, SUCCESS all 13 reported steps. Log confirms cache restored; strict fresh build and named gates passed. App 1481 tests including 28 skipped; SDK 18 tests, zero skips; 1471 total passed, zero errors/failures. All 14 required named cases explicitly true including both actual worker/session integration fixtures. Debug APK 20226008 bytes, SHA-256 54a2bb621a51fdce0b4f9cbf55397ac5b0a2ca9d25ac05a481a9653ab3b6d1ad. Artifact 16165036034, 10007628 bytes, upload SHA-256 d750f3fea280f450b40d3679fed885f21ad5170cd84a8241c6a386392b00907d. Archives not independently downloaded. Evidence covers JVM simulation and compilation, not physical USB, audible Honda output, API37 runtime, or signed release. No DB-P03 transition.

## EV-080 — Verified field regression source integrated on release base (2026-12-08)

Compared tested field head 89058bb against signed release review source 256c8aca6d54b5e5c5662aa8722fcadb2e0de720. Diverged by 29/5 commits from c9a6b7a; release-only changes comprise production workflow, app version settings, signed upgrade script and 0.6.21 change notes, with no overlap in the 12 changed Android source/test files. Created separate audit/db-p02-release-integration at [a650894](https://github.com/hp8crn9vmd-code/DriveBridge/commit/a650894f5d1cbe9d999cab00fdf601cdee2e6240), using exact tested blobs for those 12 files and adapting the regression workflow. Compare to release base confirmed only 13 changed files (including workflow). [6b8ad92](https://github.com/hp8crn9vmd-code/DriveBridge/commit/6b8ad923acea518853ae78cb785436f46bb7f0e5) triggers strict combined debug verification and asserts the four release-only files unchanged. [Run 48054716046](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48054716046) status pending. No production signing or publishing triggered; existing signed draft and main source unmodified. Combined tree not yet verified; physical audio/USB and API37 runtime remain open.

## EV-081 — API37 independent authenticated display-proof candidate (2026-12-08)

Exact API37 diagnostic run 48043985360 established local DisplayInfo constructor and alternate displayId field access failures, while native VDM host reported a positive group. AOSP public Display/VirtualDevice APIs do not provide the required group readback. Candidate on audit/db-p02-vdm-latency uses the separate existing HMAC-authenticated, PID/UID-pinned ShellPanelHelper, independently of VDM host claims. Read-only wire opcode 11, fixed shell owner 2000, positive display ID/group, no arbitrary command/UID, fresh direct IDisplayManager snapshot with exact ID/group/owner and trusted/always-unlocked flags. Wire/client 820c78f/0107cb3, helper b3f9934, proof policy 49a1cd8, gateway f89fd85, scoped wake-lock ee8c629. Known local mismatch is never overridden. Family, producer, display validity and group checked again after proof; unavailable helper fails closed. No hidden API exemption or lowering target SDK. Existing shell helper framework access is still platform-dependent. No proof caching; additional latency to be measured. Older running helper may require fresh activation. Test host d6a9607 and scene 7169fa9/fa4a309 launch actual authenticated helper and require positive proof, wrong group and primary-display rejection. Four named policy tests 4a51cbc. [366809d](https://github.com/hp8crn9vmd-code/DriveBridge/commit/366809d7d40da530fd321ce4612837c8699c9c) enables exact API37.0 KVM replay and named XML gates. New run not yet visible. Release-base integration run 48054716046 was in progress at inspection. No compile, runtime, latency, Samsung device, physical USB or release pass claimed for this candidate; not merged into release base.

## EV-082 — Release-base integration passed; API37 candidate reached runtime gate (2026-12-08)

[Run 48054716046](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48054716046), exact source 6b8ad923acea518853ae78cb785436f46bb7f0e5, job 147439517476: SUCCESS all 13 reported steps, release-only file comparison passed. App 1481 tests/28 skipped, SDK 18/0 skipped, 1471 passed, zero errors/failures, all 14 named field regressions true. Debug APK 20226008 bytes, SHA-256 226385b308ae3851da25855a56910b22f75e724f8a849dade4a71d41237230d5. Artifact 16165054395, 10008018 bytes, upload SHA-256 3218d74bf85515f57576013a4ea422bdff54add1eea2abf7673149be4771a53c; archive not independently downloaded. API37 initial run [48055750520](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48055750520), exact 366809d7, job 147440685623: strict debug/instrumentation build, required named policy XML gate and KVM preparation succeeded; exact API37 runtime step in progress. Initial run was not visible through commit-run query at first inspection; an additional workflow-only update [759abec](https://github.com/hp8crn9vmd-code/DriveBridge/commit/759abec86a6b80b218aa6f9291b600ffadb87406) adds dispatch/path triggers and fresh strict task execution with dependency cache enabled. [Run 48056533778](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48056533778), job 147443368189, strict build in progress. Both runs now confirmed via repository Actions listing; no production source difference between them. No runtime pass or latency measurement yet. No new signing or publication; API37 candidate remains separate from verified release-base integration. Do not start additional identical replay while these runs are active.

## EV-083 — API37 independent display proof passed twice; combined candidate prepared (2026-12-08)

[Run 48055750520](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48055750520), job 147440685623, source 366809d7; [run 48056533778](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48056533778), job 147443368189, source 759abec8: both SUCCESS all 14 reported steps. Each strict build reported app 1471 tests/28 skipped and SDK 18/0 skipped = 1461 passed, zero errors/failures, all four named proof cases true. Both exact API37 KVM runs completed the production gateway/independent helper positive proof, wrong-group rejection, primary display rejection, external fixture child touches and frame observations, six windows of 12 samples (72 per run), secure lock with phone OFF and child ON through 180s, instrumentation code -1 and threeMinutesSecureLockedRawInputCompleted=true. At locked180s, RPC medians 6.462/7.431 ms, raw frame medians 36.990/37.394 ms, framework dispatch medians 3/3 ms; awake raw frame medians 109.299/127.581 ms. No phase p95 (12 samples), no HSD comparison, no 1000-event B07 pass, no CarLife/USB touch-to-photon claim or physical device evidence. Artifacts 16164314343 (105978 bytes, upload SHA-256 ccd984bba00a95cf2caf8fec26c5c422545ba0ddee5d4d32c4a745bd27566de4), 16165453383 (104565 bytes, upload SHA-256 97b648404082272817b761ea6decc6ea862ea767dbeae269c0f6af2ac2aa6875); archives not independently downloaded. Verified release integration base 6b8ad923 preserved; compared changes against common ancestor, no overlap in selected ten Android files and three API37 replay scripts. Copied exact verified blobs into [c92594a](https://github.com/hp8crn9vmd-code/DriveBridge/commit/c92594a05597fd6199a5f476216c1a5dfc3ac8c4) on audit/db-p02-release-integration, adapted replay workflow, excluded unrelated TLS test/other audit workflows. [e2e414c](https://github.com/hp8crn9vmd-code/DriveBridge/commit/e2e414c20ed636eed58351b642404c981ed00b26) requires all 18 named field/API37 regression tests and exact runtime gate on combined tree. [Run 48058500257](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48058500257) status in_progress. No signed rebuild/publication, combined pass or Samsung/Honda field acceptance claimed.

## EV-084 — Signed 0.6.22 review preparation, gated on combined API37 run (2026-12-08)

Combined source [e2e414c](https://github.com/hp8crn9vmd-code/DriveBridge/commit/e2e414c20ed636eed58351b642404c981ed00b26), [run 48058500257](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48058500257), job 147450138773: reviewed metadata/wrapper and SDK gate passed; strict compile/tests in progress at inspection. Current releases listing confirms v0.6.21 remains draft/prerelease and v0.6.20 is published. Prepared separate audit/db-p02-signed-preparation at [b144419](https://github.com/hp8crn9vmd-code/DriveBridge/commit/b14441926e6df8acd1f48edefe96d4ca782e6054), versionName 0.6.22/versionCode 65. Comparison confirms exactly four changed paths: production workflow, version settings, upgrade assertion script and review notes. Workflow checks exact successful run 48058500257, pinned head/branch/workflow ID, required completed job/step outcomes, ancestry and allowed path diff before accessing signing credentials; version and upgrade script changes are compared to exact expected transformations. Previous published 0.6.20 APK hash and signer continuity, real API36 run-as upgrade and draft-only creation remain required. No release-candidate/0.6.22 trigger branch created, signing not started; workflow preparation not executed or verified. No public publication, physical Samsung/Honda claim or DB-P03 transition. The API37 runtime evidence is currently from debug builds, not a signed candidate.

## EV-085 — Combined Android 17 and field regression gates passed; signed 0.6.22 triggered (2026-12-08)

[Run 48058500257](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48058500257), exact e2e414c20ed636eed58351b642404c981ed00b26, job 147450138773: SUCCESS all 14 reported steps. Strict build evidence JSON reports app 1491 tests including 28 skipped, SDK 18 tests with zero skips; 1481 passed, no errors/failures, all 18 named field and VDM regression tests true. Exact API37 runtime: 72 local input/frame observations, instrumentation code -1, threeMinutesSecureLockedRawInputCompleted=true, phone OFF and child ON in every locked window through 180s. At 180s median RPC 4.878ms, raw local frame 36.065ms, framework dispatch 3ms; awake raw frame median 79.687ms and maximum 695.361ms. No p95 claim, no physical USB/CarLife latency or Samsung/Honda field pass. Artifact 16165849459, 106744 bytes, upload SHA-256 671a6290fb30305da73f4e524093ac8e412e613b0c2e205f16c06fdceb4cb678; archive not independently downloaded. Created release-candidate/0.6.22 from prepared b144419; workflow-only name change [9c1e52b](https://github.com/hp8crn9vmd-code/DriveBridge/commit/9c1e52bb74f528867cba013e885ee170ec171159) triggered [run 48060012602](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48060012602), confirmed by repository Actions listing, queued at discovery. Signing gate still checks pinned successful combined source, allowed version-only changes and ancestry; production certificate continuity, signed upgrade and draft review remain required. No signed APK or release result yet. Existing releases unchanged, no DB-P03 acceptance.

## EV-086 — Signed 0.6.22 review candidate built and upgrade verified (2026-12-08)

[Run 48060012602](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48060012602), exact source 9c1e52bb74f528867cba013e885ee170ec171159: all three jobs and 27 reported steps SUCCESS (build 147455375816, activation-runtime 147458045299, draft-review-release 147459317084). The pinned combined API37 gate passed, production signing configuration and certificate continuity against published 0.6.20 passed, English inventory empty, strict app 1491 tests/28 skipped and SDK 18/0 skipped = 1481 passed, no errors/failures. Package com.headswap.desk, version 0.6.22/code 65, compile SDK 37, activation-compatible debuggable manifest with production certificate (trusted ADB hosts only). API36 real signed upgrade reported SIGNED_UPGRADE_UID_PRIVATE_DATA_AND_SETUP=PASS, preserving UID/private fixture data and setup launch. Build artifact 16168127070 (8604971 bytes, SHA-256 082c0e294d9ae3679569c96ce484c3d73c1cff0830aeefcd41308679080cbf45); upgrade artifact 16167871892 (398 bytes, SHA-256 94fc2f4c2864559519d11891ba5c1799fd6f1ef9227636953741db9b83d0c7ac). CI download digests matched and SHA256SUMS check passed in both downstream jobs. GitHub release listing confirms [draft v0.6.22](https://github.com/hp8crn9vmd-code/DriveBridge/releases/tag/untagged-6edd61aaacaf5d454aad), ID 473710644, prerelease, exact source target, 15 assets. APK asset 850389114, 20076888 bytes, API-reported SHA-256 83719a8cfbf40c98528e595669ca2ea560d4bbf1ad1e5e44340782c8a2152d5b. No independent local download/reverification of APK or archives. No public stable publication. API37 runtime acceptance is for the combined debug source, not the signed binary; physical Samsung/Honda, audible audio, full-screen receiver behavior, and end-to-end CarLife/USB latency remain open. No DB-P03 acceptance.

## EV-087 — Exact signed 0.6.22 API37 runtime verification initiated (2026-12-08)

Created isolated audit/db-p02-signed-api37 from signed release source 9c1e52bb74f528867cba013e885ee170ec171159. [68a35ee](https://github.com/hp8crn9vmd-code/DriveBridge/commit/68a35eeb6d20c2d64fd1dd3a4556288bbe1600a4) permits explicit pinned host and fixture paths in the disposable emulator harness, verifies the host APK digest before installation and again after pulling the installed base APK, and asserts version code 65/version name 0.6.22. [e192f0e](https://github.com/hp8crn9vmd-code/DriveBridge/commit/e192f0eea7bb2b8105e9317a58967b0edf9adacc) downloads the exact existing signed build artifact from run 48060012602, checks its checksum manifest and pinned APK SHA-256 83719a8cfbf40c98528e595669ca2ea560d4bbf1ad1e5e44340782c8a2152d5b, requires unchanged application and test source and reviewed strict dependency metadata, compiles instrumentation only, signs the temporary instrumentation fixture to match the production certificate using existing CI secrets, and checks signer equality. The signing key is temporary and removed by trap; the signed fixture is confined to the disposable runner and not uploaded, and only evidence directories are uploaded. No host APK rebuild or modification, no publication, and no production application source change. [Run 48061975289](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48061975289) confirmed queued. No signed API37 runtime result yet; physical Samsung/Honda, CarLife transport and DB-P03 acceptance remain open.

## EV-088 — Signed API37 replay blocked by certificate report labels; exact digest gate corrected (2026-12-08)

[Run 48061975289](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48061975289), job 147462118892: immutable source/metadata, pinned signed artifact checksum and strict fixture compilation passed. The signer comparison failed because apksigner reported the same SHA-256 certificate digest with different scheme labels: V2 Signer versus V3.0 Signer, both 8868f62e6b5a9a6de7702a512c014fb9a0678773770d868f59f097346259db27. Runtime step skipped; no signed API37 result. Evidence artifact 16167947338, 4980 bytes, upload SHA-256 7d07aea424d7cf4bc8176681c7f1a53cdd7844ed59f980e513820a886bf06c81 (archive not independently downloaded). [fd337bc](https://github.com/hp8crn9vmd-code/DriveBridge/commit/fd337bc853e189883cbaee8ca90081b6065b6b14) changes only the isolated audit workflow: require well-formed certificate digests from successful apksigner verification, pin the exact observed digest and reject missing, malformed or additional distinct digests; ignore scheme labels, not certificate identity. Host APK, production source, dependency policy and release unchanged. [Run 48062727417](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48062727417) status in_progress. No signed runtime or physical field pass, no publication, no phase transition.

## EV-089 — Exact signed DriveBridge 0.6.22 passes Android 17 runtime (2026-12-08)

[Run 48062727417](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48062727417), job 147464716080, audit workflow source fd337bc853e189883cbaee8ca90081b6065b6b14: SUCCESS all 18 reported steps. Downloaded release artifact digest matched 082c0e294d9ae3679569c96ce484c3d73c1cff0830aeefcd41308679080cbf45. PINNED_HOST_AND_FIXTURE_CERTIFICATE_SHA256=PASS for production certificate 8868f62e6b5a9a6de7702a512c014fb9a0678773770d868f59f097346259db27. Exact existing host APK SHA-256 83719a8cfbf40c98528e595669ca2ea560d4bbf1ad1e5e44340782c8a2152d5b passed before install and again on pulled installed base APK; package versionCode=65, versionName=0.6.22, minSdk=33, targetSdk=37. No host rebuild. Production gateway/independent helper and actual local child input/frame probe passed on exact API37.0 KVM emulator: six phases with 12 observations each (72 total), secure lock and primary OFF/child ON through 180s, instrumentation code -1, threeMinutesSecureLockedRawInputCompleted=true. At locked180s RPC median 6.231 ms, raw local frame median 36.969 ms, framework dispatch median 3 ms; awake raw frame median 98.978 ms and maximum 340.534 ms. No phase p95, no deep idle/power-save coverage, no USB/CarLife touch-to-photon or matched HSD result, no B07 1000-event acceptance. Evidence artifact 16169796031, 109135 bytes, upload SHA-256 acab4b8d2ee9aed248d76d92763dc57d06498bfe3801dbcba6b32d6aff6850b4; archive not independently downloaded. Signed temporary fixture removed and not published. This closes the scoped API37 display-group runtime blocker for the exact signed review APK on the tested emulator. Physical Samsung/Honda, audible output, unlock recovery, full-screen receiver behavior and remaining benchmark/phase acceptance gates are open. Draft release unchanged; no stable publication or DB-P03 transition.

## EV-090 — Exact signed APK local input and panel continuity stress initiated (2026-12-08)

Created separate audit/db-p02-signed-input-stress from successful signed API37 audit fd337bc. Fixture [2234f67](https://github.com/hp8crn9vmd-code/DriveBridge/commit/2234f67343747c524576bf5ec2beed47fba7269a) independently encodes DOWN, UP and CANCEL counters into synthetic frames. [4561ae2](https://github.com/hp8crn9vmd-code/DriveBridge/commit/4561ae202b39ba1d0fad6f3708165fb1525ebc15) specifies ten nonsecure phone panel OFF/ON cycles, 25 sequential tap pairs per state (500 pairs/1000 DOWN+UP events), matching cumulative counters, zero cancellation, stable child display, before/after state checks and independently verified group after every window. Credential-entry automation was not available through the repository tool; no credential changes are made, and repeated secure unlock remains open. [7abc138](https://github.com/hp8crn9vmd-code/DriveBridge/commit/7abc1380d637ee444f28cbc3c0f1dbdbd9ea53be) adds strict summary and ten positive/negative assertions; per-phase descriptive p95 from 25 tap pairs, no pooling or transport comparison. Harness 8761de7 requires exact completion markers and bounded runtime. [68be51b](https://github.com/hp8crn9vmd-code/DriveBridge/commit/68be51b908f64c3f66ba711a56c292df20840b1a) restricts changed files to QA fixture/probe/scripts/workflow, retains pinned signed 0.6.22 APK and production signer verification, verifies installed bytes, and removes temporary signed instrumentation without publishing it. [Run 48064862977](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48064862977) confirmed queued. New fixture and summary not yet executed or verified; 1000 events are planned, not passed. No production source/release change; no physical USB/CarLife, repeated secure unlock, full B07/B11, matched HSD or DB-P03 acceptance claimed.

## EV-091 — Exact signed 0.6.22 local input stress passed (2026-12-08)

[Run 48064862977](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48064862977), source 68be51b908f64c3f66ba711a56c292df20840b1a, job 147472111846: SUCCESS all 18 reported steps. Pinned host artifact and installed APK digest, signer equality and strict fixture build passed. Summary self-test passed ten assertions before and after runtime. Instrumentation code -1, signedLocalInputStressCompleted=true, verifiedTouchEvents=1000, completedPanelCycles=10. Exact signed host on API37: 500 sequential tap pairs, 20 windows of 25 pairs, matching cumulative DOWN/UP and zero CANCEL, child display ID 3 retained and ON in every window; nonsecure phone panel OFF/ON as expected. At cycle10 OFF/ON raw local frame medians 40.916/41.457 ms, descriptive nearest-rank p95 45.676/45.164 ms, RPC medians 4.709/4.439 ms and framework dispatch medians 2/2 ms. Across windows maximum raw frame observation 334.294 ms (cycle2 OFF), early warmup variability remains; no pooled percentiles or causal optimization claim. No duplicate/missing counts observed in synthetic tap sequence. Evidence artifact 16170192477, 42552 bytes, upload SHA-256 2255e2737e0b6a3ed2812ab7f92aaf692879c381a7d3a9ab35e7d67ddff55c0d; not independently downloaded. [Field screening protocol c97df73](https://github.com/hp8crn9vmd-code/DriveBridge/commit/c97df7309b4f73cf4e212c92b5d421dfe6051589) prepared, not executed. B07/B11 remain PARTIAL: no CarLife transport, physical touch-to-photon, repeated secure unlock, gestures/multitouch or matched HSD trial. Signed host APK unchanged; draft release and DB-P02 status unchanged.

## EV-092 — Signed API37 IME and playback capture checks initiated (2026-12-08)

Created separate audit/db-p02-signed-ime-audio from successful signed API37 audit fd337bc853e189883cbaee8ca90081b6065b6b14. Existing production VDM functional probes and application source remain unchanged. [bcb0e1d](https://github.com/hp8crn9vmd-code/DriveBridge/commit/bcb0e1de118ace532bf917792c9b42fb93bfa4b2) runs local IME and playback-capture probes separately on a disposable API37 emulator, requiring successful instrumentation status, actual local keyboard visibility while the phone panel is OFF, synthetic character entry and single-back dismissal with field state preserved, and external-UID synthetic playback capture with phone panel OFF. Audio evidence checks at least 24000 frames per usage, expected 1000Hz or 1500Hz tone, excluded alarm usage with zero matching windows, and at least three matching windows for media, navigation and assistant. Independent failures are retained; no claim of physical speaker output, concurrent audio sources, CarLife receiver delivery or Honda source-switch recovery. [3991e91](https://github.com/hp8crn9vmd-code/DriveBridge/commit/3991e917b8b2a59d92c456bf9568de7fb49d03bf) retains strict dependency verification, exact production source gate, pinned signed 0.6.22 APK and certificate verification, installed APK digest check, and temporary signed instrumentation cleanup. [Run 48066280150](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48066280150) confirmed queued. Runtime results pending; no host APK change, public release or DB-P03 transition.

## EV-093 — Fifty subsequent local reconnects prepared on exact 0.6.22 source (2026-12-08)

Signed IME/audio [run 48066280150](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48066280150), job 147477035665: immutable source/dependency checks, pinned release artifact, unchanged fixture build, signer match and KVM passed; runtime in progress at inspection. No IME/audio result yet. Reviewed exact signed source 9c1e52b release DebugTransport.kt: port/connect return null and tcp6/wifiB false; preserve this intentional restriction. Isolated audit/db-p02-local-reconnect-50 [b6be0d7](https://github.com/hp8crn9vmd-code/DriveBridge/commit/b6be0d795025aec635af2fa3bd7271ad05219c85) changes only QA scripts/workflow, reuses EV-056 local pre-auth greeting and terminal marker gates, builds Debug from exact 0.6.22 source with strict dependency verification, and requests 51 sessions including 50 subsequent explicit local reconnects on API36 (same API as EV-056). Requires same process, exact session and terminal counts, no extra terminal after final session, expected pre-auth counters, zero authentication/video evidence; records min/median/mean/max/nearest-rank p95 per metric. [Run 48066868315](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48066868315) queued at inspection. No runtime pass yet, no signed host modification, no physical USB, automatic recovery, app state restoration or matched HSD comparison. B12 and DB-P02 remain open.

## EV-094 — Signed API37 IME/audio runtime blockers isolated (2026-12-08)

[Run 48066280150](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48066280150), job 147477035665, exact signed host and installed APK hash, strict build and signer gates passed; runtime FAILED. IME stopped at VdmFunctionalProbe.kt:74 initial gateway childImeVisibility == 0 assertion; fixture reported display=3 ime=false, so unknown versus visible gateway state was not yet distinguished. Audio stopped before PCM analysis at Scene.onDisplay line 229 with NoSuchFieldException: displayId on reflected running task; no actual usage capture result. Both instrumentation codes 0. Artifact 16169189336, 23045 bytes, upload SHA-256 1424b6bfa8e35c29b8722e38799ff91e15bebb7fd617e0d93951f2688b585e4a; not independently downloaded. [f97803a](https://github.com/hp8crn9vmd-code/DriveBridge/commit/f97803a666c19210e22e4d3732358c1f752719c7) changes only QA probe: retain strict initial IME assertion while emitting actual visibility, fixture state, API availability and direct observation exception class chain; replace unavailable task-field reflection with exact class and child display ID in visible input-window observations, matching existing input fixture approach. [12e8bc5](https://github.com/hp8crn9vmd-code/DriveBridge/commit/12e8bc523708fc570d7036a184b8dd20aec21056) permits only that test change plus prior QA workflow/harness, preserves exact signed host and dependency gates. [Run 48067918105](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48067918105) confirmed queued; local reconnect run 48066868315 build/KVM passed, runtime in progress. No IME or audio pass claimed, no production APK modification, no physical USB or DB-P03 transition.

## EV-095 — Signed audio and local reconnect pass; native VDM IME repair candidate (2026-12-08)

[Run 48067918105](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48067918105), job 147482726423, exact signed APK: IME failed with initialGatewayImeVisibility=-1, activationImeAvailable=false and directImeObservation=NoSuchFieldException while fixture ime=false. Independent audio probe passed code -1 and VDM_AUDIO_USAGE_GATE=PASS, external UID and phone OFF: media 162752 frames/156 matching windows, navigation 161792/152, assistant 162752/156, all peak 12000; alarm 162752 frames/zero matching windows/peak zero. Synthetic local capture, not audible Honda receiver. Artifact 16171297524, 22926 bytes, upload SHA256 f94c55153a674ff9ed03d8db70f4af33430bbfa5e3231e466694dbb7b26c1c61. [Run 48066868315](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48066868315), job 147479055357, all 14 steps success: API36 Debug 51/51 local pre-auth sessions, 50 subsequent explicit connections. Median/P95 (ms): start-to-accept 85.396/268.463, greeting 31.132/130.759, close-to-terminal observation 150.188/589.442. Max greeting 1224.268 ms. No USB or automatic recovery claim. Artifact 16171246817, 7443 bytes, upload SHA256 92cd515846c0cd57b057c28e809a39d8cbfba63bf5e19a4a3616168cb7b8a4ca. Neither archive independently downloaded. [1a8a93d](https://github.com/hp8crn9vmd-code/DriveBridge/commit/1a8a93d1df6314d1f3041a1d3921006c87b5f41d) on audit/db-p02-vdm-ime-owner appends two AIDL operations without reordering existing transactions; uses current native owner's existing keyboard policy API, checks live producer, owned slot, positive expected group, valid trusted independently grouped display, shell owner and existing display-name/type/owner check before operations. Gateway selects the VDM session and rechecks identity, reports unavailable rather than false on error; legacy app-owned path retained. QA adds primary, foreign, wrong-token and released-child rejection assertions. [b4ba4d3](https://github.com/hp8crn9vmd-code/DriveBridge/commit/b4ba4d3940fb8329221c1d7263edfb43217d35b7) requires rejection markers. [0a3b2a8](https://github.com/hp8crn9vmd-code/DriveBridge/commit/0a3b2a89b3b3367a6b5786a50c1e0d4e1c32a5bd) starts strict build/unit regression and IME/audio probes on API37 candidate debug build. No production signing, publication or pass of this new candidate yet. 0.6.22 draft unchanged. DB-P02 open.

## EV-096 — Cross-version compatibility matrix initiated (2026-12-08)

The supported minimum remains API33 (Android 13), target API37. API37 native VDM IME changes must not regress the pre-37 routes. Isolated audit/db-p02-api33-36-compatibility [74c8c79](https://github.com/hp8crn9vmd-code/DriveBridge/commit/74c8c791fcff02313a692aa11485bbce2a0f957f) differs from IME repair candidate 0a3b2a89b3b3367a6b5786a50c1e0d4e1c32a5bd only by its new QA workflow. Builds one shared debug APK and instrumentation APK under strict dependency verification, checks their hashes independently on four emulator APIs (33/34/35/36), exercises six existing probes per API: first-run/migration, offline IME, density isolation, hardware input, audio capture categories, display isolation capability. Matrix fail-fast disabled, two parallel jobs maximum; preserve independent evidence, no production signing or APK publication. Display isolation probe can report unsupported capability without treating it as an isolation pass. API37 repair run 48070448912 separately in progress. [Matrix run 48070792257](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48070792257) in_progress at inspection. No results claimed, Android 12 remains outside current scope, no OEM-specific or physical USB compatibility claim. Require evidence per API rather than infer compatibility from API37; signed 0.6.22 unchanged.

## EV-097 — Correct SDK test evidence path without weakening gate (2026-12-08)

[Run 48070448912](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48070448912), job 147491582062: strict Gradle regression and debug APK build succeeded (3m7s); evidence collection failed AssertionError: desktop-panel-sdk because workflow incorrectly searched android/desktop-panel-sdk/build/test-results instead of sdk/desktop-panel-v1/build/test-results. Runtime skipped, no IME repair pass. Artifact 16170784303 (4915 bytes, upload SHA256 876aee1f99bb4b08fdaf73bf895d631302108037ae9acf5a4cc34f3e6cc5b4b9), not independently downloaded. [de83ca8](https://github.com/hp8crn9vmd-code/DriveBridge/commit/de83ca85e860b3e6b0323d5de2111a3665b3c2da) changes workflow only, uses proven SDK XML path from combined run 48058500257, retains zero failures/errors, >=1463 app passes, >=18 SDK passes, <=28 app skips and zero SDK skips, additionally requires all 18 named display-proof/field regression cases from previous combined gate. [Retry 48071611638](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48071611638) in progress. Legacy matrix [48070792257](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48070792257) common APK build passed, API33/34 jobs entered runtime, API35/36 queued at jobs inspection. No runtime compatibility result yet. Candidate production code unchanged by retry, signed 0.6.22 unchanged.

## EV-098 — API37 native-owner IME repair passed; legacy matrix harness corrected (2026-12-08)

[Run 48071611638](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48071611638), source de83ca85e860b3e6b0323d5de2111a3665b3c2da, job 147495625894, SUCCESS 15/15 steps. Strict build: app 1491 total/28 skipped, SDK 18/0 skipped, 1481 passed overall, zero failures/errors; all 18 named regression cases true. Both instrumentation codes -1, initialGatewayImeVisibility=0 despite activationImeAvailable=false, localImeVisibleWithPhoneOff=true, textEnteredAndSingleBackKeepsField=true, imeRejectsPrimaryForeignAndWrongToken=true, imeRejectsReleasedChild=true. Audio external UID with phone OFF: media 162688 frames/156 matching windows, navigation 162752/156, assistant 162752/151, peak 12000; alarm 162752/0 matching/peak zero. VDM_AUDIO_USAGE_GATE=PASS and API37_VDM_OWNER_IME_AND_AUDIO=PASS. Debug candidate, not signed 0.6.22; no physical CarLife evidence. Artifact 16172574419, 72902 bytes, upload SHA256 5354d2bcd5bb4ed952ac8115f864827d9e90efecbf9c9d90582a53cedd1be6cd, not independently downloaded.

Legacy [48070792257](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48070792257): common debug host/test build passed, API33/34/35/36 jobs failed because emulator-runner executes each script line separately; shell for loop failed before probes, not evidence of application incompatibility. API34 log explicitly confirms installation of both APKs succeeded. Shared artifact 16172611068, 8945103 bytes, upload SHA256 050b9280e5bade8286445e820b7a711aed66e9c2d5e85f738f6e4654aed84be1, host SHA256 2054507ee76f39a53656ac664f171834de0db72064d7f21ffaf959aac11dee2a, test SHA256 a30985fb92adab3f83c1a13671d13ded0b6dada35bb56c7dec47b95e730f1ed6. [9594434](https://github.com/hp8crn9vmd-code/DriveBridge/commit/9594434e15987e6c75a972a146bf1394a5b16319) moves original six-probe loop to one Bash file; [b49c8c9](https://github.com/hp8crn9vmd-code/DriveBridge/commit/b49c8c9e62ad914a0a9f5475f8ea857af91875d5) checks syntax and reuses exact previous artifact with SHA256SUMS verification, one shell invocation per API, no rebuild or host change. [Retry 48073352646](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48073352646) queued. No legacy runtime passes claimed. DB-P02 remains open, signed release unchanged.

## EV-099 — Legacy compatibility runtime results and activated-route replay (2026-12-08)

[48073352646](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48073352646) ran all six probes on each API33/34/35/36 using identical previously built host/test APKs. All four APIs: density primaryUnchanged=true, synthetic PCM capture media/navigation/assistant peak 12000 and alarm zero matching windows/peak zero, independent=true with phone state OFF (1) and projection ON (2), nonsecure keyguard, instrumentation code -1 for these three probes. 12/24 pass; 12/24 fail. All four first-run failures at FirstRunProbe.kt:59 (stale clean-default DriveDeck assertion; DexPrefs and onboarding specify Android Desktop), offline-ime at line 27 (no authenticated helper and offline API availability check), hardware-input at line 55 (Cannot verify display owner; local reflection unavailable and helper absent). Do not classify these failures as fixed or treat offline/activated functionality as interchangeable. Artifact IDs API33 16173922405, API34 16171804437, API35 16173821994, API36 16172529004; logs inspected, archives not independently downloaded. [adaa83b](https://github.com/hp8crn9vmd-code/DriveBridge/commit/adaa83b56ed2949e01faaa658123f6eb877179f6) corrects test-only first-run default and explicitly selects legacy DriveDeck before testing its permissions; pre-37 VdmProbeHost starts existing authenticated shell helper in disposable QA, no VDM creation. Separate helper-ime probe requires actual display ownership, applied LOCAL route and hidden IME readback for parent/children, retaining original offline probe and its unavailable failure. [39991ac](https://github.com/hp8crn9vmd-code/DriveBridge/commit/39991ac7f2955734acf86385078ae411b11c03d7) adds seventh probe without dropping existing gates. [3a96006](https://github.com/hp8crn9vmd-code/DriveBridge/commit/3a96006e9cc87cd08baa5d59c2989f8d5812da86) builds once with strict verification and replays same new artifacts on four APIs, production source unchanged. [Run 48077987864](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48077987864) in_progress at inspection. Offline support remains unresolved; no final matrix pass, no release signing or publication. API37 repair verified in EV-098, not merged.

## EV-100 — Activated legacy routes verified on API33–36 (2026-12-08)

[Run 48077987864](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48077987864): strict common APK build passed; all 28 probes executed across API33/34/35/36. 20/28 pass, 8 fail. All four helper-ime probes returned code -1 with child1=3, child2=4, actual owner proof, LOCAL route confirmation and hidden IME readback. All four hardware-input probes returned code -1 and all five behavioral markers true (doubleBackHome, focusFollowsTwoChildTouches, localActionInterruptsDoubleBack, modalBackSharesDoubleBackSequence, rotaryAndOkOnFocusedChild). Density, synthetic audio categories and nonsecure panel isolation passed on all four APIs. Helper IME route/readback is not yet full text-entry proof. Offline-ime returned code 0 and offlineImeAvailable=false on every API; not waived, no bypass or production change. First-run API33 failed at focus wait for wizard; API34/35/36 reached the corrected Android Desktop default and legacy missing-component permissions readback, then failed stale permission-section expectations at FirstRunProbe.kt:112. Artifact IDs API33 16176611819, API34 16175292531, API35 16174683767, API36 16175804535; logs inspected, archives not independently downloaded. [0d5463b](https://github.com/hp8crn9vmd-code/DriveBridge/commit/0d5463bb44c24676c7bfc095b9cb10d71a13249e) aligns QA with actual DriveBridge permissions heading and excludes legacy component permissions on built-in profile, preserves disabled Finish setup and permission checks, replaces focus listener with bounded polling of actual attached/shown/focused state. [a65f092](https://github.com/hp8crn9vmd-code/DriveBridge/commit/a65f0925db6dd17712cb0e52be7dcc1090261a43) triggers seven-probe matrix, no production source changes. [Run 48082914850](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48082914850) in_progress at inspection. Signed 0.6.22 unchanged; DB-P02 open; no physical USB or automatic recovery claim.

## EV-101 — Legacy onboarding passes; functional keyboard matrix initiated (2026-12-08)

[Run 48082914850](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48082914850), common build success, all 28 probes executed. API33/34/35/36 each passed 6/7: first-run/migration/explicit close and resume, authenticated helper IME route/readback, density, hardware input (all five markers), synthetic audio categories, nonsecure panel isolation. Total 24/28; four offline-ime failures remain with offlineImeAvailable=false and code 0. First-run checks now pass real built-in default, missing legacy component permission screen without granting listener access, profile-specific permissions, disabled Finish setup before activation, Back and resumed activation step. This does not establish actual activation completion. Artifact IDs API33 16178297807, API34 16178291751, API35 16177879603, API36 16176979199; logs inspected, archives not independently downloaded. [0cd9f62](https://github.com/hp8crn9vmd-code/DriveBridge/commit/0cd9f62943965b7f9135cccb8923bde8ff66ff78) extends existing functional IME fixture to authenticated legacy path using helper-confirmed registration and independent display flags plus actual phone-OFF/child-ON checks (no claim of known framework group when unavailable). Requires confirmed IME route, exact child input-window identity, actual insets visibility and pixel change, synthetic character entry, single Back retains text, rejection of primary/foreign/wrong-token/released display. API37 audio guard retained; no production changes. [b3014f3](https://github.com/hp8crn9vmd-code/DriveBridge/commit/b3014f3eb5ba33f3473752669c6794b5911461f8) adds eighth probe and requires all four result markers; original offline probe remains. [e9c6b1b](https://github.com/hp8crn9vmd-code/DriveBridge/commit/e9c6b1bb0f9172d4713f93dca04ebb62f408f537) triggers strict shared debug build and 32-probe matrix. [Run 48086835439](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48086835439) in_progress at inspection. No functional legacy keyboard pass yet, no offline waiver, production APK or release change; DB-P02 remains open.

## EV-102 — Authenticated legacy helper reconnect probe initiated (2026-12-08)

Functional legacy keyboard matrix [48086835439](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48086835439) still in progress at initial inspection; no functional result claimed. Reviewed existing production heartbeat, authenticated helper client and scoped IME route retry. Offline API availability remains false in previous four emulator tests; do not bypass owner proof or equate a helper socket reconnect with offline support. Isolated audit/db-p02-legacy-helper-reconnect [18576a4](https://github.com/hp8crn9vmd-code/DriveBridge/commit/18576a43dac2ed5c9696e058e45fc18a832354e2) adds test-only EOF of existing authenticated helper socket, waits up to 10 seconds for fresh connection identity, requires same live child, fresh parent/child owner checks, route refresh and actual hidden IME readback, records reconnect duration; no credential or production changes. [3b21b34](https://github.com/hp8crn9vmd-code/DriveBridge/commit/3b21b3476c50487443c9109f6666930f908b2660) requires exact markers; [ecf08ed](https://github.com/hp8crn9vmd-code/DriveBridge/commit/ecf08ed6dfe0edb05018e34236e798ebe068334c) scopes independent four-API workflow to these QA changes and strict shared debug build. [Run 48087315942](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48087315942) in_progress at inspection. This focused test does not replace the 32-probe matrix or prove worker death, physical USB handoff, or offline IME. Signed 0.6.22 unchanged, DB-P02 open.

## EV-103 — Legacy functional IME power-state blocker isolated for diagnosis (2026-12-08)

Partial results from [48086835439](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48086835439): API33 job 147551127030 and API34 job 147551127297 completed failure; both passed setup, helper IME route, density, hardware input and nonsecure isolation, both failed offline IME availability and functional IME at VdmFunctionalProbe.kt:102 waiting for keyboard visible after phone sleep and child touch. Both initialGatewayImeVisibility=0, imeRejectsPrimaryForeignAndWrongToken=true, fixture display=6 ime=false text empty. API33 audio passed, API34 alarm/media/navigation passed but assistant measurement stopped at RegisteredPlaybackMix.kt:47 (registered audio route did not create initialized source); previous successful audio trials do not establish stability. API33 6/8, API34 5/8. Artifact IDs 16179347547 and 16180163134, not independently downloaded. API35/36 and helper reconnect run 48087315942 not finalized at inspection. [9f69dc2](https://github.com/hp8crn9vmd-code/DriveBridge/commit/9f69dc26b5b124a3924dfa858c79a306154ee286) changes QA only, adds independent awake IME scenario on API33/34, retains phone-OFF test and all original text/visibility/ownership gates, captures exact stage, phone/child states and gateway visibility, retrieves emulator-only failure screenshots and input/window diagnostics into per-probe artifacts. [Run 48088182051](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48088182051) in_progress at inspection. No causal claim beyond observed failure; no production changes, no offline waiver, no physical USB evidence. DB-P02 remains open.

## EV-104 — API35 functional IME success and helper harness syntax repair (2026-12-08)

[Run 48086835439](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48086835439), API35 job 147551127128: 7/8 probes passed, functional IME code -1 with localImeVisibleWithPhoneOff=true, textEnteredAndSingleBackKeepsField=true, primary/foreign/wrong-token and released-child rejection true. Audio all four categories passed, setup/density/input/isolation/helper route passed. Offline IME unavailable remains the only failed API35 probe. Artifact 16180581362, 2887 bytes, not independently downloaded. API36 still executing at inspection. [Helper run 48087315942](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48087315942) strict shared APK build succeeded, all four runtime jobs stopped before instrumentation at Bash syntax check (unmatched quote from malformed test-script replacement, not evidence of helper failure). Archive 16180046818, 8947160 bytes, SHA256 117b5587f8bcf54491ddef193450fc06399bc0d57fe2419d0d247773015d0b5f matched in API33 download log. [a55ab2f](https://github.com/hp8crn9vmd-code/DriveBridge/commit/a55ab2f86b540f525caf24171a549793d9a968e7) replaces harness with literal focused script retaining exact success and reconnect markers; [4d56e77](https://github.com/hp8crn9vmd-code/DriveBridge/commit/4d56e775608f4d50c9a6d3e66db9ce2a79980b91) reuses previous build artifact and SHA256SUMS, preserves Bash syntax gate. [Retry 48088483492](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48088483492) queued. API33/34 power-state diagnostic 48088182051 building at inspection. No helper reconnect pass yet, no production change or release promotion. DB-P02 remains open.

## EV-105 — Helper reconnect verified; legacy IME observer discrepancy confirmed (2026-12-08)

[Run 48088483492](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48088483492) all four jobs passed with identical downloaded archive digest: authenticated helper socket EOF recovery retained same child and route in 118/201/411/276 ms on API33/34/35/36 respectively (one observation per API, mean 251.5 ms). Not worker death or USB recovery. [48086835439](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48086835439) final 25/32: API33 6/8, API34 5/8, API35/36 7/8 each. API36 full functional keyboard passed. Four offline IME failures, two API33/34 functional observation failures, one API34 intermittent audio source initialization failure. [48088182051](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48088182051) API33/34 awake and sleeping all four initial test gates failed at WAIT_VISIBLE while gateway=1, fixture insets=false, child ON and phone matched requested power state. Independently downloaded archives API33 16180922620 SHA256 ef44c9f1b72a6589af0891ceda1e26746fa5c4f312fb6da78bd5f9db32851289 and API34 16180258168 SHA256 02da5b22968bd4e27acf3e3a6312012e98ae8cd9bbab50019e19d21aacb51f55, both verified locally. Actual child frame screenshots show the composed keyboard, and dumpsys confirms exact InputMethod window display IDs 3 (awake) and 5 (off), mCurTokenDisplayId matching, mInputShown=true. Lower-region changed sample counts API33 awake/off 4740/4582, API34 4740/4740, out of 5846. Thus insets readback discrepancy, not absence of visible keyboard in these runs. [c9d50f8](https://github.com/hp8crn9vmd-code/DriveBridge/commit/c9d50f865fb913268842b2fabfcf31d663db703c) test-only API33/34 gate now requires gateway visibility, exact child input window and compositor pixels, preserves newer insets checks, verifies initial/hidden pixel baseline, actual text entry, single Back retention and display identity. [33ba899](https://github.com/hp8crn9vmd-code/DriveBridge/commit/33ba899f81d3ded3a4596b4776a2aa6e468d4001) triggers replay. [Run 48091026261](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48091026261) in_progress at inspection. No legacy text-entry pass claimed yet, offline IME remains unavailable, audio instability remains open, production APK unchanged, no release promotion or phase acceptance.

## EV-106 — API34 audio route repeatability audit initiated (2026-12-08)

Reviewed EV-103 intermittent API34 AudioRecord initialization failure against production RegisteredPlaybackMix and DesktopAudioCapture. The production capture worker already attempts up to three route opens with 150 ms separation, while CompatibilityProbe raw route test has one attempt. RegisteredPlaybackMix releases the recorder and unregisters its policy on failed initialization. Existing evidence does not show whether the failure was transient platform cleanup, a repeatable route defect or an actual production capture failure. [8218f36](https://github.com/hp8crn9vmd-code/DriveBridge/commit/8218f36d63ed77ad5eeb694d04f9df450d845804) on isolated audit/db-p02-api34-audio-repeat changes QA only, executes five cycles of alarm/media/navigation/assistant PCM measurements (20 independently opened routes), records per-trial outcome and duration including failures, and requires 20/20 with all exact markers, no retries hidden in the test. Retains existing PCM gates and strict shared APK build. [Run 48091957563](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48091957563) in_progress at inspection. Legacy corrected IME replay 48091026261 build passed; runtime results not yet available at initial inspection. No production change, no audio stability pass claimed; DB-P02 remains open.

## EV-107 — API34 functional IME confirmed with independent display evidence (2026-12-08)

[Run 48091026261](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48091026261), source 33ba899f81d3ded3a4596b4776a2aa6e468d4001, common strict build passed; API34 job 147566674782 SUCCESS. Both awake and phone-off probes completed with instrumentation code -1 and imeStage=COMPLETE, all four required markers true (scenario-specific visibility, synthetic text retained after single Back, wrong/foreign/primary rejection, released-child rejection). Each had initial hidden lower-region changed sample count 0, visible 4740, hidden after Back 0, gateway visibility 1 after touch and fixtureInsetsVisible=false. Phone state retained ON (2) or OFF (1), child state ON (2) before/after touch. Confirms visible and functional keyboard in these local activated scenarios despite older fixture-insets discrepancy. Artifact 16182660342, 54867 bytes, upload SHA256 599e87a51d8047888df46840574567bdd7b2e947523b42783ae13a1f4e717e3c, logs inspected, archive not independently downloaded in this review. API33 still executing, audio repeat audit 48091957563 still building. No production source change, offline IME capability remains unavailable in prior tests, no full compatibility or signed release acceptance. DB-P02 remains open.

## EV-108 — Functional IME verified across Android 13–17 in activated local fixtures (2026-12-08)

[Run 48091026261](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48091026261) both runtime jobs and common build SUCCESS. API33 job 147566674822 passed both PHONE_ON and PHONE_OFF, code -1, imeStage=COMPLETE, all four functional and ownership markers true, gateway=1 after touch, fixtureInsetsVisible=false, hidden/visible/hidden lower-region changed samples 0/4740/0 for both, phone states retained as requested, child ON. Artifact 16182890588, 57030 bytes, upload SHA256 04daecb74d00eed27fd30e7af13129708b13b8ab6393bbce3a7904426fa1c5e7, logs inspected, archive not independently downloaded. Together with EV-107 (API34), EV-104/105 (API35/36) and EV-098 (API37), activated functional IME with phone OFF verified on all five emulator APIs with the same candidate production source and differing QA revisions. Do not retroactively change failed matrix results; the independent corrected diagnostic run is 4/4 scenarios. Helper socket reconnect verified separately on API33–36 in EV-105. Offline IME remains unavailable on API33–36, audio repeat audit 48091957563 still building at inspection. No physical vehicle or signed updated APK claim; no release promotion or DB-P02 acceptance.

## EV-109 — API34 repeat audio audit 17/20; isolate preceding fixture audio (2026-12-08)

[48091957563](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48091957563), job 147570103937: strict build passed, 20 raw route trials executed, 17 pass/3 fail, code 0. Media/navigation/assistant each 5/5; alarm negative control 2/5. Failed cycles 2/3/5 alarm had peak 12000 and matching windows 2/1/2; no route initialization failure in this series. Artifact 16182311442, 1245 bytes, upload SHA256 2dac6120ae2a31bbda3b1a0453be07e682ece835c877b893a948e258abdaa3de, logs inspected, archive not independently downloaded. Original repeated test opened capture before launching next tone; prior assistant tone can remain active until its Activity pauses, and it shared the alarm's frequency. This is a plausible confound, not proven cause. [d7632e8](https://github.com/hp8crn9vmd-code/DriveBridge/commit/d7632e842fa50c8674a6837ef68c84eae09de803) changes QA repeat path to launch each fixture before opening capture, declare 300ms fixture settling, identify each synthetic tone independently (media 1000, assistant 1250, navigation 1500, alarm 2000 Hz), record all four matching-window counts, require zero peak for alarm and zero unexpected tone windows; no captured samples discarded, no raw open retries. [9ac0f14](https://github.com/hp8crn9vmd-code/DriveBridge/commit/9ac0f146ae51e811f10881d8a0833005e928c0c1) adds bounded test fixture frequency option; original one-pass defaults unchanged. [b736f0d](https://github.com/hp8crn9vmd-code/DriveBridge/commit/b736f0d3d7c420f40b0d8e2f8df6ee02655d16f2) triggers strict isolated repeat audit. [Run 48093707039](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48093707039) in_progress at inspection. No production changes; audio instability not resolved. Attempted separate host-side supervisor unit test was blocked before repository write, not executed. Offline IME and physical validation remain open, no release promotion.

## EV-110 — Unavailable legacy capability fail-closed audit initiated (2026-12-08)

Reviewed existing gateway requireTrustedDisplay and registerParent path: where local owner readback is unavailable, registration requires authenticated helper owner proof; absence of proof rejects before registry insertion. Direct activation IME API unavailable in all four prior emulator tests is a real capability limitation, not a passing keyboard test. [73ed672](https://github.com/hp8crn9vmd-code/DriveBridge/commit/73ed672c5a431f6a54336939e5d86a9298c40ba9) on isolated audit/db-p02-legacy-unavailable-capability adds separate negative fixture on API33–36, requiring actual unavailable direct API and missing local owner readback, rejection of display0 and a live test-owned virtual display without independent owner proof, empty registry and rejected IME query. No input injection or change to authorization; original offline functional probe remains unchanged. Strict build and four independent runtime gates require exact rejection markers. [Run 48094622105](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48094622105) in_progress at inspection. This is safety/negative capability verification, not recovery after helper death or offline keyboard success. Audio isolated repeat 48093707039 build=completed/success, runtime (34)=in_progress at inspection. No production change or release promotion; DB-P02 open.

## EV-111 — B05 hundred-operation catalog resize workload initiated (2026-12-08)

[2cd3820](https://github.com/hp8crn9vmd-code/DriveBridge/commit/2cd382090dd455bcccb0a0ff0c051bbb83525125) on audit/db-p02-catalog-resize-100 extends existing real Launcher/catalog integration with 100 divider drags (first existing drag plus 99 timed follow-ups). Uses actual parent-surface gesture path; requires fresh confirmation with changed ratio and rendered touched-fixture area, same app and Launcher task/display identities and registered ownership after every operation. Records completed count and follow-up durations even on failure; preserves original first and final touch checks and stability observations. Strict builds, pinned independent Launcher 52fe124da5460a3efe5faa5cd9d788d88685f27b, SDK equality, exact four APK hashes, QA-only diff scope and explicit 100-operation gate. [Run 48095177336](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48095177336) in_progress at inspection. This does not prove continuous frame-by-frame resize, memory trend, matched benchmark or physical CarLife. Audio isolated repeat 48093707039 build=completed/success, runtime (34)=completed/success at inspection. Unavailable-capability gate 48094622105 not finalized. No production change or release promotion; DB-P02 remains open.

## EV-112 — API34 isolated playback repeat passes 20/20 (2026-12-08)

[Run 48093707039](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48093707039), exact source b736f0d3d7c420f40b0d8e2f8df6ee02655d16f2, build and API34 runtime job 147576669557 SUCCESS. Instrumentation code -1, audioRouteTrials=20, audioRoutePassed=20, audioRouteFailed=0. Media/navigation/assistant 5/5 each, peak12000; each trial detects only its expected 1000/1500/1250 Hz tone, matching windows 144–152 across positive cases. Alarm 5/5, peak0, all four frequency-window counters zero; every route opened successfully without test retries. Downloaded build archive digest c7de0a0654d5557c8fc1d24273187db55a9f394e2190b2ec06683e22742b3f7b in job log. Evidence artifact 16183286633, 1096 bytes, upload SHA256 a10a39abb562990846c251916070c9abba7d172ae5a0a1a1c13bd170479f9bdc; logs inspected, archive not independently downloaded. This supports isolated sequential route capture with declared 300ms fixture settling; earlier 17/20 unisolated failure remains in EV-109 and cannot prove a production leak or its absence during overlapping transitions. Earlier intermittent initialization failure did not recur in this run. No production audio changes; no physical receiver audio, concurrent workload, long-duration stability or B08 acceptance claim. B05 resize and unavailable-capability gates still separate; DB-P02 remains open.

## EV-113 — Native Gemini widget integration candidate (2026-12-08)

User explicitly requires native Gemini text, voice, Live and original widget with phone panel OFF. Launcher [d56895e](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/d56895ee590622b3c5cfc02c00076112fdf48ef9) on feature/native-gemini-widget, based on pinned catalog 52fe124da5460a3efe5faa5cd9d788d88685f27b: new official AppWidgetHost/AppWidgetHostView and phone-side provider selection, Android bind consent/configuration, persisted active widget ID, replacement/cancel cleanup, connected secondary-display rendering and listening lifecycle. User selects actual installed Google provider, not a fabricated Gemini component; no SDK changes or Google account/mic interception. [Build 48097963785](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48097963785) in progress at inspection. [Acceptance scope](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/blob/feature/native-gemini-widget/docs/NATIVE_GEMINI.md) requires real widget rendering and each provider-owned click destination, actual native app text/voice/Live with phone OFF vs secure lock, audio routing, switching/reconnect, user-authorized activation. Official Android host API https://developer.android.com/develop/ui/views/appwidgets/host and Google widget/Live help https://support.google.com/gemini/answer/16179553 and https://support.google.com/gemini/answer/15274899 . No guarantee provider PendingIntents launch on car display, no actual Gemini runtime evidence, no build pass yet. DB-P03/DB-P10 implementation candidate does not close DB-P02. Unavailable-capability run 48094622105 all jobs report success at inspection, detailed markers pending review. No merge/release promotion.

## EV-114 — Native Gemini Launcher compilation correction and ordinary app entry (2026-12-08)

Initial Launcher [48097963785](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48097963785) failed Java compilation: AppWidgetHost.clearViews() protected. [693a66d](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/693a66d84186acbdab81dc1590f2f42c58ebbace) uses a subclass to call its protected lifecycle method, no hidden API. [8f525be](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/8f525beb2657789aa083f7e5d671f63fd6bbea13) adds a separate installed Gemini app tile using the resolved package launch intent only if the exact component is present in the already approved ordinary app catalog; uses existing host launch path and original icon, no undocumented intent or fake widget. Native widget updates actual viewport dimensions on layout changes and removes listener/view on stop. [Run 48098477067](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48098477067) in_progress at inspection. No real Google account/device/widget click or text/voice/Live runtime validation; no main merge or release. Core unavailable-capability run reports success across four APIs; B05 resize run reports failure before hundred-operation acceptance, details not yet reconciled. DB-P02 open.

## EV-115 — Gemini candidate build, widget identity tests and legacy safety evidence (2026-12-08)

Launcher [48098477067](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48098477067) source 8f525beb2657789aa083f7e5d671f63fd6bbea13, job 147590975287 SUCCESS; BUILD SUCCESSFUL, debug artifact 16184921787 (916483 bytes, upload SHA256 002c6ad368886e5cac6c37d16ad51759a4cb03badf2648faea0494c8b2fa6d68, logs inspected, archive not independently downloaded). [a602d55](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/a602d5500f28b1efd74f1233692afa8e834c610e) pins exact user-selected provider identity with saved widget ID, rejects missing/mismatched provider and stale/denied/mismatched permission results; three new unit test cases for package, binding and result policy. Earlier experimental saved IDs without provider identity require rebind rather than unverified reuse. [48099258897](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48099258897) in progress at inspection. No actual Gemini provider/widget rendering, native text, voice, Live or lock-state test yet.

Core [48094622105](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48094622105) all four API33–36 runtime jobs SUCCESS, logs independently checked: offlineImeAvailable=false, primaryRejected=true, registryRemainsEmpty=true, unverifiedDisplayRejected=true, instrumentation code -1 in each. Negative safety gate 4/4, not offline IME functionality. B05 [48095177336](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48095177336) failed before resize at VdmProbeHost.startLegacyHelper line19 (already connected authenticated helper). [b9b9d40](https://github.com/hp8crn9vmd-code/DriveBridge/commit/b9b9d40a51c1c013c94fc83ea974314cef866c0a) fixes QA-only duplicate bootstrap by explicitly reusing caller-owned authenticated helper on legacy API, preserving all actual ownership and display checks and 100-operation gate. [48099098017](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48099098017) in progress. No production Core change, no B05 pass, no new signed release or phase acceptance.

## EV-116 — Native widget identity build passed; Android allocation lifecycle probe initiated (2026-12-08)

Launcher [48099258897](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48099258897), source a602d5500f28b1efd74f1233692afa8e834c610e, job 147593762381 SUCCESS, app:testDebugUnitTest and assembleDebug BUILD SUCCESSFUL. Debug artifact 16184098007 (917068 bytes), upload SHA256 215f362aa0cd852e955cc06dc64a27233a4dfe31165c9dee43e2770d65e57812; log inspected, archive not independently downloaded, named unit XML not independently collected in this run. [343da94](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/343da9460468ae2e9b664d279f641669f78f4a5f) isolated audit/native-gemini-widget-runtime introduces actual API36 Android AppWidget service test for abandoned pending allocation release, unbound ID rejection, ten negative host show/stop cycles and missing binding hidden; counts installed Google provider records without assuming any is Gemini. No permission grant, mock provider rendering, account or credentials. [5cb99f6](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/5cb99f68b8753cba68c8681a58d273281ab8bfe2) adds fresh fixture precondition before any state mutation; preserves existing configuration if accidentally run on nonfresh emulator. [Latest run 48099899718](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48099899718) in_progress at inspection. Runtime workflow asserts named three unit cases and records both APK hashes, no production code changes. Actual bound RemoteViews, provider click destination, Gemini text/voice/Live and phone OFF/lock behavior remain unverified. Core B05 replay 48099098017 still in progress. No release promotion or phase acceptance.

## EV-117 — Live native widget binding refresh (2026-12-08)

[Launcher f8173e5](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/f8173e5631469c498310360e56f8a464e5eb415b) registers a binding-preference listener only during the active Activity lifecycle, refreshes host on phone-side bind/remove/replace without requiring Launcher recreation, rechecks connected nonprimary display and exact widget provider identity, and clears the displayed provider on stop. No provider action interception or SDK change. [48100267050](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48100267050) in progress. Android framework source RemoteViews.getLaunchOptions includes launch display ID in modern implementations; framework change fa21ea62e7d2 addresses secondary-display widget interactions (https://android.googlesource.com/platform/frameworks/base/+/fa21ea62e7d2). Actual OS build, provider PendingIntent behavior, permissions and target activity policy still determine destination. Do not use hidden APIs or override Google's actions. Native widget negative-runtime audit 48099899718 and B05 48099098017 remain in progress at inspection. No positive Google widget, text/voice/Live or release acceptance evidence yet.

## EV-118 — Actual Android widget lifecycle passed; Gemini readiness and provider inventory (2026-12-08)

Launcher [48099899718](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48099899718) exact 5cb99f68b8753cba68c8681a58d273281ab8bfe2 API36 job 147596050591 SUCCESS. Named three unit tests gated, actual Android AppWidget allocation cleanup, ten negative host lifecycle cycles, unbound widget rejected, missing binding hidden, instrumentation code -1; six Google-package widget providers discovered, not identified as Gemini. Artifact 16185947877 727 bytes upload SHA256 a9b34078eba1cdd518233e590fdd8da71b043992a0c1165a6347db2be08dfbad. Live binding refresh build [48100267050](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48100267050) exact f8173e5631469c498310360e56f8a464e5eb415b job147597394011 SUCCESS, debug artifact16185029732 917655 bytes upload SHA256 99ef0144306822053823559dad581d18fe329641ca75727ff9af1273a7dfb060. Job logs reviewed; archives not independently downloaded. New [58501ac](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/58501ace688dffedaed76a4bdcbe3f287c9101a3) adds phone-only initial setup entry, actual package launch availability and explicit microphone permission readbacks for Gemini and Google app, official application details settings, no permission grants or microphone interception. [48100840360](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48100840360) pending. Separate QA [166560f](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/166560f272f5728c3cb5465d7a69ce1827a0c939) lists exact installed Google widget provider components and labels and verifies whether real resolved Gemini launch component appears in approved catalog. [Run 48100888251](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48100888251) in_progress at inspection. Core SDK microphone/voice flags are reserved, not implemented voice APIs; existing playback capture is playback-only and user-authorized. Use Gemini's own phone microphone, not assume car mic or captured Live output. No actual Google login, widget positive render/click, text, Live or physical display evidence. No merge or signed release acceptance.

## EV-119 — Gemini provider inventory completed; lock-policy setup refined (2026-12-08)

Launcher [48100840360](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48100840360) readiness build completed SUCCESS (job 147599404760). [48100888251](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48100888251) runtime job 147599580483 SUCCESS, BUILD SUCCESSFUL, instrumentation code -1; exact log reviewed: geminiLaunchComponent=UNAVAILABLE, geminiApprovedCatalogEntry=false. Six Google app providers: Search, Google Assistant, Google, At a Glance, Routines and Finance Watchlist; none identified as Gemini. This is an environment limitation, not a Gemini launch failure or positive widget/Live test. [4a5267b](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/4a5267b8669fc4c148f62e5031fee10d953a34d4) on feature/native-gemini-widget adds official Google app settings access, separates installed from launchable state, exposes exact widget component names, scrollable setup and explicit lock policy. Google documents that Live cannot be started on a securely locked screen and may continue after locking when enabled; held/ended chats require unlock (https://support.google.com/gemini/answer/15274899). Phone panel OFF and secure lock remain separate tests. No permission grants, no bypass or voice interception. New build status at inspection: 48101472776 in_progress/pending. No physical test, production merge or release promotion.

## EV-120 — Approved native Gemini launcher entry selection (2026-12-08)

[48101472776](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48101472776) readiness refinement build job 147601644570 completed SUCCESS. Reviewed native shortcut and catalog: Android getLaunchIntentForPackage prioritizes CATEGORY_INFO before CATEGORY_LAUNCHER (https://developer.android.com/reference/android/content/pm/PackageManager#getLaunchIntentForPackage(java.lang.String)), so the prior exact-only shortcut may hide a package whose preferred front-door component is not in the approved MAIN/LAUNCHER catalog. This is a potential general compatibility defect, not observed Gemini behavior. [71175e1](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/71175e1364352af10e0cf8f80e046251625397e9) selects exact approved preferred entry or unique same-package approved fallback, rejects ambiguous or unrelated entries; [8a8e99a](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/8a8e99a72ff29e4af8b37a4861716573097a05b8) wires the Gemini shortcut to this policy without bypassing ordinary launch/split or host authorization. [d57ee9d](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/d57ee9d02377c8f933f2ee508e11970fa148a6b7) adds six unit cases: preferred match, INFO mismatch fallback, null preferred fallback, ambiguity, foreign/lookalike rejection and absent catalog. Intermediate build 48101960651 in progress at initial inspection. Final test-inclusive build 48101990880 in_progress/pending at inspection. No new tests claimed passed yet. No actual Gemini install, account, physical display, Live, audio routing or screen-off evidence. No merge/release promotion.

## EV-121 — Gemini shortcut unit build passes; catalog readiness readback (2026-12-08)

[48101990880](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48101990880) exact d57ee9d02377c8f933f2ee508e11970fa148a6b7, job 147603481553 SUCCESS. Log reviewed: app:testDebugUnitTest executed, assembleDebug BUILD SUCCESSFUL in 24s; debug archive artifact 16187005760, 919987 bytes. Individual six test XML cases and archive bytes not independently inspected; do not assert independently counted 6/6. [e5cbf2f](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/e5cbf2f062fd77977b2c9b09354a9bba98c80910) adds separate phone package presence, phone entry, approved catalog count and exact selected Home shortcut readback using the same catalog and selector as Launcher; ambiguity remains explicit. [c8296f4](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/c8296f4b72ced6b2e8a4ecfa8f4f5854cdc84542) moves catalog enumeration to a dedicated worker, suppresses obsolete generations and terminates worker on Activity destruction. Package and permission readbacks do not establish a live session. New build 48102339337 in_progress/pending at inspection. No physical Gemini or account available, no widget positive render, actual text/Live, phone OFF or audio route success claimed. No release promotion or main merge.

## EV-122 — Readiness build passed; positive secondary-display widget audit initiated (2026-12-08)

[48102339337](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48102339337) job 147604729836 completed SUCCESS for c8296f4b72ced6b2e8a4ecfa8f4f5854cdc84542; job status verified, individual XML/artifact not independently inspected. On isolated audit/native-gemini-widget-runtime (older pinned a602d55 production host, not latest feature), [b2a91ed](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/b2a91ed341cd867ed89a4b5bd005b7a2f9a8b551) adds positive Android AppWidget service binding to exact installed Google Search provider, creates owned virtual display, requires attached actual AppWidgetHostView with matching widget/provider/display IDs and nonzero layout, stops host and checks allocation cleanup. [50effb7](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/50effb7d4196f18383ebadcb0235528085ed68b2) gates four positive markers plus original negative tests, with Android CTS-style shell binding grant limited to disposable emulator, revoked on exit; no production permissions changed. [f9d2c88](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/f9d2c8844bdd30791eb9a2892ce27de4f2961311) identifies positive audit in workflow. Run 48102758675 in_progress/pending at inspection. Host-view attachment alone does not establish updated RemoteViews pixels, provider click destination, Gemini widget, phone OFF, Live or vehicle operation. No actual Gemini account available, no positive pass yet, no production merge/release.

## EV-123 — Secondary widget visual and provider-resource evidence strengthened (2026-12-08)

EV-122 run 48102758675 still in progress at inspection, job setup not completed. [c6cd171](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/c6cd171907b9171dd5318be63cb17d0e33e32757) extends the isolated audit with main-thread view construction, real ImageReader compositor sampling (576 RGB samples), exact provider resource ID readback within the widget view tree and at least 10 changed pixel samples versus hidden baseline, while preserving widget/provider/display identity and cleanup requirements. [1a02baf](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/1a02bafac80b2cb1c10664c5d19bf06f1b639278) rejects stale baseline frames by requiring at least 90% of samples to match the declared solid background. These tests use installed Google Search and older pinned a602d55 production host; provider resource layout may be initial/default provider content, not proof of a fresh RemoteViews update or a working action. Pixel evidence is not a standalone attribution of each changed pixel to the widget. New run 48103198394 in_progress/pending at inspection. No positive runtime result yet, no production code change, no Gemini installation, phone OFF, voice, Live or release claim.

## EV-124 — Google Search binding verified; denied secondary Activity launch isolated (2026-12-08)

[48102758675](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48102758675) job 147606209386 failed at runtime after successful compilation, with googleSearchBound=true, abandonedAllocationReleased=true, unboundWidgetRejected=true, missingBindingHidden=true and hostLifecycleCycles=10. Instrumentation code 0; exact exception SecurityException from SafeActivityOptions.checkPermissions on launchDisplayId=2 at startActivitySync. This is a denial of the isolated QA Activity launch, not a failed actual Gemini or production projection session. Android restricts Activity launch on untrusted displays (https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/services/core/java/com/android/server/wm/ActivityTaskSupervisor.java). [ea59d62](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/ea59d6215f01ff32010c55665f745e8848515810) adapts host argument type from Activity to Context on audit branch only; [d829e0b](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/d829e0bdaa52d93976954b1039253f40c068066b) uses official Presentation on owned private virtual display, retains actual provider/widget/display and compositor gates, no third-party activity launch or elevated display permission; [71a76a9](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/71a76a9c8aa0a81a7f4da5bc33647db7f06c511f) verifies exact allowed host type adaptation against pinned base and retains all other scope gates. New run 48103654660 in_progress/pending at inspection. Presentation evidence would not prove the production Launcher Activity launch or click routing. No positive display pass yet, no production merge or release.

## EV-125 — Older visual audit repeats launch denial; physical Gemini evidence collector added (2026-12-08)

[48103198394](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48103198394) job 147607778589 compiled successfully (33s) but instrumentation code 0, same SecurityException at startActivitySync with launchDisplayId=2. This revision predates the Presentation correction; visual gates were not reached. [48103654660](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48103654660) corrected audit status at inspection: 147609406810 in_progress/pending. No result inferred. Feature branch [26922e0](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/26922e0de5ba60d70dd2990c017781b54a0415aa) adds tools/qa/gemini-field-readback.py, read-only local ADB snapshots of explicit panel state, Android API, wakefulness and allowlisted resumed package/display pairs; seven synthetic parser assertions supplied but not executed in this review. [e39a2da](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/e39a2da9ad963a70899d03dd5657d272cd513882) avoids inferring absence from unreadable package paths. [3cc22bc](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/3cc22bcd6f5b13d6882eefc25fd18c4ff907dc4f) documents eight manual scenario labels and privacy limits. No raw dump persistence, audio, screenshot, unlock, permission grant or automatic upload. Device parser compatibility not verified; missing/ambiguous readback is not proof. Real native widget, text, Live, audio and secure-lock behavior remain unverified. No production application code change, no merge or release.

## EV-126 — Positive native Google widget rendering verified; panel-off retention audit initiated (2026-12-08)

[48103654660](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48103654660) job 147609406810 SUCCESS, BUILD SUCCESSFUL 26s, instrumentation code -1. Actual Google Search binding, exact secondary display ID 2, PRESENTATION host, providerResourceObserved=true, secondaryPixelsChanged=true, secondaryChangedSamples=64/576, boundSecondaryHostView=true, boundHostStopCleared=true, boundAllocationReleased=true, original 10 negative lifecycle cycles and cleanup markers true. Gemini launch component still UNAVAILABLE. Artifact 16187378428 (1093 bytes), upload SHA256 b975988c00031d04f521eae7e8defd47c57246d1ad07d24bdae7518a9739c298; logs inspected, archive not independently downloaded. This proves provider-layout and compositor evidence in isolated Presentation with older pinned host and QA context adaptation, not production Launcher Activity routing, new RemoteViews update, click destination or actual Gemini. [d5e4abe](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/d5e4abe41cd9ef88ac90764eaea011b694354207) introduces separate lightweight field-parser gate; [48105150095](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48105150095) job 147614761516 SUCCESS, log verifies py_compile and 7 synthetic parser assertions, exact blob 98640be0ac48852cd3edb2d19509646a689627d9. Not physical readback. [692180f](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/692180f3228dddc4f40b12aa024ab42395ab71ed), [0eb2b5e](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/0eb2b5ee3d9ff167053ce6f49823a9b01c968bc3), [60fb09f](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/60fb09f6e7193f2af30915c0b8c1ed502f65c253) add isolated disposable-emulator sleep/wake test after positive rendering: primary OFF (1), secondary ON (2), five repeated matching attached widget/provider/display observations, drain previous queued frames, secondary changed pixel samples and final state required. Wake restored in finally; no production permissions or lock settings changed. [48105304567](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48105304567) queued at inspection. No panel-off pass claimed, no actual Gemini account/widget/Live, physical display or release acceptance. No production merge/release.

## EV-127 — Active-session Gemini package refresh candidate (2026-12-08)

[48105304567](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48105304567) panel-off audit still in progress at inspection; no panel-off result. Reviewed feature LauncherActivity: approved catalog originally loaded at startSession only, so Gemini package install/update/removal while Launcher remains started could leave stale shortcut/catalog until a later session. [0baa023](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/0baa023ee21ce3d72e511b2a6d9d08e03d0135b3) adds lifecycle-scoped non-exported receiver restricted to exact Gemini/Google package events, skips removal during replacement, debounces 300ms, refreshes the same approved catalog on worker and suppresses obsolete session/generation results; unregisters on stop. Refresh does not explicitly invalidate the host session or alter its authorization, and rechecks widget binding. This is a source-derived compatibility candidate, not an observed physical Gemini defect. Build at inspection: 48105736761 in_progress/pending. No runtime package-change test executed yet; ongoing projection continuity and receiver delivery remain unverified. No actual Gemini widget, voice, text, Live, physical phone-off or signed release acceptance. No merge/release.

## EV-128 — Google Search widget panel-off retention confirmed; repeat-cycle audit initiated (2026-12-08)

[48105736761](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48105736761) job 147616845643 SUCCESS, testDebugUnitTest and assembleDebug BUILD SUCCESSFUL in 17s. Debug archive artifact 16187734161, 922500 bytes, upload SHA256 d33db44ef3442fec0b10e797db69a9007a32b9bd293276dc5b076bed9cd39c59; log inspected, not independently downloaded. Package-change delivery and session continuity not runtime verified. [48105304567](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48105304567) exact 60fb09f6e7193f2af30915c0b8c1ed502f65c253, job 147615308545 SUCCESS, instrumentation code -1. Android 16 isolated Presentation host: primary panel OFF=1, secondary ON=2, 5/5 retained widget observations over 5550ms, 64/576 changed samples, exact provider/display ID 2, all original binding/cleanup gates true. Artifact 16189355862, 1162 bytes, upload SHA256 03055c754b4ed45c1335a7c582db12eaed415bf3d7c429c8b7bc7b3ac5423c1f, logs inspected, archive not independently downloaded. This is Google Search, not Gemini, older isolated host, not production Launcher. [95fca25](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/95fca253c09627ccaf8a1058205d9e37b841aac8) and [2db495b](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/2db495b3cbcd7037396e875213394fa6a8c70b7f) extend isolated audit to three sleep/wake cycles, each five panel-off observations, changed visual samples, same widget/provider/display after primary wake and per-cycle metrics; explicit gates and bounded 150s instrumentation timeout. New run 48106142341 in_progress/pending at inspection. No repeated-cycle result yet, no actual Gemini account, Live or production release acceptance. No production merge or release.

## EV-129 — Three sleep/wake cycles verified; native Search touch observation initiated (2026-12-08)

[48106142341](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48106142341), job 147618292802, exact gate commit 2db495b3cbcd7037396e875213394fa6a8c70b7f, SUCCESS; BUILD SUCCESSFUL 31s; instrumentation code -1. Three completed sleep/wake cycles, five retained widget observations per cycle (15 total by code and completed-cycle evidence); OFF durations 5097, 5599, 5686ms, sum 16382ms; 64/576 changed samples each, primary OFF=1 and secondary ON=2, exact identity and wake retention all true, allocation released. Artifact 16189610973, 1253 bytes, upload SHA256 1838684e6fcfabfa13feadc5b837773769cc4811f1d4b9d6fcda147f03a810e8; logs inspected, archive not independently downloaded. Isolated Google Search Presentation, not Gemini or production Launcher. [7732bd3](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/7732bd3616dcdeeaecf903fdbdbd4974e8f3e372) adds observational tap after waking on disposable emulator: require unique visible enabled clickable provider-owned view with exact Search description; send display-targeted input tap, count DOWN/UP delivery at host slot and compare allowlisted provider resumed-display IDs before/after. No redirection or permission elevation for activity launch; no raw activity dump persisted. [602b12a](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/602b12a8c007ccc069c1e2ddfeb10a6cde594519) requires explicit outcome classification, not success of click routing. Destination may remain unavailable or ambiguous, and a newly resumed package is observational not proof of a specific PendingIntent. [48106848903](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48106848903) in progress at inspection. No touch result yet; no real Gemini account, text, Live, secure-lock or production release acceptance. No production merge/release.

## EV-130 — Touch audit shell syntax failure corrected (2026-12-08)

[48106848903](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48106848903), job 147620815735, FAILURE before compile/emulator: bash -n tools/qa/native-widget-runtime.sh line 32, unterminated preceding outcome regex quotation (missing end anchor/closing quote). No touch runtime result or artifact. [400e0ca](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/400e0cada756c0cc286b3968edddfb516bd3fb2e) restores exact anchored outcome check and preserves original error gate. Local bash -n passed on reconstructed file, git hash-object exactly matches committed blob ea4ba3952c2ef6d5af034cfc6b6e0c3a0981ff8d; nine synthetic grep cases passed (six allowed explicit outcomes, three rejected invalid/empty/extended outcomes). This is syntax and classification validation, not runtime touch acceptance. New run 48107106428 in_progress/pending at inspection. Prior EV-129 sleep/wake result unchanged. No actual Gemini, physical screen, Live or production merge/release.

## EV-131 — Touch audit syntax gate passes; native widget endpoint-death handling candidate (2026-12-08)

[48107106428](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48107106428) corrected touch audit job 147621725441 in progress at inspection; checkout, test-only scope including bash -n, Java and Android setup passed; no touch result yet. Reviewed feature branch HostLink: connected() previously meant a non-null ProfileSession, not actual Binder endpoint liveness. [e14310d](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/e14310dff271ed322f65ab3fd7ae71a3ae54f68a) adds local Binder liveness and death registration/unregistration helpers to ProfileSession without AIDL/wire contract change. [35604b2](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/35604b296afca7540f4754b23c36992bae7f3e99) registers/unregisters per attached session, posts death callbacks to main and ignores obsolete endpoint identity; connected() now requires live Binder. [018278f](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/018278f4dacb580817d2a6dae3822afebe7834cd) refreshes/stops widget on endpoint death while started; normal onStop cleanup unchanged. This detects endpoint process death, not every USB/session disconnect when Binder remains alive. [48107647605](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48107647605) queued at inspection. No Binder-death runtime test or new build result yet, no actual Gemini account/widget, Live, physical vehicle or production acceptance. No merge/release.

## EV-132 — Binder candidate builds; touch target unavailable; provider control inventory (2026-12-08)

[48107647605](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48107647605), job 147623666624, SUCCESS: testDebugUnitTest and assembleDebug, BUILD SUCCESSFUL in 19s, debug artifact 16190050336 (923718 bytes). Runtime Binder death not yet tested. [48107106428](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48107106428), job 147621725441, SUCCESS, instrumentation code -1, three sleep/wake cycles retained, total 16826ms, each 64 changed samples; searchActionCandidates=0, searchTouchOutcome=UNAVAILABLE_UNAMBIGUOUS_SEARCH_TARGET, no tap injected and no destination established. Artifact 16188732268 (1311 bytes); logs inspected, archives not independently downloaded. [667c40c](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/667c40c0583c53fd4cb7cf046fc15c3e7ba15b36) adds visible provider-owned resource inventory (entry name, enabled/clickable flags, presence of description, dimensions; no description text) without relaxing touch target criteria. [a4edc43](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/a4edc43fc979fbc43e9df7941ef296c0e1588d2b) requires an explicit inventory count. New run 48107952136 in_progress/pending at inspection. No real Gemini account, widget, Live, production vehicle or release acceptance. No production merge/release.

## EV-133 — Inventory shell gate repaired and independently validated (2026-12-08)

[48107952136](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48107952136), job 147624750638, failed before emulator execution at bash -n line 31. Readback showed unterminated inventory regex and duplicated tail, introduced by replacement-string interpolation. [9922ad9](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/9922ad9566736db2346e12d91ccd0c429484a423) replaces the tail without replacement interpolation, retains all prior gates and the inventory requirement. Readback exact blob 441e1ce39cc14fa5a9f291f34fa77ecd72203caa. Independently reconstructed local file matched this Git blob hash; bash -n succeeded, and 14/14 synthetic regex acceptance/rejection fixtures passed (5 inventory, 9 touch classification). New run 48109121025 in_progress/pending at inspection. No new emulator evidence, touch routing remains unverified. No production merge/release.

## EV-134 — Isolated secondary-display input delivery control (2026-12-08)

[48109121025](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48109121025), job 147628963031: corrected inventory gate passed including bash -n, Java and Android setup passed, Gradle setup in progress at inspection; no provider inventory result yet. [b032aa4](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/b032aa4c80bdb727bbedb069d6831aa31e5f233f) adds a disposable owned button in the isolated QA Presentation, after visual and sleep/wake gates, before native Google touch observation. It measures actual laid-out visible bounds on the exact secondary display, uses display-targeted shell tap, records DOWN/UP/click counts and removes the control in finally. No fabricated Google widget or direct performClick, no production change. [7f1b592](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/7f1b5920668cfbe262b99986eaa774ce065b3167) requires an explicit owned touch outcome separately from the original provider inventory/action checks. Both modified files read back identical to intended contents; no new local compilation or runtime result claimed. New run 48109760479 in_progress/pending at inspection. Local fixture click success would establish input delivery to that Presentation only, not Google PendingIntent delivery or CarLife touch. No production merge/release.

## EV-135 — Widget listener cleanup and size-update retry candidate (2026-12-08)

Reviewed feature branch GeminiWidgetHost. A partial startListening failure previously could skip stopListening because the flag was only set after the call. Failed size updates were cached before the service call, suppressing retry at the same dimensions. [0612b6d](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/0612b6d8a0cd320c2d966e643c93089dbbc4590b) marks listening attempt before the call, retains the original cleanup path, caches dimensions only after updateAppWidgetSize returns without exception, and rechecks dimensions on repeated show of the same binding. This is source-derived defensive handling; a returned call is not proof that the provider applied the dimensions. Exact readback matched intended content, blob 62ae0df29821a58135e7dc3a307dcebecae0ed74. Feature build not yet visible at inspection. Prior isolated audits at inspection: 48109121025: in_progress/pending; 48109760479: in_progress/pending. No new runtime result inferred, no fault injection or physical Gemini acceptance. No merge/release.

## EV-136 — Secondary input delivery verified; exact observed Google Search target selected (2026-12-08)

[48110097846](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48110097846), job 147632457459, SUCCESS, testDebugUnitTest and assembleDebug, BUILD SUCCESSFUL 23s; debug artifact 16190402967 (923726 bytes). Widget cleanup/resize fault injection remains unverified. [48109760479](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48109760479), job 147631250264, SUCCESS, instrumentation code -1: ownedTouchDown=1, ownedTouchUp=1, ownedTouchClicks=1, ownedTouchOutcome=CLICK_CONFIRMED, exact display 2; 14 visible provider-owned controls, including enabled clickable googleapp_search_widget_ghost_text_search (620x56), ghost voice search (48x56), voice button (48x48) and Lens controls. Old content-description selector had zero candidates; no Google action was injected by that selector. Three panel-off cycles total 16976ms with 64 changed samples each. This proves shell input to the owned test button on isolated Presentation, not CarLife input or Google action routing. [cfa62ef](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/cfa62ef498b0269dd1a5c71257b4b9fceff7310c) selects the exact observed provider resource for text search, requiring unique visible enabled clickable match and measured bounds; no fallback coordinate guess or private intent. [7c4461a](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/7c4461afb27b803c00fdc1a39b17d843a7130f2e) checks exact target identity. Both modified files read back identical to intended contents. [48110559305](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48110559305) queued at inspection. No new provider touch/destination result, no actual Gemini widget, text/Live or physical acceptance. No production merge/release.

## EV-137 — Paired physical panel/Gemini placement readback comparison (2026-12-08)

[48110559305](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48110559305) corrected native Google text-action audit scope and compilation passed; job status at inspection 147634101741 in_progress/pending. No native touch result at inspection. [638fce2](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/638fce2a6d2f33d83a81ed4d5d8b0066e79f375a) adds local paired snapshot comparison with explicit positive secondary display ID, chronological timezone-aware timestamps, matching Android API, expected scenarios and six explicit state/placement checks; missing evidence yields NOT_ESTABLISHED rather than claimed success. [829965b](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/829965bfc9df7bf51d4c5717d4317ad8ee03901c) documents usage and limits. [48110977943](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48110977943), job 147635590789, SUCCESS, py_compile and 15 synthetic assertions passed, exact blob 873afdc2555bf0a204bd8934d6abddeab7c3ae34. Two snapshots cannot establish device identity, continuous operation, audible Live or secure lock; same phone/session must be confirmed by tester. No physical device test or actual Gemini acceptance claimed. No production app code change, merge or release.

## EV-138 — Native Google widget slot touch received; destination unconfirmed (2026-12-08)

[48110559305](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48110559305), job 147634101741, SUCCESS, instrumentation code -1: unique native text search resource candidate 1, exact googleapp_search_widget_ghost_text_search, two touch events delivered to the widget slot, searchNewResumedDisplayIds=[], searchTouchOutcome=TOUCH_RECEIVED_DESTINATION_UNCONFIRMED. Owned control DOWN/UP/CLICK each 1; 14 visible provider controls; 3 retained sleep/wake cycles over 16367ms. This is slot-level touch delivery, not proof the target child consumed the click or that the provider PendingIntent executed. [48110978097](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48110978097), job 147635591113, SUCCESS, testDebugUnitTest and assembleDebug BUILD SUCCESSFUL 20s, debug artifact 16190207151 (923723 bytes), SHA256 zip reported e6cc6edd9452ff6db05ad0145cfe368e25efc5fa301e1606381e7cae89f2e91a; logs inspected, archive not independently downloaded. [fc5043e](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/fc5043efac0b31da1d670d6bd1483f15ee8a76c4) extends observation to 8s, separately records before/after resumed display IDs, changed provider component display IDs, poll count, and keyguard state. Allows same-display component transitions to be distinguished from newly observed displays without upgrading the original destination outcome. No raw activity dump or component identifiers emitted, no lock or launch permissions changed. Exact source readback verified. New run 48111401310 in_progress/pending at inspection. No actual Gemini, physical vehicle, production merge/release or native action execution claim.

## EV-139 — Stop expanding proxy-widget tests; prepare signed native Gemini field candidate (2026-12-08)

Owner requests practical delivery rather than more repeated Google Search tests. DB-P03/P10/P12 candidate scope; no phase closure or road approval. [48111401310](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48111401310) job 147637108978 SUCCESS, 28 observation polls, keyguard unlocked before and after, two touch events, no resumed Google component/display transition observed. Outcome remains TOUCH_RECEIVED_DESTINATION_UNCONFIRMED; stop repeating proxy widget tests for now. Feature [985d76f](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/985d76f750706dfb0ca3a02ec457492158830457) increments versionCode to 3, versionName 0.3.0-rc.1. [3348904](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/33489045475c9601853fda51b73f525dfb17ec38) enables signed candidate artifact on feature branch only using existing CI secrets, exact package/version metadata, non-debuggable flag, APK signature and SHA-256 report, and certificate digest comparison to published v0.2.0 APK. No tag, stable release replacement or production merge. Candidate [48112073181](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48112073181) status in_progress/pending at inspection. Actual stable asset availability, signer match and installation remain unverified until gate and field evidence. Feature differs from main by prior workspace/SDK work; main-only governance commits preserved on main. Compatibility with installed host and real Gemini widget/text/Live/panel-OFF remains open. Deliver signed artifact for authorized parked field trial only if gate passes; no claim of full support.

## EV-140 — Independent rootless guest engine feasibility lab (2026-12-08)

Owner requested independent apps, no Work Profile, with better measured performance. DB-P03/P04/P05/P12 research only; no replacement of current architecture. Reviewed Wayondroid upstream README, GPL-3.0 license, Gradle and CI at [99f64b1](https://github.com/yoro1836/wayondroid/commit/99f64b19a62500f03ee3b82175fe06ebcf54299c). Upstream reports rootless Android 13 guest on Galaxy S24 Android 17; GPU acceleration experimental, shared host UID/storage, no proven Gemini account, mic input, secure lock continuity or comparative performance. Not a proven security boundary between guest apps and host data. AVF public implementation is restricted to system APIs; BlackBox Android 17 stock compatibility not established. [research/virtual-wayondroid](https://github.com/hp8crn9vmd-code/DriveBridge/tree/research/virtual-wayondroid) branch contains pinned upstream-only lab workflow [f664fe2](https://github.com/hp8crn9vmd-code/DriveBridge/commit/f664fe283938ec8947a6315ed95a96cd230957dd); run [48115631935](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48115631935) failed before jobs. [c28db21](https://github.com/hp8crn9vmd-code/DriveBridge/commit/c28db21d138ad76bab15520ab4142010625ad516) removes suspected invalid runner context from job-level env; run status 48115701372 in_progress/pending. No repo write permissions, account, signing secrets, production code change or release. Build scope is original independent debug APK, native library inventory, source archive and hashes if successful. Not integrated or tested on device. Do not use personal accounts until provenance, isolation and license gates are reviewed. Separate branch is used because no repository creation action is available. Prior candidate signed build 48112073181 failed after package metadata check; follow-up signer diagnostic f45a920 run 48113495067 pending at earlier inspection. Existing stable remains untouched.

## EV-141 — Pinned guest ROM preparation tool (2026-12-08)

[48115701372](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48115701372), job 147652382979: exact upstream fetch completed successfully, independent APK compilation still running at inspection. [43ea5ec](https://github.com/hp8crn9vmd-code/DriveBridge/commit/43ea5ec92fa6b401ba9fc955435cc459e7e782ba) adds actual local ROM preparation code on the research branch, blob cbd87faa24d6242ba32e61a8b4cfde55a1a4deef, exact readback. Official Waydroid/OTA master entries inspected: ARM64-only VANILLA system and MAINLINE vendor both dated 2026-09-27; compressed archive sizes 733009660 and 77357342 bytes; SHA-256 values a7806741ea8ca5be917d0c66b031d97a60abb7a95031ca5b35c40620b6273ccd and bd502c53ada5019e0fad3beb6feb248ce45c9ea500870f4725e0d12624baef0a. Script downloads locally, verifies exact hashes/lengths, extracts only required bounded entries, computes image digests and builds upstream VROM format. No actual image download, script execution, guest boot or Google account test performed; source readback only. VANILLA is deliberately first; no Google apps. No production modification, license redistribution or performance claim. Disposable rootless lab only until isolation review.

## EV-142 — Actual upstream APK build delivered; guest image preparation initiated (2026-12-08)

[48115701372](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48115701372), job 147652382979 SUCCESS, BUILD SUCCESSFUL in 4m23s, exact upstream commit 99f64b19a62500f03ee3b82175fe06ebcf54299c. APK signature/metadata and ARM64 libtawcroot.so/libbinderd.so inventory gates passed. Artifact [16191234753](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48115701372/artifacts/16191234753), 29469950 bytes (whole ZIP including source and reports), reported SHA256 e34d9e8758e10fc58b8f412f1de0b24d5002efea9368bd07be41d9a3360fae7b, expires 2026-12-15T17:18:27Z. Actual upstream debug APK built, not a DriveBridge-integrated APK; artifact not independently downloaded. [0ade7ae](https://github.com/hp8crn9vmd-code/DriveBridge/commit/0ade7ae5b918db18427f17d7b2f2a4a10e8b91bb) initiates actual official pinned VANILLA ROM download/package/re-read verification on isolated runner; only manifest/hash reports and preparation tool uploaded, not the ROM images. Run status at inspection: 48116799469 in_progress/pending. No ROM boot, GPU/microphone/Gemini/lock or performance validation; guest security boundary unproven. Do not use personal accounts. Production unchanged.

## EV-143 — Real ARM64 guest ROM verified; unified installation kit (2026-12-08)

[48116799469](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48116799469), job 147656297235 SUCCESS: official archive download/size/SHA-256 checks, exact image extraction, VROM generation and independent re-read all passed. VROM 1868849904 bytes; system.img 1633239040 bytes SHA256 890bb709c06c68e95f7d35809996f3142bac67db741fc824b5f8617b0f5c13dd; vendor.img 235610112 bytes SHA256 ad424225175307bbdd098b777962f05d208794bac67b9c1771ee1a2078fd4cc6. Artifact 16193136723 report only; actual VROM removed from runner per workflow. PACKAGE_VERIFIED_NOT_BOOTED. GitHub standard ARM64 macOS runners lack nested virtualization; ordinary x86 CI cannot establish ARM64 guest runtime. No physical ARM Android test device is accessible. [00dd665](https://github.com/hp8crn9vmd-code/DriveBridge/commit/00dd665e78e4e94a93457972ac0ed187d6e3d5c2) adds local deployment tool validating exact APK manifest digest, both independently pinned image digests, authorized single ARM64 API33+ enforcing device, free storage and no existing lab installation/ROM, explicit disposable-device opt-in; stages ROM and verifies remote SHA, opens upstream app via public Activity. Manual SAF import/start remains necessary. No root, account, permission changes or automatic deletion. [96f346b](https://github.com/hp8crn9vmd-code/DriveBridge/commit/96f346ba82f992d5c79b85f46c0cad70f515c2b3) packages prior verified build and corresponding source plus tools without rebuilding or redistributing images. New workflow status at inspection: 48117372100 in_progress/pending. No actual device installation, boot, security isolation, Gemini, car integration or relative performance proven. Do not use personal account or daily-use phone until review. Existing production remains unchanged.

## EV-144 — Installation kit delivered; x86 guest boot attempt initiated (2026-12-08)

[48117372100](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48117372100), job 147658332328 SUCCESS: 8 original artifact file digests matched, both scripts compiled, deploy help executed. Kit [16192453459](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48117372100/artifacts/16192453459), 29475735 bytes, SHA256 60aae09701c531570083fdaeec380279e37706511a5779e8889d0dd0b20e4a7e, expires 2026-12-15T17:22:05Z. ARM64 phone runtime remains inaccessible. [f19f4fd](https://github.com/hp8crn9vmd-code/DriveBridge/commit/f19f4fd6430983cf47077583ca47c699357c9bf9) adds pinned official paired 2026-09-27 x86_64 VANILLA system/vendor download option (default ARM64 unchanged). [359516c](https://github.com/hp8crn9vmd-code/DriveBridge/commit/359516c35314ed15956d5bcfcdbac8c744a5856d) adds disposable enforcing x86_64 emulator UI import/start attempt with unique exact labels, bounded retries and debug app's own documented guest boot marker readback; no real account, no root, no production permissions changes. [716227c](https://github.com/hp8crn9vmd-code/DriveBridge/commit/716227c29121d6c54ce64ded39840ee5d3dccf69) reuses original APK and attempts boot in API36 emulator with a real x86 guest ROM. Run at inspection: 48118023947 in_progress/pending. Marker alone is not proof of rendered usable guest or ARM64 compatibility; UI path may fail on source/OS variations; no boot, performance or Gemini result yet. No production integration.

## EV-145 — Real x86 ROM staged for emulator; microphone authorization blocker (2026-12-08)

[48118023947](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48118023947), job 147660634214: original APK artifact download, checksum/native x86 library gates, real pinned x86 image preparation and KVM setup succeeded. Emulator runner status at inspection in_progress/pending. No guest boot result yet.
Source review at [99f64b1](https://github.com/yoro1836/wayondroid/commit/99f64b19a62500f03ee3b82175fe06ebcf54299c): app/src/main/AndroidManifest.xml has neither RECORD_AUDIO nor FOREGROUND_SERVICE_MICROPHONE; VineService declares only specialUse and calls startForeground with its existing notification. Native audio/pulse/pa_server.cpp create_record invokes backend open_input; vine_pulse_main.cpp selects AAudio or clock backend (silent capture). Thus the presence of a guest record stream does not establish authorized physical microphone access. Explicit host permission, user-visible microphone activation with appropriate foreground service type and lifecycle, source gating, teardown on permission revocation/session end and actual audio verification are prerequisites; do not add automatic recording or bypass lock restrictions. No microphone changes or guest boot/Live claim. Existing production unchanged; no further duplicate run started while current real boot attempt is active.

## EV-146 — Actual guest import reached; launch selector correction and SDK download retry (2026-12-08)

[48118023947](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48118023947), job 147660634214: disposable enforcing API36 x86 emulator verified; genuine upstream APK installed, real pinned x86 guest ROM transferred, public ROM picker selected it, imported ROM label observed, Create Instance route opened and create action tapped. The subsequent name tap did not establish navigation to instance detail; no unique Launch action observed and no GUEST_LAUNCH_REQUESTED or boot evidence. Report artifact 16192134410. Upstream InstanceCard.kt at 99f64b1 renders both instance and ROM names; unique accessible Start action is the supported Home path to the same VM display. [34597e6](https://github.com/hp8crn9vmd-code/DriveBridge/commit/34597e6eb8cfcfa51c00386ed89ecfffc581b05f) uses exact Start Waydroid x86 LAB label, bounded wait and allowlisted failure UI labels; [f78ba5f](https://github.com/hp8crn9vmd-code/DriveBridge/commit/f78ba5fed96e45b990fcb9fd504043a7dd3e16be) adds script-triggered runs. Corrected attempt [48119300557](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48119300557), job 147665198160, passed APK and ROM preparation, x86 image digests 30c87ee44412fee4f50173716a6bb7c6941d3021853f0adab4a249da8a9455ab (system), 5cc4267517ded28f1cf60a5d2b6e8b88b15d8520de1f55a39de7764e7929a877 (vendor); SDK manager emulator download failed with Premature EOF before launching the emulator. Failed job retry requested: accepted. No repeated APK build or unrelated tests. Guest boot, rendering, ARM64, actual Gemini, isolation and performance remain unverified. Production unchanged.

## EV-147 — Actual guest launch requested; boot completion not observed (2026-12-08)

[48119300557](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48119300557), retry job 147667156283: actual disposable emulator, APK installation, guest ROM import and instance creation UI, unique Start action at 17:41:35Z, GUEST_LAUNCH_REQUESTED at 17:41:37Z. 420-second marker observation ended without boot evidence at 17:48:41Z; artifact 16195861542. Underlying runtime cause is unknown because the prior attempt did not collect app-owned boot logs or screenshot. [0d30e88](https://github.com/hp8crn9vmd-code/DriveBridge/commit/0d30e88a9ee828ab94608cc9162f5f2137d2d839) adds bounded per-instance preparation/init/binder/Wayland/audio/GPU log tails, genuine emulator screenshots at launch/error/marker, and early termination on explicit upstream UI error; [65147b4](https://github.com/hp8crn9vmd-code/DriveBridge/commit/65147b4f6aa99a45eea27c939fcc0ee01018a149) retains these artifacts even when the test fails. Account-free emulator only. Script commit independently triggered 48123047757; workflow commit run 48123078472 in_progress; no cancellation action available in connected tool. No actual boot, rendered guest, ARM64 or Gemini verified. No production code altered. Owner-approved master plan rev1.2 retains native fallback and targets ADB-independent normal use.

## EV-148 — Source-confirmed conditional ABI defect; isolated corrective patch (2026-12-08)

Pinned upstream rootless_prep.cpp lines 350–369 and 451–467 show props_64bit_only hardcoding arm64-v8a in the partition CPU abilist when host_has_32bit is false, including an x86_64 build. [36bad919](https://github.com/hp8crn9vmd-code/DriveBridge/commit/36bad91901468b0ffe18503ed034e16c3d37cad4) stores an isolated architecture-aware patch (x86_64 vs arm64-v8a), verified hunk matches seven exact original lines at 360, fourteen replacement lines. Not applied to upstream APK, not compiled or runtime-validated; triggering condition and causality for failed guest boot remain unproven. No speculative rebuild while [48123078472](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48123078472) is in_progress/pending. Next inspect actual engine logs and screenshot before selecting a boot fix. Production unchanged.

## EV-149 — Actual APK binary inspection and diagnostic artifact readback (2026-12-08)

Downloaded original artifact 16191234753 and independently hashed its ZIP: e34d9e8758e10fc58b8f412f1de0b24d5002efea9368bd07be41d9a3360fae7b, matching CI. Actual contained APK 28791392 bytes, SHA256 302e14a2bcbe4a4bc537640ef399b7b88ca8a5bb4d5b3d6f85816ad1f6a3d809. Inspected APK ZIP entries directly: 12 native libraries per ARM64 and x86_64; all seven required baseline components (libtawcroot, libbinderd, libvine_wl, libvine_pulse, libvine_lmkd, libvine_helper, libvine_runtime) present in both ABIs. Optional gfxstream GPU runtime libraries absent; CPU graphics is default. Presence does not prove executable compatibility or runtime. Downloaded and read actual diagnostic artifact [16195724840](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48123078472/artifacts/16195724840): boot-report.json contains DISPOSABLE_X86_EMULATOR_VERIFIED, UPSTREAM_APK_INSTALLED, STOPPED_WITHOUT_BOOT_EVIDENCE, CalledProcessError, before GUEST_ROM_STAGED. Failure screenshot 1080x2400 shows host emulator home, not guest; no guest logs. Transfer-command error details unavailable; no root cause claim. The separate already-running diagnostic attempt 48123047757 remains in_progress/pending. No additional CI triggered. No boot, ARM64 execution, security or performance certification.

## EV-150 — Actual rootless launch logs observed; reliable ROM staging integrated (2026-12-08)

[48123047757](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48123047757), job 147678550194: real x86 emulator installed upstream APK, transferred/imported ROM, created instance, tapped Start. At 17:55:29Z prepare.log observed; at 18:02:30Z prepare.log, init.log, binderd.log, vine_wl.log and vine_pulse.log read successfully by diagnostic script. Downloaded artifact 16196507305 (529 bytes) contains only boot-report.json (old upload workflow): one diagnostic instance, rootless directory exists, no unique boot marker within 420s, outcome NOT_BOOTED, no allowlisted UI labels. Log presence proves diagnostic files exist, not successful service initialization; contents were not retained. Cause remains unknown. [65748b0](https://github.com/hp8crn9vmd-code/DriveBridge/commit/65748b072150fd79ca4a160e99f45d3957d646df) adds disposable emulator-only staging helper with free-space check, bounded transfer retry, SHA256 verification on device, partial-file staging and failure output. [970d57d](https://github.com/hp8crn9vmd-code/DriveBridge/commit/970d57dc800dec3eb6362002b5fb26133c7406c6) integrates that helper, periodic evidence capture and command exit/stderr in boot test; existing workflow uploads actual PNG and logs. Run 48125653678 in_progress at inspection. No duplicate run started, no APK rebuilt. Conditional ABI patch remains unapplied pending runtime evidence. No guest boot or user-visible system proof, no ARM64 or production integration. Production unchanged.

## EV-151 — Native x86_64 ABI function differential verification (2026-12-08)

Locally extracted exact props_64bit_only function from upstream source tar.gz in downloaded artifact 16191234753. Compiled original and patched function with g++ -std=c++17 -Wall -Wextra -Werror on x86_64 host, using the architecture-aware replacement stored in 36bad919. Eight deterministic cases: system/vendor ABI, odm ABI32, zygote, unrelated property, comments, combined properties, empty input. Original 5/8 (three architecture failures), patched 8/8. Initial harness signed/unsigned comparison warning corrected before both builds. This is function-level host compilation only, not full APK compilation, ARM64 execution or real Android boot. Existing upstream fixture also hardcodes ARM64 expectation, so its architecture assumptions need review before full regression. Current real guest run 48125653678 status in_progress/pending at inspection. Patch remains isolated, no new CI run started; production unchanged.

## EV-152 — ABI correction prepared for actual APK build (2026-12-08)

Pinned upstream app/build.gradle.kts declares arm64-v8a, armeabi-v7a, x86_64 and x86 for app native build; rootless tawcroot only supports the two 64-bit ABIs. The earlier patch's #error would break 32-bit compilation. [2cc4de5](https://github.com/hp8crn9vmd-code/DriveBridge/commit/2cc4de54e2e981c795ffce424aaaaf24af961e51) corrects patch to select x86_64 for x86 family and arm64-v8a for ARM family without introducing a 32-bit compilation failure; hunk matches exact pinned upstream lines. This does not enable rootless 32-bit execution. [2451d48](https://github.com/hp8crn9vmd-code/DriveBridge/commit/2451d4857e353a3c95476bf669700dffa4dfb933) adds separate corrected APK build: exact upstream commit, git apply --check, patch, diff check, corresponding patched source archive/license/patch, APK signature and seven required native libraries per 64-bit ABI. Build status: 48126761984 in_progress. No production changes. Existing diagnostic boot 48125653678 remains active at last inspection; no confirmed boot or root cause. This is a corrective candidate build, not a duplicate unchanged APK rebuild, and no additional boot workflow was started.

## EV-153 — Corrected APK built; actual rootless exit 137 identified (2026-12-08)

[48126761984](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48126761984), job 147691752406 SUCCESS, BUILD SUCCESSFUL in 5m20s, artifact [16196939319](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48126761984/artifacts/16196939319), 29470524 bytes, corrected source, APK signature and 7/7 required libraries for each 64-bit ABI verified in CI. [48125653678](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48125653678), job 147687803022: actual original APK, verified ROM transfer 2390106916 bytes, SHA256 852c0bfaa640d53ce6732ca964b1ed566809f5b9ef38da1d1bd0464241f8fb83, guest import, start requested; 420s boot marker absent. Downloaded artifact 16198806825 and inspected actual failure.png: UI reads "Could not start Waydroid x86 LAB / The rootless engine stopped (exit code 137)" behind Android first-use immersive tutorial; prepare/init/binderd logs empty, vine_wl serving 576x1280 at 60 Hz, vine_pulse serving on run/pulse/native. Exit 137 is consistent with SIGKILL, not proof of OOM, phantom-process enforcement or ABI causality. [7d3e2df](https://github.com/hp8crn9vmd-code/DriveBridge/commit/7d3e2df69926c22a19810c7815c3672a86e65d7b) dismisses tutorial, captures bounded relevant host logs, meminfo, exit-info and explicit UI error. Script edit unintentionally triggered original APK run 48131260385; no cancellation action available. [a2a59c4](https://github.com/hp8crn9vmd-code/DriveBridge/commit/a2a59c43d69aeb50368758a3b457d7ca9e353d1e) switches boot workflow to corrected artifact with same emulator configuration, removes script-only auto-trigger to prevent repetition. Corrected run [48131296895](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48131296895) queued at inspection. No security changes, no production change, no completed guest boot, no ARM64 runtime proof.

## EV-154 — Independent runtime production eligibility blocked by upstream limitations (2026-12-08)

Exact [upstream rootless documentation, Risks](https://github.com/yoro1836/wayondroid/blob/99f64b19a62500f03ee3b82175fe06ebcf54299c/docs/rootless.md#risks) states that a booted guest has over 60 processes, Android's phantom-process limit can terminate app descendants, file ownership emulation does not enforce guest app isolation, 16 KB hosts cannot load the guest's 4 KB-aligned ELFs, and booted Android 13 memory is estimated at 1.5–2 GB. [Rootless boot notes](https://github.com/yoro1836/wayondroid/blob/99f64b19a62500f03ee3b82175fe06ebcf54299c/docs/rootless-boot.md) describe additional guest/host memory pressure and guest lmkd adaptation. These are upstream statements, not measured target-device results; exit 137 cause remains unconfirmed pending [corrected runtime](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48131296895) and [original runtime](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48131260385), both active at inspection. V01 research remains open; Wayondroid as-is is not eligible for V02/V06 because real guest app isolation and unmodified-device operation are mandatory in plan revision 1.2. Do not disable phantom-process monitoring, modify system limits, use root, or load personal accounts to turn a failed acceptance into a pass. A genuine architectural remedy must be demonstrated, otherwise select another engine. Official [AVF API documentation](https://android.googlesource.com/platform/packages/modules/Virtualization/+/HEAD/libs/framework-virtualization/README.md) describes restricted SystemApi MANAGE_VIRTUAL_MACHINE access and Microdroid native payloads, not a generally available full Android app guest solution for a normal third-party app. [AOSP AVF overview](https://source.android.com/docs/core/virtualization) explains protected VM isolation. AVF is not a verified stock-phone substitute; no new dependency or implementation selected. No new CI started. Keep native fallback and user-approved independent-app goal unchanged.

## EV-155 — Failed rootless runtime comparison; alternate full-system QEMU research (2026-12-08)

Original Wayondroid [48131260385](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48131260385), artifact 16201215511, failed with exit 137 and host phantom-process trimming. Corrected ABI [48131296895](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48131296895), artifact 16201160746, failed with Android init exit 139; host low-memory kills also observed, but no precise native crash location established. No guest boot. Do not repeat unchanged Wayondroid tests or disable monitoring; retain branch and evidence. Owner approved provisional 2 GB budget (plan rev1.3) and full normal Android service baseline before specialization (rev1.4).

Alternate research branch [research/virtual-qube](https://github.com/hp8crn9vmd-code/DriveBridge/tree/research/virtual-qube): [QubeVM 7.1.6](https://github.com/rhn-1k/QubeVM/releases/tag/7.1.6), source commit 7723b0feaab3b24a62b0c2da6959ce02adbd8f86, GPLv3 COPYING, min API30/target37, arm64 and x86_64 host. Pinned JNI vm-executor-jni.c loads QEMU via dlopen and qemu_init/qemu_main_loop in a host process; guest kernel/processes are emulated, unlike Wayondroid's host process model. This is architectural evidence, not measured isolation/performance proof. Stock-device TCG is documented, KVM optional on custom/rooted devices and excluded. Upstream requests broad file access and uses a dataSync foreground service; review/narrow before any production integration. No source build of QubeVM yet. [35faf0f](https://github.com/hp8crn9vmd-code/DriveBridge/commit/35faf0f86edb4d64fc18ee4e8f8c7c2ce3b9d603) pins the release/source tag and validates upstream release asset digest, full BlissOS 16.9.7 Android 13 FOSS ISO SHA256 0f38520bd2bd43e1426a03ee5a8235bbddafb77ec9e6ff6b2670234e23360adc (SourceForge file page https://sourceforge.net/projects/blissos-x86/files/Official/BlissOS16/FOSS/Generic/Bliss-v16.9.7-x86_64-OFFICIAL-foss-20240911.iso/download). No ROM redistribution or accounts. [0120c1e](https://github.com/hp8crn9vmd-code/DriveBridge/commit/0120c1eb5064b9a163c43fc8e1634da04590244d) implements disposable stock x86_64 Android emulator public UI launch attempt with full ISO, verified 2048 MB guest allocation, network disabled, screenshots and diagnostic capture; fail closed if controls differ. [7a8f20c](https://github.com/hp8crn9vmd-code/DriveBridge/commit/7a8f20cb58267de9adc32ec0944013ab7b018237) starts workflow, run 48135302140 in_progress. Boot remains unverified; x86 guest is feasibility only, not ARM64 production OS or genuine Gemini support. No production code changed.

## EV-156 — Actual QubeVM APK and full Android ISO verified; permission automation corrected (2026-12-08)

[48135302140](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48135302140), job 147722064161, artifact [16202820594](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48135302140/artifacts/16202820594): downloaded and read report, UI labels, and screenshot. Original release APK 159405222 bytes, SHA256 0cfe9a68c00b4a73fdf7da106d40d4a4c8f90cdf90e814f3856687d19a65a628; FOSS Android 13 ISO 2310012928 bytes, pinned SHA256 verified on runner and host emulator. Actual APK installed, ISO staged, no guest start. UI automation failed to locate machineval because Android notification permission dialog remained open; actual UI labels show typographic Don’t allow and resource ID permission_allow_button. [dbda4ba](https://github.com/hp8crn9vmd-code/DriveBridge/commit/dbda4baaa5eb14ec3e35291dd1b130ea9b404b82) uses stable ID, [95a00da](https://github.com/hp8crn9vmd-code/DriveBridge/commit/95a00da9fa8137d9e2b6ac7f29cead30ae081b63) handles upstream exact Write Access/Allow labels, verifies QubeVM settings screen before visible storage consent in disposable emulator. [93c6de1](https://github.com/hp8crn9vmd-code/DriveBridge/commit/93c6de121b7dea737f5c97593d119ccd899bdb0a) adds syntax check and triggers one retry: 48136869020 in_progress. Actual screenshot is Android host permission dialog, not guest. No successful guest boot, source build or production changes.

## EV-157 — QubeVM second attempt cleared notifications; first-run welcome blocker identified (2026-12-08)

[48136869020](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48136869020), job 147727632877, artifact [16203395558](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48136869020/artifacts/16203395558). Downloaded actual ZIP and inspected report.json, ui-labels.txt and last-state.png. Both pinned input hashes verified, APK installed, ISO staged, notification permission allowed. Failure: required unique id:machineval not found; actual 832x1848 screenshot shows QubeVM 7.1.6 welcome modal above main configuration UI with OK and Check for Updates on Startup. No guest creation/start, no evidence of QEMU engine crash. [Pinned upstream QubeActivity.java](https://github.com/rhn-1k/QubeVM/blob/7723b0feaab3b24a62b0c2da6959ce02adbd8f86/qube-android-lib/src/main/java/com/max2idea/android/qube/main/QubeActivity.java) confirms first-launch help callback installs files before checking storage consent. [0f64ead](https://github.com/hp8crn9vmd-code/DriveBridge/commit/0f64ead57e50a3736e403be9858ea87e1794ffd9) handles exact welcome title, turns off version auto-check for pinned lab only, taps OK; [a189a97](https://github.com/hp8crn9vmd-code/DriveBridge/commit/a189a97284eae4cc4d7c23355ff2e1d7e2c0034b) permits 90s for first-run initialization before consent, 60s for machine UI and captures media selection. [8f250cc](https://github.com/hp8crn9vmd-code/DriveBridge/commit/8f250cc81c1a262c0411a993304ccfdd985ac1f6) triggers single retry 48138581335 in_progress. No guest boot or security proof. No production changes. User requires real screenshots of booted guest and actual app interaction, not generated images or host UI presented as guest.

## EV-158 — Source frontend implementation for deterministic complete Android guest setup (2026-12-08)

[2cec67e](https://github.com/hp8crn9vmd-code/DriveBridge/commit/2cec67ed16b4009f8f454542d621ac610a38b6da) implements DriveBridgeLabPreset using actual pinned upstream Machine, MachineOpenHelper and MachineController APIs; fixed SHA256-verified FOSS ISO, 2048 MB, two vCPUs, MTTCG, no KVM, offline network, no shared folder, QGE renderer, CDROM boot, usb-tablet; persists and reloads configuration, rejects existing preset instead of overwriting. Only debuggable com.qubevm.main.lab on x86_64, after existing visible storage consent. [c6371c3](https://github.com/hp8crn9vmd-code/DriveBridge/commit/c6371c310fcc65bacfe244f973910d2e5f0339d9) applies source overlay to exact upstream 7723b0f, adds explicit menu confirmation, separate application ID, copies native x86_64 libraries and missing generated assets from verified original APK SHA256 0cfe9a68c00b4a73fdf7da106d40d4a4c8f90cdf90e814f3856687d19a65a628 with per-file inventory. [7717fe8](https://github.com/hp8crn9vmd-code/DriveBridge/commit/7717fe8d5587079ce76511612847e019b8d42f9e) starts Java source frontend build [48139823944](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48139823944), in progress; intended debug-signed APK, source archive, overlay and provenance evidence. This is explicitly a hybrid lab build, not a full QEMU native source rebuild. No confirmed compilation or runtime yet. Existing original APK boot attempt [48138581335](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48138581335) completed input verification and entered host emulator stage, still in progress. No new duplicate boot run initiated. No service removal, production integration, guest boot proof, ARM64 or security certification. Preserve native fallback.

## EV-159 — Android 17 ISO pinned and baseline initiated; frontend SDK bootstrap corrected (2026-12-08)

QubeVM original APK third attempt [48138581335](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48138581335), job 147733659808, artifact 16206390166: actual ZIP inspected, report confirms notification/welcome/storage dialogs cleared, machine creation performed, x86_64 selected, stopped at missing unique id:rammemval before guest start. No QEMU boot failure demonstrated. The source frontend build [48139823944](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48139823944) failed before source compilation: sdkmanager 16.0 reported Failed to find package 'platforms;android-37'. [aa6b387](https://github.com/hp8crn9vmd-code/DriveBridge/commit/aa6b387d7f5318e4a893550902b28c09f78265f6) removes premature explicit SDK package installation, lets AGP resolve declared API 37 as in earlier successful Wayondroid build, finds installed signing tools dynamically, validates actual targetSdk 37. Retry [48140755601](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48140755601) active at inspection; no APK built yet. Android 17 target plan rev1.5. CapivaOS [device tree 739ade6](https://github.com/mateusseiboth/android_device_pc_x86_64/tree/739ade60692326179ca6e488019669c7c2a79891) documents LineageOS 24 Android 17 live ISO and QEMU/KVM boot, but explicitly warns that without KVM or SSE4.2 CPU model the kernel panics at start of Android and virgl video can freeze. Thus this ISO is a Linux KVM feasibility baseline, NOT a demonstrated stock Android TCG/ARM64 solution. Upstream has guest root-related features and direct boot example with permissive SELinux; no modification of guest security flags or host Android protections attempted. Review guest security before accounts or production. Official download https://sourceforge.net/projects/capivaos/files/android-17/lineage-pc-microg-20261208-1001.iso/download publishes SHA256 fee8b5e457c646f7b6f2f0c8cfe3463f3fae733f8f9056ae86ca90acbe5b17a3. [ef04deb](https://github.com/hp8crn9vmd-code/DriveBridge/commit/ef04debd6f005783c172e0ce96e28fd51731dec2) captures actual QMP framebuffer every 30s via Unix socket, 6144 MiB/4 vCPU (upstream reference budget; not phone budget), UEFI, virtio-vga-gl, offline/no host share. [a10dfd1](https://github.com/hp8crn9vmd-code/DriveBridge/commit/a10dfd17773772d6d0058f9be61687c7b0691d84) initiates verified media Linux baseline [48140906638](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48140906638), in progress. No actual booted guest screenshot yet. Boot proof requires visual review and runtime SDK evidence, interaction separately. No Android 17 nested host success, no ARM64 or production changes, no Google services certification. No duplicate Android 13 boot retry initiated.

## EV-160 — Source frontend APK built and inspected; Android 17 capture interruption corrected (2026-12-08)

[48140755601](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48140755601), job 147741415720, SUCCESS, Gradle BUILD SUCCESSFUL in 1m19s. Artifact [16204815850](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48140755601/artifacts/16204815850), ZIP 57611496 bytes. Actual downloaded APK inspected: 162867553 bytes, SHA256 57957d577c68d80b2bcec6b3ec475e4b8bc408f4fb496068f89a761d4f17ccb6, package com.qubevm.main.lab, version 7.1.6, compile and target SDK 37, min SDK 30, 13 x86_64 native libraries including libqube.so and libqemu-system-x86_64.so; DriveBridgeLabPreset present in DEX. Build evidence includes debug signature, exact upstream source, frontend patch and binary inventory. This is a compiled Java frontend with verified reused QEMU native binaries, not native QEMU source rebuild or guest runtime verification. Preset currently uses Android 13 ISO for engine bring-up only.

[48140906638](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48140906638), job 147741934866, artifact [16205506446](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48140906638/artifacts/16205506446): actual downloaded ZIP inspected. Android 17 candidate ISO 2616086528 bytes, expected SHA256 matched; El Torito confirms BIOS and UEFI entries; QEMU 10.2.1, Linux KVM. Actual guest-00.png displays Display output is not active; serial.log contains GRUB menu, automatic countdown and Booting LineageOS. At 30s QMP screendump returned GenericError no surface; capture script terminated VM. No guest boot failure or success established beyond GRUB loading; no runtime SDK or desktop screenshot. [28b3e93](https://github.com/hp8crn9vmd-code/DriveBridge/commit/28b3e93855590e3716bc24199dd09ef024551370) keeps VM running through missing QMP surface, records status, attempts Xvfb SDL screenshot with explicit capture method, retains errors and actual images for 600s. [8021c3f](https://github.com/hp8crn9vmd-code/DriveBridge/commit/8021c3f750f2a0ffdececc2e279146db66044e9e) triggers retry 48142371388 in_progress. Same verified ISO and reference Linux KVM configuration, no security bypass or guest service removal. Android 17 stock Android host TCG/ARM64 and genuine Gemini remain unverified; no production changes.

## EV-161 — Android 17 guest UI observed; ARM64 firmware mismatch and compiled preset UI blocker isolated (2026-12-09)

[48142371388](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48142371388), job 147747201580, artifact [16205983491](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48142371388/artifacts/16205983491): actual ZIP downloaded and 21 frames inspected. GRUB booted LineageOS; frames 01–20 (30–600 s) show a guest LineageOS-branded UI with status bar, clock and notification icon, but Xvfb cropped the SDL display. QMP query-status reports running throughout, screendump no surface after 0 s. Visual guest UI evidence, not full desktop/interactive or runtime SDK certification. [b785c85](https://github.com/hp8crn9vmd-code/DriveBridge/commit/b785c85b169e1a9f50f393b2c90bb6eecc14504f) and [1375bb0](https://github.com/hp8crn9vmd-code/DriveBridge/commit/1375bb0277bcbfb696c6cab0312efc0a82ac9777) enlarge capture display and move identifiable QEMU window to origin, log geometry; run 48227560437. No UI synthesized.

[48142822565](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48142822565), artifact [16208462281](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48142822565/artifacts/16208462281): compiled preset APK installed, ISO staged and hash verified; actual host screenshot shows PREPARE ANDROID 13 LAB action behind same-version New Version: 7.1.6 dialog, stopped at missing machineval. No preset execution or nested guest start. [c9f15d8](https://github.com/hp8crn9vmd-code/DriveBridge/commit/c9f15d89d070f68f6ab0c350c018dc26f134271d) handles exact observed modal and uppercase action; [b031307](https://github.com/hp8crn9vmd-code/DriveBridge/commit/b0313076dfb4cfaa4d77e9c9710fc1593c6ed278) starts run 48227629369.

ARM64 Android 17 source candidate [jqssun release v2026.11.29](https://github.com/jqssun/android-lineage-qemu/releases/tag/v2026.11.29) archive SHA256 a3f70a6fb2b354fe15a18daeaaeae55617d0436c5e4a1e40b710adf51fcc2480, verified in [48144098793](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48144098793), artifact [16208422279](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48144098793/artifacts/16208422279). Both QCOW2 disk checks passed, vda 2230714368 bytes, vdb 196864 bytes, virtual sizes 5 and 16 GiB. QEMU failed before guest boot: virt.flash1 requires 67108864 bytes, source efi_vars.fd 334848 bytes. Matching-template attempt 48227504465 failed shell preflight before QEMU (precise test not logged). [416d2c5](https://github.com/hp8crn9vmd-code/DriveBridge/commit/416d2c52cc4b0d995490cad86af960371f0d472a) logs actual firmware layout and creates a disposable 64 MiB copy retaining every source byte and padding erased flash state; no edits to original records or host protections. Compatibility still requires actual boot. Run 48227744747 in_progress. [3a24b8d](https://github.com/hp8crn9vmd-code/DriveBridge/commit/3a24b8df484466b072704a9af0951409b5d8fda7) corrects future report provenance. ARM64 guest boot, Android-host TCG, usable Gemini and production readiness remain unverified. No production code changes.

## EV-162 — Full guest setup screen independently inspected; first interaction test (2026-12-09)

[48227560437](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48227560437), job 148042980576 SUCCESS, [artifact 16247729960](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48227560437/artifacts/16247729960), ZIP 267181 bytes. Downloaded and read report.json, serial.log, window-geometry.txt, and actual guest-08.png. Nine frames captured, QEMU running through 240 s. Xvfb 2560x1440, actual QEMU window at 0,0 size 1280x720. Full screenshot confirms Welcome to LineageOS with Start button; not desktop. Exact window crop provided to owner, no generated content. Guest runtime SDK and app functionality not yet verified. [f0e0b43](https://github.com/hp8crn9vmd-code/DriveBridge/commit/f0e0b439e4f0db131014f0c36d4e8161605390d3) adds input test matching two stable pixel region SHA256 hashes verified across frames 01–08, exact window geometry and identity, sends one Start click, captures response, no unknown-screen taps. [0458a3b](https://github.com/hp8crn9vmd-code/DriveBridge/commit/0458a3bf8d8ef11fff030e1c73ead73a9c089603) starts run 48229359983. ARM64 run 48227744747 reached actual boot/capture step after input checks, ongoing, no final proof yet. Compiled preset retry 48227629369 failed before emulator at curl 56 SSL unexpected EOF fetching ISO; [f8ccc1c](https://github.com/hp8crn9vmd-code/DriveBridge/commit/f8ccc1cd0199c8ba19294fdebd0b7e2516597924) adds bounded transfer retries without removing hash verification, run 48229395918 in_progress. No production changes.


## EV-163 — Actual ARM64 pointer conflict isolated; real QEMU routing verified (2026-12-09)

Run [48294795219](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48294795219), job 148271249020, FAILED at the guarded absolute pointer check. Artifact [16279349894](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48294795219/artifacts/16279349894) was downloaded and reviewed in the preceding session; SHA-256 reported by Actions 4e28ab86d6a865af311b30ab639c39ebb9a882e12b739d7e0d21730d98a1f9f5. Log independently re-read: 3,680 serial lines, first boot action 479.165185 s, Zygote SIGKILL 486.275877 s, later boot action 581.267726 s; no matched OOM/I/O errors, stable boot false. Earlier artifact inspection found relative mouse active, tablet inactive. [PR 15](https://github.com/hp8crn9vmd-code/DriveBridge/pull/15) fixes capture coordinates and evidence; [PR 17](https://github.com/hp8crn9vmd-code/DriveBridge/pull/17) removes redundant relative mouse and selects/verifies the unique absolute tablet before input. Both merged into research/virtual-qube, not production.

Real QEMU 10.2.1 run [48300301551](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48300301551), job 148290509185 SUCCESS: tablet-only active and QMP click acknowledged; relative mouse conflict reproduced, mouse_set activated the absolute tablet, click acknowledged, clean QEMU exit. Explicit result REAL_QEMU_QMP_ROUTING_VERIFIED; ANDROID_DELIVERY_NOT_TESTED. Unit runs [48297715393](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48297715393) 9/9 input; [48299843690](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48299843690) 9/9 input + 6/6 serial analysis; [48296598673](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48296598673) 5/5 runtime + 10/10 persistence. Draft PRs [16](https://github.com/hp8crn9vmd-code/DriveBridge/pull/16) and [18](https://github.com/hp8crn9vmd-code/DriveBridge/pull/18) retain these test gates without launching redundant VM jobs.

Full guest runs [20](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48295260992), [21](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48296273460) and [22](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48297806807) were in progress in the boot step at inspection; no artifacts. Run 22 contains the pointer fix. No full guest response, stable boot, independently pinned runtime identity, app launch, private app data persistence, Android phone-host engine integration or car operation is certified. Do not substitute unit tests or QMP acknowledgement for these gates.

Earlier embedded frontend run [48229395918](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48229395918), job 148049091229 FAILED. Re-read job log confirms host emulator boot, QUBE_APK_INSTALLED, FULL_ANDROID13_ISO_STAGED_VERIFIED and PINNED_VERSION_PROMPT_DISMISSED, followed by STOPPED_WITHOUT_VERIFIED_GUEST_BOOT. No QUBE_GUEST_START_REQUESTED marker in that log. Artifact [16248862801](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48229395918/artifacts/16248862801) exists but was not newly inspected in this review. That x86 Android 13 feasibility run is not ARM64 Android 17 certification. Production implementation unchanged.


## EV-164 — Unified APK build recovered; full guest execution gate active (2026-12-09)

Full Linux ARM64 interaction [run 48309490767](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48309490767), artifact [16293620852](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48309490767/artifacts/16293620852): independently recomputed ZIP SHA-256 c2aa76fa7425eed242dc5c1bcf857a8e746e9bdd7f5f71f399f2148292bfbf78 and CRC pass. 91 sampled frames, 21 distinct, 6144 MiB / 4 vCPUs, x86_64 host TCG, software virgl. QMP selected the active absolute tablet; actual visual change persisted 10 and 30 seconds after Start. Serial log records a Zygote SIGKILL and watchdog trace, no matched memory/I/O errors. ADB not requested; stable boot and completed setup unverified. Native aarch64 host [run 48310188316](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48310188316), artifact 16292115704: SHA-256 df6741cc07a0595b8be51227b8c1ba0a8b7835a0f5892fd9f95d2c3fe394b983 and CRC pass. KVM missing or inaccessible, TCG actually used; first boot action 267.75483 s versus 505.40821 s in the x86_64 run (single non-controlled comparison, not performance certification); no matched watchdog/Zygote kill; welcome transition gate failed. No stable boot claim.

Unified APK [first run 48331644774](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48331644774) failed at Gradle classpath dependency resolution, HTTP 429 for Kotlin plugin 2.4.20 from Maven Central. [Recovery c832348](https://github.com/hp8crn9vmd-code/DriveBridge/commit/c83234820dd8a4b1ac0fdfb9a6d067616275abfa) retries bounded throttling only, preserves dependency versions/repositories, builds before full guest download, retains build logs. [Run 48333461533](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48333461533), job 148407952598: at inspection, native staging, single debug APK plus instrumentation build, verified pinned system inputs and KVM setup steps completed SUCCESS. Outer Android emulator runtime step in progress; no final run conclusion or unified APK artifact available yet. This cross-ABI debug experiment is not native ARM64 phone-host certification, stable guest desktop, app runtime, persistence or CarLife operation. No duplicate workflow launched. Production code and release unchanged.


## EV-165 — Parity program approved; PX-01 provenance audit of PR 24 (2026-12-11)

Owner approved the [PX-01–PX-10 program](PARITY_PROGRAM.md) as master plan revision 1.6 ([PR 25](https://github.com/hp8crn9vmd-code/DriveBridge/pull/25)). PX-01 audit of [PR 24](https://github.com/hp8crn9vmd-code/DriveBridge/pull/24) head 32e2d45, all 375 added files against AARE 5d932ae and CarDeck 503ed37: 272 upstream-identical, 21 upstream files adapted by HSD, 68 HSD-original files with no published license, 6 removed, 8 notices/public certificates/DriveBridge docs ([table](px01/pr24-provenance.tsv), [report](PX-01_PROVENANCE_AUDIT.md)). Commit 32e2d45 removes code that obtained an Android Auto phone private key from a third-party service or another installed app (rule 3); Android Auto is BLOCKED pending PX-04 feasibility. Missing CarPlay trust asset recorded. PR 24 converted to draft; it must not be merged. Earlier commit 60dcc01 on that branch: aap-transport 41/41 unit tests pass and :app:compileDebugKotlin fails with 114 errors (local container build, not CI). Clean-room procedure and legal matrix drafted; legal decisions, HSD source request and the origin of the "1cc8cd3" source remain with the owner. No runtime, vehicle or comparative evidence. Production unchanged.


## EV-166 — DB-P01 final-review reconciled with main; local strict builds; Launcher metadata gate blocker (2026-12-11)

Scope: master plan revision 1.0, DB-P01 only. The PX program is withdrawn (AGENTS.md); nothing here reopens it. Environment: local cloud container, OpenJDK 21.0.13, Gradle 9.8.0 wrapper, Android SDK platform 37.0 and build-tools 37.0.0. Not CI, no emulator, no device, no vehicle.

- Host branch `integration/db-p01-main-reconcile` at [7fb9854](https://github.com/hp8crn9vmd-code/DriveBridge/commit/7fb98543a99a851ff3bb78c4475b0f92d34900cd): merge of main ee87d38 into the final-review candidate 4e883a0 ([PR 14](https://github.com/hp8crn9vmd-code/DriveBridge/pull/14)). No conflicts. Main contributes 12 documentation and evidence paths only; `android/`, `sdk/` and `.github/` are byte-identical to 4e883a0. The tested ref 4e883a0 is unchanged.
- SDK parity: the seven `sdk/desktop-panel-v1/src/main` entries match Launcher `integration/db-p01-final-review` [b28b83b](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/b28b83bec40bec4d83e8cee7b236fa9bd7330ab4e) `profile-sdk/src/main` by path, mode and Git blob (7/7).
- Host strict build at 7fb9854 with `--dependency-verification strict` and the CI task list of the strict paired workflow (`:launcher-qa-fixture:assembleDebug :app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :desktop-panel-sdk:testDebugUnitTest :app:assembleRelease`): SUCCESS. App unit tests 1441, 0 failures, 28 skipped (AaServerCheck 3, AaBridgeIntegration 3, AapSession 9, AapTls 8, BridgeGraceIntegration 1, DriveDeckPreparation 1, AaConnectorLoop 3; assumption-based skips, not reviewed individually). SDK unit tests 18/18. Unsigned/debug APK SHA-256: app-debug 4165d154c81d4083b8633c0890adbae35842c3a51b0f08ced279c6ad8795faf0, app-release-unsigned 8061191202586800bd6d8cc5850345b9b0320ceea16d82f75a6f7eb052c3f16f, androidTest 9b9095314d06d71cfefe1d00bc89fe2d6dd1ce58200ff480d12fa99e7db920de, QA fixture aa563f4a64d31c04660242d0fbdfd2fefb4519ade7070d7b30844d95907aacea. These are local development artifacts, not release candidates.
- Launcher strict build (`:app:testDebugUnitTest :app:assembleDebug :app:assembleRelease`): at ff91e6b FAILED dependency verification of `org.apache.groovy:groovy-bom:4.0.29` POM required by `:profile-sdk:androidLintTool`; at b28b83b SUCCESS, 49/49 unit tests, app-debug 1b972a21daffe51e48c1535ef43d6a9b380f7724ddb11cee590eb7023ea86179, app-release-unsigned 8f4ba93e10b9060a68a16cfc5de74c0f756657632bda0d05ae87bc39380ea0f8.
- Final metadata gate `tools/qa/check-final-metadata.py`: PASS (481) with the pinned Launcher candidate cbdac3e1 (= Launcher ff91e6b); BLOCKED with Launcher b28b83b (`Unreviewed bytes: launcher`). b28b83b adds one entry, groovy-bom-4.0.29.pom SHA-256 c24277dec93f146bcda25f5ae4391d6527e384e2132efa32184c1e852b42bca9, identical to the host's existing entry and present in the reviewed report. It fails `check-metadata-structure.py` only because its origin text is not `Generated by Gradle`, and the reviewed report counts (launcher 349, shared 293) no longer match. Local simulation with the standard origin and counts launcher 350 / shared 294: structure PASS 350, consistency PASS 481, unique set unchanged. No new checksum would enter the trusted set. Applying it changes reviewed evidence and needs owner approval; not applied.
- Maven Central returned HTTP 429 to this container (as in EV-164). Local builds used a Gradle init script outside the repository that redirects `repo.maven.apache.org` to `repo1.maven.org` with bounded retries. Strict verification still checked every artifact.
- Reference note (no code used): `hp8crn9vmd-code/HSD` commit 1cc8cd3 ("Release HSD 0.8.2 with DriveDeck build 357", author SadykovIV) contains a root GPL-3.0 LICENSE and CREDITS stating "HSD is distributed under GPL-3.0. DriveDeck belongs to its original author." The commit is not an ancestor of `SadykovIV/HSD` main, v0.8.2 or v0.8.3, which publish documentation only. Its provenance still needs the owner's statement before any reuse decision.

Remaining for DB-P01: owner decision on the Launcher metadata reconciliation; paired API 36 emulator regression (split/reconnect, catalog resize, widget) on the exact pair 7fb9854 + b28b83b in CI; packaged-notice inspection; owner approval. No merge, release or phase acceptance.


## EV-167 — Owner-approved Launcher metadata reconciliation; final paired CI pinned (2026-12-11)

Owner approved the reconciliation proposed in EV-166 (DB-P01, master plan revision 1.0).

- Launcher `integration/db-p01-metadata-reconcile` at [793ad96](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/793ad96e6017d0020d144aed58c9caf7c7cc4a9a), parent b28b83b: one line in `gradle/verification-metadata.xml`, origin text of `org.apache.groovy:groovy-bom:4.0.29` POM set to `Generated by Gradle`. Checksum c24277dec93f146bcda25f5ae4391d6527e384e2132efa32184c1e852b42bca9 unchanged. File SHA-256 3be0b2003cd621aa37189d2fa459fcf75b5230e2f0079fca7dbcb7bfa321fdf0, 350 entries. The reviewed refs b28b83b and ff91e6b are unchanged.
- Host: `docs/engineering/candidates/launcher-verification-metadata.xml` replaced by the byte-identical Launcher file; reviewed report counts launcher 349 → 350 and shared 293 → 294 (host 425 and unique 481 unchanged; no entry row changed), report SHA-256 6209e95bb31eb0b3371e5df1d37418c9c58dbc43c0dc6fdc53645c19060e0a97; `tools/qa/check-final-metadata.py` pins updated to these values.
- Local gates: `check-final-metadata.py` PASS 481 with the candidate copy and with the Launcher file at 793ad96; still BLOCKED with the old b28b83b bytes (fail closed). `test-metadata-structure.py` PASS 14 negative controls for host and Launcher metadata. No new checksum entered the trusted set; this is consistency, not publisher trust approval.
- New workflow `.github/workflows/db-p01-final-paired.yml` pins Launcher 793ad96, requires the committed metadata to equal the reviewed candidate and pass the final gate before any Gradle execution, then runs the unchanged strict paired steps: strict builds of both apps, unit tests, packaged notice inspection, APK hashes, API 36 split/reconnect, catalog resize and standalone widget regression. Its pre-Gradle step passed in a local simulation.

- First final paired run [48768789993](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48768789993) at 1c2c34c: metadata gate, wrapper pins and SDK match PASSED in CI; host build FAILED after 21 s while resolving the Kotlin Gradle plugin, HTTP 429 from repo.maven.apache.org (as in EV-164). No compilation, test or runtime result. Both build steps now retry only on that HTTP 429 message, at most three attempts with 60/120 s waits, retaining every attempt log; commands, repositories, versions and strict verification are unchanged (same approach as c832348).

Next: inspect the final paired CI run and record results. No merge, release or phase acceptance.


## EV-168 — DB-P01 final paired candidate passed in CI (2026-12-11)

Run [48769118365](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48769118365), job 149928376932, workflow `db-p01-final-paired.yml`, conclusion SUCCESS. Host [ecc0553](https://github.com/hp8crn9vmd-code/DriveBridge/commit/ecc05532713810a7d26992a2e991c53a0aa53c81) (tree as 1c2c34c plus the 429-only retry), Launcher [793ad96](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/793ad96e6017d0020d144aed58c9caf7c7cc4a9a). Ubuntu 26.04 runner, Temurin 21.0.13, API 36 google_apis x86_64 emulator, hardware acceleration enabled (`disable Linux hardware acceleration: false`). Results were read from the job log; artifact [16517541186](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48769118365/artifacts/16517541186) (2,692,197 bytes, sha256:da927a7a6b25480d0a0f99e9d64a55488bf7036f79fe5da4d74d2b8b1a3d9aa9 as reported by Actions) could not be downloaded from this session and was not independently inspected.

- Pre-Gradle gates: final metadata gate PASS 481; 14/14 negative controls for host and Launcher metadata; wrapper JAR and distribution pins verified; SDK `diff -r` match.
- Strict builds: host BUILD SUCCESSFUL in 4 m 9 s, Launcher in 51 s, both on the first attempt (no HTTP 429 retry used). Host and SDK unit tests and Launcher unit tests ran inside these builds (counts are in the artifact, not re-read here; local counts are in EV-166).
- Packaged notices: host release APK assets match the 19 source notice files; Launcher release APK matches LICENSE, NOTICE, Kotlin and runtime notices.
- APK SHA-256: host debug b1aac08f5038fe3fd76d2c051242cabe31f86e19ef204381e5644621197096e4, androidTest 5c7d0d5ae95b82d26e849b1a574bb0970ec76f408e03d8c4b67c01b119e74c2b, QA fixture 9936025f3cc8e1ca30a3a19c6c1c0fc547cbbfb80eb5a706541591edc25a01d1, Launcher debug 45504229a62c65e47229cefdcbd124324cf4a272e5c2e75d3dc17d5dcc65a4be; host release-unsigned 8061191202586800bd6d8cc5850345b9b0320ceea16d82f75a6f7eb052c3f16f (byte-identical to the local container build in EV-166), Launcher release-unsigned d175e7a525bd26ab9f20ce2a8207df4be851d6cdb5941ae24f8aa07ddabaea92. Unsigned/debug development artifacts, not releases.
- Split and reconnect (`WORKSPACE_QA_EDGE=2`): INSTRUMENTATION_CODE -1 (RESULT_OK). Initial and reconnect phases both: parent and child ownership verified, continuous split verified, parent touch reached the fixture, first pane retained after touch, fixture rendered (colour fraction 0.4804); stability samples 34 and 35; reconnect used the observed record; independent fixture UID and ownership negative controls passed. The separate display-owner diagnostic reported `ownershipVerdict=UNAVAILABLE` (owner getter not present on API 36); it is diagnostic only and does not override any check.
- Catalog resize on a clean emulator: RESULT_OK; real parent touch, same task and display, state retained after resize, catalog fraction 0.6242 → 0.3733 (full 0.9617), 20 stability samples. Scope: not continuous frame-by-frame resize.
- Standalone widget regression on the same Launcher build: VERIFIED real drag reorder without persisting; width toggle and undo; save persisted exact order and width; reset cancel preserved saved layout; process restart restored exact layout; reset save restored defaults.

Scope: emulator only, actual host and Launcher APKs, Settings and QA fixture; no physical CarLife link, device, vehicle or Android 12. This satisfies the DB-P01 paired emulator regression criterion for this exact pair. DB-P01 is not DONE: owner review and approval of the reconciled branches, merge to main in both repositories, and the remaining source and notice obligations recorded in the DB-P01 audit documents are open. No merge, release or signing performed.

Review: owner-requested pull requests [DriveBridge 27](https://github.com/hp8crn9vmd-code/DriveBridge/pull/27) and [DriveBridge-Launcher 9](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/pull/9) opened for merge review. Launcher branch reconciled with its main at f4b28b7 (documentation only; LAUNCHER_FIRST_BETA.md removed as on main); no source, SDK, build or workflow change relative to the tested 793ad96.


## EV-169 — DB-P01 final baseline merged to main in both repositories (2026-12-11)

With owner approval, [DriveBridge PR 27](https://github.com/hp8crn9vmd-code/DriveBridge/pull/27) was merged as [12663f0](https://github.com/hp8crn9vmd-code/DriveBridge/commit/12663f02e0c70905fc0e4f3d863357810229abec) (head 11c3eb3) and [DriveBridge-Launcher PR 9](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/pull/9) as [5207f3f](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/5207f3f67b84efd4ff04efce420b324428d652ad) (head f4b28b7). Both merges were pinned to the reviewed head SHA. PR metadata and Launcher build checks passed before merging.

Post-merge check: host main `android/`, `sdk/`, `.github/` and `tools/` trees are identical to ecc0553, the host commit tested in EV-168; Launcher main differs from the tested 793ad96 only in `AGENTS.md` and `docs/`. The EV-168 paired evidence therefore applies to the code now on main in both repositories. Superseded drafts PR 14 and Launcher PR 6 were closed without merging; their branches are kept.

DB-P01 acceptance criteria (issue 3): reviewed against master plan revision 1.0 and approved by the owner; pinned commits with unit and paired emulator regression (EV-168); commits, runs, results and limitations recorded (EV-166 to EV-169); trackers updated. Items still recorded as open in the DB-P01 audit (EV line "Remaining" of the source publication review): applicable distribution/notice and installation-information review, and association of corresponding source with final signed binaries. These concern distribution of signed releases.

Owner decision (2026-12-11): both items move explicitly to the DB-P14 release gate ([issue 13](https://github.com/hp8crn9vmd-code/DriveBridge/issues/13)); they must be completed before any signed stable release. With all four DB-P01 acceptance criteria met, DB-P01 is DONE for its stated scope: emulator-verified joint baseline on main. It is not physical vehicle, Android 12 or release approval. No release or signing performed.


## EV-170 — DB-P02 version-1 telemetry schema and aggregation (pure code) (2026-12-11)

Branch `feat/db-p02-telemetry-v1` from main 48bf705. Adds `diag/telemetry` (schema, session aggregation, codec) and `TelemetrySessionTest` (16 tests), implementing step 1 of the contract in [DB-P02_DIAGNOSTICS_PREFLIGHT.md](DB-P02_DIAGNOSTICS_PREFLIGHT.md). The code is not called from any runtime path yet, so app behaviour is unchanged.

The tests cover the seven required cases: missing vs zero, session replacement, bounded memory, percentile definition, partial-window flush, invalid time order and privacy rejection (reflection check that the summary type has no text or collection field, and a format and key check of the encoded output). They also cover negative values, slot bounds and sum overflow. A local mutation check confirmed the tests detect a floor-rank percentile and a removed time-order check; the source was restored byte-identical.

Local container build with the CI task list and `--dependency-verification strict`: SUCCESS. App unit tests 1457, 0 failures, 28 skipped (1441 before plus 16 new); SDK 18/18. Same environment as EV-166. No CI run, emulator, device or measurement. No metric value is reported by this entry.

Next DB-P02 step: opt-in local export fixture, then integration at observed event boundaries with overhead measured against the unchanged baseline.


## EV-171 — DB-P02 opt-in local telemetry export (pure code) (2026-12-11)

Branch `feat/db-p02-telemetry-export` from main 1a343da (PR 29 merged, EV-170). Adds `diag/telemetry/TelemetryFileSink.kt` and `TelemetryFileSinkTest` (7 tests), contract step 2 in [DB-P02_DIAGNOSTICS_PREFLIGHT.md](DB-P02_DIAGNOSTICS_PREFLIGHT.md). Nothing calls it at runtime; no setting or UI is added, and app behaviour is unchanged.

Behaviour under test: nothing is created or written unless the caller enables it; one validated JSON line per summary, identical to the codec output; appends across batches; rotation keeps every file at or under the limit and at most the configured number of files, discarding the oldest data; `clear()` removes all files; the line format rejects package-like text, free-form fields, nested objects, decimals and malformed lines. Storage location: `noBackupFilesDir/telemetry` (the app already sets `allowBackup="false"`; this directory is also excluded from device transfer). A local mutation check confirmed that removing rotation and ignoring the opt-in flag each make a test fail; the source was restored byte-identical.

Local container strict build with the CI task list: SUCCESS. App unit tests 1464, 0 failures, 28 skipped (1457 + 7); SDK 18/18. No CI run, emulator, device or measurement.

Next DB-P02 step: integration at observed event boundaries behind a user-controlled switch, with overhead measured against the unchanged baseline.

## EV-172 — DB-P02 opt-in telemetry wired into the runtime, off by default (2026-12-11)

Branch `feat/db-p02-telemetry-runtime` from main 7190fd6 (PR 30 merged, EV-171), commit 9815ccb. Contract step 3 in [DB-P02_DIAGNOSTICS_PREFLIGHT.md](DB-P02_DIAGNOSTICS_PREFLIGHT.md), which lists the exact metric definitions.

- Adds `diag/telemetry/TelemetryCollector.kt` (thread-safe; one volatile read per hook while off), `TelemetryRuntime.kt` (choice stored in app-private preferences, default off; one background daemon writer to `TelemetryFileSink`; turning off discards the open session and deletes the files), and a switch in Settings → Help, "Local performance measurements".
- Hooks: `CarLifeSession.start()`/`close()` (scenario `FIELD`), completed non-empty VIDEO_DATA writes, and `DesktopInputDiagnostics.completed` (delegated, Shizuku, child-pane input).
- Renames `FIRST_VIDEO_WRITE_FROM_LINK` to `FIRST_VIDEO_WRITE_FROM_SESSION_START`, because the origin available at runtime is the CarLife session start, not the USB link. The old name was never used at runtime or in any recorded data.
- Data stays on the device; there is no network path, no upload and no automatic share.

`TelemetryCollectorTest` (10 tests) covers:
- off by default, and nothing recorded while off;
- the first write measured from session start, then intervals;
- `NOT_OBSERVED` when a session sends no video;
- a stale owner cannot feed or end a newer session;
- turning the switch on mid-session waits for the next session start;
- turning it off discards the open session;
- input queue/injection/error values;
- input with no session is ignored;
- completed windows are emitted before the session ends;
- 2,000 concurrent input hooks on 4 threads are all counted.

Two mutations were tried locally: removing the owner check and ignoring the off switch. Each made tests fail, and the source was restored byte-identical.

Local container strict build with the CI task list: SUCCESS. App unit tests: 1474, 0 failures, 28 skipped (1464 + 10).

Not done:
- No CI run, emulator, device or overhead measurement yet.
- No value has been recorded on hardware.
- Frame age, touch-to-next-write, dropped frames, process memory/CPU and app first frame are not wired.

Next: measure overhead against the unchanged baseline (switch off, switch on, and main 7190fd6) on an emulator, then on a device.

## EV-173 — DB-P02 telemetry hook overhead on an emulator (2026-12-11)

Branch `feat/db-p02-overhead-benchmark` from main 7f8af35 (PR 31 merged, EV-172), commit 7b2c423.

What was run:
- Workflow `DB-P02 telemetry overhead`, run 48780848491: SUCCESS. It included the strict CI build task list.
- Emulator: `sdk_gphone64_x86_64`, API 36 (`ranchu`), KVM acceleration.
- Probe `telemetry-overhead` (`TelemetryOverheadProbe`), run three times; each run returned RESULT_OK.

Method:
- One event = one video-write hook plus one input hook.
- Four variants, interleaved round by round:
  - BASELINE: the same loop with no telemetry call, as the hook sites were before EV-172;
  - OFF: the shipped default;
  - ON_MEMORY: on, windows discarded;
  - ON_FILE: on, with the app's background file writer.
- 5 warm-up rounds and 31 measured rounds of 20,000 events each.
- Reported: nanoseconds per event, as the median and p90 of the round means.
- The probe uses its own collectors and the target package's cache, so the app's stored choice and files are not touched.

| Run | BASELINE median | OFF median (change) | ON_MEMORY median (change) | ON_FILE median (change) | Lines written |
| --- | --- | --- | --- | --- | --- |
| 1 | 130.6 ns | 135.4 ns (+4.8) | 2546.7 ns (+2416.2) | 2495.6 ns (+2365.0) | 9 |
| 2 | 69.9 ns | 90.0 ns (+20.1) | 1150.0 ns (+1080.1) | 1167.0 ns (+1097.1) | 9 |
| 3 | 110.0 ns | 99.8 ns (−10.2) | 2748.2 ns (+2638.2) | 2214.5 ns (+2104.5) | 5 |

Reading:
- Switched off (the default), the difference from the baseline is −10 to +20 ns per event pair. That is within the variation between runs, which is about 60 ns in the baseline itself.
- Switched on, the hooks cost about 1.1–2.6 microseconds per event pair on this emulator.
- ON_FILE and ON_MEMORY are not distinguishable, because file appends happen on the background thread and only when a window closes.
- p90 values reach 9.3 microseconds in some rounds; this is scheduling noise on the emulator.

Limits:
- This is a micro-measurement of the hook cost on one emulator. It is not an end-to-end projection measurement and not a physical device.
- The master plan sets no overhead budget, so no pass or fail is claimed.
- The artifact host is blocked from this session; the values above are copied from the job log.

Next: the same probe on a physical device; matched HSD scenarios.

## EV-174 — DB-P02 matched-scenario specification and transport/process metrics (2026-12-11)

Branch `feat/db-p02-matched-scenarios` from main c498697 (PR 32 merged, EV-173).

Specification:
- [DB-P02_MATCHED_SCENARIOS.md](DB-P02_MATCHED_SCENARIOS.md) pairs each HSD reference figure in master plan section 12 with a DriveBridge metric, says whether the definitions match, and fixes the B01/B06/B07/B10 procedure and pinned configuration.
- Competitor versions stay as the plan pins them: HSD 0.8.5 (238), DriveDeck 0.7.5 (392). The hsd-ref analysis covers 0.8.2 and 0.7.0/0.7.8 and is not the comparison build.
- Not comparable until the owner defines them: first video "from link start" and "frame age".

Code, all DriveBridge's own instrumentation, wired behind the same off-by-default switch as EV-172:
- `TOUCH_TO_NEXT_WRITE`: `CarLifeSession.onTouch`, paired with the next completed non-empty VIDEO_DATA write.
- `VIDEO_FRAMES_DROPPED`: the three existing drop sites, and frames handed to the transport in `sendVideoData`.
- `PROCESS_PSS` and `PROCESS_RSS`: `Debug.getPss()` and `/proc/self/statm`, every 5 s on the writer thread while a session is open.

`TelemetryCollectorTest` now has 14 tests (+4):
- touch pairing;
- the pending-touch bound, with no carry-over between sessions;
- drop counting with exposure and stale-owner rejection;
- memory samples, which need an open session, with unsupported values reported as unavailable.

A local mutation check (pending touches not cleared after a write) made a test fail; the source was restored byte-identical.

Local strict build with the CI task list: SUCCESS. App unit tests: 1478, 0 failures, 28 skipped.

Not done:
- No emulator, device or paired run.
- The EV-173 overhead probe exercises only the video-write and input hooks; the new hooks have not been measured.
- The paired HSD runs need the owner items listed in the specification.

## EV-175 — DB-P02 measurement share, summary tool and wider overhead probe (2026-12-11)

Branch `feat/db-p02-benchmark-tooling`, stacked on PR 33 (EV-174), commit 6cdc5d7.

Measurement share:
- Settings → Help → "Share performance measurements".
- `TelemetryFileSink.exportTo` copies the stored lines oldest first into one file, re-checks every line against the fixed format, and skips anything else.
- The share sheet opens only when the user taps the item. The file is separate from the report archive. Nothing is sent automatically.
- The switch subtitle now says that nothing leaves the phone unless the user shares it.

Summary tool:
- `tools/qa/db-p02-summarize.py` turns exported files into a Markdown table per session and metric.
- Exact aggregates (count, sum, mean, min, max, rejections) are combined across windows.
- Percentiles are shown only per window: the median window p50 and the max window p95. A merged percentile is never computed.
- `tools/qa/test-db-p02-summarize.py` checks the tool on synthetic lines.

The run procedure is added to [DB-P02_MATCHED_SCENARIOS.md](DB-P02_MATCHED_SCENARIOS.md).

Tests:
- `TelemetryFileSinkTest` +2 (export order and foreign-line rejection; empty export leaves no file).
- Local strict build with the CI task list: SUCCESS. App unit tests: 1480, 0 failures, 28 skipped.

Overhead, workflow run 48785637281: SUCCESS, including the summary self-check PASS.
- Emulator: `sdk_gphone64_x86_64`, API 36, KVM.
- The probe now covers four hooks per event: touch, frame outcome, video write and input. Each of the 3 runs returned RESULT_OK.

| Run | BASELINE median | OFF median (change) | ON_MEMORY median (change) | ON_FILE median (change) |
| --- | --- | --- | --- | --- |
| 1 | 56.5 ns | 192.6 ns (+136.1) | 7337.6 ns (+7281.1) | 6357.9 ns (+6301.4) |
| 2 | 56.4 ns | 72.9 ns (+16.5) | 1269.5 ns (+1213.1) | 1243.8 ns (+1187.4) |
| 3 | 113.1 ns | 153.3 ns (+40.3) | 3405.9 ns (+3292.9) | 3338.4 ns (+3225.3) |

Reading:
- Switched off (the default), the four hooks cost +16 to +136 ns per event.
- Switched on, they cost +1.2 to +7.3 microseconds per event.
- Run 1 shows high p90 values in every variant (BASELINE p90 1022.7 ns), which points to emulator scheduling noise.
- No budget is defined, so no pass or fail is claimed. Emulator only; not a device.
## EV-176 — DB-P03 started: generic default voice entry (2026-12-11)

Branch `feat/db-p03-default-assistant` from main 190dda0 (PR 34 merged, EV-175). Phase DB-P03 ([#5](https://github.com/hp8crn9vmd-code/DriveBridge/issues/5)) moves to IN_PROGRESS under master plan revision 1.0, section 05. Scope and steps are in [DB-P03_APPLICATION_MANAGER_PREFLIGHT.md](DB-P03_APPLICATION_MANAGER_PREFLIGHT.md). DB-P02 stays open; its remaining items need the owner's devices and definitions (EV-174).

Change:
- `DesktopAssistant` no longer contains four hardcoded Yandex packages or an Alice message, as AGENTS.md owner scope requires.
- It tries the Activity that Android resolves by default for `ACTION_VOICE_COMMAND`, then `ACTION_ASSIST`.
- `DesktopAssistantChoice` (pure) never starts the platform chooser shown when no default is set, this app, or unusable entries, and tries the same Activity only once.
- Task reuse, display ownership and `isActivityStartAllowedOnDisplay` checks are unchanged.
- With no default assistant, the message reads "Voice input is unavailable. Choose a default assistant app on the phone."
- Behaviour change: a phone with a Yandex app installed but not set as the default assistant no longer starts it from the voice button. A phone whose default is any assistant app, Yandex included, starts that app.

Tests: `DesktopAssistantChoiceTest` (3), and the existing `DesktopHardwareInputTest` (7) passes. Local strict build with the CI task list: SUCCESS. App unit tests: 1481, 0 failures, 28 skipped.

Not verified: which installed assistants (Gemini, Google) register as the default handler for these actions on a real phone, and launching them on the owned display. That is part of the owner's device test.

## EV-177 — DB-P03 app lifecycle state model (pure code) (2026-12-11)

Branch `feat/db-p03-app-state`, stacked on PR 35 (EV-176). Step 2 of [DB-P03_APPLICATION_MANAGER_PREFLIGHT.md](DB-P03_APPLICATION_MANAGER_PREFLIGHT.md). It is not called from any runtime path yet.

`desktop/AppLifecycle.kt` models one app in one owned surface.
- States: NOT_RUNNING, LAUNCHING, VISIBLE, BACKGROUND, FAILED. SUSPENDED is listed but never entered: process suspension is not observable with the APIs used, so it is reported as unsupported.
- Each completed launch reports:
  - warm or cold (warm = the task was already present at the request);
  - whether it followed a failure ("recovered");
  - request→placement, left unmeasured when placement was not observed or the launch was warm;
  - request→first frame.
- Failure reasons are typed: START_REJECTED, PLACEMENT_TIMEOUT, LEFT_OWNED_DISPLAY. Leaving the owned display forgets the task id.
- The model holds no package name or other text.

`AppLifecycleTest` (9) covers:
- a cold launch with its stages;
- a launch with no observed placement;
- a warm relaunch;
- a duplicate request while launching;
- a recovered launch after a failure;
- leaving the owned display;
- removal from every state;
- events outside a launch, which create no state;
- suspension reported as unsupported.

A local mutation check (recovery flag never set) made a test fail; the source was restored byte-identical.

Local strict build with the CI task list: SUCCESS. App unit tests: 1492, 0 failures, 28 skipped.

Next, step 3: feed the model from the existing pane and child-display launch and placement paths, and wire `APP_FIRST_FRAME` and the stage timings into the DB-P02 telemetry behind the off-by-default switch.

## EV-178 — DB-P03 pane launch stages wired to lifecycle and telemetry (2026-12-11)

Branch `feat/db-p03-lifecycle-runtime` from main 0256136 (PRs 35 and 36 merged, EV-176, EV-177), code commit 9e96974. Step 3 of [DB-P03_APPLICATION_MANAGER_PREFLIGHT.md](DB-P03_APPLICATION_MANAGER_PREFLIGHT.md), which lists the exact definitions and what is unmeasured by design.

Code:
- `desktop/PaneLifecycleFeed.kt` (thread-safe) feeds an `AppLifecycle` per `DesktopAppPane`:
  - request: launch start;
  - placement: observed on the owned display by the dashboard, notification or component watch;
  - first frame: the first `onSurfaceTextureUpdated` after placement;
  - typed failures, guarded against stale launch serials;
  - close: home, close, or child release.
- The package name is held in memory only, to tell a relaunch from a different app, and is never recorded.
- New metrics behind the off-by-default switch: `APP_FIRST_FRAME` (cold), `APP_FIRST_FRAME_WARM`, `APP_TASK_PLACEMENT` (cold), `APP_LAUNCH_FAILED` (0/1 per ended launch).
- `AppLifecycle.placed` accepts an unknown task id.

Tests:
- `PaneLifecycleFeedTest` (5): frames before placement are not counted; warm relaunch of the same app and cold launch of another; one failure per launch, none after the app was shown; closing mid-launch reports nothing; a launch without a placement watch stays unmeasured.
- `TelemetryCollectorTest` +1: cold, warm and failure separation.
- A local mutation check (counting frames before placement) made 2 tests fail; the source was restored. A first restore attempt used the wrong backup path, which was caught by inspection and corrected before the build.
- Local strict build with the CI task list: SUCCESS. App unit tests: 1498, 0 failures, 28 skipped.

Regression on an emulator:
- The DB-P01 paired workflow was triggered on this branch only by a temporary trigger edit, reverted before review.
- [Run 48789732246](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48789732246): SUCCESS, 28/28 steps, all four instrumentation runs RESULT_OK.
- Split and reconnect, catalog resize on a clean API 36 emulator, and the standalone widget regression (6 VERIFIED) passed. The 14 metadata negative controls and the 481-entry metadata gate also passed.
- The display-owner diagnostic reports `ownershipVerdict=UNAVAILABLE`, which is diagnostic only and matches the DB-P01 baseline.

Not measured: no recorded launch timing values yet, because the probes do not turn on the switch; device timings are part of the owner's test.


## EV-179 — DB-P03 five-app switching continuity on an emulator (2026-12-11)

Branch `feat/db-p03-switching-continuity` from main cfb273a (PR 37 merged, EV-178). Step 4 of [DB-P03_APPLICATION_MANAGER_PREFLIGHT.md](DB-P03_APPLICATION_MANAGER_PREFLIGHT.md), emulator part of the B03 scope.

Probe and script:
- `SwitchingContinuityProbe` (androidTest), driven by `tools/qa/switching-continuity.sh` and `.github/workflows/db-p03-switching-continuity.yml` (API 36 emulator):
  - one parent desktop display and two owned 640x720 child displays: a steady child and a switching child;
  - a silent local media session (`SilentPlayerActivity`, now with an optional bounded duration) plays on the phone display;
  - installed launcher apps are taken in package order; the first that can be placed stays on the steady child, the next five are opened one after another on the switching child and then each opened again;
  - after every switch: the media session is still playing with zero pauses, and the steady app keeps the same task id on its display.
- Placement means the app's task is in front of the switching child. An app that shows another package's activity inside its own task still counts, and these are counted (`placementsWithForeignTopActivity`).
- A return switch may repeat its request once. Each repeat is counted, its cause is recorded and the full time including the repeat is reported.
- Each run starts its own read-only owner helper with a new ephemeral token. The token is masked and never stored.
- Local split scenes on API 36 now verify child ownership (gateway registration and helper confirmation) instead of group independence, the same as the parent. Group isolation stays with the dedicated isolation probes and is reported as not certified here.

Result, [run 48803363644](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48803363644) (commit b1d8991, run again after a Maven Central download failure in the build step), three runs, all RESULT_OK:

| Run | First open, ms (n=5) | Return, ms (n=5) | Return repeats | Media continued | Steady task kept |
|---|---|---|---|---|---|
| 1 | p50 220, max 471 | p50 739, max 20801 | 1 | yes, 10/10 | yes, 10/10 |
| 2 | p50 592, max 1002 | p50 556, max 20262 | 1 | yes, 10/10 | yes, 10/10 |
| 3 | p50 436, max 484 | p50 609, max 20138 | 2 | yes, 10/10 | yes, 10/10 |

Findings:
- Return switches did not always reach the app on the first request: 4 of 15 needed a second request, and each cost about 20 s (the probe's wait before repeating). Two causes were seen:
  - the previous app stayed in front after a request to return to the system settings app;
  - another app's task came forward with a sign-in page from a system service while the request was pending.
- Earlier runs on this branch, before the repeat was allowed, failed for these reasons. Those runs are 48795433699, 48798448071 and 48799997746.
- The product pane does not repeat a return request today. This is a follow-up for DB-P03, not a closed item.

Not covered by this evidence:
- navigation guidance (no route runs on the emulator);
- calls (`callContinuity=UNAVAILABLE_ON_EMULATOR`);
- first frames and CarLife projection (placement only);
- the B04 case with two apps that both produce output;
- any device.

## EV-180 — DB-P03 dashboard pane repeats a held-back start once (2026-12-11)

Branch `feat/db-p03-return-repeat` from main 63d25f2 (PR 38 merged, EV-179), code commit 95d5b7c. Follow-up to the EV-179 finding, step 4 of [DB-P03_APPLICATION_MANAGER_PREFLIGHT.md](DB-P03_APPLICATION_MANAGER_PREFLIGHT.md).

Code:
- `DashboardPlacement.decide` gains a `REPEAT` decision. It applies when all of these hold:
  - the start is repeatable;
  - the app's task is already on its child display but not in front (state 1);
  - 2.5 s have passed since the start.
- `EmbeddedSessionRegistry.launchDashboardApp` now reports whether the start reuses the app's task or creates a new task each time (`FLAG_ACTIVITY_MULTIPLE_TASK`). It also reports when consent is required, which before was `false`.
- `DesktopAppPane` repeats a task-reusing dashboard start at most once, within the existing 12 s deadline. A start that creates a new task is never repeated, so a repeat cannot add a task.
- A rejected repeat leaves the original wait to decide. The lifecycle placement time includes any repeat.

Tests:
- `DashboardPlacementTest` +1. It covers:
  - no repeat before 2.5 s;
  - no repeat without the app's task on the display, or for an unknown state;
  - no repeat when not repeatable, or once the single repeat is spent;
  - confirmation and the deadline still take precedence.
- A local mutation check that dropped the state-1 condition made the new test fail; the source was restored.
- Local strict build with the CI task list: SUCCESS. App unit tests: 1499, 0 failures, 28 skipped.

Regression on an emulator:
- The DB-P01 paired workflow was triggered on this branch only by a temporary trigger edit, reverted before review.
- [Run 48806915549](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48806915549): SUCCESS, 28/28 steps, four instrumentation runs RESULT_OK, widget regression 6 VERIFIED.
- `ownershipVerdict=UNAVAILABLE` is diagnostic only and matches the DB-P01 baseline.

Limitations:
- EV-179 observed held-back returns on the shell child launch path. This change applies to the dashboard pane path, the only pane path that waits for placement.
- No run here has yet shown a repeat taking place on the dashboard path, and the paired regression does not provoke one. Its effect needs a dashboard-path switching probe or the owner's device test.
- The plain launch path still has no placement watch, as recorded in EV-178.

## EV-181 — DB-P03 dashboard-path switching and own-task placement (2026-12-11)

Branch `feat/db-p03-dashboard-switching` from main 34eaa86 (PR 39 merged, EV-180). Probe commit 1fd9f9f, fix commit 6e5c2d2. Step 4 of [DB-P03_APPLICATION_MANAGER_PREFLIGHT.md](DB-P03_APPLICATION_MANAGER_PREFLIGHT.md).

Probe:
- `SwitchingContinuityProbe` gains a dashboard mode (`switching-continuity-dashboard`). It starts each app the way a dashboard pane does for a task-reusing app, in the same order as `launchHostChild`:
  - a tracked launch;
  - a start-allowed check;
  - an activity start from the host onto the child display.
- It then waits with the production `DashboardPlacement` decisions, the single repeat and the 12 s deadline. The pane's own view plumbing is not involved.
- `tools/qa/switching-continuity.sh` runs the dashboard mode and the shell mode, three runs each.

Finding (the first dashboard run on this branch, [run 48810493633](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48810493633)):
- An app's own task was in front with another package's page on top: a document app showing a sign-in page from a system service.
- Task state reported 1, so the pane repeated its start and then reached the 12 s deadline. In the product, the pane then closes the app and shows "Application did not appear in its desktop window".

Fix:
- `DelegatedDesktopPolicy.taskState` returns a raw value 3, `OWN_TASK_FOREIGN_TOP`, when the front task on the child display belongs to the app but its top activity does not. The existing navigator hand-off rule is checked first and is unchanged.
- `publicTaskState` maps 3 to 1. `EmbeddedSessionRegistry.taskState` uses it, so every existing consumer sees the same values as before:
  - components through the SDK gateway;
  - Back handling, foreground checks and panel watches.
- Only the new `EmbeddedSessionRegistry.placementState`, used by the dashboard pane's placement wait, sees 3. `DashboardPlacement` confirms on 2 or 3.

Tests:
- `DelegatedDesktopPolicyTest`:
  - the own-task case reports 3 raw and 1 public;
  - the app's task behind another app's task stays 1;
  - other values pass through unchanged (+1 test).
- `DashboardPlacementTest`: 3 confirms placement. The example of an unknown state changed from 3 to 4.
- A local mutation check that passed 3 through to the public state made 2 tests fail; the source was restored.
- Local strict build with the CI task list: SUCCESS. App unit tests: 1500, 0 failures, 28 skipped.

Result, [run 48812545697](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48812545697) on commit 6e5c2d2: SUCCESS, six runs, all RESULT_OK.

| Path | Run | First open, ms (n=5) | Return, ms (n=5) | Repeats | Media continued | Steady task kept |
|---|---|---|---|---|---|---|
| dashboard | 1 | p50 49, max 224 | p50 627, max 794 | 0 | 10/10 | 10/10 |
| dashboard | 2 | p50 195, max 3369 | p50 132, max 629 | 1 | 10/10 | 10/10 |
| dashboard | 3 | p50 63, max 134 | p50 654, max 1317 | 0 | 10/10 | 10/10 |
| shell | 1 | p50 195, max 423 | p50 598, max 1239 | 0 | 10/10 | 10/10 |
| shell | 2 | p50 331, max 968 | p50 458, max 821 | 0 | 10/10 | 10/10 |
| shell | 3 | p50 624, max 938 | p50 532, max 1131 | 0 | 10/10 | 10/10 |

Notes:
- The single dashboard repeat (run 2) was a first open of the system settings app while the previous app stayed in front. It resolved within 3.4 s, inside the deadline. This is the first observed repeat on the dashboard path.
- The shell path needed no repeat in these runs, against 4 of 15 returns in EV-179. The rate varies between runs and is not a measured property.
- In dashboard mode, own-task placements confirm through state 3 and are not counted separately (`placementsWithForeignTopActivity` stays 0 there).

Regression:
- The DB-P01 paired regression was started on this branch through a temporary trigger edit (run 48814511832). It was cancelled before completion at the owner's direction to rely on unit tests between emulator checkpoints.
- The trigger edit is reverted, and the branch is removed again from the switching workflow trigger.
- No paired regression result exists for the task-state change. It is due at the next emulator checkpoint.

Not covered: navigation, calls, first frames, B04 and devices, as in EV-179.

## EV-182 — DB-P03 interim acceptance review and neutral default pins (2026-12-11)

Branch `feat/db-p03-acceptance-review` from main cdbc151 (PR 40 merged, EV-181).

Code:
- `DesktopPins` default seed order is now Google Maps, YouTube Music, Google Phone, Android Phone. Yandex Navigator and Yandex Music are no longer default selections (AGENTS.md owner scope). Only a rail that was never initialized is affected; saved user rails are unchanged.
- `AndroidManifest.xml`: removed the `com.yandex.searchapp` and `ru.yandex.searchplugin` package queries. Nothing referenced them after the voice entry change (EV-176).

Tests:
- `DesktopPinsTest` fixtures use the new preferred packages. The seed, reorder and unavailable-app behaviour are unchanged.
- Local strict build with the CI task list: SUCCESS. App unit tests: 1500, 0 failures, 28 skipped.
- No emulator run and no mutation check, per the owner's direction for small changes.

Review:
- An interim acceptance table against issue #5 is in [DB-P03_APPLICATION_MANAGER_PREFLIGHT.md](DB-P03_APPLICATION_MANAGER_PREFLIGHT.md).
- It lists the remaining Yandex-specific integrations that need an owner decision. They were not changed.

## EV-183 — Yandex-specific integrations removed from the app (2026-12-11)

Branch `feat/db-p03-remove-yandex` from main d2c7d8e (PR 41 merged, EV-182). The owner directed the removal of the Yandex integrations listed in the EV-182 review (AGENTS.md owner scope).

Removed:
- Cluster guidance from Yandex sources:
  - notification parsing (`YandexGuidanceCard`, the notification text parser);
  - reading the navigator's visible window (`ShellYandexGuidance`, `ForegroundYandexManeuver`, `YandexNextRoad`, `CarLifeForegroundGuidance`, the foreground poller and route coordinator, `ShellManeuverSample`, `ShellGuidanceWire`);
  - the shell helper's guidance requests (wire codes 7, 9 and 16 are retired) and the `readShizukuGuidance*` service transactions (21 and 26 are retired);
  - the registry and service guidance scopes;
  - the privileged `GET_TOP_ACTIVITY_INFO` request and its activation flag and preference reader.
- The Maps-to-Navigator hand-off rule in task state.
- The Navigator package from the guidance adapter's trusted list and from the manifest queries.
- The vendor display names in DPI correction.
- The default DPI correction selection of the two Yandex map apps: the list now starts empty.

Kept:
- Cluster guidance from the generic, signature-checked guidance adapter (`NavigationAdapterClient`), limited to a visible pane of the adapter's own package.
- The notification listener for head-unit notifications.
- The CarLife navigation protocol behaviour.

Tests:
- The tests of removed code were deleted: Yandex parsers, the wire format, the coordinator and the notification parser.
- Rewritten:
  - the pane visibility test now covers the adapter scope;
  - the Honda status test now delivers hints directly;
  - the policy test uses neutral packages;
  - the access test checks that no HUD flag is sent;
  - the render tests check that nothing is corrected by default.
- Local strict build with the CI task list: SUCCESS. App unit tests: 1464, 0 failures, 28 skipped. The count fell from 1500 with the removed code.
- No emulator run, per the owner's direction.

Behaviour change for users:
- The cluster no longer shows manoeuvres from Yandex Navigator or Yandex Maps.
- DPI correction no longer preselects those apps.
- `INSTALL.md` is updated.

Open: the DriveDeck companion patch (`tools/drivedeck-companion`) keeps its own Yandex defaults and the legacy two-package DPI request. It needs a rebuilt companion release.

## EV-184 — Yandex defaults removed from the DriveDeck companion sources (2026-12-11)

Branch `feat/db-p03-companion-yandex` from main 26ca1b6 (PR 42 merged, EV-183). This closes the companion item left open in EV-183, at the owner's direction.

Removed from `tools/drivedeck-companion` and the shared policy:
- The setup fallback that pinned Yandex Navigator and Yandex Music when no app was selected. Setup now uses only the previously saved packages.
- The legacy two-package DPI rule (`DesktopRenderPolicy.DEFAULT_PACKAGES`, `isMap` and the package-based `geometry`), and the Navigator reference scale in `EmbeddedRenderProfile`.
- The Navigator relaunch on resume.

Behaviour now:
- A host without per-package configuration gets the pane's own size and DPI, unscaled.
- A package-less render request from an older companion is answered with correction off.
- Per-package correction for apps the user selected is unchanged.

Tests:
- Companion JVM tests compiled with `javac --release 8`, as `build.py` does. All 7 pass, including the rewritten `EmbeddedRenderProfileTest`.
- The companion sources compile against `android-37.0` with the generated AIDL. The `CompanionSymbols` used for this compile was a stub, because the upstream APK is not in this workspace.
- App: `DesktopRenderConfigTest`, `DesktopRenderPolicyTest` and `DesktopSettingsProbe` now use neutral packages.
- Local strict build with the CI task list: SUCCESS. App unit tests: 1464, 0 failures, 28 skipped.
- No emulator or device run, per the owner's direction.

Not done:
- No companion APK was built, signed or released. Users keep the old behaviour until a new companion release is produced through the release workflow with a new version code.

## EV-185 — Per-app compatibility, priority and recovery profile (2026-12-11)

Branch `feat/db-p03-app-profiles` from main c68e880 (PR 43 merged, EV-184). Master plan section 05: per-app compatibility, priority and recovery profiling.

Added `desktop/AppProfiles.kt`, a per-app profile built only from what desktop panes observe in this process.
- Recorded per app:
  - shown launches, and how many of them were warm;
  - failures by reason: start rejected, placement timeout, left the owned display;
  - recovered launches: shown after one or more failures of the same app;
  - consecutive failures;
  - repeated held-back starts (the EV-180 dashboard repeat).
- Compatibility is an observed verdict over the last 8 outcomes, not a prediction:
  - `UNVERIFIED`: no outcome yet, or fewer than 3 failures in a row with no shown launch;
  - `PLACES`: no recent failure;
  - `UNSTABLE`: both shown and failed launches;
  - `NOT_PLACED`: no recent shown launch and 3 or more failures in a row.
- Priority role:
  - comes only from the app's declared `ApplicationInfo.category` and the user's default dialer;
  - order: calls, navigation, media, other;
  - is recorded only; decisions that use it under resource pressure belong to DB-P06.
- Privacy: memory only and bounded to 64 apps, dropping the least recently used. Package names are never written to disk, logged or sent to telemetry.

Wiring:
- `PaneLifecycleFeed` records each ended launch, each loss of a shown app and each dashboard repeat.
- The pane reads the role on its worker. A role that cannot be read leaves the recorded role unchanged.
- One user-visible use: when an app is `NOT_PLACED`, the pane's existing error adds that it has repeatedly failed to open in a desktop window and suggests the phone.
- No launch, repeat or close decision changes.

Tests:
- `AppProfilesTest`, 7 tests: roles, priority order, verdict transitions, the recent window, loss after showing, role refresh, bound and LRU, and the error text.
- `PaneLifecycleFeedTest`, 1 new test: outcomes reach the profile once per launch, and closing keeps what was observed.
- Local strict build with the CI task list: SUCCESS. App unit tests: 1472, 0 failures, 28 skipped.
- No emulator or device run, per the owner's direction.

Not measured:
- No real app has a verdict yet. Verdicts appear only at runtime.
- Recovery here means a later shown launch. There is no automatic relaunch, and none was added.

## EV-186 — Emulator checkpoint: paired regression, switching with profiles and first frames (2026-12-11)

Branch `checkpoint/db-p03-emulator` from main 278d645 (EV-185). The two workflows were triggered on this branch only by a temporary trigger edit, reverted before review.

Paired regression (due since EV-181):
- [Run 48822850438](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48822850438) on c44d3b5: host main plus a probe-only change, and Launcher 793ad96. Launcher 793ad96 has the same app and SDK code as Launcher main 5207f3f.
- SUCCESS: 28/28 steps, four instrumentation runs RESULT_OK, widget regression 6 VERIFIED.

Switching probe changes (androidTest only):
- Each placement now feeds an `AppProfiles` registry, and the probe reports role and verdict per app. Here "shown" means placed on the owned display.
- The probe now times the first frame on the switch display after placement was observed, the same rule the pane uses. It also counts placements with no frame within 3 s.

[Run 48822850449](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48822850449), profiles only, on c44d3b5: SUCCESS.
- 6 runs (3 dashboard, 3 shell), 60 switches.
- Media continued and the steady task was kept on every switch.
- Dashboard repeats: 0, 1 and 1, all resolved.
- Shell return retries: one, a return to Maps, which succeeded. The profile recorded it as `UNSTABLE` with one recovery.
- Every other app read `PLACES`. Maps had role `NAVIGATION` from its declared category; the others were `OTHER`.

[Run 48825599959](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48825599959), with first frames, on d43f787:
- Attempt 1 FAILED before switching started: the media fixture was not playing within 8 s of boot. This step precedes the probe change.
- Attempt 2 SUCCESS: 6 runs, 60 switches, media and steady task kept.
- Every placement was followed by a frame within 3 s.

Placement and first-frame times, attempt 2. Each run reports n=5; values are p50 / max in ms.

| Run | Path | First-open placement | First-open first frame | Return placement | Return first frame |
| --- | --- | --- | --- | --- | --- |
| 1 | dashboard | 81 / 356 | 430 / 1682 | 410 / 699 | 941 / 1679 |
| 2 | dashboard | 131 / 140 | 343 / 696 | 646 / 3312 | 1023 / 3472 |
| 3 | dashboard | 119 / 279 | 596 / 825 | 146 / 725 | 753 / 1226 |
| 4 | shell | 371 / 505 | 528 / 757 | 707 / 20305 | 393 / 1013 |
| 5 | shell | 280 / 362 | 438 / 601 | 376 / 20033 | 262 / 692 |
| 6 | shell | 69 / 140 | 80 / 188 | 197 / 20128 | 180 / 875 |

- Dashboard repeats: 0, 1 and 0, all resolved. No dashboard return needed a retry.
- Each shell run had one return retry. Its time includes the first request's 20 s timeout. The apps were Settings twice (the docs and chrome tasks in front) and Photos once (the messaging task in front).
- Profiles recorded these returns as `UNSTABLE` with one recovery.
- In run 6, Maps' first open timed out, so another app took its slot. Maps read `UNVERIFIED` with one failure, as the rule requires: one failure is not a verdict.

Scope and limits:
- API 36 emulator, swiftshader, installed system apps, a silent local media session.
- First-frame time includes up to 250 ms of placement polling. These are emulator observations, not device or vehicle numbers.
- Not covered:
  - navigation guidance;
  - calls (unavailable on the emulator);
  - two apps that both produce output (B04);
  - device runs;
  - usable interaction.

## EV-187 — DB-P04 step 1: memory pressure monitor and owned-resource snapshot (2026-12-11)

Branch `feat/db-p04-memory-monitor` from main 4530909. Preflight: `docs/engineering/DB-P04_MEMORY_RESOURCES_PREFLIGHT.md`.

Added:
- `resource/MemoryPressure`:
  - pressure from the system's available memory against its own low-memory threshold: up to 1× is CRITICAL, up to 2× LOW, up to 4× MODERATE;
  - pressure from trim callbacks: RUNNING_* levels, BACKGROUND and above; UI_HIDDEN is not pressure. Each signal is held for 30 s, and a stronger one replaces a weaker one at once;
  - the more severe of the two sources is reported. UNKNOWN when neither source is readable.
  - It is registered once from `BridgeService`.
- `EmbeddedSessionRegistry.ownedResources()`:
  - counts created, not-closing child displays, the full-screen ones, and the requested pixels;
  - follows create, resize and release.
  - Producer buffer sizes and the embedded apps' own memory are not counted.
- Telemetry, additive and still off by default:
  - new metrics `SYSTEM_AVAILABLE_MEMORY` (KiB), `MEMORY_PRESSURE` (0 to 3), `OWNED_CHILD_DISPLAYS` and `OWNED_DISPLAY_PIXELS`;
  - all in a new `RESOURCE` stage and sampled with PSS and RSS;
  - unreadable values are marked unavailable.
- Nothing acts on the pressure level yet. No process is stopped.

Tests:
- `MemoryPressureTest`, 5 tests: trim mapping, the system threshold multiples and UNKNOWN, severity order, hold and expiry, and the owned-resource snapshot.
- `EmbeddedNativeLifetimeTest`, 1 new test: create, full-screen, resize and release.
- `TelemetryCollectorTest`, 1 new test: resource samples, unavailable values and argument checks.
- Local strict build with the CI task list: SUCCESS. App unit tests: 1479, 0 failures, 28 skipped. The DB-P02 summary tool self-check passes with the new metrics. No emulator run, per the owner decision.

Not measured: no real device or emulator values. The runtime acceptance runs are deferred to the release-candidate batch.

## EV-188 — DB-P04 step 2: pressure responder (2026-12-11)

Branch `feat/db-p04-pressure-manager` from main 70ee9ab (PR 47 merged, EV-187).

Added `resource/PressureResponder`, which decides what DriveBridge releases under memory pressure (master plan section 06):
- MODERATE or lower: nothing is released.
- LOW: owned caches that are rebuilt on demand.
- CRITICAL: caches first, then idle owned holders.
  - An idle holder is one the user cannot see.
  - A holder whose app has the calls, navigation or media role (EV-185) is never released.
  - A holder whose idle check fails is kept.
- A failing holder does not stop the others. No other app's process is stopped.

Wiring:
- Each trim callback goes to the responder with the level it maps to (EV-187).
- The system reading is not used here, because it is sampled only while telemetry is on.
- Registered now: the shared brand bitmap (`BrandArtwork`, at most 512 × 512 ARGB, about 1 MiB). It is dropped under pressure; views that hold it keep their copy, and the next use decodes it again.
- No idle holder is registered yet. Releasing a hidden pane's child display would move or remove the app's task. That changes app state, so it needs runtime evidence, and runtime runs are deferred to the release-candidate batch.

Tests:
- `PressureResponderTest`, 6 tests: no release at MODERATE or lower, caches only at LOW, the CRITICAL order and role protection, a failing idle check, the registry (respond, unregister, failing holder), and the cache helper.
- Local strict build with the CI task list: SUCCESS. App unit tests: 1485, 0 failures, 28 skipped.
- No emulator run, per the owner decision.

Not measured: memory reclaimed on a device. One cached bitmap is the only owned disposable resource found so far; most memory pressure comes from the encoders and the embedded apps, which this step does not touch.

## EV-189 — DB-P04 step 3: teardown check and stale lease reclaim (2026-12-11)

Branch `feat/db-p04-teardown` from main 183ddd5 (PR 48 merged, EV-188).

Gap found by review: a child display lease is removed on the owner's stop confirmation (`producerStopped`), on an explicit release, or on consumer death. If the native producer ended and its owner never confirmed the stop, the lease record stayed in the registry for the life of the process. Nothing can render into such a lease.

Changes:
- `OwnedResources.staleLeases` counts held leases whose native producer has ended. It is expected to be 0; any other value is a teardown leak.
- Activating the next session reclaims stale leases on the cleanup thread. For a dead producer, closing only drops the record and unlinks the death recipient; no producer call is needed.
- Telemetry, additive and off by default: `OWNED_STALE_LEASES` is sampled with the other resource metrics (EV-187).

Tests:
- `EmbeddedNativeLifetimeTest`, 2 new tests:
  - leases are held until the producer confirms and return to zero after `producerStopped`;
  - a lease of an ended, unconfirmed producer is counted stale and reclaimed by the next session.
- Extended checks in `TelemetryCollectorTest` and `MemoryPressureTest`.
- Local strict build with the CI task list: SUCCESS. App unit tests: 1487, 0 failures, 28 skipped.
- No emulator run, per the owner decision.

Not covered:
- Encoder and buffer teardown, which belong to the producer process.
- The 2 h soak, which is deferred to the release-candidate batch.

## EV-190 — DB-P04 step 2: encoder load reduced under critical memory pressure (2026-12-11)

Branch `feat/db-p04-encoder-pressure` from main 077aa6f (PR 49 merged, EV-189). This step reduces nonessential work under pressure (master plan section 06).

Changes:
- `ThermalThrottle.levelFor` and `update` take the held memory pressure signal (EV-187). CRITICAL selects WARM (20 fps cap, 75 % bitrate ceiling), never HOT; only heat selects HOT.
- The existing hysteresis applies unchanged: load is reduced at once and restored one level at a time after 60 s at the lower state.
- `CarLifeSession.checkThermal`, which runs every second, reads the held trim signal from `MemoryPressure.tracker`. The system reading is not polled here.
- Each memory level change is logged, and the memory level is added to the existing throttle log line.
- Passthrough video stays unthrottled, as before.

Tests:
- `ThermalThrottleTest`, 1 new test:
  - memory levels below CRITICAL change nothing;
  - CRITICAL gives WARM with its fps and bitrate caps;
  - heat still selects HOT;
  - the cap stays for the 60 s relax period after the signal expires.
- Local strict build with the CI task list: SUCCESS. App unit tests: 1488, 0 failures, 28 skipped.
- No emulator run, per the owner decision.

Not measured: memory saved by the lower frame rate and bitrate on a device. Under pressure, the encoder ceilings now drop, which lowers picture smoothness. This is the intended trade-off, and it needs owner review on a device.

## EV-191 — DB-P04 interim acceptance review (2026-12-11)

Branch `docs/db-p04-acceptance-review` from main 552dff4 (PR 50 merged, EV-190). Documentation only.

An interim acceptance review table was added to `docs/engineering/DB-P04_MEMORY_RESOURCES_PREFLIGHT.md`. It covers each issue #6 criterion and each master plan section 06 component.

Status: DB-P04 stays IN_PROGRESS.
- Met so far:
  - no unrelated app termination;
  - records kept.
- Partial:
  - plan review;
  - leaks: owned leases are checked and one teardown leak is fixed.
- Not run, deferred to the release-candidate batch by the owner decision:
  - repeated resizing, switching and reconnect;
  - the 2 h soak.
- Not built:
  - surface, bitmap and buffer pools;
  - CPU or GPU load reading;
  - a memory-based budget.
- Not measured on a device: memory saved by releases or the encoder cap.

## EV-192 — DB-P05 step 1: explicit display fit and geometry matrix (2026-12-11)

Branch `feat/db-p05-display-fit` from main 8f9a325 (PR 51 merged, EV-191). Preflight: `docs/engineering/DB-P05_DISPLAY_COMPATIBILITY_PREFLIGHT.md`.

Gap found by review: with the Auto desktop resolution, `DesktopVideoSelection.resolve` used the default 1280 × 720 whenever the receiver's request was outside the supported range. This covered portrait requests, requests over 1920 × 1080, requests below 640 × 480 and odd sizes. Nothing recorded that the picture no longer matched the receiver's request.

Changes:
- `aa/DisplayFit` states the fit of the locked desktop geometry against the receiver's first request:
  - `NATIVE`: exactly the requested size;
  - `USER_SIZE`: a fixed or custom size chosen by the user that differs from the request;
  - `FALLBACK`: Auto could not use the request.
- Any size that was not used gets a reason: `NOT_REPORTED`, `PORTRAIT`, `TOO_SMALL`, `TOO_LARGE` or `ODD_DIMENSION`.
- `DesktopVideoSelection.fit` is set when the geometry locks.
- `CarLifeSession` logs every fit that does not match the request and keeps it in `CarLifeState.displayFit`, which is reset at session start.
- No geometry decision changes.

Tests:
- `DisplayFitMatrixTest`, 5 tests over 17 receiver requests:
  - landscape 5:3, 16:9, full HD and 4:3;
  - ultrawide 8:3 and 4:1;
  - square and square maximum;
  - three portrait shapes;
  - beyond the width or height limit, below the minimum, odd width, odd height, and not reported.
- What the tests check:
  - every accepted request is applied natively;
  - every other request falls back with its reason and is never reported as matching;
  - touch maps 1:1 at the corners and centre of every native shape, with no crop;
  - density stays within 120–640;
  - a user size is never reported as matching a different request;
  - the first request locks the fit.
- Local strict build with the CI task list: SUCCESS. App unit tests: 1493, 0 failures, 28 skipped.
- No emulator run, per the owner decision.

Not covered:
- Receiver evidence for the actual visible area, and the Honda allocation; both need a real head unit.
- Portrait support, which is unsupported and now reported as such.
- The fit is not yet shown in the UI.

## EV-193 — DB-P05: Android Auto geometry and touch matrix (2026-12-11)

Branch `feat/db-p05-aa-matrix` from main 0e2bb14 (PR 52 merged, EV-192).

`AaGeometryMatrixTest` adds 4 tests. They cover all 11 `VideoMode` presets and 10 custom sizes, from 640 × 640 to 2240 × 1080, including scaled ones. The test checks invariants rather than per-mode constants:
- The interface region keeps the picture's aspect ratio within 1 %, so nothing is stretched.
- Crops are inside the frame and centred. A crop exists exactly when there are margins.
- Touch maps (0, 0) to (0, 0), and the far corner to within one scaled pixel of the region's far corner. Touch stays inside the region and never runs backwards along either axis. Input outside the frame is clamped into the region.
- With transcoding, every geometry is unchanged. In passthrough, a cropped geometry stays only when SPS cropping can carry it; any substitute is a known preset that settings show.
- Density stays within the manual range (100–280) and bitrate within 2–8 Mbps.

Observation: a custom size whose region is 1:1 with cropable margins stays in passthrough through SPS cropping. An example is 1920 × 720, which has the same geometry as the WIDE_HD preset. The `CustomVideoMode` comments said custom sizes are transcoding-only; they are corrected. Behaviour is unchanged.

Local strict build with the CI task list: SUCCESS. App unit tests: 1497, 0 failures, 28 skipped. No emulator run, per the owner decision.

Not covered: receiver evidence that the picture fills the head unit's visible area. That needs a real unit.

## EV-194 — DB-P05: display fit shown on the home screen and in the shared log (2026-12-11)

Branch `feat/db-p05-fit-ui` from main 6d2bad5 (PR 53 merged, EV-193).

- The home screen's video stage now says when the applied size is not the head unit's own request. It shows `1280×720 · your size` for a fixed user size and `1280×720 · fallback size` when Auto could not use the request. A native fit, and sessions without a desktop fit (Android Auto), show the plain size as before.
- The fit is shown only while a session's video mode is known. `CarLifeState.displayFit` is still reset at session start (EV-192).
- The shared log's bridge settings add a `display fit` line from `DisplayFit.describe()`. It contains sizes, status and reason only: no package names or identifiers.
- `HomeLogicTest.videoStageNamesSizeThatIsNotTheHeadUnitRequest` covers no fit, native, user size, a portrait fallback and a not-reported fallback.

Local strict build with the CI task list: SUCCESS. App unit tests: 1498, 0 failures, 28 skipped. No emulator run, per the owner decision. Not verified: how the new labels look on a device. That is deferred to the release-candidate batch.

## EV-195 — DB-P05: desktop path supports every orientation (2026-12-11)

Branch `feat/db-p05-portrait` from main 5a049df (PR 54 merged, EV-194). Owner decision on 2026-12-11: support all orientations.

**Changes**
- `DesktopGeometryPolicy` bounds the long side to 640–1920 and the short side to 480–1080, with even dimensions. Landscape, portrait and square requests are used natively. Accepted landscape sizes are unchanged.
- The automatic scale follows the short side (`density(width, height)`). A portrait desktop gets its landscape twin's DPI; 720 × 1280 gets 128. Landscape values are unchanged.
- The `DisplayFit.Reason.PORTRAIT` value is removed. TOO_LARGE and TOO_SMALL are judged on the long and short sides.
- There is a new preset, `R720_1280` ("720 × 1280 — portrait").
- The custom size dialog accepts portrait. Its validation now goes through `DesktopGeometryPolicy.accepts`, and its help text is updated.
- Unchanged and already orientation-aware: desktop split layout (`SplitViewport` stacks apps in portrait), 1:1 touch for native geometry, and the encoder check (`areSizeAndRateSupported` with the real size).

**Tests**
- `DisplayFitMatrixTest`: 23 requests, including portrait 9:16, 3:4, tablet, a tall strip, and portrait rows that are too large, too small or odd.
- Density symmetry for every accepted shape.
- `DesktopVideoSelectionTest`: portrait custom and Auto keep every pixel with 1:1 touch; new invalid portrait inputs.
- `DesktopPrefsTest`: the corrupt-value sample `640x900` is valid now. It was replaced with truly invalid values.

**Build**
Local strict build with the CI task list: SUCCESS. App unit tests: 1499, 0 failures, 28 skipped. No emulator run, per the owner decision.

**Not covered**
- The Android Auto path is still landscape only. That is the next step.
- Not verified on a device: a head unit decoding and showing a portrait stream, and phone encoders at portrait sizes beyond the declared capability check.

## EV-196 — DB-P05: Android Auto path supports portrait (2026-12-11)

Branch `feat/db-p05-aa-portrait` from main 3997b83 (PR 55 merged, EV-195). This follows the owner decision recorded in EV-195.

**Changes**
- AA service discovery now sends portrait frames with resolution codes 720x1280 = 6 and 1080x1920 = 7. The codes come from the public `VideoCodecResolutionType` definition in opencardev/aasdk (`protobuf/aap_protobuf/service/media/sink/message/VideoCodecResolutionType.proto`). Only the numeric values are used; no code was copied.
- New presets `P720` (720×1280) and `P1080` (1080×1920). Each has no margins and uses the density and bitrate of its landscape twin. They are appended after the existing presets, so saved preset names keep their meaning. Settings shows them in a new "Portrait screens" group with ratio 9:16.
- `CustomVideoMode` accepts any orientation: long side 640–2240, short side 640–1080, even. Accepted landscape sizes are unchanged.
  - A portrait size uses the smallest portrait AA frame that contains it. If none does, it is fitted into 1080×1920 and scaled; 976×2240 mirrors WIDE_976.
  - The `CustomResError` values are now LONG_RANGE, SHORT_RANGE and ODD, with matching developer screen messages and hint.
- The passthrough fallback keeps the orientation: `VideoMode.passthroughFallback` gives P720 for portrait and R720 otherwise.

**Tests**
- `AaGeometryMatrixTest` adds 7 portrait custom sizes, and the two new presets are covered through `VideoMode.entries`. The aspect, crop, touch, passthrough, density and bitrate invariants hold for all of them.
- New: the passthrough substitute keeps the orientation; portrait geometries use portrait AA frames; every geometry has a resolution code in service discovery.
- `VideoModeTest` and `CustomVideoModeTest` are updated for the new presets and portrait validity.

**Build**
Local strict build with the CI task list: SUCCESS. App unit tests: 1501, 0 failures, 28 skipped. No emulator run, per the owner decision.

**Not verified**
- Whether the phone's Android Auto honours a portrait frame request.
- How a head unit shows the portrait stream.
- Transcoder and SPS-crop behaviour on real portrait streams.

All three need a device, and are recorded for the release-candidate batch.

## EV-197 — DB-P05: interim acceptance review (2026-12-11)

Branch `docs/db-p05-interim-review` from main 4e51cf3 (PR 56 merged, EV-196). Documentation only.

The review is in `DB-P05_DISPLAY_COMPATIBILITY_PREFLIGHT.md`. It maps each issue #7 criterion and each plan item to evidence EV-192 to EV-196.
- Met in unit tests: the geometry and touch matrix on both paths in every orientation.
- Met so far: explicit fit and fallback states, and no false fullscreen claims.
- Not run: receiver area evidence, the Honda allocation, and any on-device check of portrait or the fit labels.

The preflight inventory is corrected: desktop density now follows the short side, and the PORTRAIT reason was removed. No code change and no build. The phase stays IN_PROGRESS.

## EV-198 — DB-P06: frame age and stale frames in telemetry (2026-12-11)

Branch `feat/db-p06-frame-age` from main 822e615 (PR 57 merged, EV-197). DB-P06 preflight added.

**Gap found.** `Metric.FRAME_AGE_AT_WRITE` (capture to completed write) was defined in the telemetry schema but no code recorded it. The plan's frame-age target therefore had no in-app source. Separately, `DesktopAvTimeline` retired stale desktop frames that appeared only in a diagnostics log line. `VIDEO_FRAMES_DROPPED` ends at the transport and does not include them.

**Changes**
- `DesktopAvTimeline` takes an `observe(ageUs, stale)` callback, called outside its lock.
  - A frame written within its age budget reports its capture-to-write age. This is measured when the last fragment's write completes; a fragmented access unit is judged once.
  - A frame retired as stale reports stale with no age. Stale means too old at admission, at write start or at write end, or behind a broken reference chain.
  - Frames discarded by a reset are not judged.
- `TelemetryCollector.desktopFrame` records `FRAME_AGE_AT_WRITE` for fresh frames and a new `VIDEO_FRAMES_STALE` (count, transport stage; 0 fresh, 1 stale) for every judged frame. The metric is additive; schema version 1 is unchanged, as with the DB-P04 metrics.
- `CarLifeSession` wires the timeline to the collector. As with every hook, nothing is recorded unless telemetry is on.

**Tests**
- `DesktopAvTimelineTest.everyJudgedFrameIsObservedWithItsCaptureToWireAgeOrAsStale` covers: a fresh age, a fragment judged once, stale at admission, stale behind a broken chain, stale by the end of a blocked write, stale at write start, and no judgement after a reset.
- `TelemetryCollectorTest.desktopFramesRecordAgeForFreshFramesAndAStaleShareForAll`.
- `AvPlayoutProbe` (instrumentation) is updated for the named `emit` argument.

**Build**
Local strict build with the CI task list: SUCCESS. App unit tests: 1503, 0 failures, 28 skipped. No emulator run, per the owner decision.

**Limitations**
- Desktop path only: Android Auto frames carry no capture time.
- An idle redraw is stamped at redraw time (`SurfaceFrameClock`), so its age covers encode and transport, not the age of the picture content.
- Write completion is not receiver decode or display.
- No measured values yet.

## EV-199 — DB-P06: video stage split in telemetry (2026-12-11)

Branch `feat/db-p06-stage-split` from main bc4b110 (PR 58 merged, EV-198).

**Changes**
- `DesktopAvTimeline` now reports a `FrameTiming` for each fresh frame, and null for each stale frame. It is built from four monotonic points on the capture clock:
  - capture (the frame's presentation time);
  - the encoded frame reaching the timeline;
  - the first write start;
  - the last fragment's write end.

  Each point is clamped to the one before, so the stages are never negative and always sum to the capture-to-write age.
- Three new metrics, additive at schema version 1:
  - `CAPTURE_TO_ENCODED` (encoder stage): composition and encoding together, because the encoder's input time is not observed;
  - `VIDEO_QUEUE_WAIT` (transport stage);
  - `VIDEO_WRITE_TIME` (transport stage).
- The collector API is `desktopFrameWritten` (stages, age and a fresh count) and `desktopFrameStale`. It replaces EV-198's `desktopFrame`.

**Tests**
- `DesktopAvTimelineTest.everyJudgedFrameIsObservedWithItsStageTimesOrAsStale` covers:
  - exact stages for a written frame;
  - a fragmented frame, whose queue wait ends at its first fragment;
  - a future presentation time, which gives zero stages;
  - the four stale cases;
  - no judgement after a reset.
- `TelemetryCollectorTest.desktopFramesRecordStagesAndAgeForFreshFramesAndAStaleShareForAll` checks that the stage sums equal the age sum.

**Build**
Local strict build with the CI task list: SUCCESS. App unit tests: 1503, 0 failures, 28 skipped. No emulator run, per the owner decision.

**Limitations**
- Desktop path only.
- Composition and encoding are not separated.
- Write end is not receiver decode or display.
- No measured values yet.

## EV-200 — DB-P06: applied video settings and thermal level in telemetry (2026-12-11)

Branch `feat/db-p06-applied-settings` from main a9da4be (PR 59 merged, EV-199).

**Changes**
- Three new metrics, additive at schema version 1, with two new units, `FRAMES_PER_SECOND` and `BITS_PER_SECOND`:
  - `APPLIED_FPS_CEILING` and `APPLIED_BITRATE_CEILING` (encoder stage): the ceilings applied to the app's own encoder, desktop or transcoding, after the thermal, memory and receiver limits. In passthrough the app runs no encoder, so they are recorded as unavailable (NOT_SUPPORTED).
  - `THERMAL_LEVEL` (resource stage): the encoder throttle level, 0 normal, 1 warm, 2 hot. A held critical memory pressure counts as warm (EV-190).
- `CarLifeSession` samples them from its one-second tick, once per telemetry window (5 s), and only while a measured session is open. A zero value is passed as unavailable rather than rejected, so sampling can never throw in the tick.
- `TelemetryCollector.videoSettings` validates its input and records the samples.

**Tests**
`TelemetryCollectorTest.videoSettingsRecordAppliedCeilingsAndThermalLevelOrPassthroughAsUnsupported` covers:
- recorded ceilings and level;
- other owners ignored;
- passthrough unavailable with the thermal level still recorded;
- input validation.

**Build**
Local strict build with the CI task list: SUCCESS. App unit tests: 1504, 0 failures, 28 skipped. No emulator run, per the owner decision.

**Limitations**
- These are ceilings, not delivered rates. Delivered frame rate comes from `VIDEO_WRITE_INTERVAL`.
- The receiver's own limits appear only as they lower the ceiling.
- No measured values yet.

## EV-201 — DB-P06: interim acceptance review (2026-12-11)

Branch `docs/db-p06-interim-review` from main d96ec6d (PR 60 merged, EV-200). Documentation only.

The review is in `DB-P06_VIDEO_PERFORMANCE_PREFLIGHT.md`. It maps each issue #8 criterion and each video engine item to evidence:
- **Instrumented:** frame age and its stages, stale frames, applied ceilings and thermal level (EV-198 to EV-200).
- **Met so far:** quality and compatibility are preserved, because the changes add measurement only.
- **Not run:** repeated matched static and dynamic scenarios.

Open plan items:
- composition is not separated from encoding;
- there is no receiver-side measurement;
- the idle FPS targets are not measured; the rate is controlled by congestion, not by content.

No code change and no build. The phase stays IN_PROGRESS.

## EV-202 — DB-P07: input ingress stage in telemetry (2026-12-11)

Branch `feat/db-p07-input-ingress` from main 9d32e73 (PR 61 merged, EV-201). DB-P07 preflight added.

**Gap found.** The plan asks to measure ingress, queue, injection, app rendering and video egress independently. Telemetry had queue wait, injection and touch to next video write, but nothing from the receiver message to the desktop input task being queued.

**Changes**
- `dex/InputIngress`: a thread-scoped receipt time. `CarLifeSession.onTouch` stamps it once per receiver message, for touch and hard keys, and the same time feeds the existing touch-to-write hook. The desktop connectors read it when they queue an input task.
- `DesktopInputDiagnostics` and `TelemetryCollector.input` take an optional `receivedNs`. The new `INPUT_INGRESS` metric (input stage) is recorded only when the receipt time is known.
- `TouchDecimator`: a held MOVE keeps its own receipt time when a later event releases it, so ingress is not understated.
- `AaBridge`: input handed to the Delphi batch pacer carries no receipt time, because it may leave later or from another thread, so it is not measured.

**Tests**
- `InputIngressTest`:
  - the receipt time is scoped to the handling thread;
  - other threads see none;
  - nested and null scopes restore the previous value, including after a failure;
  - a held MOVE is released with its own receipt time.
- `TelemetryCollectorTest.ingressIsRecordedOnlyWhenTheReceiptTimeIsKnown`.

**Build**
Local strict build with the CI task list: SUCCESS. App unit tests: 1507, 0 failures, 28 skipped. No emulator run, per the owner decision.

**Limitations**
- Desktop path only: Android Auto input goes to the projection session, not a desktop worker.
- The receipt is when the session handles the message, after transport reassembly.
- App rendering and receiver display time are not measured.
- No measured values yet.

## EV-203 — DB-P07: 1,000-event input regression through the app's own path (2026-12-11)

Branch `test/db-p07-input-regression` from main 40594ce (PR 62 merged, EV-202).

**Change**
`DesktopTouchState.contacts` is now the single conversion from bridge touch points to injection contacts, with clamping and validation. It replaces identical copies in `ShizukuDexConnector` and `DelegatedDexConnector`; behaviour is unchanged. The legacy DeX connector keeps its own encoder and is out of scope.

**Test**
`InputRegressionTest` replays exactly 1,000 receiver `TOUCH_ACTION` messages through the real chain:
- protobuf bytes;
- `CarlifeTouch.parse`;
- the session's forwarding rule;
- `AaBridgeCore` (decimation, finger tracking, mapping);
- `DesktopTouchState.contacts`;
- `DesktopTouchState` (the worker's contact state).

The messages are seeded taps, drags, two-finger gestures and cancels.

The test checks:
- **Decimation off, in 1280×720, 720×1280, 1920×720 and 1080×1080:**
  - all 1,000 events reach the contact state in order, with the same action, pointer index and exact coordinates for both fingers;
  - a cancel releases the live contacts;
  - every DOWN ends in an UP or a cancel;
  - no contact is left down.
- **Decimation X2:**
  - everything except single-finger MOVE arrives unchanged and in order;
  - MOVEs are thinned;
  - the point before every release is kept.
- **Clamping and rejection:** out-of-display coordinates are clamped, and invalid packets (empty, wrong contact count, duplicate ids, zero size) are never injected.

**Mutation check**
With the decimator's flush of the held MOVE disabled, 1 of 3 tests failed. The change was reverted.

**Build**
Local strict build with the CI task list: SUCCESS. App unit tests: 1510, 0 failures, 28 skipped. No emulator run, per the owner decision.

**Not covered**
- Android's routing of the injected event to the target pane.
- Real CarLife transport timing.
- The Samsung DeX mouse path.
- The Delphi batch pacer.

Pane identity remains for the emulator batch, alongside EV-091.

## EV-204 — DB-P07: interim acceptance review (2026-12-11)

Branch `docs/db-p07-interim-review` from main d35fd00 (PR 63 merged, EV-203). Documentation only.

The review is in `DB-P07_INPUT_PERFORMANCE_PREFLIGHT.md`. It maps each issue #9 criterion and each input engine item to evidence:
- **Met in unit tests:** coordinates in the 1,000-event regression (EV-203).
- **Partial:** pane identity, from the earlier signed 0.6.22 emulator stress (EV-091), not repeated for this build.
- **Instrumented, not measured:** touch-to-wire and its ingress, queue and injection stages (EV-202).
- **Not run:** receiver display latency.

Open plan items:
- drag and drop between panes;
- app rendering time.

No code change and no build. The phase stays IN_PROGRESS.

## EV-205 — DB-P08: desktop audio measurements in telemetry (2026-12-11)

Branch `feat/db-p08-audio-telemetry` from main 23a42e4 (PR 64 merged, EV-204). DB-P08 preflight added.

**Gap found.** Telemetry had no audio metric. Non-silent buffers, PCM held to the video timeline and stale PCM were visible only in log lines. The plan requires validation with non-silent content, not merely PCM traffic.

**Changes**
- `DesktopAvTimeline` takes an `observeAudio(ageUs)` callback. PCM outcomes are gathered under the timeline lock and reported after it is released:
  - a packet handed to the transport reports its capture to hand-off age;
  - a packet skipped on arrival, or dropped as stale or over budget, reports stale;
  - packets cleared by a reset or a receiver calibration change are not judged.
- New metrics, additive at schema version 1, with a new `AUDIO` stage:
  - `AUDIO_AGE_AT_SEND` (transport);
  - `AUDIO_PCM_STALE` (transport; 0 handed over, 1 stale);
  - `AUDIO_NON_SILENT` (audio; 1 when any sample of a captured buffer is non-zero).
- `CarLifeSession` wires the timeline, and `DesktopAudioCapture` reports each captured buffer. Only booleans and ages are recorded, never audio content. As with every hook, nothing is recorded unless telemetry is on.

**Tests**
- `DesktopAvTimelineTest.everyJudgedPcmPacketIsObservedWithItsAgeOrAsStale` covers:
  - a released packet with its exact age;
  - a stale packet skipped on arrival;
  - a packet held behind a stalled video write and then dropped;
  - no judgement after a reset.
- `TelemetryCollectorTest.audioRecordsAgeStaleShareAndNonSilentShare`.

**Build**
Local strict build with the CI task list: SUCCESS. App unit tests: 1512, 0 failures, 28 skipped. No emulator run, per the owner decision.

**Limitations**
- Desktop path only.
- Hand-off is not receiver playback; the transport may still expire a timed packet, which is counted in its own log.
- Non-silent means non-zero samples, not audible or correct content.
- No measured values yet.

## EV-206 — DB-P08: desktop audio outages and recovery time (2026-12-11)

Branch `feat/db-p08-audio-interruptions` from main ee1c9e9 (PR 65 merged, EV-205).

**Gap found.** Issue 10 requires measured interruptions and recovery. When the receiver stopped taking writes, desktop capture was released after the 3 s output lease, and it restarted once any transport write completed again. This was visible only as a log line, and there was no recovery time.

**Changes**
- New `dex/DesktopAudioInterruptions` tracks one outage at a time on the capture owner's thread.
  - It opens an outage when a running capture is released for a receiver-side reason (no completed write within the output lease, or the receiver asking for Bluetooth audio) while every user and access opt-in still holds. A capture error also opens one.
  - The next capture that starts recording closes the outage with its recovery time.
  - Detach, reattach, a setting or an access change ends the outage without a recovery, so no time spans a reconnection.
- New metrics, additive at schema version 1:
  - `AUDIO_INTERRUPTIONS`: value 1 per outage;
  - `AUDIO_RECOVERY`: in nanoseconds.
  - Outages minus recoveries is the number that did not recover in the session.
- Calls, inventoried without a change:
  - Call audio is never captured.
  - On a VW CNS2 Delphi receiver, a telephony call pauses media and resumes it when the call ends (existing `AaBridgeTest` cases).
  - Other receivers are left unchanged.

**Tests**
- `DesktopAudioInterruptionsTest` (4) covers:
  - one count per outage;
  - recovery on the next running capture;
  - abandonment;
  - a clock step back;
  - receiver-side classification, which needs every opt-in.
- `TelemetryCollectorTest.audioRecordsOutagesAndRecoveryTimes`.

**Build**
Local strict build with the CI task list: SUCCESS. App unit tests: 1517, 0 failures, 28 skipped. No emulator run, per the owner decision.

**Limitations**
- Desktop path only.
- Recovery is capture recording again, not receiver playback.
- No measured values.
- Call controls and overlays are not implemented here.

## EV-207 — DB-P08: head unit microphone gated on advertised voice support (2026-12-11)

Branch `feat/db-p08-mic-capability` from main b13dfdd (PR 66 merged, EV-206).

**Gap found.** The head unit's VOICE_MIC value was used only to echo it in a MODULE_STATUS message (Mobis CCNC). The Android Auto microphone router ignored it.
- In car mode, a receiver that advertises no voice support was still asked to record, and the router waited indefinitely. This implied microphone transport the receiver had declined.
- Auto mode lost 2 s before falling back to the phone microphone.

**Changes**
- `AaBridgeCore.onHuFeatureConfig` now takes VOICE_MIC from FEATURE_CONFIG and keeps it for the current CarLife session. `attach` clears it.
- `AaMicRouter` takes a `huVoiceUnsupported` input, which is true only for `VOICE_MIC=2`:
  - car mode rejects the open and never sends MIC_RECORD_RECOG_START;
  - auto mode opens the phone microphone at once, with no head unit request and no 2 s wait.
- An absent key and the values 0, 1 and other values keep the previous behaviour.
- The desktop path carries no microphone and is unchanged.

**Semantics source.** The repository's Baidu 8.6.7 reference (`Handshake.baiduMicStart`, FeatureConfigManager micStatus) reads the values as:
- `0`: head unit microphone, the default;
- `1`: phone microphone;
- `2`: no voice support, which Baidu answers with MIC_RECORD_END.

The master plan's sentence names `VOICE_MIC=0`, which conflicts with this reference. It is recorded as an open owner question and not acted on.

**Tests**
- `AaMicTest`:
  - `headUnitWithoutVoiceSupportIsNeverAskedToRecord`;
  - `onlyTheExplicitNoVoiceValueDeclines` (null, 0, 1 and 3 keep car-mode recording).
- `AaBridgeTest.noVoiceFeatureConfigDeclinesHeadUnitMicrophoneUntilTheNextSession`.

**Build**
Local strict build with the CI task list: SUCCESS. App unit tests: 1520, 0 failures, 28 skipped. No emulator or receiver run.

**Limitations**
- No receiver that advertises `VOICE_MIC=2` has been observed in this repository's evidence.
- `VOICE_MIC=1` (phone microphone in Baidu) still lets car mode ask the head unit.

## EV-208 — DB-P08: interim acceptance review (2026-12-11)

Branch `docs/db-p08-interim-review` from main 45ae498 (PR 67 merged, EV-207). Documentation only.

**What was added.** An interim acceptance review in `DB-P08_AUDIO_CALLS_PREFLIGHT.md`. It checks the issue 10 criteria and the plan items in section 07 against EV-205 to EV-207 and the earlier audio evidence.

**Findings recorded**
- On the desktop path, media, navigation and assistant are captured into one MEDIA channel. Separation exists only on the Android Auto path.
- There is no desktop focus or ducking logic.
- There are no on-screen call accept/reject controls and no call overlay.
- The `VOICE_MIC=0` semantics are an open owner question.

**Status.** No audio value has been measured for this build. DB-P08 stays IN_PROGRESS.

## EV-209 — DB-P08: opt-in desktop navigation voice on the receiver's TTS channel (2026-12-11)

Branch `feat/db-p08-navigation-voice` from main f89fab5 (PR 68 merged, EV-208).

**Gap (EV-208).** The desktop path captured media, navigation guidance and assistant into one MEDIA stream. The receiver could not tell guidance from music, so it could not lower music for a prompt. On the Android Auto path, guidance already uses the TTS channel.

**Changes**
- New setting `separateNavigationVoice` ("Navigation voice on the car's guidance channel"), under Desktop setup > Audio. It is **off by default** and applies from the next capture.
- With the setting on:
  - the music loopback covers media and assistant only;
  - a second loopback captures `USAGE_ASSISTANCE_NAVIGATION_GUIDANCE` at 16 kHz mono PCM16, the AA speech format.
- The guidance stream goes through the existing bridge speech path (AA channel 4 → CarLife TTS). It inherits the TTS INIT, NAVI module status and receiver-specific rules already used for Android Auto guidance.
- New `DesktopSpeechGate`:
  - silent loopback buffers are never sent while no prompt plays;
  - a prompt starts on the first non-silent buffer and carries pauses inside it;
  - the prompt stops after 800 ms of continuous silence;
  - a capture that ends mid-prompt sends exactly one STOP.
- If the guidance route cannot be opened, music continues and guidance stays silent; this is logged.
- With the setting off, behaviour is unchanged: one mix with all three usages.
- `RegisteredPlaybackMix.open` takes the usages and the format. `@JvmOverloads` keeps the androidTest `CompatibilityProbe` call.

**Tests**
`DesktopSpeechGateTest` (4) covers:
- silence never sent;
- prompt start, pauses, hangover and restart;
- one STOP when capture ends mid-prompt;
- mix usages with and without separation, with the usage, channel and format constants checked against Android and AA values.

**Build**
Local strict build with the CI task list: SUCCESS. App unit tests: 1524, 0 failures, 28 skipped. No emulator or receiver run.

**Limitations**
- Not validated on any receiver; that is why it is off by default.
- Two concurrent loopback policies are not yet exercised on a device.
- Guidance sent as TTS is not timed to the video timeline, as on the Android Auto path.
- Ducking is the receiver's behaviour and is not measured.

## EV-210 — DB-P08: call-state permission defect and opt-in call controls (2026-12-12)

Branch `feat/db-p08-call-controls` from main ff7ca97 (PR 69 merged, EV-209).

**Defect found.**
- The settings screen requested `READ_PHONE_STATE` for "Report calls to head unit", and `PhoneCalls` requires it on API 31 and later.
- The manifest never declared it. Android denies an undeclared runtime permission without showing a prompt.
- With minSdk 33, telephony call state was therefore never available on any supported device. The VW CNS2 Delphi telephony path (EV-206 inventory) fell back to `AudioManager` mode.

**Changes**
- The manifest declares `READ_PHONE_STATE` and `ANSWER_PHONE_CALLS`, with comments. No call log, contacts or `CALL_PHONE` permission is added.
- New `CallControlPolicy`:
  - offers accept and reject while ringing, and end while off-hook;
  - offers nothing when idle, for an unknown state, without the opt-in, or without either permission.
- New `PhoneCallControls`:
  - re-checks the policy before each action;
  - calls `TelecomManager.acceptRingingCall` or `endCall`, the documented API for `ANSWER_PHONE_CALLS` holders. DriveBridge does not take the dialer role.
  - Logs carry only the action and the result, never numbers.
- New setting "Call controls" (Desktop setup > Audio), **off by default**:
  - enabling it requests both permissions;
  - a denial turns it back off.
- Nothing invokes the actions yet. The car-screen overlay is the next step.

**Tests**
`CallControlPolicyTest` (3):
- actions per state;
- nothing without the opt-in or either permission;
- the manifest declares every requested call permission and no call log, contacts or `CALL_PHONE` permission. This guards the defect class.

**Build**
Local strict build with the CI task list: SUCCESS. App unit tests: 1527, 0 failures, 28 skipped. The merged release manifest contains both permissions. No emulator or device run.

**Limitations**
- Telecom behaviour on devices is not run.
- On API 29 and later, `endCall` may be restricted by some OEMs.
- No UI invokes the actions yet.

## EV-211 — DB-P08: telephony call state wired; car-screen call overlay (2026-12-12)

Branch `feat/db-p08-call-overlay` from main 7e40319 (PR 70 merged, EV-210).

**Second defect found.**
- `BridgeService` constructed every CarLife session with `CallStateSource.NONE`, and `PhoneCalls` was never instantiated anywhere.
- Telephony call state was therefore never monitored, independently of the permission defect in EV-210.
- "Report calls to head unit" had no effect. The VW CNS2 Delphi telephony path, and the call reporting covered by `AaBridgeTest`, never ran in the app.

**Changes**
- `BridgeService` passes `PhoneCalls` when "Report calls to head unit" (Android Auto settings) or "Call controls" is on. `PhoneCalls` still listens only with `READ_PHONE_STATE`.
- New `CarLifeSession` parameter `reportCallsToHu`:
  - the call state always updates `DesktopCallState`, for the overlay;
  - the bridge and the head unit receive it only with the report opt-in, so call controls alone do not change receiver behaviour.
  - A closing session resets `DesktopCallState` to idle.
- New `DesktopCallOverlay`, owned by `BridgeService` alongside the notification shade:
  - a small, non-focusable, non-touch-modal bar at the top centre of the owned CarLife display;
  - "Incoming call" with Accept and Decline while ringing; "Call in progress" with End call while off-hook.
  - It shows only with:
    - the "Call controls" opt-in and both call permissions;
    - display-over-other-apps consent;
    - a live desktop session;
    - an owned parent display.
  - It shows no caller number, name or photo.
  - Each tap re-checks the policy through `PhoneCallControls`.

**Tests**
- `CallStateSessionTest` (2), using a real `CarLifeSession` with a stub call source:
  - with call controls alone, the call state reaches `DesktopCallState`, while the bridge logs no call;
  - with reporting on, the bridge receives the call;
  - after close, the state is idle and the source is stopped.
- `CallOverlayPolicyTest` (3):
  - content and action order;
  - every hide condition;
  - the content type carries only a title and actions.

**Build**
Local strict build with the CI task list: SUCCESS. App unit tests: 1532, 0 failures, 28 skipped. No emulator or device run.

**Limitations**
- The overlay window and Telecom actions are not run on a device.
- Turning on "Report calls to head unit" now really reports calls, which was never exercised in the app before. Receiver behaviour comes from the Delphi analysis only.
- Overlay placement over receiver-specific chrome is not checked.

## EV-212 — DB-P08: focus analysis and guidance ducking measurement (2026-12-12)

Branch `feat/db-p08-guidance-ducking` from main 7056ac4 (PR 71 merged, EV-211).

**Analysis (EV-208 open item "focus and ducking")**
- Audio focus between phone apps is Android's. Since API 26, Android ducks a media player itself when another app takes transient "may duck" focus, as navigation apps do for prompts. Apps that ask to pause instead are paused by their own focus handling.
- The desktop loopback captures player output after that ducking.
- A DriveBridge focus request of its own would compete with the apps' focus handling, so none is added.
- The open question was whether ducking actually happens on the captured music. Before this change there was no way to tell from the app.

**Changes**
- New `DesktopDuckMeter`, used only when guidance is separated (EV-209):
  - the reference is the music level in the second before a prompt;
  - it is compared with the music level while guidance is audible;
  - a music buffer counts only between two audible guidance buffers, so the prompt's trailing silence and the 800 ms hangover (when Android may already restore the music) are excluded;
  - prompts over music quieter than -50 dBFS, or without overlap, are not judged;
  - only sums of squares are kept, never samples.
- New metric `AUDIO_GUIDANCE_DUCKING` in the new unit `CENTIBELS`, additive at schema version 1. 0 means none or louder; 600 means silenced.
- The capture loop feeds both streams on its single worker thread. Mixed mode measures nothing, because guidance and music cannot be told apart.

**Tests**
- `DesktopDuckMeterTest` (4):
  - a 20 dB duck reads as 200 cB, with the hangover excluded;
  - louder music reads 0 and silenced music 600;
  - quiet music, absent music and prompts without overlap are not judged;
  - only the second before the prompt is the reference.
- `TelemetryCollectorTest.guidanceDuckingIsRecordedInCentibelsOnlyInASession`.
- The first version counted music in the 60 ms after the last audible guidance. That diluted a 20 dB duck to 11.8 dB, and the test caught it. The meter now counts only music bracketed by audible guidance.

**Build**
Local strict build with the CI task list: SUCCESS. App unit tests: 1537, 0 failures, 28 skipped. No emulator or device run.

**Limitations**
- Only with the off-by-default separation.
- Receiver-side ducking of the TTS channel is not observable from the phone.
- No measured values.

## EV-213 — DB-P08: interim review update (2026-12-12)

Branch `docs/db-p08-interim-review-2` from main 697bc7b (PR 72 merged, EV-212). Documentation only.

**What was added.** An "Interim review update" section in `DB-P08_AUDIO_CALLS_PREFLIGHT.md`. It records the changes since EV-208, from EV-209 to EV-212:
- opt-in navigation voice separation;
- two call-state defects fixed, so call state is now monitored and reported only by opt-in;
- opt-in Telecom call controls and a car-screen overlay;
- the focus analysis and ducking measurement.

**Status.** None of EV-209 to EV-212 has run on an emulator, device or receiver. DB-P08 stays IN_PROGRESS.

**Remaining open items**
- The `VOICE_MIC=0` owner decision.
- The release-candidate batch.
- Receiver validation.

## EV-214 — DB-P09: launcher geometry matrix and saved app pairs (2026-12-12)

Work is in [DriveBridge-Launcher](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher), tracked by [launcher issue #3](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/issues/3). This host repository records it as the canonical ledger and changes no code.

**Preflight and geometry matrix.** [Launcher PR #20](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/pull/20) was merged as `1e16e32`. It adds `DB-P09_SMART_WORKSPACE_PREFLIGHT.md` and `WorkspaceMatrixTest`, which covers:
- 10 projections × 5 scales × 4 edges × 101 ratios (20,200 layouts): each must tile the screen, keep each pane at least 128 px and move the divider monotonically. The launcher accepts the exact host bounds.
- Rejection of any one-pixel disagreement, other edge or other ratio.
- 1,280 edge and orientation transitions.
- App + catalog tiling on every edge.

A rounding mutation in the host conversion is caught (it needs the 4/3 and 5/3 scales).

**Saved app pairs.** [Launcher PR #21](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/pull/21) (branch `feat/db-p09-saved-pairs`, commit `33e9a40`, open):
- `SavedPairs` is a bounded (8), versioned list of ordered pairs with ratio, launched through the existing observed split path.
- A pair is saved only after the host observes exactly the user-chosen apps and ratio.
- Evidence: `SavedPairsTest` 8 tests; local launcher unit tests 175/0 and `assembleDebug`.

**Earlier launcher L01 work in the same period.** [PR #18](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/pull/18) (`77dfaf8`) and [PR #19](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/pull/19) (`3e682de`, with review fixes for orphaned and overload-rejected icons).

**Status.** Unit and build evidence only. The owner deferred emulator runs to the release-candidate batch, so no paired runtime result exists for these changes. Shared SDK geometry is unchanged. DB-P09 stays IN_PROGRESS.

**Next actions.**
- Merge launcher PR #21 after CI.
- Step 3: the named mode model.
- The paired runtime in the release-candidate batch.
- Acceptance review.

## EV-215 — DB-P09: launcher workspace mode model (2026-12-12)

Recorded here as the canonical ledger; no host code changes.

**Saved app pairs.** [Launcher PR #21](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/pull/21) (EV-214) was merged as `5cbfa00`.

**Mode model.** [Launcher PR #22](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/pull/22) (branch `feat/db-p09-mode-model`, commit `054d526`, open) adds `WorkspaceMode`:
- It names the six plan modes over the existing composition.
- Minimal, Full App, Dual Apps, App + Catalog and App + Widgets are derived only from observed or rendered state. Unconfirmed requests are transitions.
- Custom Workspace is never reported and is marked not implemented.
- Evidence: `WorkspaceModeTest` 4 tests; local launcher unit tests 179/0 and `assembleDebug`.

**Owner questions.**
- The plan does not define Minimal or Custom Workspace. Minimal is interpreted as the home with no placed application.
- Custom Workspace needs a definition before work starts.
- App + Widgets currently means the music column only.

**Status.** Unit and build evidence only. DB-P09 stays IN_PROGRESS.

**Next actions.**
- Merge launcher PR #22 after CI.
- Owner definitions.
- The paired runtime in the release-candidate batch.
- Acceptance review.

## EV-216 — DB-P09: interim acceptance review (2026-12-12)

Recorded here as the canonical ledger; no host code changes.

[Launcher PR #22](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/pull/22) (EV-215) was merged as `45c93b7`. [Launcher PR #23](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/pull/23) (branch `docs/db-p09-interim-review`, commit `2505d46`, open) adds an interim acceptance review to the launcher's DB-P09 preflight.

**Findings against issue #3**
- Paired runtime for resize and touches is not met on this main. Earlier paired API36 runs covered the split, reconnect and catalog gates only.
- 100 resizes and all edge and orientation transitions are met at geometry level only (PR #20).
- Task continuity and reconnect are partial, with earlier-build evidence. Continuity is not measured.
- Records are met so far (EV-214 to EV-216).

**Plan section 10**
- Five of the six modes can be presented. Custom Workspace is not implemented.
- The split divider has no direct drag; only the catalog divider applies on release.
- Relaunch count and catalog accessibility under scaling are not measured or reviewed.

**Open items, in order**
1. Owner definitions of the modes.
2. A decision on split divider drag.
3. A catalog accessibility review.
4. The paired runtime in the release-candidate batch.
5. The final review.

**Status.** Not a completion claim. DB-P09 stays IN_PROGRESS.

## EV-217 — DB-P09: catalog accessibility review (2026-12-12)

Recorded here as the canonical ledger; no host code changes.

[Launcher PR #23](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/pull/23) (EV-216) was merged as `f7ff5aa`. [Launcher PR #24](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/pull/24) (branch `fix/db-p09-catalog-accessibility`, commit `2bba1d4`, open) is a code review of the catalog controls.

**Defect found and fixed.** The catalog size slider committed only after a touch gesture. TalkBack adjust actions, keyboard and D-pad changed the label without applying the ratio. They now commit after 600 ms of settled input, through `CatalogResizeGate.discrete`, which never commits during a touch gesture.

**Usability fixes**
- Key steps are now 5 percentage points.
- The drag-only divider is hidden from accessibility services.

**Open**
- The divider's 24 dp touch band (owner choice).
- Possible clipping of the drag preview at large font scales.

**Evidence.** Two new `CatalogResizeGateTest` cases; local launcher unit tests 181/0 and `assembleDebug`. No TalkBack, keyboard or font-scale run was made; it belongs to the release-candidate batch.

**Status.** DB-P09 stays IN_PROGRESS.

## EV-218 — DB-P09: delegated decisions, divider band and in-place split resize (2026-12-12)

Recorded here as the canonical ledger; no host code changes.

[Launcher PR #24](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/pull/24) (EV-217) was merged as `05f5e67`.

**Delegated decisions.** On 2026-12-12 the owner delegated the open DB-P09 questions with the instruction to choose the best user experience. [Launcher PR #25](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/pull/25) (branch `feat/db-p09-owner-decisions`, commit `a0eab4e`, open) records:
- Minimal is the home with no placed application.
- Custom Workspace is a user-saved workspace (dock edge, mode, apps and ratio) restored in one action. It is still to be built.
- App + Widgets is the music column for now.
- The catalog divider gets a 48 dp touch band.
- The split gets an in-place resize. A direct split drag is host-dependent: the host panes cover the content.

**Code**
- `CatalogDividerBand`: a 48 dp touch target drawn as a 24 dp strip, overlapping only the drawer padding.
- `resizeSplit`: requests only the new layout, launches no app, confirms on the observed ratio and restores the previous ratio if the host declines.

**Evidence.** Two new `CatalogDividerBandTest` cases; local launcher unit tests 183/0 and `assembleDebug`. No runtime evidence; it belongs to the release-candidate batch.

**Status.** DB-P09 stays IN_PROGRESS.

**Next actions**
- Merge launcher PR #25 after CI.
- Build Custom Workspace.
- The paired runtime.
- The final review.

## EV-219 — DB-P09: Custom Workspace (2026-12-12)

Recorded here as the canonical ledger; no host code changes.

[Launcher PR #25](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/pull/25) (EV-218) was merged as `41bfe62`. [Launcher PR #26](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/pull/26) (branch `feat/db-p09-custom-workspace`, commit `93bde60`, open) builds Custom Workspace to the EV-218 decision:
- `SavedWorkspaces` is a bounded (6), versioned list of saved workspaces: edge, mode, apps and ratio.
- `WorkspaceRestore` restores one observed step at a time (exit a different split, set and confirm the edge, then home, launch or reveal, catalog or pair). Each step is issued once, and a step that ends without its target fails.
- The dock menu offers "Workspaces" and "Save this workspace".
- A restore is bounded to 45 s, owned by one session and superseded by deliberate dock actions.

**Evidence.** `SavedWorkspacesTest` (4 tests) and `WorkspaceRestoreTest` (9 scenarios); local launcher unit tests 196/0 and `assembleDebug`. No runtime evidence; it belongs to the release-candidate batch.

**Status.** All six modes now exist in code. DB-P09 stays IN_PROGRESS. Open: the paired runtime and the final acceptance review.

## EV-220 — DB-P10: preflight and widget inventory (2026-12-12)

Recorded here as the canonical ledger; no host code changes.

[Launcher PR #26](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/pull/26) (EV-219) was merged as `f5cc22b`. With it, the DB-P09 code steps are complete; the paired runtime and final review remain.

[Launcher PR #27](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/pull/27) (branch `docs/db-p10-preflight`, commit `0802b95`, open) adds the DB-P10 preflight.

**Present**
- Versioned widget layout v5 with migration.
- Identity-based drag/drop, undo, reset and cancel/save, runtime-verified standalone on API 36 in the DB-P01 harness (run 47898745929).
- Real clock, host now-playing, Open-Meteo weather after permission, and favorites.

**Gaps**
- No driving-state source in the launcher or shared SDK, so editing is not gated.
- Name-only preview.
- No presets.
- Connectivity shows the host link only.
- No AppWidget hosting.
- Two-column resize only.

**Status.** DB-P10 is IN_PROGRESS. Next: step 1, the safe editing context.

## EV-221 — DB-P10: safe editing context (2026-12-12)

Recorded here as the canonical ledger; no host code changes.

[Launcher PR #27](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/pull/27) (EV-220) was merged as `ea35b44`. [Launcher PR #29](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/pull/29) (branch `feat/db-p10-safe-editing`, commit `e51c39a`, open) adds `EditingContext`:
- Driving state is UNKNOWN, since no source exists, and is never treated as verified parked.
- The car-screen widget editor asks for the driver's "Vehicle is parked" statement every time, stating that movement cannot be detected.
- The phone settings screen offers the editor without the gate, previewing the last measured car-screen width.
- VERIFIED_PARKED and MOVING are reserved for a future verified source.

**Evidence.** `EditingContextTest` 3 tests; local launcher unit tests 199/0 and `assembleDebug`.

**Limitations.** The confirmation is the driver's statement, not a verified state. No runtime run.

**Status.** DB-P10 is IN_PROGRESS. Next: the real preview.

## EV-222 — DB-P10: real editor preview (2026-12-12)

Recorded here as the canonical ledger; no host code changes.

[Launcher PR #29](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/pull/29) (EV-221) was merged as `15e2cb6`. [Launcher PR #30](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/pull/30) (branch `feat/db-p10-real-preview`, commit `94341f5`, open) makes editor preview tiles show each widget's live content, read from the same views, with no sample data:
- Car-screen editor: clock, apps, favorites, weather, music and connection.
- Phone editor: time, apps and favorites. Car-only data shows the name only.

**Evidence.** `WidgetPreviewTextTest` 4 tests; local launcher unit tests 203/0 and `assembleDebug`.

**Limitations.** A text snapshot, not a scaled image. No runtime run.

**Status.** DB-P10 is IN_PROGRESS. Next: presets.

## EV-223 — DB-P10: named widget layout presets (2026-12-12)

Recorded here as the canonical ledger; no host code changes.

[Launcher PR #30](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/pull/30) (EV-222) was merged as `434ae2b`. [Launcher PR #31](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/pull/31) (branch `feat/db-p10-presets`, commit `97f1f31`, open) adds `WidgetPresets`:
- Four fixed names (Day, Night, Trip, Commute), each with its own saved layout, in a versioned form.
- The active layout stays in the existing preference.
- Switching keeps the layout being left; a never-saved preset starts from the current layout.
- A one-tap "Layout" pill on the car home and in the phone settings.

**Evidence.** `WidgetPresetsTest` 4 tests; local launcher unit tests 207/0 and `assembleDebug`.

**Limitations.** No automatic switching. No runtime run.

**Status.** DB-P10 is IN_PROGRESS. Next: phone connectivity.

## EV-224 — DB-P10: phone network in the connectivity widget (2026-12-12)

Recorded here as the canonical ledger; no host code changes.

[Launcher PR #31](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/pull/31) (EV-223) was merged as `f0883bd`. [Launcher PR #32](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/pull/32) (branch `feat/db-p10-phone-network`, commit `4305865`, open):
- The connectivity widget now shows the phone's default network class (none, Wi-Fi, mobile data, Ethernet, other) and Android's internet validation.
- It holds no SSID, operator, address or identifier.
- The callback runs only while the launcher is started.
- Adds the normal `ACCESS_NETWORK_STATE` permission.

**Evidence.** `PhoneNetworkTest` 4 tests; local launcher unit tests 211/0 and `assembleDebug`.

**Limitations.** Validation is not a speed measurement. No runtime run.

**Status.** DB-P10 is IN_PROGRESS. Next: the AppWidget hosting investigation.

## EV-225 — DB-P10: native AppWidget hosting study (2026-12-12)

Recorded here as the canonical ledger; no host code changes.

[Launcher PR #32](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/pull/32) (EV-224) was merged as `ad788c7`. [Launcher PR #33](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/pull/33) (branch `docs/db-p10-appwidget-study`, commit `44a903b`, open) adds a desk study of the public AppWidget API against the launcher.

**Verdict.** Hosting is feasible as a bounded prototype:
- no private API, no new dangerous permission and no fake widgets;
- `BIND_APPWIDGET` consent and configuration on the phone only.

**Main risk.** Widget clicks starting activities on the owned display outside the host's pane placement. This needs a runtime check.

**Status.** Nothing was run. DB-P10 is IN_PROGRESS. Next: an owner decision on whether to build the prototype.

## EV-226 — DB-P10: native Android widget hosting prototype (2026-12-12)

Recorded here as the canonical ledger; no host code changes.

[Launcher PR #33](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/pull/33) (EV-225) was merged as `08cf019`. [Launcher PR #34](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/pull/34) (branch `feat/db-p10-native-widgets`, commit `31e6b3e`, open) builds the prototype from the study:
- Up to 4 bound widgets.
- Binding happens on the phone, with the system consent and provider configuration shown there. An ID is stored only after success and freed otherwise.
- Car-screen hosting below the built-in grid, listening only while the launcher is started.
- A missing provider shows the system error view.
- No private API, no new permission, no fake widgets.

**Evidence.** `NativeWidgetsTest` 4 tests; local launcher unit tests 215/0 and `assembleDebug`.

**Limitations.** Not run. Consent, rendering on the owned display and click placement are unverified.

**Status.** DB-P10 is IN_PROGRESS.

## EV-227 — DB-P10: finer widget resize (2026-12-12)

Recorded here as the canonical ledger; no host code changes.

[Launcher PR #34](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/pull/34) (EV-226) was merged as `b34455b`. [Launcher PR #35](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/pull/35) (branch `feat/db-p10-finer-resize`, commit `fb82005`, open) implements preflight step 6:
- Each widget stores a span: 1, 2 or 3 columns, or full row. Layout format `v6`; `v5` wide migrates to full row and compact to 1 column.
- The grid has 1 column below 640 dp, 2 from 640 dp and 3 from 960 dp. Spans are clamped to the grid.
- The editor cycles 1 → 2 → full row and skips sizes the current width cannot show.

**Evidence.** 3 new `WidgetLayoutTest` tests (no overlap or overflow across widths and span pairs, size cycling, migration and invalid-span fallback); local launcher unit tests 218/0 and `assembleDebug`.

**Limitations.** Not run on a receiver; deferred to the release-candidate batch.

**Status.** DB-P10 is IN_PROGRESS.

## EV-228 — DB-P10: interim acceptance review (2026-12-12)

Recorded here as the canonical ledger; no host code changes.

[Launcher PR #35](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/pull/35) (EV-227) was merged as `b22da8f`. [Launcher PR #36](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/pull/36) (branch `docs/db-p10-interim-review`, commit `bbe130a`, open) adds an interim acceptance review to the DB-P10 preflight:
- Real provider data and no fake widgets: met at code level.
- Persistence and responsive layout: unit-tested. Gestures: runtime evidence only from an earlier standalone main.
- Safe editing: met with the stated limitation that no verified driving-state source exists.
- Recording: met so far (EV-220 to EV-227).

**Open items, in order.**
1. The release-candidate runtime batch, including native widget consent, rendering and click placement.
2. Native widgets outside presets and the editor; possible leak of one allocated ID on activity recreation.
3. The performance widget, deferred until measurements exist.

**Evidence.** Launcher main `b22da8f`: 218 unit tests, 0 failures; `assembleDebug`.

**Status.** Not a completion claim. DB-P10 is IN_PROGRESS.

## EV-229 — DB-P11: premium UX preflight (2026-12-12)

Recorded here as the canonical ledger; no host code changes.

[Launcher PR #36](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/pull/36) (EV-228) was merged as `ff8120e`. [Launcher PR #37](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/pull/37) (branch `docs/db-p11-preflight`, commit `7af888a`, open) adds the DB-P11 preflight. It covers the issue #5 and plan section 09 scope and an inventory against `ff8120e`.

**Present.**
- Glass-inspired dark palette.
- Four-edge dock and six favorites.
- 12-hour default and numeric date.
- Navigation app on connect.
- User-confirmed, verified updates.

Palette contrast, computed locally: muted text 6.3:1 or more; body text 11.0:1 or more.

**Gaps.**
- Accessibility, states and duplicates audit.
- Reduced motion; no driving-state source.
- First-run setup.
- Themes.
- Periodic update check, which waits for owner confirmation.
- Runtime visual tests.

**Evidence.** Code inspection only.

**Status.** DB-P11 is IN_PROGRESS.

## EV-230 — DB-P11: accessibility, state and duplicate audit (2026-12-12)

Recorded here as the canonical ledger; no host code changes.

[Launcher PR #37](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/pull/37) (EV-229) was merged as `f74fb8b`. [Launcher PR #38](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/pull/38) (branch `feat/db-p11-ux-audit`, commit `5d4e83a`, open) implements preflight step 1. All 35 click handlers were reviewed.

**Fixed.**
- Text pills and icon buttons now have a 48 dp minimum, and pills are announced as buttons.
- The search clear button is 48 dp and labelled "Clear search" (it was 44 dp and "Remove").
- The search glyph is hidden from screen readers.
- The status message is a polite live region with a "Dismiss" action.

**Checked, no change.**
- Each of the ten phone settings is read by the car screen.
- The dock "Map" and the home navigation card were kept on purpose.
- No missing state was found at code level.

**Evidence.** `ContrastTest` keeps the `colors.xml` text colors at 4.5:1 or more on every surface; the lowest pair is 6.3:1. Local launcher unit tests 220/0 and `assembleDebug`.

**Limitations.** No TalkBack or Switch Access run and no visual check; both are in the release-candidate batch. Type size at projection density is not reviewed.

**Status.** DB-P11 is IN_PROGRESS.

## EV-231 — DB-P11: reduced motion (2026-12-12)

Recorded here as the canonical ledger; no host code changes.

[Launcher PR #38](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/pull/38) (EV-230) was merged as `8e90ab8`. [Launcher PR #39](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/pull/39) (branch `feat/db-p11-reduced-motion`, commit `4b5dcf8`, open) implements preflight step 2.

**How motion is decided (`core/MotionPolicy`).**
- Android's "Remove animations" always reduces motion.
- A verified moving state always reduces motion; nothing produces it today.
- Otherwise the new "Reduce motion" setting decides. It is on by default.
- Unknown driving state is never treated as parked.

**What reduced motion removes.** The launcher's only own motion, the press-scale feedback on icons. The decision is re-applied on resume and when the setting changes.

**Kept.** Ripple highlights and system animations, which follow Android's animation scale.

**Evidence.** `MotionPolicyTest` (3 tests); local launcher unit tests 223/0 and `assembleDebug`.

**Limitations.** Not run on a device. No low-power or thermal input is available to the launcher today.

**Status.** DB-P11 is IN_PROGRESS.

## EV-232 — DB-P11: first-run setup checklist (2026-12-12)

Recorded here as the canonical ledger; no host code changes.

[Launcher PR #39](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/pull/39) (EV-231) was merged as `c86663d`. [Launcher PR #40](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/pull/40) (branch `feat/db-p11-first-run`, commit `4dcc0b5`, open) implements preflight step 3: a skippable "Get started" card at the top of phone settings.

**Items.**
- Required: navigation app and favorites.
- Optional: voice app, phone app and weather.
- Guidance only: dock position, which is set on the car screen.

**Behavior.**
- Each status is derived from stored values only (`core/SetupChecklist`).
- A tap jumps to the existing setting without scroll animation. No setting is added.
- The car screen is unchanged.

**Evidence.** `SetupChecklistTest` (3 tests); local launcher unit tests 226/0 and `assembleDebug`.

**Limitations.** Not run on a device. The card cannot be shown again after hiding.

**Status.** DB-P11 is IN_PROGRESS.
## EV-233 — DB-P08: VOICE_MIC owner decision (2026-12-12)

**Owner decision.** The owner asked for the best and strongest option for the open `VOICE_MIC=0` question (EV-207). Decided:
- The Baidu reference governs: `0` is the head unit microphone (the default), `1` the phone microphone, `2` no voice support.
- The plan's "VOICE_MIC=0" names the no-voice case, which is `2` on the wire.

**Change.** This branch (`feat/db-p08-voice-mic-decision`):
- `0` and an absent key keep the head unit microphone. No behavior change.
- `1`: auto mode opens the phone microphone at once instead of waiting 2 s for head unit audio. Car mode keeps the user's explicit head unit choice.
- `2`: unchanged (EV-207).

**Why.**
- Reading `0` as "no microphone" would disable the head unit microphone on every receiver that uses the default value.
- Honoring `1` removes a 2 s delay.
- Auto mode still falls back to the phone microphone when head unit audio does not arrive.

**Evidence.** `AaMicTest`: 31 tests, 2 new (`voiceMicZeroKeepsTheHeadUnitMicrophone`, `voiceMicOneUsesThePhoneMicrophoneAtOnceInAutoMode`). Local host unit tests: 1,539 tests, 0 failures.

**Limitations.** No receiver that advertises `1` or `2` has been observed. Receiver validation is open.

**Status.** DB-P08 is IN_PROGRESS.

## EV-234 — Owner decision: scoped release exception for runtime tests (2026-12-12)

The owner deferred the runtime test batch until after the first stable release and approved DB-P11, DB-P12 and DB-P14 on that basis. The scoped exception is recorded in [ROADMAP.md](ROADMAP.md).

**What the first official APK may ship without.**
- The emulator batch.
- Paired integration.
- Device and vehicle validation.
- DB-P13 competitive testing.

**Conditions.**
- The release notes must say the build is not runtime-verified.
- No performance, compatibility or competitive claim may be made.

**Still required.**
- Exact builds.
- Unit tests and CI.
- Security review.
- Licenses and notices.
- Package and signing identity.
- A rollback release.
- Release evidence.

**Status.** No phase status changes: DB-P02 to DB-P13 stay IN_PROGRESS.

## EV-235 — DB-P11: Dark and Night themes (2026-12-12)

Recorded here as the canonical ledger; no host code changes.

[Launcher PR #40](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/pull/40) (EV-232) was merged as `cb655d9`. [Launcher PR #41](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/pull/41) (branch `feat/db-p11-themes`, commit `8f1a6cd`, open) implements preflight step 4.

**Themes.** Two fixed palettes:
- "Dark": the default, unchanged.
- "Night (dimmer)": a dimmer variant for night driving.

There is no free color choice. All drawn colors, gradients and window bars follow the active palette, and the car screen redraws when the theme changes.

**Evidence.**
- `PaletteTest` (4 tests):
  - Dark matches `colors.xml`;
  - every palette keeps text at 4.5:1 or more on every surface and gradient stop (lowest Night pair 5.3:1).
- Local launcher unit tests: 230 tests, 0 failures; `assembleDebug` passes.

**Limitations.** Not run on a device (EV-234 exception). No automatic switch by time of day.

**Status.** DB-P11 is IN_PROGRESS.

## EV-236 — DB-P11: daily stable-update check (2026-12-12)

Recorded here as the canonical ledger; no host code changes.

[Launcher PR #42](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/pull/42) (branch `feat/db-p11-update-check`, commit `a86bb1c`, open, stacked on PR #41) implements preflight step 5, which the owner approved with DB-P11.

**What it does.**
- When the car screen starts, it checks the official stable release metadata at most once every 24 h.
- A newer version is announced once per version.
- Download, verification and installation stay user-started on the phone and confirmed in the Android installer. Nothing installs silently.
- A phone setting, on by default, turns the daily check off.

**Evidence.** `UpdateScheduleTest` (3 tests); local launcher unit tests 233 tests, 0 failures; `assembleDebug` passes.

**Limitations.** Not run on a device (EV-234 exception).

**Status.** DB-P11 code steps 1–5 are implemented. DB-P11 is IN_PROGRESS: runtime visual tests and the acceptance review remain.
## EV-237 — DB-P12: power and recovery preflight (2026-12-12)

Branch `docs/db-p12-preflight`. Adds [DB-P12_POWER_RECOVERY_PREFLIGHT.md](DB-P12_POWER_RECOVERY_PREFLIGHT.md), covering the issue #11 and plan section 08 scope and an inventory against main.

**Present.**
- Screen-idle handoff and power diagnostics.
- The 8 s USB grace with session adoption.
- Service start ownership, epochs and bounded VDM recovery.
- Owned-resource teardown checks.
- Launcher resume and workspace restore.
- Audio outage telemetry.
- Crash logging.
- Host update check through Android's installer.

**Earlier runtime evidence.** EV-093, EV-095, EV-105 and EV-129 were on older builds.

**Gaps (steps 1–4).**
- Continuity records review.
- Screen-off and lock safety review.
- A reconnect and recovery model with a 50-cycle unit test.
- Host update checksum.

Runtime gates are deferred under EV-234.

**Evidence.** Code inspection only.

**Status.** Not a completion claim. DB-P12 is IN_PROGRESS.

## EV-238 — DB-P12: continuity records review (2026-12-12)

Preflight step 1. [Launcher PR #43](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/pull/43) (branch `feat/db-p12-continuity-records`, commit `1455e31`, open).

**Host.** No stored task or workspace record.

**Launcher.**
- The short-reconnect split resume is saved only from an observed pair and is fresh for 5 minutes, with clock-skew rejection (existing `SplitResumePolicyTest`).
- Saved pairs and workspaces are user-owned and restored only on user action.

**Fixed.**
- The short-reconnect resume was silent. It now says the last two apps were reopened and each app restores its own content.
- The workspace restore message says the same. Task restore is therefore not presented as app-content restore.

**Evidence.** Local launcher unit tests 233/0 and `assembleDebug`.

**Limitations.**
- The resume record is not bound to a specific head unit.
- Not run on a device (EV-234).

**Status.** DB-P12 is IN_PROGRESS.

## EV-239 — DB-P12: screen-off and lock safety review (2026-12-12)

Preflight step 2. Branch `feat/db-p12-session-wake`.

**Checked, no defect.**
- No keyguard dismissal or disabling.
- `setShowWhenLocked(true)` is used only by desktop activities that finish unless they run on a registered secondary display (ID above 0). The phone's own lock screen is never covered.
- Phone panel blanking refuses while the phone is locked.
- Other wake locks have release paths or are timed.

**Fixed.**
- The session partial wake lock had a 4 h timeout and was never renewed. Sessions longer than 4 h, including the 8 h soak, ran without it. It is now non-reference-counted and renewed hourly while owned (`SessionWakePolicy`).
- `onDestroy` did not release it. It now stops renewal and releases it.

**Evidence.** `SessionWakePolicyTest` (2 tests); local host unit tests: 1,541 tests, 0 failures.

**Limitations.** Not run on a device (EV-234).

**Status.** DB-P12 is IN_PROGRESS.

## EV-240 — DB-P12: reconnect and recovery model, 50-cycle unit test (2026-12-12)

Preflight step 3. Branch `feat/db-p12-reconnect-cycles`. Test only; no production code change.

**What was checked.** `BridgeHost` already models the 8 s grace, adoption, single teardown and the previous-host closure wait, and accepts an explicit scheduler. New `BridgeHostReconnectCycleTest` (3 tests):
- 50 short reconnects reuse one source. It is started once and never stopped, and every stale deadline is ignored.
- 50 mixed cycles (16 long): each retired source is closed exactly once and each host started once. A dead host refuses adoption.
- A user stop closes at once.

`AaBridgeCore.attach` was reviewed: it resets per-session audio, call, microphone and input state on adoption.

**Evidence.** Local host unit tests: 1,544 tests, 0 failures. A first run failed only because the test expected 17 long cycles instead of 16; the test count was corrected.

**Limitations.** Code-level stand-in only. The runtime 50-reconnect gate is deferred (EV-234).

**Status.** DB-P12 is IN_PROGRESS.

## EV-241 — DB-P12: verified DriveBridge self-update (2026-12-12)

Preflight step 4. Branch `feat/db-p12-verified-self-update`.

**Before.** The update dialog opened the browser on the APK. Only Android's installer signature check applied.

**Now.** "Verify and install":
- downloads the release's `SHA256SUMS.txt` (bounded, strict parsing) and the exact APK (GitHub hosts only, HTTPS only, bounded redirects, up to 96 MiB);
- refuses unless all of these hold:
  - the SHA-256 matches;
  - the package is the same;
  - the signer set equals the installed app's;
  - the version code is higher;
  - the version name matches the release;
- then opens Android's system installer, which still asks the user.

"View release" opens the release page. Nothing installs silently.

**Evidence.** `SelfUpdatePolicyTest` (4 tests); local host unit tests 1,548 tests, 0 failures; `assembleDebug` passes.

**Limitations.** Not run on a device (EV-234).

**Status.** DB-P12 code steps 1–4 are done. DB-P12 is IN_PROGRESS: the runtime items and the acceptance review remain.

## EV-242 — DB-P14: DriveBridge 0.6.23 signed candidate (2026-12-12)

- Latest-main baseline at candidate preparation: 2c1fd096fe09916bc9f08d1dec9f5be5c9edad1f; exact signed source 7378f4b9076d46e66aab8dbb7646f63773ce5532; Launcher 0.2.3 source 254201d4df56ab2e9a901cafc80f95283441016e. All seven SDK main files match byte-for-byte.
- [CI run 48947441311](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48947441311): success; strict dependency verification, English inventory, package com.headswap.desk/versionCode 66/versionName 0.6.23, production signer continuity against published 0.6.20, companion verification. Gradle build 2m 59s.
- App tests: 1548 recorded, 1520 passed, 28 skipped, zero failures/errors. SDK tests: 18 passed, zero skipped/failures/errors. Skipped-test identities/reasons were not emitted in the run summary; no claim that these passed.
- [Signed artifact 16605752581](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48947441311/artifacts/16605752581), 15395183 bytes, archive SHA-256 ee9e937250f3ca32851f539ea429138d99eb89bd70c1464c15f4f8aa0e8866e6; contains APK, exact source archive, verification reports, notices/source license and SHA256SUMS.
- Focused static review of manifest and SelfUpdate/SelfUpdatePolicy: HTTPS host allowlist, bounded reads/redirects, checksum/package/signer/version checks, user-confirmed installer, no backup. Existing activation-compatible debuggable policy requires trusted ADB hosts; not an independent security audit. Runtime and actual signed installation/upgrade not executed under EV-234. No receiver/full-screen, safety, performance or compatibility claim.
- Distribution review remains open: exact third-party source correspondence and historical notices per DB-P01 license review, skipped-test justification and remaining security review. Official publication not yet authorized by completed review. v0.6.20 retained for rollback. No phase closed.

## EV-243 — DB-P14: published releases reconciled with main (2026-12-12)

- Published, all under owner exception EV-234 and not runtime-verified:
  - DriveBridge [v0.6.23](https://github.com/hp8crn9vmd-code/DriveBridge/releases/tag/v0.6.23), stable, versionCode 66, source 7378f4b, APK SHA-256 268f9eccec8f8d9945b41e734999ca909e81cf29e9483343f402ae2f5882d13d, publish run [48948578539](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48948578539). Candidate evidence: EV-242 (PR #102).
  - DriveBridge [v0.6.24](https://github.com/hp8crn9vmd-code/DriveBridge/releases/tag/v0.6.24), field-test prerelease, versionCode 67, post-pairing ADB recovery (PR #103), APK SHA-256 e3f28edd810b3ea10360038895f34924017abcbcf40e8cea793b78500d0e77e6, publish run [48952423465](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48952423465). The reported Xiaomi Android 16 activation problem stays open until an activation reaches READY on that device.
  - Launcher [v0.2.3](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/releases/tag/v0.2.3), stable, versionCode 6, source 254201d, APK SHA-256 055b2ada45f1b4c64b7d5a7784eea8dbec2427c99363a86143f6a6a9e7dbdc2c, publish run [48946897516](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48946897516).
- Problem found: both main branches still declared the older versions (host versionCode 63, Launcher 5), so a build from main would be a downgrade, and the release branches were not part of main's history.
- Fix: release-candidate/0.6.24 merged into host main and publish/0.2.3 into Launcher main, without changing the published artifacts. Their workflows trigger only on their own release branches.
- Self-update compatibility: the v0.6.23 SHA256SUMS.txt uses the `<sha256>  <name>` format that SelfUpdatePolicy (EV-241) parses, and the APK name is DriveBridge-0.6.23.apk. Static check only; the in-app upgrade was not executed.
- Local checks: host main a06cbd9 and the host sync branch (versionCode 67), app unit tests 1,549 recorded, 0 failures, 0 errors, 28 skipped. Launcher sync branch: 233 tests, 0 failures; assembleDebug OK.
- My unpublished local Launcher 0.3.0 draft (versionCode 6) was discarded because v0.2.3 already uses versionCode 6. Nothing was pushed for it.
- Next: owner field result for v0.6.24 activation on Xiaomi, the deferred runtime batch, distribution and security review. No phase closed.

## EV-244 — DB-P11: acceptance review (2026-12-12)

[Launcher DB-P11_ACCEPTANCE_REVIEW.md](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/blob/main/docs/engineering/DB-P11_ACCEPTANCE_REVIEW.md), on Launcher main `d57722f`.

- Code-level scope of issue #5 is complete: glass palette, Dark and Night themes, four-edge dock with six favorites, 48 dp targets, 12-hour default and numeric date, accessible controls, first-run checklist (EV-229–EV-236).
- Met at code level: plan review, no fake settings, one intentional duplicate kept, records.
- Partial: accessibility (no TalkBack/device pass); motion while driving (reduced motion on by default, no driving-state source).
- Open, deferred under EV-234: portrait/landscape visual tests and UX tasks.
- No runtime measurement exists and none is claimed. DB-P11 stays IN_PROGRESS.

## EV-245 — DB-P12: acceptance review (2026-12-12)

[DB-P12_ACCEPTANCE_REVIEW.md](DB-P12_ACCEPTANCE_REVIEW.md), on host main `3032892` and Launcher main `d57722f`.

- Code-level scope of issue #11 is complete: screen-off and lock safety, session wake lock, deterministic reconnect model, restore wording, verified self-update, cleanup (EV-237–EV-241).
- Found while reviewing: Launcher B12 run [48813744541](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48813744541) completed SUCCESS on 2026-12-11 (QA head 087e51d, artifact 16540442429) but was still recorded as pending. Recorded from the run and job status; the artifact could not be downloaded from this session, so its CSV was not re-checked here. It is emulator projection recovery on an earlier host build with a QA patch, not physical USB reconnection.
- Partial: 50 reconnects (unit + earlier emulator B12), lock/unlock (code review).
- Open: interruption and restart on the current build; 2 h and 8 h soak (owner-deferred; B13 cancelled, B14 not started).
- Met: app-internal state distinguished from restored tasks.
- DB-P12 stays IN_PROGRESS.

## EV-246 — DB-P14: distribution and corresponding-source review (2026-12-12)

[DB-P14_DISTRIBUTION_REVIEW.md](DB-P14_DISTRIBUTION_REVIEW.md). Covers the two gates transferred from DB-P01 to issue #13.

- Corresponding source: published source ZIPs of DriveBridge v0.6.23 (901 files), v0.6.24 (903) and Launcher v0.2.3 (223) are identical to `git archive` of their recorded source commits; all downloaded assets match SHA256SUMS.txt. No independent byte-for-byte rebuild.
- Notices: every resolved runtime dependency project of both apps has a bundled license file and attribution.
- Open, need owner decisions: SPAKE2-Java (GPL-3.0) source availability beyond the upstream link; a release-level host NOTICE file; exact Kotlin stdlib version in the host notice; licensing of the DriveDeck companion re-signing flow.
- Checked: no AA head-unit certificates in the host APK, by design of this fork; no key or companion payload in release assets.
- Engineering review, not legal advice. DB-P14 stays IN_PROGRESS.

## EV-247 — DB-P14: owner-delegated distribution decisions (2026-12-12)

The owner delegated the four open items of EV-246. Recorded in [DB-P14_DISTRIBUTION_REVIEW.md](DB-P14_DISTRIBUTION_REVIEW.md).

- SPAKE2-Java 1.1.1 (GPL-3.0): new `tools/release/third-party-gpl-source.sh` builds the exact source from tag commit 809ad7a (tree 6c7ed2a checked); `spake2-java-1.1.1-source.zip` SHA-256 0322e58a4a15e2854badbbb4e73109eec30ad12357972647be910fadcca87666, identical across two local runs. To be attached to v0.6.23 and v0.6.24 and required for future host releases.
- Host `NOTICE.txt` to be attached as a release asset to v0.6.23 and v0.6.24 and required for future releases.
- Kotlin version item withdrawn: the notice already names 2.4.20.
- DriveDeck companion: keep the user-initiated flow, never bundle a payload; `NOTICE.txt` now discloses that DriveDeck is third-party and not under DriveBridge's license. Risk decision, not legal clearance; removed if its author objects.
- Published SHA256SUMS.txt files are not modified; new assets carry THIRD-PARTY-SOURCE-SHA256SUMS.txt.
- DB-P14 stays IN_PROGRESS.

## EV-248 — DB-P02: owner field log review and diagnostic number locale fix (2026-12-12)

The owner shared a field log from 2026-12-08: DriveBridge 0.6.20 (code 63), Android 14 phone, Honda head unit over USB CarLife. The raw log is not stored in the repository.

**Observed in the log (0.6.20, older than every current release):**
- First USB session ended after 0.6 s with an accessory read I/O error, then a physical USB detach; after the user stopped and restarted, a session ran about 10 minutes.
- Video reached the head unit throughout; CarLife output 16 to 29.5 fps against a 30 fps target, lowest in the first three minutes and at the end.
- Touch input worked: all input reports show 0 errors.
- Media audio was dropped 86 times because the head unit stayed on its own audio source. That is head-unit source selection, not a stream failure.
- Every decimal number in diagnostic lines was written in Arabic-Indic digits.

**Fixed.** Kotlin `String.format` uses the phone's default locale. 15 diagnostic format calls in `AaBridge`, `AaTranscoder`, `AaMic`, `BitratePolicy`, `TranscodeSelfCheck` and `CarLifeSession` now use `Locale.ROOT`, so logs keep ASCII digits on Arabic and other locales. Hex and hash formatting was already unaffected. The Launcher has no such calls.

**Evidence.** New `DiagnosticNumberLocaleTest` (2 tests, default locale ar-EG). Host unit tests 1,551, 0 failures; `assembleDebug` OK.

**Limitations.** The I/O error at first connect and the frame rate below 30 fps were not reproduced; one log on an old version is not enough to locate a cause. A log from the current build on the same phone and car is needed.

## EV-249 — DB-P14: owner field log, DriveBridge 0.6.24 on Xiaomi Android 16 (2026-12-12)

The owner shared a log from DriveBridge 0.6.24 (code 67) on a Xiaomi phone with Android 16, connected over USB to a CarLife head-unit emulator (not the vehicle). About 6 minutes, four sessions. The raw log is not stored in the repository.

- Activation: phase CHECKING then READY within 20 ms, using the existing grant. This is the first observation of READY on the Xiaomi Android 16 phone with a release build. A fresh pairing on that phone was not part of this log.
- Desktop: 800x1168 Android Desktop projected; first frame about 1.2 s after the accessory opened.
- Touch: every input report shows 0 errors.
- USB link: twice the accessory read failed with an I/O error immediately followed by a physical USB detach broadcast, after 4 s and 47 s. The app reconnected both times; the second gap was 22 s, longer than the 8 s grace, so the desktop was restarted. The detach broadcast points to the cable, port or emulator host, but this log alone does not prove it.
- Video: CarLife output 18 to 24.5 fps against 30 fps; in the sampled windows about half the encoded frames are repeats of an unchanged screen (100 ms repeat), so the figure is not a measured frame loss. Not a performance claim.
- Audio: no non-silent media during the log.
- Diagnostic digits were Arabic-Indic again; fixed in EV-248.

Next: the same check with the vehicle head unit, and a fresh pairing on the Xiaomi phone. DB-P14 stays IN_PROGRESS.

## EV-250 — DB-P14: owner field report, apps do not open on the desktop (0.6.25) (2026-12-12)

The owner reported that apps do not open on the projected Android Desktop, with the on-screen message "Could not open “DriveBridge Launcher” on the desktop". Phone: Xiaomi, Android 16, DriveBridge 0.6.25; head unit: CarLife HU emulator. The raw log and photo are not stored in the repository.

**From the log.**
- The desktop starts and projects at 800x1168; touch reports show 0 errors.
- The app start failure itself is not in the log: `DesktopAppPane` wrote the reason only to Android logcat, so the cause cannot be determined from the field log.
- Three USB sessions ended with an accessory read I/O error followed by a USB detach, and one "stream desynchronized" header error from the emulator. Same pattern as EV-249.
- Diagnostic digits are now ASCII, confirming EV-248 on the device.

**Changed.** Every desktop app start failure is now written to the app log with the start route (component, panel, dashboard, shell, notification), the package and the error type and message; placement timeouts are logged too. No behavior change.

**Evidence.** Host unit tests 1,551, 0 failures; `assembleDebug` OK.

**Open.** Root cause unknown until a log from a build with this change. One candidate, not confirmed: Android refusing an app-UID start on the shell-owned child display (`isActivityStartAllowedOnDisplay`) on this phone.

## EV-251 — DB-P14: apps could not open on a portrait desktop (2026-12-12)

Owner field log with DriveBridge 0.6.26 (Xiaomi, Android 16, CarLife HU emulator, desktop 800x1168 portrait). The new start-failure logging (EV-250) showed every app start, on both the component and shell routes, failing with `IllegalArgumentException: Invalid desktop window dimensions or DPI`. The raw log is not stored in the repository.

**Cause.** `DesktopRenderPolicy.geometry` accepted only windows up to 1920 wide and 1080 high, a landscape-only limit. The desktop itself supports portrait up to 1080x1920 (`DesktopVideoSelection`), so on the 800x1168 portrait desktop every app window (height 1168) was rejected before any display was created.

**Fix.** The check now limits the long side to 1920 and the short side to 1080, in either orientation. The per-axis output clamp is unchanged, so corrected buffers stay within the child display limits (3840x2160).

**Evidence.** New `DesktopRenderPortraitTest` (4 tests): 800x1168 and 1080x1920 accepted; corrected portrait buffers pass `EmbeddedDisplayPolicy.requireSize` at 96–640 DPI; landscape results unchanged; oversize rejected in both orientations. Host unit tests 1,555, 0 failures; `assembleDebug` OK.

**Limitations.** Not yet run on the device. The shared source is also used by the DriveDeck companion build; the published companion (code334) is a separate prebuilt APK and is not changed by this fix.
