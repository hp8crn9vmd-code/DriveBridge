# DriveBridge 0.6.27 — field-test build

Version code 70; package com.headswap.desk; same signing certificate as v0.6.26.

## Changes since v0.6.26
- Apps open on a portrait desktop. App windows were limited to 1920x1080 landscape, so on a portrait desktop such as 800x1168 every app failed with "Could not open ... on the desktop". The limit now applies to the long and short side in either orientation (EV-251).

## Not runtime-verified
Built and unit-tested only; the fix has not yet been run on the device. Runtime, paired, device and vehicle tests are deferred under EV-234. No performance, compatibility or competitive claim.

## Rollback
v0.6.23 (stable) and v0.6.24–v0.6.26 stay published. Installing an older version requires uninstalling first, which removes local data.
