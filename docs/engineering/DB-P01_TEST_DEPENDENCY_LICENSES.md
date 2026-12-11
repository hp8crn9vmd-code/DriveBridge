# DB-P01 — pinned test dependency license review

Reviewed 2026-12-07. Parsed actual generated verification XML (artifact 16094913349), prior resolved runtime inventory (16094531753), and published consistency report (16096096034). The following exact test-related components are present in verification metadata and absent from the prior release runtime inventory. This does not yet establish final APK contents.

| Coordinate | Host | Launcher | Source license at exact release |
|---|---|---|---|
| junit:junit:4.13.2 | Yes | Yes | [EPL 1.0](https://github.com/junit-team/junit4/blob/05fe2a64f59127c02135be22f416e91260d6ede6/LICENSE-junit.txt) |
| org.hamcrest:hamcrest-core:1.3 | Yes | Yes | [BSD 3-clause terms](https://github.com/hamcrest/JavaHamcrest/blob/36d525e1e425006939a77aec5183aecd7c775b05/LICENSE.txt) |
| org.hamcrest:hamcrest-parent:1.3 | Yes | Yes | Parent POM, not a shipped executable; same upstream project |
| org.json:json:20240303 | Yes | No | [Public Domain declaration](https://github.com/stleary/JSON-java/blob/f9b5587c87aaf02e4a5ed1991d48d6c05993624a/LICENSE) |

Source tags resolved to exact commits: JUnit `r4.13.2` -> `05fe2a64f59127c02135be22f416e91260d6ede6`; Hamcrest `hamcrest-java-1.3` -> `36d525e1e425006939a77aec5183aecd7c775b05`; JSON-java `20240303` -> `f9b5587c87aaf02e4a5ed1991d48d6c05993624a`. Inspected license texts at these revisions. JSON-java's exact version declares public domain; do not infer older JSON license restrictions from historical releases.

All seven unique artifact entries belonging to these four coordinates report MATCH in the earlier published checksum report (three JARs and four POMs). This is not new independent artifact verification or binary/source reproducibility proof. Do not apply test-only license conclusions to shipped runtime code without examining final configuration graphs and packaging. Preserve upstream notices if any test binary is redistributed. No changes to dependency versions, application source, tests, or release artifacts. Remaining build/toolchain and runtime source/notice obligations remain open, as does the pending Kadb artifact verification.
