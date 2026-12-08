# DB-P01 — runtime POM evidence reconciliation

Reviewed 2026-12-07. Compared the SHA-256 of every archived runtime POM byte-for-byte against its exact literal POM coordinate in the published consistency report. Runtime inventory ZIP 16094531753 SHA-256 1bc3fe6faa178ded72ef50039bb2678d63ee6aca34dc9be32d70e88341312fe8 matches GitHub artifact metadata; checksum report ZIP 16096096034 local SHA-256 4bc2561bc4a2f488a998df357145426390f65430d70d9f46d62fdb9a9f90f7fe.

| Scope | Archived POMs | Exact published report match | No literal POM entry | Mismatch |
|---|---:|---:|---:|---:|
| Host | 35 | 13 | 22 | 0 |
| Launcher | 2 | 1 | 1 | 0 |
| Total | 37 | 14 | 23 | 0 |

The 23 files below are present in the earlier license inventory but their literal POM artifact coordinates are absent from the later verification report. This is not a Gradle dependency failure: Gradle may resolve module descriptors instead of POMs. The hashes below identify the archived bytes, not independently verified upstream digests. Review exact published POMs separately for license evidence; do not append these hashes automatically to verification metadata or change the 481-entry denominator.

| Component | Archived POM SHA-256 |
|---|---|
| androidx.annotation:annotation-experimental:1.1.0 | 550a6601e1af47cf99501cc6cc15d1ebe9cef17b51e5dd58b6ab6c23568ef7a9 |
| androidx.annotation:annotation-jvm:1.8.1 | d49203733aa6fae046c3a3de4e796eed347595755486a64273989844759750b4 |
| androidx.annotation:annotation:1.8.1 | b71225974ec087eb96c25ef6819f55b1c22f530e85ca446ba735fb66ed04ff5c |
| androidx.core:core:1.7.0 | 6c4e7ff09a769cf49ec56705c02ca5caaa25fb2b035e2a3135f1d9787c61702c |
| androidx.documentfile:documentfile:1.1.0 | f3d68f5cc51f74d5415eefa617b5e6539aa89a941525762940a812e78415e4a8 |
| androidx.lifecycle:lifecycle-common:2.3.1 | 8cd23d889a14095c6ce16840d29b1a6388fa5e115144c1309d4d6d469c1bc351 |
| androidx.lifecycle:lifecycle-runtime:2.3.1 | b4442a84fc397edb2e908a1fdf713c6ae7d3a87641a09ee13d10ec8ee10b331f |
| com.flyfishxu:kadb-android:2.1.5 | 78cf4c3b65313f41f9883fb8fcf7b1690eee7c5bbcba40761d3c7e47bf33696b |
| com.flyfishxu:kadb:2.1.5 | ef3fbbd5df0ce365b98004409eea4f2c0eb56cbd683cde329e3e03892748b903 |
| com.github.Flyfish233:spake2-java:1.1.1 | 3ad42618b40d078fa90ccae5c176b07c39e148cf407fcdb43c46e3effc20b7e0 |
| com.squareup.okio:okio-jvm:3.18.2 | 94ef678c6c26f04c380a902951174f216bbae4d3f1bfc421e1830f9aac556d28 |
| com.squareup.okio:okio:3.18.2 | d63868feb53befeae594494d329bfaabd58cd9c6f0818b1a1daab89ed204b786 |
| dev.rikka.shizuku:aidl:13.1.5 | 068afe284102d3629562e6807423f6d1c8a4eb3dfa62fe241c7163633daaef3a |
| dev.rikka.shizuku:api:13.1.5 | 1e9d3b6f3a9b95580433f0486f3debb84c42f250e1fdc43a9fdcf121e14bd751 |
| dev.rikka.shizuku:provider:13.1.5 | 3413e9812ea3c3842212aa6eb04b8a785dfc25a2e114a972a0cead1ca003cd46 |
| dev.rikka.shizuku:shared:13.1.5 | 90a416caf523964cec3e533c0f2e9a96ecd5edc0f66888758fd80c285a2f1f7e |
| org.jetbrains.kotlin:kotlin-stdlib:2.4.20 | bd69b382dba8e2b7ae3846375eb2f1389017eb908987277051ae4e3acec8c938 |
| org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0 | 224567420d3e0ed5fef40f789fded45dfd51b162319e28d77d3c9a8dec4821b8 |
| org.jetbrains.kotlinx:kotlinx-coroutines-core-jvm:1.11.0 | dd54b97aa3fab91fc24f5df2916c22be9429a339d2f45b7ff092332f6c19dc39 |
| org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0 | 41b6e78c1b0d11bc99de795390df9e4ece64dc113f482d6e308f1b7a421c1d30 |
| org.jspecify:jspecify:1.0.0 | cdab929a3b95211f43d2090c5e2d0dfe8465960e378bc32b35841dab324433a6 |
| org.lsposed.hiddenapibypass:hiddenapibypass:6.1 | 55109914ea9c6ef31c903198e9af0b671be208412a1539bfab025ff47d9f9597 |
| org.jetbrains.kotlin:kotlin-stdlib:2.2.10 (Launcher) | 454ba507a3d36b4ac253df6df96f8739bd26ea19df3f332b10b13f2c5715f787 |

Maven Central's [Kadb Android catalog](https://central.sonatype.com/artifact/com.flyfishxu/kadb-android/2.1.5) confirms AAR packaging, Apache-2.0 declaration and richer Gradle metadata. The [Kadb catalog](https://central.sonatype.com/artifact/com.flyfishxu/kadb/2.1.5) confirms publication. This is declaration evidence, not a byte hash. The direct module URL could not be fetched in the web environment, and a separate local HTTPS attempt failed DNS resolution. No actual AAR digest obtained. The existing report still shows the module descriptor MATCH, the logical kadb.aar UNAVAILABLE, 480/481 matched overall. The [queued run](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47899645501) points to the earlier retry SHA 5a0967d; no new run for routing fix c746ab39 was visible at inspection. No additional CI was started.

No production source, dependency selection, approved verification XML or release change. This is a separate evidence reconciliation, not a new mandatory Gradle gate, and not a full license compliance determination.
