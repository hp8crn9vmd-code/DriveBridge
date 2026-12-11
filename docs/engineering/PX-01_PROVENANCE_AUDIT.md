# PX-01 — Provenance and licensing audit of PR 24

**Phase:** PX-01 (DB-P01) · **Date:** 2026-12-11 · **Status:** IN_PROGRESS — audit complete; owner and legal decisions open.
**Subject:** [PR 24](https://github.com/hp8crn9vmd-code/DriveBridge/pull/24), branch `feat/protocol-integration-aa-carplay`, head `32e2d45`. Per-file table: [px01/pr24-provenance.tsv](px01/pr24-provenance.tsv).

## Method

Every file the PR adds (375) was matched by file name against the two upstream projects named in its own notices, at the exact pinned commits: [prototux/AARE `5d932ae`](https://github.com/prototux/AARE/tree/5d932aec4cffda124fe0b42dd5e9ed80de4f007f) (GPL-3.0) and [shaonialife/cardeck `503ed37`](https://github.com/shaonialife/cardeck/tree/503ed3730d5a9365272294b79306cea5fcce115b) (MIT). Similarity is a line-sequence ratio ignoring `package`/`import` lines; 1.000 means byte-identical. A file-name match below 0.5 is weak evidence of origin (for example, a build script that merely shares a name). The PR's own notices state that its AARE and CarDeck code was "adapted for HSD"; the 60 `com.headswap.desk` files were renamed from HSD's `com.hsd.universal`.

## Result

| Classification | Files | Meaning |
|---|---|---|
| UPSTREAM-IDENTICAL | 272 | Byte-identical to AARE (255 aasdk `.proto` + 5 Kotlin) or CarDeck (12). License clear; notices retained. |
| UPSTREAM-ADAPTED-BY-HSD | 21 | AARE (16) or CarDeck (5) files modified by HSD; similarity 0.19–0.99. Upstream portion is licensed; HSD's modifications have no published license. |
| HSD-ORIGINAL-UNLICENSED | 68 | No upstream counterpart: 60 `com.headswap.desk` files (AutoService, AutoProjection, CarPlay session, routes, settings UI, …), 4 string resources and HSD-authored files placed in AARE's package name. HSD 0.8.x publishes no source and no license. |
| REMOVED (rule 3) | 6 | Android Auto phone identity-key acquisition, removed in `32e2d45`; see below. |
| NOTICE / PUBLIC-CERTIFICATE / DRIVEBRIDGE-AUTHORED | 8 | License texts and notices; two public Google Automotive Link certificates (no private key); the reconciliation document. |

No private key is stored in the repository. The PEM matches found are parsers and redaction tests.

## Findings

1. **Identity-key acquisition (removed).** The port contained code that obtained an Android Auto phone private key from outside DriveBridge, both from a third-party download service and from another installed application. This violates program rule 3 and was removed from the branch. Consequence: the ported Android Auto path has no lawful phone identity. PX-04 must establish whether Android Auto interoperability is achievable without such material. Until then, Android Auto is **BLOCKED pending PX-04 feasibility**, not "in progress".
2. **68 unlicensed HSD files.** Program rule 1 forbids merging them. The only path to reuse is a license from their author, normally the GPL-3.0 corresponding source of HSD (HSD distributes GPL-3.0 AARE). Otherwise the functionality is re-implemented clean-room under [CLEAN_ROOM.md](CLEAN_ROOM.md).
3. **21 HSD-adapted upstream files.** Replace them with the pristine upstream file at the pinned commit. Re-apply only changes that DriveBridge writes itself and documents.
4. **Missing CarPlay trust asset.** `CarPlayIapChannel` loads `assets/carplay/apple-accessory-ca.pem`, which the PR does not contain. The notice says it was converted from public Apple Security test fixtures (APSL-2.0). It must be regenerated from that public source, with its license, before CarPlay can run.
5. **Public certificates.** `aa_google_automotive_link.der` (self-signed, valid to 2044) and `aa_car_service.der` (valid to 2027-01-20) are public certificates used as trust references. Legal review is listed in [PROTOCOL_LEGAL_MATRIX.md](PROTOCOL_LEGAL_MATRIX.md). Note that the second expires in under six weeks.
6. **Unknown origin of the "HSD 0.8.2 (`1cc8cd3`)" source.** It is not in any public repository found (`SadykovIV/HSD` contains documentation and releases only). The owner must state how it was obtained.

## Decision

PR 24 stays a **draft and must not be merged**. It is a reference for behavior only. PX-03, PX-04 and PX-05 start from pristine AARE and CarDeck at the pinned commits, plus DriveBridge-authored code.

## Next actions

- Owner: state the origin of the `1cc8cd3` source; approve sending the HSD source request (draft below).
- Owner and counsel: decide the open items in the legal matrix.
- Engineering: open PX-03 on a new branch from `main` with pristine upstream modules only.

### Draft request to the HSD author (not sent)

> Hello. DriveBridge (GPL-3.0, https://github.com/hp8crn9vmd-code/DriveBridge) is an independent fork of HeadSwap Desktop. HSD 0.8.x includes AARE, which is licensed under GPL-3.0. We request the complete corresponding source code for HSD 0.8.5 (versionCode 238) under GPL-3.0 section 6, or your written statement of the license under which HSD's own code is offered. We will keep all attribution. Thank you.
