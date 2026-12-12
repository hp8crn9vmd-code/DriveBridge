# DriveBridge 0.6.25 — field-test build

Version code 68; package com.headswap.desk; same signing certificate as v0.6.24.

## Changes since v0.6.24
- Diagnostic logs keep ASCII digits on phones set to Arabic or other non-Latin languages (15 log lines; EV-248). No other application behavior change.
- `NOTICE.txt` in the APK now discloses the DriveDeck companion handling and the attached SPAKE2-Java source (EV-247).
- The release also attaches the GPL-3.0 source of SPAKE2-Java 1.1.1 and the notice file.

## Not runtime-verified
Built and unit-tested only. Runtime, paired, device and vehicle tests are deferred under EV-234; the field test this build is for is the first runtime check. The Xiaomi Android 16 activation problem stays open until activation reaches READY on that device. No performance, compatibility or competitive claim.

## Rollback
v0.6.23 (stable) and v0.6.24 stay published. Installing an older version requires uninstalling first, which removes local data.
