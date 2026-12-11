# DB-P01 — bundled font provenance

Reviewed 2026-12-07 against host candidate `85b7e4deae49ae92ab25bef27e105c030f13171d`. Exact Git blob identities and byte counts were compared with pinned Google Fonts distribution trees. These are Git object identities, not independent SHA-256 attestations or maintainer signatures.

| Host asset | Version | Git blob | Bytes | Pinned distribution |
|---|---|---|---:|---|
| `android/app/src/main/res/font/golos_text_vf.ttf` | Golos Text 2.004 | `05ee5ecc570b97818e24e58693662cd8294fdfc9` | 184292 | [Google Fonts](https://github.com/google/fonts/tree/37f2be10a78866be564594309611ec9db1d84e97/ofl/golostext) |
| `android/app/src/main/assets/licenses/Golos-Text-OFL.txt` | OFL 1.1 | `4db2dc99dd31ec2dd9655d3b71565a9959394ab1` | 4394 | Same pinned tree, `OFL.txt` |
| `android/app/src/main/res/font/jetbrains_mono_vf.ttf` | JetBrains Mono 2.211 | `aa310be8b717fe3774f9444dd89d5f4101cc6d10` | 187208 | [Google Fonts](https://github.com/google/fonts/tree/2e05c1cf00a6e4f40a4b931600a90881c26e15cd/ofl/jetbrainsmono) |
| `android/app/src/main/assets/licenses/JetBrains-Mono-OFL.txt` | OFL 1.1 | `821a3dac22aff15a1f1c9689a1d79c45bb58ca39` | 4399 | Same pinned tree, `OFL.txt` |

**Result: 4/4 exact Git blob matches.** Google Fonts version import commits identify upstream Golos Text revision [d321a70](https://github.com/googlefonts/golos-text/commit/d321a70cd12f84603617d4cf5d0e0321c2291dd9) and JetBrains Mono revision [6a005ca](https://github.com/JetBrains/JetBrainsMono/commit/6a005ca77d9202aa12fc277aefa8f5bb4eb7f0cd). The current Golos Text distribution is 2.005 and is not the bundled binary; the historical 2.004 distribution matches exactly. No update or asset modification is warranted by this finding.

Launcher tested revision `d86cc5e1e9b48bb25cd9288fc3c16ef39f9401` has no `.ttf` or `.otf` blobs in its recursive tree. Final APK asset and notice inspection, other asset provenance, corresponding-source and build/test dependency reviews remain separate open tasks. No phase closure or new release.
