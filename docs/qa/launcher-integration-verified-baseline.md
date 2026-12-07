# Verified Launcher integration baseline — cycle 12

Result: PASS, December 7, 2026, API 36 emulator.
- Host commit: a48e31f33f1e6798d4a306f2385bc1c4485d3e55.
- Independent Launcher commit: 35075c36ad600a3e3bd62266a840f98c7a12ff67.
- [Workflow run 47869484563](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47869484563)
- [Evidence artifact 16082761679](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47869484563/artifacts/16082761679).

| Measurement | Initial | Reconnect |
| --- | ---: | ---: |
| Parent display | 3 | 7 |
| Launcher display | 4 | 8 |
| Settings display | 5 | 9 |
| Standalone fixture display | 6 | 10 |
| Continuous placement/render samples | 34 | 34 |
| Fixture color coverage | 46.59% | 46.59% |
| Fresh observed record (epoch ms) | 1796662102144 | 1796662133293 |
| Parent and children ownership | PASS | PASS |
| Parent touch changes fixture and restores color | PASS | PASS |
| First pane retained after touch | PASS | PASS |

Both 1280x720 screenshots are in the evidence artifact. The crash buffer file is empty. Distinct app UIDs and ownership negative controls passed. Reconnection used the observed record without re-seeding. SDK comparison, shell syntax check, host unit tests and APK builds passed. The old Kotlin test fixture crash was resolved by an independent Java-only test APK.

## Scope and remaining checks

This establishes actual composed split rendering, touch and relaunch of the two selected apps on the local Android 16 emulator. It does not certify physical CarLife, restoration of third-party internal state, hidden framework display-group isolation, all Android versions or long-duration road operation. The independent read-only ownership diagnostic returned UNAVAILABLE; production authenticated ownership checks passed. Do not describe the diagnostic itself as an ownership match.

The subsequent fixture-preflight branch adds only QA preflight and strict XML record checks; it needs its own verification. Preserve the successful host/Launcher commit pair as the regression baseline.
