# DB-P14 — distribution and corresponding-source review

Phase issue: [DriveBridge #13](https://github.com/hp8crn9vmd-code/DriveBridge/issues/13), the two mandatory gates transferred from DB-P01 (EV-169). Ledger: EV-246. Reviewed 2026-12-12 against the published release assets, downloaded through the GitHub REST API. This is an engineering review, not legal advice or an independent audit.

## Gate 1 — corresponding source matches the signed binaries

| Release | Source commit | Checksums | Source ZIP vs `git archive` of the commit |
| --- | --- | --- | --- |
| DriveBridge v0.6.23 (stable) | `7378f4b9076d46e66aab8dbb7646f63773ce5532` | APK, source ZIP, LICENSE, SOURCE-COMMIT match SHA256SUMS.txt | Identical: 901 files, `diff -r` reports no difference |
| DriveBridge v0.6.24 (prerelease) | `b4adcc967a6f68c1c8889af2332aee2414e7be69` | Source ZIP, SOURCE-COMMIT match SHA256SUMS.txt | Identical: 903 files, no difference |
| Launcher v0.2.3 (stable) | `254201d4df56ab2e9a901cafc80f95283441016e` | APK, source ZIP, LICENSE, NOTICE.md, SOURCE-COMMIT match SHA256SUMS.txt | Identical: 223 files, no difference |

The release workflows build the APK from the same checkout that produced the source ZIP. That binding is by workflow, not by a reproducible-build comparison; no independent rebuild was compared byte for byte.

**Status: MET for these three releases.** Earlier releases are not re-certified here.

## Gate 2 — notices and installation information

**Launcher v0.2.3.** Runtime classpath: `kotlin-stdlib 2.2.10` and `org.jetbrains:annotations 13.0`. The APK carries `assets/licenses/LICENSE.txt` (GPL-3.0), `NOTICE.md` (upstream HeadSwap Desktop SDK attribution, DriveDeck independence statement, Open-Meteo CC BY 4.0), `KOTLIN-LICENSE.txt` and `RUNTIME-NOTICES.txt`. The release attaches LICENSE and NOTICE.md. Open: the exact source tag for JetBrains Annotations 13.0, as `RUNTIME-NOTICES.txt` itself states.

**DriveBridge v0.6.23.** The 37 resolved `releaseRuntimeClasspath` coordinates belong to these projects, and each has a license file in `assets/dex/` with attribution in `assets/dex/NOTICE.txt`: AndroidX, Bouncy Castle, kotlinx.coroutines, Curve25519/Ed25519-Elisabeth, Guava listenablefuture, AndroidHiddenApiBypass, JetBrains Annotations, JSpecify, Kadb, Kotlin, Okio, Shizuku, SPAKE2-Java. Bundled scrcpy-server 4.1 is listed with its source commit and SHA-256. `assets/licenses/` adds the DriveBridge license and the two font OFL texts. The release attaches LICENSE and INSTALL.md.

Open items:
1. **SPAKE2-Java 1.1.1 is GPL-3.0.** The notice points to the upstream tag commit. Under GPL-3.0 section 6(d), relying on a third-party server keeps the obligation to ensure the source stays available. Recommendation: attach the exact SPAKE2-Java 1.1.1 source archive (with its hash) to future host releases.
2. **No release-level NOTICE file for the host.** Notices exist inside the APK only. Recommendation: attach `assets/dex/NOTICE.txt` as a release asset, as the Launcher does.
3. ~~Kotlin stdlib version not named~~ — withdrawn: `NOTICE.txt` already names Kotlin standard library 2.4.20 with its source revision. The first reading missed it.
4. **DriveDeck companion (`ru.drivedeck.headswap`).** No companion APK is published by DriveBridge. The app downloads the upstream HeadSwap Desktop adaptation (`DriveDeck-HeadSwap-0.6.9-code334.apk`, SHA-256 pinned) and applies a published signature patch locally (`DriveDeckPreparation`). DriveDeck itself is not open source. Whether this re-signing flow is permitted is a licensing question for the owner, not an engineering finding. It is not resolved by this review.

**Status: PARTIAL.** Notices cover every resolved runtime project.

## Owner-delegated decisions (2026-12-12, EV-247)

The owner delegated these decisions ("make the best decision on my behalf").

1. **SPAKE2-Java source: attach it.** `tools/release/third-party-gpl-source.sh` builds `spake2-java-1.1.1-source.zip` from the pinned tag commit `809ad7aa731f475c07763b1ad2c165ae192dfb5f` and checks the tree hash `6c7ed2a45eae1128b3b1147a2e66142fd0e1f829`. Archive SHA-256 `0322e58a4a15e2854badbbb4e73109eec30ad12357972647be910fadcca87666`. It is attached, with `THIRD-PARTY-SOURCE-SHA256SUMS.txt`, to the already published v0.6.23 and v0.6.24, and every future host release workflow must attach it.
2. **Host notice file: attach it.** `NOTICE.txt` (the bytes bundled in the APK) is attached to v0.6.23 and v0.6.24 as a release asset, and future releases must attach it.
3. Withdrawn (see above).
4. **DriveDeck companion: keep the current user-initiated flow, disclose it, never bundle.** DriveBridge publishes no DriveDeck payload, only a signature patch; the user triggers download from the upstream HeadSwap release. `NOTICE.txt` now states that DriveDeck is third-party, not open source, not under DriveBridge's license, and not distributed by DriveBridge. If DriveDeck's author objects, the flow is removed. This is a risk decision, not a legal clearance.

The existing SHA256SUMS.txt of published releases is not modified; the new assets carry their own checksum file, so verified release artifacts and the self-update checksum path stay unchanged.

**Gate 2 status after the decisions: MET for engineering purposes, with the DriveDeck item accepted as an owner-delegated risk decision.**

## Checked, no defect

- The host APK has no Android Auto head-unit certificates. This is intentional: the build file states this fork never opens Android Auto, and the certificate sync task is not wired into the build.
- No signing key or companion APK payload is in any release asset.

## Result

DB-P14 stays IN_PROGRESS. Gate 1 is met for v0.6.23, v0.6.24 and Launcher v0.2.3. Gate 2 is met for engineering purposes after the owner-delegated decisions (EV-247). The phase still needs the deferred runtime batch and the remaining DB-P14 gates.
