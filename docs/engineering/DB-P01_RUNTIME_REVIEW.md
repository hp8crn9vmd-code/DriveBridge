# DB-P01 resolved runtime review

Source: [successful inventory run](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47895278938), artifact 16094531753. Inspected both license-report.json files and their module coordinates. Host 35 selected external Maven components; Launcher 2; no unresolved edges or missing POMs. The graph includes metadata/variant/BOM components and does not mean all 37 modules are separate shipped binaries.

| Host component group (exact versions) | Count | POM license evidence |
|---|---:|---|
| AndroidX annotation-experimental 1.1.0; annotation-jvm, annotation 1.8.1; arch core-common/core-runtime 2.1.0; collection 1.0.0; concurrent-futures 1.0.0; core 1.7.0; documentfile 1.1.0; lifecycle-common/runtime 2.3.1; versionedparcelable 1.1.1 | 12 | Apache-2.0 |
| cafe.cryptography curve25519-elisabeth, ed25519-elisabeth 0.1.0 | 2 | MIT |
| com.flyfishxu kadb-android, kadb 2.1.5 | 2 | Apache-2.0 |
| com.github.Flyfish233 spake2-java 1.1.1 | 1 | GPL-3.0 declaration; exact corresponding source and downstream obligations require review |
| com.google.guava listenablefuture 1.0 | 1 | Parent POM guava-parent 26.0-android; Apache-2.0 inherited, exact parent check queued |
| com.squareup.okio okio-jvm, okio 3.18.2 | 2 | Apache-2.0 |
| dev.rikka.shizuku aidl, api, provider, shared 13.1.5 | 4 | MIT |
| org.bouncycastle bcpkix-jdk18on, bcprov-jdk18on, bcutil-jdk18on 1.86 | 3 | Bouncy Castle Licence; review actual license terms |
| org.jetbrains.kotlin kotlin-stdlib 2.4.20 | 1 | Apache-2.0 |
| org.jetbrains.kotlinx coroutines-android, bom, core-jvm, core 1.11.0 | 4 | Apache-2.0 |
| org.jetbrains annotations 23.0.0 | 1 | Apache-2.0 |
| org.jspecify jspecify 1.0.0 | 1 | Apache-2.0 |
| org.lsposed.hiddenapibypass hiddenapibypass 6.1 | 1 | Apache-2.0 |

Launcher: org.jetbrains.kotlin:kotlin-stdlib:2.2.10 and org.jetbrains:annotations:13.0, both Apache-2.0 declarations.

Guava child POM identifies parent precisely: https://central.sonatype.com/artifact/com.google.guava/listenablefuture/1.0 . Parent license evidence: https://mvnrepository.com/artifact/com.google.guava/guava-parent/26.0-android . The Maven Central parent POM is fetched and checked directly by integrity CI. Do not label the absence of a direct child license a missing license.

Bundled scrcpy-server-v4.1 SHA-256 matched the repository NOTICE: deacb991ed2509715160ffdc7907e47b4160eb30d1566217e9047fd5b8850cae.

## Toolchain integrity

Gradle distribution and wrapper checksum source: https://github.com/gradle/gradle-distributions/releases/tag/v9.8.0 . The official release API body and binary ZIP asset digest agree. Pin distributionSha256Sum to bafd5ce9cfaea0fbccfdc8439a1ac42fbd4cd9c89dc9a988228d8a2639a58e6c; check wrapper JAR against 238e777fcddd7e34f9708186085def2abd6e08e658505b38718d79d74c21abd5 before execution. No version change.

Generate candidate SHA-256 dependency verification metadata on an isolated CI runner, archive it for independent source/checksum review, and do not treat generation from currently resolved artifacts as evidence of trust. Review all entries, then commit approved metadata and rerun strict verification in a separate step. No weakening or bypass of verification is allowed. Runtime POM inventory is not a complete compliance or supply-chain audit; test/build transitives, asset provenance, actual packaged notices and corresponding source remain open.
