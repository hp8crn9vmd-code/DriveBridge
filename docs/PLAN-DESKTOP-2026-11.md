# HeadSwap Desktop development plan

Request dated November 9, 2026. Historical starting point before source synchronization: branch `dev/0.5.0-components`, commit `080bb92`, HeadSwap 0.5.0-hud.1 (40). Retain independent profiles and existing DriveDeck modifications. Port original HeadSwap changes after checking their applicability to the virtual desktop.

The target version is **0.6.0**. As clarified by the user, publication on GitHub is allowed only after their manual verification.

**Publication authorized on November 9:** the user explicitly requested release 0.6.0 with a short description of changes. Verified build58 and DriveDeck code333 were selected for release; earlier do-not-publish notes below refer to preparatory stages.

## Current interface refinements following Samsung verification

1. [x] Temporarily disable the head-unit notification shade and its DriveDeck entry point while retaining HUD and phone pairing notifications.
2. [x] Restore one scrollable screen of sections, combine image and phone-display controls, and remove the app submenu.
3. [x] Separate activation from previously completed initial setup; expose permissions through a separate button with ✓/✕ statuses.
4. [x] Display DriveDeck and CarBridge as consecutive cards with independent installation states.
5. [x] Build58 and checks of the new structure/retained settings passed on Android13–17. APK installed on Samsung, reactivation confirmed by HEADSWAP_READY, settings retained. No publication before manual acceptance.

## Initial stage — history before VDM and new interface additions

1. [x] Compare local and remote sources, record the original HeadSwap revision. Analyze the three attached logs and distinguish confirmed failures from hypotheses.
2. [x] Separate the ADB identity `headswap-desk`, including initial pairing and reactivation.
3. [x] Restore wireless CarLife transport with lifecycle and permission management. Distinguish activation Wi-Fi from wireless head-unit connectivity.
4. [x] Add understandable pairing via code entry in a notification. Provide brief initial setup covering permissions, battery and component installation.
5. [x] Compare locking with the original and verify virtual-display retention. Do not substitute bypassing phone protection for genuine locking. Implement supported behavior and explicitly describe platform limitations.
6. [x] Unify head-unit commands: double Back → Home, Navigator voice assistant, and rotation and pressing of hardware controls.
7. [x] Introduce dynamic frame rate and bitrate selection in Mbps. Verify adaptation to encoder, head unit, load and throughput.
8. [x] Add a notification shade with explicit user authorization and an automatic music playback setting.
9. [x] Investigate audio and video delays. Correct queues and timestamps based on measurements, without fixed delay for a particular player.
10. [x] Check the official DriveDeck release and port our modifications to a compatible new version. Add verifiable CarBridge updating from the specified repository without replacing the author's signature.
11. [x] Verify artwork delivery alongside the track title through supported CarLife messages.
12. [x] Refactor the affected module boundaries, remove duplication and unused paths. Preserve settings migration and component compatibility.
13. [x] Build, run unit checks, and test on available Android emulators and the transport test bench. For hardware capabilities, separately record verified results and remaining phone/head-unit checks.
14. [x] Update instructions and the final report. Publication is outside the current request.
15. [x] After functional corrections, replace the icon and service images with the user-provided artwork, verify appearance and rebuild the package. User addition dated November 9, completed after the main matrix.

## Readiness criteria

- Checks cover the Android versions actually supported by the manifest (currently Android 13+), not just the developer's phone version.
- Verify clean installation, updates retaining settings, permission denial, stopping and reconnecting.
- Verify component package, version, source and signature. Original DriveDeck patches are reproducible.
- Notifications, pairing codes, media data and app contents are excluded from publicly accessible diagnostic files.
- Emulator tests are not presented as verification of real Bluetooth/Wi-Fi Direct, hardware lock button, car microphone or instrument cluster.

## History of early builds and evidence (before VDM)

- At the start, the plan was created before changes and the working tree was clean. The local version was already newer than 0.4.0, so the existing 0.5.0 with the independent component API serves as the baseline.


- Sources synchronized from `origin/main`, 0.5.1 code42 (`e5c0bd6`). Work proceeds in `codex/desktop-connectivity-media`. Original pinned at `8ab72c8846e7777ac355ae6260ab1ce78cba0af4`.
- Verified DriveDeck 0.6.9 code331 and CarBridge 0.52-headswap.2 code2 releases. Checksums match the GitHub API. Public CarBridge certificate SHA-256 `4cb7c733435e69d2da1056711aa97021dfd5fd0235863cf76dc96c3406887d52`.
- Actual initial pairing through a notification on disposable Android 17 completed with access ready; the new Android record is named `headswap-desk`.
- Extracted common policies for wireless startup, hardware input, display independence, FPS regulation, audio-queue limits, PCM clocks and notification models. DriveDeck 0.6.8 and 0.6.9 adapters are selected by the exact original checksum and validate the contract before modifying the APK.
- Integrated build 19: APK and instrumentation APK built; 1185 unit tests, 0 errors, 27 skipped; lint — 0 errors. Corrections addressed loss of child-window focus, premature cessation of audio waiting, unbounded PCM queue and a bitrate-application race discovered during verification.
- Historical pre-VDM backend result: Android13–16 retained independence under PIN lock, Android 17 returned shared group0. The new VDM path resolves this defect, which no longer describes current Android Desktop; positive results are below.
- The initial Android13–17 implementation matrix was completed; later changes require their own regressions. Final functional build 21 passed 1188 unit tests (0 errors, 27 skipped) and lint without errors. Fullscreen Settings and return via an actual Home touch in DriveDeck were additionally inspected visually on Android 14.
- Tasks requiring a real vehicle remain in manual acceptance: Bluetooth/Wi-Fi Direct of the specific head unit, its microphone, artwork display in the instrument cluster, and resulting decoder/audio delay. Emulator and protocol checks do not replace these results.
- After the functional matrix, the original user PNG was applied without changing its contents. Replaced adaptive icon, home and initial-setup images, notifications and video-stream placeholder. A monochrome head-unit and phone symbol is used for the status bar.
- Final build 23: APK 0.6.0 code43, 1188 unit tests, 1161 passed and 27 skipped because AA certificates were unavailable; no errors. Lint: 0 errors, 141 warnings. Android 14 inspection covered the home screen, initial setup, actual pairing notification, adaptive icon and waiting frames at 1280×720, 1024×768 and 640×480. APK, instructions, DriveDeck patches and checksums prepared in a local package; publication postponed.

## Repeat audit requested by the user

The repeat audit began from local commit `511f74a`, without publication. The history below is retained; the current result refers to build 47. Implementation and successful emulator testing are not equivalent to satisfying a hardware requirement on all firmware.

1. [x] Compare original HeadSwap and official component releases again.
2. [x] Independently check all 16 requirements against code, call paths and primary results; identify limitations and actual defects.
3. [ ] Correct confirmed defects and perform the corresponding regression checks.
4. [x] Assess the actual refactoring scope and remaining architectural limitations; do not substitute mechanical rewriting for verification.
5. [ ] Prepare a status table for each requirement and update the local 0.6.0 package if changes occur.
6. [x] At the user's additional request, recheck the latest original HeadSwap release: date and tag, changes relative to studied sources, and applicability of fixes to our profiles. Checked 4.1.1 (`43c32c6a`); results in `UPSTREAM-RELEASE-0.6.0-REVIEW.md`. Release wording was compared with code; no new mandatory transport/media/input ports beyond the examined baseline were identified.

## Mandatory continuation: Android 17 locking

The user clarified that independent head-unit operation during genuine phone locking is mandatory. Panel blanking does not fulfill this requirement. Final 0.6.0 packaging is postponed until the original working VDM mechanism is verified and adapted; publication remains prohibited until manual acceptance.

1. [x] Reproduce the original VirtualDevice on disposable Android 17: standard CDM associate without synthetic restore, separate group1, genuine PIN/keyguard and panel OFF, continued new frames and touch. Evidence: `../artifacts/runtime-qa/0.6.0-vdm/api37-pin-lock-positive.json`. The test-created association and test PIN were removed, original roles retained. This is initial proof of the mechanism; subsequent production integration was verified separately.
2. [x] Integrate a common backend for Android Desktop/DriveDeck parent and child windows. Retain ownership checks, producer termination before Surface release, IME and protocol17 input handling. Do not mix isolated and ordinary displays within one session.
3. [x] Integrate host lifetime and recovery with main activation. Samsung42 confirmed phone activation and recovery after USB reset using retained pairing/an available TLS listener without a computer. Global TCP 5555 is not enabled; recovery is not guaranteed without a listener. New shared app/notification UI is tested separately in build47.
4. [ ] Complete final regressions and package after VDM: baseline PIN/input/audio/IME checks and Samsung42 physical lock/USB recovery are already confirmed. New build47 fullscreen/notification/setup changes are still being tested; the package is not sealed yet.

The completed pre-VDM pass is preserved separately: main APK build33 (`e6e5b32dff72354005486f74e995a472502c4d559e14da44e6a627fdb704e021`), QA build34, 35 successful version/instrumentation-check-group combinations on API33–37. Primary files and hashes are listed in `../artifacts/runtime-qa/0.6.0-audit/matrix-main33-qa34.json`. This is a checkpoint, not a claim that Android 17 independent locking is ready.

## User addition: notifications and regressions before manual acceptance

All items refer to 0.6.0; publication remains postponed.

1. [ ] Complete code333 runtime verification: opening the shade from the upper-left DriveDeck status area is implemented; earlier code332 remains a separate verified checkpoint.
2. [ ] Complete runtime verification of opening a card: only a current Activity PendingIntent from the same publisher/UID/user in the app's own fullscreen host is implemented; canceled/foreign actions and PIN are rejected. Build47 checks are pending.
3. [x] Compare navigation with 0.5.1 and correct the VDM UID/attribution and phone-lock guard regression. Samsung46 confirmed actual Yandex Assist and changing CarLife NAVI packets. Physical Honda remains subject to manual acceptance; this item does not mean it passed.
4. [ ] Complete investigation of the full latency path: raw VDM/PIN input passed a three-minute test without increasing delay; this is not a test of encoder/CarLife/receiver buffers. Continue transport-bench and head-unit measurements without fixed compensation.
5. [x] Add custom Mbps and resolution values with bounds checking and persistence; build47 unit checks passed.

### Current checkpoint: build47

- Build and QA ready. 1247 unit tests, 0 failures/errors, 27 AA skips; 7 SDK tests; lint: 0 errors / 156 warnings. New notification and shared pairing-form runtime checks are not yet declared passed.
- Samsung42: phone activation, actual side-button/PIN lock, image and touch on VDM; USB reset recovered through a new TLS endpoint and retained keys with the same app PID. Music received pause/resume ACK. Wi-Fi/wireless debugging remained enabled; TCP 5555 and computer commands were not used.
- Samsung46: HUD reader reads an actual Yandex card under PIN lock. Transmission confirms direction change 3→12 and distances 2000/2100/2200 m. This does not prove vehicle movement or output on a physical Honda.
- AUTO: USB takes priority; without a configured head unit, USB waiting remains. When transport changes, a new session starts after the previous one closes. Unit guards PASS; real wireless head unit and handoff await manual verification.
- Home menu reorganized into Connection → Profile → Connection type; initial setup appears above these before activation. Re-entry, hiding the block after confirmed access and a common app/notification attempt are implemented. Updated runtime transitions are still under test.
- Previous matrices/packages remain historical. Final 0.6.0 package is not sealed; GitHub publication is not authorized before manual acceptance.

Primary files: `artifacts/0.6.0-local/samsung-vdm/phone-activation42-sanitized.txt`, `physical-lock42-summary.json`, `usb-replug42-logcat.txt`, `HeadSwapDesk-build46-current.log`; AVD `artifacts/runtime-qa/0.6.0-vdm/api37-latency-summary-build45.json`. Overall current status: [AUDIT-0.6.0.md](AUDIT-0.6.0.md).

## Settings redistribution by section — November 9

- [x] Compare the complete set of previous settings and actions, retaining their handlers and value keys.
- [x] Add seven pages and a common list with current values. Keep profile, connection and activation on the home screen.
- [x] Preserve visibility of dependent settings; explain unavailability rather than hiding the timer and blanking method.
- [x] Retain navigation history, section and scrolling when recreating the Activity; update instructions.
- [x] Verify build, large text, row accessibility and actual actions on Android 16/17 (main53/QA54).
- [x] Verify Android 13 and corrected disabled pairing-channel status: actual system switch, channel navigation and status restoration (main55).
- [x] Verify fullscreen Back and notifications on Android13/14/16/17; prepare local build55 package with both APKs and instructions. Publication remains postponed.

## Repeat audit of 19 requirements

- [x] Compare each item with source and primary results; remove stale pending notes from the report.
- [x] Check official DriveDeck/CarBridge releases and actual availability of CarBridge APK with size/SHA.
- [x] Close the Android15 gap: new Settings and notifications on main55/QA56, including hardwareBack, pass.
- [ ] Unfinished functional requirements and hardware acceptance are listed in AUDIT-0.6.0.md; they are not declared completed by this audit checkmark.
