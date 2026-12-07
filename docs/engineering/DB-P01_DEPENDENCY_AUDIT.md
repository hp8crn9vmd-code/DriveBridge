# DB-P01 dependency and attribution review

**Status: IN_PROGRESS.** Static review on 2026-12-07, exact candidates:
- Host: 8d67f86225e83ec85915382f5f47942f1cb274a6
- Launcher: 65197b8f2e6b1ec1c5ec2a6a815de5be1a076cd6

## Direct declarations and repository evidence

| Component | Version | Scope | Evidence / review status |
|---|---|---|---|
| DriveBridge and Launcher | candidate | source | GPL v3 texts present; unchanged from stable ancestors |
| Shared desktop-panel SDK | 1.0.0-dev | runtime | Seven main files exact blob parity; GPL attribution retained, now jointly extended |
| AndroidX Core | 1.7.0 | host runtime | Direct Gradle declaration; selected transitive graph and upstream licenses pending |
| AndroidX Annotation | 1.8.1 | host runtime | Direct Gradle declaration; selected version/license pending |
| Shizuku API and provider | 13.1.5 | host runtime | MIT per bundled NOTICE and license |
| Kadb | 2.1.5 | host runtime | Apache-2.0 per bundled NOTICE and license; Dadb/libadb-android/SPAKE2 attribution and transitive graph need review |
| kotlinx-coroutines-android | 1.11.0 | host runtime | Direct declaration; upstream license review pending |
| scrcpy-server | 4.1 | bundled binary | Apache-2.0 per bundled notice; declared SHA-256 to verify in CI |
| Golos Text, JetBrains Mono | bundled | font resources | OFL texts present; confirm exact asset provenance |
| JUnit | 4.13.2 | tests | Direct test declaration in both repositories; test/build tools are distinct from shipped runtime |
| org.json | 20240303 | host tests | Direct test declaration; test-only license review pending |
| AGP / Kotlin Gradle plugin / Gradle | 9.4.1 / 2.4.20 / 9.8.0 | build tooling | Versions declared; separate build-tool provenance and distribution integrity review pending |
| Open-Meteo | service | optional weather | CC BY 4.0 data attribution recorded in Launcher NOTICE; check current usage/attribution before release |

Launcher app declares only the local SDK as its direct runtime dependency. Do not infer that no third-party code is present from the declaration alone.

## Findings

1. Launcher NOTICE and SDK build comment still describe the vendored SDK as unchanged from the historical upstream revision. Preserve upstream credit, identify the jointly modified SDK and the original source commit. A documentation-only correction must be integrated after the pinned joint test; do not mutate the running candidate.
2. The current candidate trees do not contain Gradle verification-metadata.xml or a wrapper distribution SHA-256 property. This is a supply-chain integrity gap, not proof of compromise. Review trusted checksums and strict dependency verification in a dedicated follow-up before stable release; never blindly trust generated fingerprints.
3. The pinned audit workflow resolves releaseRuntimeClasspath for both candidates, records the actual selected modules and direct POM license declarations, and verifies the bundled scrcpy checksum against the repository NOTICE. Unknown, inherited and ambiguous licenses require human/source review. POM declarations are not a legal compliance determination. The inventory does not cover test/build transitives, nested binaries, or all asset provenance; those remain explicit review items.
4. Raw private HSD logs and credentials are not used or uploaded. Only candidate metadata, dependency graphs and public Maven POMs are emitted.

## Acceptance

- [x] Inspect declared runtime and test dependencies, existing notices and binary/font inventory.
- [x] Preserve stable license files and identify stale attribution wording.
- [ ] Obtain resolved runtime inventory and review every selected component and missing POM against upstream evidence.
- [ ] Verify bundled binary SHA-256 and asset provenance.
- [ ] Review build/test-only dependencies, dependency integrity and wrapper distribution verification.
- [ ] Correct SDK attribution in Launcher and check shipped notices.
- [ ] Record exact results in the canonical evidence ledger. Do not claim full license acceptance until review is complete.

The audit branch is separate from the paired integration run. No production source or release changes.
