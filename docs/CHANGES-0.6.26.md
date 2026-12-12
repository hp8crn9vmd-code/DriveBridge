# DriveBridge 0.6.26 — field-test build

Version code 69; package com.headswap.desk; same signing certificate as v0.6.25.

## Changes since v0.6.25
- When an app cannot be opened on the projected desktop, the app log now records the start route, the app package and the error (`DESKTOP APP start failed`), and records apps that start but do not appear in their window (EV-250). No other behavior change.

## Purpose
Diagnose the owner report that apps do not open on the desktop ("Could not open ... on the desktop"). This build does not fix that problem; it makes the cause visible in the log.

## Not runtime-verified
Built and unit-tested only. Runtime, paired, device and vehicle tests are deferred under EV-234. No performance, compatibility or competitive claim.

## Rollback
v0.6.23 (stable), v0.6.24 and v0.6.25 stay published. Installing an older version requires uninstalling first, which removes local data.
