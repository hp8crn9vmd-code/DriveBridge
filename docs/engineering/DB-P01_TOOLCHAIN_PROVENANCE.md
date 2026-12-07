# DB-P01 — build toolchain source and license evidence

Reviewed 2026-12-07 against the staged strict-preparation pair. Scope: principal declared toolchain releases only, not every transitive build dependency, bundled third-party work or executable provenance.

| Tool | Version | Evidence | Status |
|---|---|---|---|
| Kotlin | 2.4.20 | [Pinned source license](https://github.com/JetBrains/kotlin/blob/890ac1d94fdb80eb85f0eeb5be5e4352df987b2f/license/LICENSE.txt) | Apache-2.0 primary license inspected |
| Kotlin | 2.2.10 | [Pinned source license](https://github.com/JetBrains/kotlin/blob/c448af19ded1b1a4e96e9af6412cd9acb100ce1a/license/LICENSE.txt) | Apache-2.0 primary license inspected |
| Gradle | 9.8.0 | [Pinned source license](https://github.com/gradle/gradle/blob/a927be5e08efe79e0b87ada06c762dde6bb9f8b8/LICENSE) | Apache-2.0 primary license inspected |
| Android Gradle Plugin | 9.4.1 | [Google official API reference](https://developer.android.com/reference/tools/gradle-api?authuser=610), [artifact catalog](https://mvnrepository.com/artifact/com.android.tools.build/gradle/9.4.1) | Release identified; catalog declares Apache-2.0; exact primary POM/source review pending |

Both Kotlin license files have identical Git blob identity d645695673349e3947e8e5ae42332d0ac3164cd7. The Kotlin upstream [third-party license inventory](https://github.com/JetBrains/kotlin/blob/890ac1d94fdb80eb85f0eeb5be5e4352df987b2f/license/README.md) explicitly documents separately licensed code. Primary Apache-2.0 declarations do not establish all licenses of the distributed compiler or plugin JARs.

The [official Gradle distribution release](https://github.com/gradle/gradle-distributions/releases/tag/v9.8.0) was re-queried: release body and ZIP asset SHA-256 agree on bafd5ce9cfaea0fbccfdc8439a1ac42fbd4cd9c89dc9a988228d8a2639a58e6c; official release body declares wrapper JAR SHA-256 238e777fcddd7e34f9708186085def2abd6e08e658505b38718d79d74c21abd5. These match the staged wrapper pin and strict preflight expectation. Previous CI verified actual wrapper JAR bytes; this review does not re-download the distribution or independently re-run wrapper verification.

Direct retrieval of the exact AGP POM from Google Maven and of the Kadb module descriptor from Maven Central was unavailable in the web retrieval environment. Do not misreport this as a digest mismatch. The existing Kadb run 47899645501 was queued at inspection, and the published consistency gate remains 480/481.

No version, operational source, or dependency verification metadata changed. Remaining: actual complete report, exact AGP primary artifact evidence, remaining transitive license/source/notice review, final paired strict execution and packaged APK verification. Do not infer runtime conflict solely from distinct Kotlin versions in the two projects.
