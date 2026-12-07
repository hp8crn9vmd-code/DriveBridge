# DriveBridge 0.6.20 - Independent Launcher integration

- Integrates the independent DriveBridge Launcher with a versioned split-window contract and authenticated display ownership.
- Supports two distinct live application windows, touch routing through the parent display and verified relaunch of the two selected apps after reconnect.
- Adds local verified legacy companion preparation and stricter installed component update checks.
- Retains USB and optional wireless behavior, and the existing activation-compatible production signing policy.

Two API 36 emulator integration cycles passed: [cycle 12](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47869484563) and [cycle 13](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47871516598). Together: 137 placement/render stability samples, eight parent touch deliveries, and two reconnect recoveries. See docs/qa/launcher-integration-verified-baseline.md.

This is not a claim of physical vehicle compatibility, full third-party app internal state restoration, or complete display group isolation. The production certificate is retained. Android debuggable remains explicitly enabled for authorized run-as activation; use only trusted debugging hosts. The candidate must pass signature continuity, English inventory, APK metadata, unit tests, companion verification and an actual signed upgrade from 0.6.19 before publication. No release is published by the candidate workflow.
