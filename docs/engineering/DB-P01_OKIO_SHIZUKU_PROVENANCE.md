# DB-P01 — Okio and Shizuku source evidence

Reviewed archived runtime inventory artifact 16094531753. Both Okio 3.18.2 POMs identify `lysine-dev/okio` as SCM (the historical square/okio URL redirects). The annotated tag `parent-3.18.2` dereferences to `9403a094ac98d5a6ba8bad4ec3301399796fad67`; [exact license](https://github.com/lysine-dev/okio/blob/9403a094ac98d5a6ba8bad4ec3301399796fad67/LICENSE.txt) is Apache-2.0, blob `d645695673349e3947e8e5ae42332d0ac3164cd7`. Added unmodified license and attribution.

All four Shizuku 13.1.5 POMs identify RikkaApps/Shizuku-API and MIT. No exact version tag was retrieved. Source commit [fc653fa](https://github.com/RikkaApps/Shizuku-API/commit/fc653fa67b73388be5643763d30a5b11fec2c7cb) changes SERVER_PATCH_VERSION from 4 to 5 while SERVER_VERSION is 13; its license blob `2a0584412ec48f8f6aae5cb6a5a6b2a604cfb789` matches the already bundled license and current upstream license. This is version-related historical source evidence, not proof that Maven artifacts were built from that exact commit. Preserve attribution; exact publication source linkage remains open.

Final strict workflow now checks 14 specified packaged license/notice files. Not executed. No new source-to-binary proof or checksum match is claimed, no dependencies or operational code changed. Kadb remains pending.
