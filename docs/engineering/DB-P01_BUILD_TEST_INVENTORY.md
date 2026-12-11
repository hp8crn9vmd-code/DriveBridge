# DB-P01 — build/test dependency inventory reconciliation

**Status: partial evidence, not license approval or strict verification.** 2026-12-07.

Downloaded and parsed the actual CI ZIPs rather than relying on prior summary counts:
- [Integrity generation](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47896988058), artifact 16094913349, ZIP SHA-256 `ddca651ed4df1b224e281e4ff09ebb330a5939f6e0fd75385b9cb341ef177817`, matching the GitHub artifact digest. Embedded host revision `4184778857bf56d954e73f300e56725833aaa8e8`, Launcher `72b97e5d5ab8c98a160ab32a09323cbc01697baf`.
- [Runtime inventory](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47895278938), artifact 16094531753, locally calculated ZIP SHA-256 `1bc3fe6faa178ded72ef50039bb2678d63ee6aca34dc9be32d70e88341312fe8`. This is a separate earlier runtime inventory; repeat against final paired revisions.

| Scope | Host | Launcher |
|---|---:|---:|
| Component coordinates in generated verification metadata | 241 | 200 |
| Artifact fingerprint entries | 425 | 346 |
| JAR | 167 | 145 |
| AAR | 12 | 0 |
| POM | 188 | 167 |
| Gradle module descriptor | 58 | 34 |
| Earlier runtime inventory coordinates present | 35/35 | 2/2 |
| Coordinates outside earlier runtime inventory | 206 | 198 |
| Coordinates without a literal POM fingerprint entry | 53 | 33 |

Union: 269 component coordinates; 172 shared. The earlier runtime inventory comprises 37 distinct coordinates, all present. The remaining 232 unique coordinates are outside that earlier runtime inventory, not proven exclusively build/test dependencies. Component counts include BOMs and metadata, not necessarily shipped binaries. Distinct artifact fingerprint count is a different metric (481, of which 480 matched in prior published checksum review).

## Findings and next acceptance requirements

- AGP 9.4.1 is declared in both projects. Host declares Kotlin Gradle plugin 2.4.20; Launcher resolves 2.2.10. The metadata contains multiple Kotlin and coroutines versions across resolutions; this alone is not a runtime conflict. Preserve the working versions and inspect exact configuration graphs rather than globally force versions.
- JUnit 4.13.2 and Hamcrest 1.3 are present in both metadata sets; org.json 20240303 is present in host. Metadata alone cannot demonstrate which artifacts enter APKs or license obligations; inspect actual releaseRuntimeClasspath and packaging separately.
- Absence of a literal POM fingerprint is not a missing dependency or a strict-verification failure by itself: Gradle may resolve module metadata instead. Obtain exact upstream POM/license evidence separately; do not invent hashes, add trusted-artifact exemptions, or silently alter generated files. Document unavailable or inherited license declarations.
- The previous runtime POM evidence is not a complete license inventory. Review the remaining coordinates with their upstream source/notice/parent evidence, distinguish tooling from distribution, and record unresolved obligations. Verify final APK notices and exact paired strict build.
- Direct local Maven access for the remaining Kadb check failed DNS resolution in this environment. Existing [checksum retry](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47899645501) was queued; no additional CI run started, no metadata approved or committed.

No changes to application code, toolchain versions, dependency selection, operational branches or published releases.
