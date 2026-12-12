# DB-P12 Power & Recovery — preflight

Status: IN_PROGRESS (2026-12-12). Tracking: [DriveBridge #11](https://github.com/hp8crn9vmd-code/DriveBridge/issues/11). Plan: [MASTER_PLAN](MASTER_PLAN.md) section 08 ("Power and continuity"). The owner approved DB-P12 on 2026-12-12.

## Scope (issue #11, plan section 08)

Power:
- Keep projection with the phone display off or locked where supported, without defeating device security.

Continuity:
- Keep task and workspace records with ownership and freshness checks.
- Resume compatible tasks after a USB disconnect and reconnect, or a phone or head unit restart, where possible.
- Keep task restore separate from app-internal playback or route restore. Do not fabricate continuity.

Recovery:
- Recover audio and input.
- Release resources.
- Prevent duplicate sessions and stale callbacks.

Updates:
- Use verified update checks and Android's permitted installation flow.

Acceptance (issue #11):
- 50 reconnects, lock and unlock, interruption, restart, and 2 h and 8 h soaks.
- App-internal state distinguished from restored tasks.
- Exact commits, runs, measured results and limitations recorded.

**Runtime.** Under the owner's scoped release exception (EV-234), the runtime items above (reconnect counts, lock and unlock, restarts and soaks) are deferred until after the first stable release. Steps here are code-level, with unit and build evidence.

## Inventory on main (not completion)

| Plan item | Present | Gap or open |
| --- | --- | --- |
| Projection with the phone screen off or locked | `PhoneScreenIdleController` hands phone-panel OFF requests to the existing panel lease. `DesktopPowerDiagnostics` observes power and lock state without changing policy. Three sleep and wake cycles passed on an earlier build (EV-129) | Not reviewed as a whole for keyguard safety (step 2). No locked-phone run on the current main |
| Short USB disconnect | The desktop and Android Auto bridge keep an 8 s grace (`BridgeHost.GRACE_MS`) and are adopted by the next USB session | Grace adoption is not covered as a model with tests (step 3) |
| Reconnects | 50 local reconnects and a helper reconnect passed on older builds (EV-093, EV-095, EV-105) | None on the current main (deferred) |
| Duplicate sessions and stale callbacks | `ServiceStartOwnership` (main-looper service start ownership), notification action epochs, `VdmRecoverySchedule` bounded recovery, launcher `SessionEpoch` | No single list of guards and their tests (step 3) |
| Resource release | `OwnedResources` with teardown check and stale lease reclaim (EV-189); memory pressure responder (DB-P04) | Soak behavior is not measured (deferred) |
| Task and workspace records | Launcher: observed split resume record (`SplitResumePolicy`), saved workspaces and observed-step restore (`WorkspaceRestore`, EV-219) | Ownership and freshness are not reviewed across host and launcher together (step 1) |
| Task restore separate from app state | The launcher restores windows only; it does not claim playback or route state | Not stated in the user interface (step 1) |
| Audio and input recovery | Audio outages and recovery time in telemetry (EV-206); input ingress stage (EV-202) | Recovery after reconnect is not tested as a sequence (step 3) |
| Crashes | `CrashLog` records uncaught exceptions locally | Restart-after-crash behavior is not reviewed (step 3) |
| Verified updates | Host: daily check of the fixed repository's stable releases, browser download of the exact asset, and Android's installer with its signature check. Launcher: checksum and signing-identity verification before staging (DB-P11, EV-236) | Host does not check a checksum before the installer (step 4) |

## Steps

1. **Continuity records.** Review every stored task or workspace record in both repositories for an owner (session or package), a freshness bound, and a clear rule that restore reopens windows only. Add any missing bound with tests. Where the restore reaches the user, say plainly that app content such as playback position or route comes from the app itself.

   **Done (EV-238).**
   - Host: no stored task or workspace record.
     - The split state sent to the launcher is a live observation, not persisted.
     - Desktop pins are user choices, not task records.
     - The last head unit size is a display preference.
   - Launcher:
     - **Short-reconnect split resume:** saved only from an observed pair; eligible for 5 minutes; a backwards clock makes it ineligible; cleared on failure, exit, reset or a stale observation (`SplitResumePolicy`, existing tests).
     - **Saved pairs and Custom Workspaces:** user-owned, restored only on user action, with uninstalled apps hidden.
   - Fixed ([launcher PR #43](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/pull/43)): a short-reconnect resume was silent. It now says the last two apps were reopened and that each app restores its own content. The workspace restore message says the same.
   - Limitation: the resume record is not bound to a specific head unit; it is bounded to 5 minutes.
2. **Screen-off and lock safety review.** Code-level review of `PhoneScreenIdleController`, the panel lease and the delegated panel paths:
   - no keyguard dismissal or disabling;
   - no wake lock held beyond the session;
   - the projected display stays independent of the phone panel state.

   Record findings and fix defects with tests.

   **Done (EV-239).** Every wake lock and lock-screen flag in the host was reviewed.

   Checked, no change:
   - **Lock screen:** no keyguard dismissal or disabling exists. `setShowWhenLocked(true)` is used only by the three desktop activities, and each finishes at once unless it runs on a registered secondary display:
     - `AndroidDesktopActivity` requires a display ID above 0;
     - DriveDeck and notification fullscreen activities require a registered embedded parent, and the registry requires a display ID above 0.

     The phone's own lock screen is therefore never covered. The phone wake window sets `showWhenLocked` and `turnScreenOn` to false.
   - **Phone panel blanking** (`DelegatedPanelAccess.mayBlank`) refuses while the keyguard or device is locked. Its screen wake lock is not reference counted and has a release path.
   - **Other wake locks:**
     - per-display locks are released on unregister and close;
     - the DeX panel restore lock is released on restore;
     - the phone idle guard is timed (5 s);
     - `FLAG_KEEP_SCREEN_ON` is restored to its previous value.

   Fixed:
   - **Session wake lock lapsed after 4 h.** The bridge session's partial wake lock was acquired with a 4 h timeout and never renewed, so longer drives and the 8 h soak ran without it. It is now non-reference-counted and renewed every hour while the service owns it (`SessionWakePolicy`).
   - **Wake lock kept after destroy.** `onDestroy` did not release the session wake lock (only `finish()` did). A destroyed service kept it until the timeout. It now stops renewal and releases it.

   Evidence: `SessionWakePolicyTest` (2 tests: no lapse for 0–72 h sessions; the old unrenewed lock lapses after 4 h); host unit tests 1,541/0.

   Limitation: not run on a device (EV-234). The long soak gate stays open.
3. **Reconnect and recovery model.** Extract or document, as pure logic with tests:
   - grace adoption (reconnect within 8 s is adopted, after 8 s a fresh session starts);
   - duplicate-session and stale-callback guards;
   - audio and input recovery order after adoption.

   Add a deterministic 50-cycle unit test over the model as the code-level stand-in for the deferred runtime reconnect gate.

   **Done (EV-240).** The model already exists as `BridgeHost`, which is testable with an explicit scheduler. No extraction was needed.

   Grace and adoption:
   - A USB close starts an 8 s grace with an owner token.
   - A return within the grace cancels it and reuses the live source (`reserveSession`).
   - Expiry tears the source down once.
   - A stale, already dequeued callback cannot expire a later grace or an adopted session.
   - A user stop closes at once with no grace.

   Duplicate sessions and stale callbacks:
   - A dead host refuses adoption.
   - A new host starts only after the previous one acknowledged closure (the single-use AA server), or tears itself down if that times out.
   - Also present: `ServiceStartOwnership` (service starts), notification action epochs and launcher `SessionEpoch`.

   Recovery after adoption: `AaBridgeCore.attach` resets per-session state before the new link runs:
   - CarLife start and pause flags;
   - the call state, which is resent;
   - `VOICE_MIC`, which arrives again;
   - head unit quirk flags;
   - the touch decimator.

   Video resumes from a new key frame. Audio and input therefore restart from fresh session state rather than carrying the old link's state.

   New `BridgeHostReconnectCycleTest`:
   - 50 short reconnects reuse one source (started once, never stopped, every stale deadline ignored);
   - 50 mixed cycles (16 long) close each retired source exactly once and start each host once;
   - a user stop closes at once.

   This is the code-level stand-in for the deferred runtime gate. Host unit tests: 1,544/0.

   Limitation: real USB, head unit timing and audio/input recovery on a device are not exercised (EV-234).
4. **Host update verification.** Match the launcher: verify the downloaded asset's checksum and signing identity before handing it to Android's installer, or document why the browser and installer path is kept. Nothing installs silently.

   **Done (EV-241).** "Download APK" opened the browser on the asset; only Android's installer signature check stood between the download and the install. Now "Verify and install":
   - downloads the release's `SHA256SUMS.txt`, bounded to 16 KiB and parsed strictly; a duplicate, malformed or missing entry is refused;
   - downloads the exact APK from the fixed repository, with GitHub hosts only, HTTPS only and bounded redirects, up to 96 MiB, hashing while streaming;
   - refuses unless:
     - the SHA-256 matches;
     - the APK is the same package;
     - its signer set equals the installed app's;
     - its version code is higher;
     - its version name matches the release.
   - stages it in the existing verified cache and opens Android's system installer, which still asks the user.

   "View release" opens the release page instead. Nothing installs silently. New `SelfUpdatePolicy` and `SelfUpdate`; the component install path (`ComponentPackages.installerIntent`) is reused.

   Evidence: `SelfUpdatePolicyTest` (4 tests); host unit tests 1,548/0 and `assembleDebug`.

   Limitation: the network path and the installer hand-off are not run on a device (EV-234). Releases without `SHA256SUMS.txt` can no longer be installed from the app; every published release since 0.6.18 has one.
5. **Runtime** (50 reconnects, lock and unlock, interruption, restarts, 2 h and 8 h soaks). Deferred after the first stable release (EV-234).
6. **Acceptance review.**

Order: 1 → 2 → 3 → 4, then 5 and 6.
