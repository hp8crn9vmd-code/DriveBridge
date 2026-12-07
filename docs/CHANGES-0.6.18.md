# DriveBridge 0.6.18 - Independent diagnostics

Includes all production fixes in 0.6.17. Separates live DriveBridge diagnostic version handling from historical upstream version thresholds, retains symptom detection and preserves legacy fixture behavior. Diagnostic display text refers to the DriveBridge release channel without recommending nonexistent upstream version numbers. Regression tests cover the independent and historical version policies.

Android 13 minimum; transport, authentication, audio, touch and video engines and permission identifiers remain unchanged. Optional DriveDeck uses the verified matching-certificate local preparation process; third-party binaries are not redistributed. Physical vehicle testing is excluded. Production signing continuity is checked against 0.6.17. Main is fast-forwarded only after the signed release is successfully published, and never forcibly updated.

See FUNCTIONAL-LOCALIZATION-REVIEW.md for review scope.
