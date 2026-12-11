# DriveBridge OS feasibility and delivery plan

**Status** Proposed · 2026-12-10  
**Scope** Standalone Android guest, with release gates for Google services, Gemini Live, and vehicle integration.  
**Program** [DB-P01 Verified Baseline](https://github.com/hp8crn9vmd-code/DriveBridge/issues/3) and [DB-P02 Diagnostics & Benchmark](https://github.com/hp8crn9vmd-code/DriveBridge/issues/4) govern sequencing. The independent runtime maps to [DB-P03](https://github.com/hp8crn9vmd-code/DriveBridge/issues/5) and the V01–V06 gates in [Master Engineering Plan §05A](MASTER_PLAN.md).

## Decision

Prove that a stock, unrooted Samsung can run a usable, independent Android 17 ARM64 guest from the DriveBridge Launcher icon. Start with the existing QEMU work, full services, and a pinned LineageOS 24 ARM64 candidate. Treat the image, emulated hardware, and TCG performance as hypotheses to validate. The phone's Android stays intact. The vehicle transport remains in DriveBridge Core, with existing production projection paths available under their current requirements.

The [DriveBridge tracker](https://github.com/hp8crn9vmd-code/DriveBridge/issues/2) and [Launcher tracker](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/issues/2) record the return to the joint roadmap on December 10. The [older Launcher beta document](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/blob/main/docs/engineering/LAUNCHER_FIRST_BETA.md) still names that beta as the immediate priority. Use the current trackers for sequencing and the [deferred beta issue](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/issues/7) for relevant acceptance criteria and historical evidence. This proposal awaits review under the joint program.

## Review of the original proposal

| Strength | Keep in the replacement |
| --- | --- |
| A complete guest with independent apps, accounts, and storage | Exercise the guest package manager and app lifecycle and test the actual host–guest boundary. |
| Full services first and reuse of the current runtime | Preserve the framework, watchdog, SELinux, and working transport. Tune measured bottlenecks after functional proof. |
| Repeatable boot, real phone acceptance, persistence, and a downloadable artifact | Give each claim a specific test, environment, and evidence record. |
| A separate Google image and a later vehicle gate | Preserve a clean account-free baseline, verify redistribution rights, and require standalone proof before vehicle integration. |
| Measurement before service removal or resource reduction | Compare identical workloads, record the whole runtime's cost, and retain rollback. |

| Weakness | Design change |
| --- | --- |
| The first gate combines image provenance, firmware, setup, storage, phone packaging, and long tests. | Check each layer in dependency order so a failed run identifies the first missing proof. |
| Zygote and framework failure are treated as a single blocker. Setup automation can also miss a valid screen or send an ineffective tap. | Separate guest stability, pixel capture, matcher, device routing, and actual post-tap state. Use an interactive control before further scripted retries. |
| The proposed RAM and vCPU figures are guest settings. KVM availability in the phone app context and foreground/background behavior are unknown. | Measure phone feasibility early using TCG, whole-runtime PSS, boot peak, free disk, responsiveness, and thermal behavior. |
| A ready-made bundle and an Android 17 GSI are described too much like interchangeable images. | Pin the full boot chain. Use a GSI only as a diagnostic where the guest vendor stack, kernel, partition layout, and architecture support it. |
| Google Play, Gemini Live, and locked-screen audio have independent prerequisites. Security and licensing need earlier evidence. | Move provenance and initial isolation checks before account use, then qualify Google and each Gemini capability separately. |
| The proposed monolithic directory tree and late reliability work increase rework. | Keep current ownership and paths, add only what a gate needs, and exercise recovery from the first phone build. |

## Evidence at the start of this proposal

| Evidence | Verified scope and open question |
| --- | --- |
| [Launcher build 48477992170](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48477992170) | ARM64 build job succeeded. Phone runtime and the Launcher-to-interactive-Home path need separate evidence. |
| [Native ARM64 run 48486206347](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48486206347) and [Launcher issue #7](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/issues/7) | Run 15 reached Restore apps and data. The issue records a tap outside the Skip button and 27 of 27 offline matcher checks on the corrected implementation. |
| [Corrected run 48492525943](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48492525943/job/148966684692) | The job sent a restore-stage action and timed out awaiting the location control. The logs alone leave the actual post-tap screen unresolved. [Artifact](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48492525943/artifacts/16376338153). |
| [Run 48539206517 at e4b03a8](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48539206517/job/149126570622) | Native Linux ARM64 used TCG and software virgl. The job recorded a watchdog trace and a Zygote SIGKILL before its first serial boot-completion action, sent the Welcome tap, and failed to observe the language screen. Logs establish event order. Causality and the UI state remain open. [Artifact](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48539206517/artifacts/16404936716). |
| [Evidence ledger](EVIDENCE.md) and [image release](https://github.com/jqssun/android-lineage-qemu/releases/tag/v2026.11.29) | EV-161 records the verified archive SHA-256 `a3f70a6fb2b354fe15a18daeaaeae55617d0436c5e4a1e40b710adf51fcc2480` and a firmware variable-store size mismatch in an earlier run. Use the exact existing candidate for the control. Verify the installed guest's release, SDK, ABI, and build variant from the guest itself. |

## Delivery gates

The next gate starts after the previous gate passes. Existing joint program and V01–V06 requirements still apply. Use **pass**, **fail**, **blocked**, and **unmeasured** in test records, with the environment and observed boundary. A required item that is blocked keeps its gate open.

### 0. Open a reproducible investigation

- Follow the active DB-P01 and DB-P02 sequencing and record the approved start under DB-P03. Pull the current lab and companion heads. Preserve the last useful candidate and all reviewed failures.
- Record immutable inputs in a manifest. Include source and revision, asset URL and SHA-256, full guest disk layout, expected guest build variant, QEMU revision and Android build options, CPU and machine model, firmware and variable-store template, image/kernel hashes, guest page size, hardware profile, and APK signing identity. Match boot, vendor, system and data layout. Review source and binary distribution rights and retain required notices.
- Keep the base image verified and protected from writes where supported by its layout. Give each VM its own writable state and firmware variables where required. Use fresh data for reproducibility tests and the same preserved data for reboot tests. Publish the actual free-space requirement for archive download, extraction, expanded data and recovery. Size the virtual disk from measured usage rather than setting a 32 GB minimum up front.
- Before another long run, review both linked artifacts if available. Align serial events, pre- and post-tap frames, active input device, and transition timing. Record the last confirmed screen and first missing observation for each run. Preserve a sanitized summary in GitHub before artifact expiry.

**Pass** A reviewer can identify and reconstruct the complete reference configuration and explain the next experiment, the result that would distinguish competing causes, and its stop condition.

### 1. Prove an interactive guest on a controlled ARM64 reference

- Reuse the existing native ARM64 Linux workflow and runtime configuration. Run with explicit TCG to establish comparability with the proposed phone path. Record any authorized KVM control separately, with actual access and accelerator verified in process. Record cold-start timestamps and the actual guest command line and graphics backend.
- Use an operator-controlled boot to trace Welcome → setup → Home → open Settings → return Home. If operator access is unavailable on the CI runner, use an interactive ARM64 lab with the pinned profile. Compare the manual result to the harness on the same guest configuration and a clean disk. A working manual flow prioritizes harness work. A failing manual flow prioritizes the first observable guest/runtime fault. If reproduced, correlate watchdog and Zygote events with guest CPU/I/O timing and compositor state. Change one variable per run and leave protections enabled.
- For automation, assert the visible before/after state at each step and stop on the first missing transition. Include frame geometry and the active pointer path. A QMP acknowledgment, changed frame, or serial `BOOT_COMPLETED` action cannot qualify this gate by itself.
- Independently record Android release 17, SDK 37, ARM64 ABI, guest build fingerprint, enforcing SELinux, and the completed and usable Android Home. Guest-only diagnostics may be explicitly enabled for the disposable lab. Keep diagnostic interfaces private and out of the normal-use acceptance path.

**Pass** A clean boot reaches a usable Home, Settings interaction succeeds, and version, architecture, and SELinux evidence all refer to that same guest run. Attach a short account-free recording or annotated captures with a diagnostic summary and exact refs.

### 2. Qualify the physical Samsung before long soak testing

- Record the actual model, chipset, OS/One UI build, ABI and page-size compatibility for packaged native libraries, total and available RAM, free storage, and test power/thermal conditions. Use the current Launcher entry point and a pinned ARM64 lab APK with the existing runtime. Run TCG inside the application sandbox. Test clean installation and setup with Developer Options, USB Debugging, and Wireless Debugging off and without root, Shizuku, KADB, or computer activation.
- Open the guest from the Launcher icon. Complete setup and reach Home. Run a small offline test app, verify touch and IME, and measure cold time to usable Home, warm return, input p95, whole-runtime PSS and boot peak, host memory headroom, temperature/thermal status, and real disk growth. Use the same phone and settings for comparisons. Log unavailable metrics and how any test instrumentation may affect results.
- Start with the smallest stable reference profile that fits the target phone. Record guest allocation and vCPUs separately from combined phone cost. Use approximately 2 GB as the initial whole-runtime planning target and the owner-approved planning allowance in the master plan when necessary. Before acceptance, record an agreed device-specific envelope for launch time, interaction, pressure, thermal behavior, battery drain, and free space. Treat degraded responsiveness, Android process termination, sustained thermal throttling, and repeated unusable setup as failed outcomes.
- If the candidate misses the envelope, use one-variable comparisons of display profile, vCPU count, guest memory and rendering contention within the existing runtime. Stop repeated trials without new diagnostic evidence. If TCG still misses the agreed envelope, document the measured limit and require a roadmap decision before changing the runtime, phone, or target scope. A supported Android virtualization API is a research path only if the ordinary application can access it and it can run the required Android guest.

**Pass** The pinned lab APK launches the complete guest on the target Samsung through the intended rootless setup and passes the agreed feasibility envelope. Linux ARM64 evidence remains reference evidence.

### 3. Accept and publish the standalone baseline

- On the same Samsung, complete 10 consecutive cold VM starts without snapshot resume. Require a responsive Home and an interaction after each boot. Include fresh setup as a separate check. Run a 60-minute mixed session with no unexplained guest or host crash or ANR. Record device pressure, thermal status, and foreground behavior.
- Test touch, typing, guest networking against a controlled HTTPS endpoint, and audible guest media. Use disposable apps to demonstrate install, launch, update, uninstall, and retained data across clean shutdown, app process death, and phone reboot. Distinguish a restarted guest from restoration of app-internal state.
- Test storage and account boundaries with disposable fixtures. Install the same fixture package on phone and guest with distinct nonsecret markers. Check that host and guest writes and uninstall actions leave the other copy and its data intact. Review file exposure and network defaults, disable unused forwards and shares, verify enforcing SELinux and app sandbox behavior, and use a dedicated writable guest disk in app-private storage. Record the actual at-rest protection, backup exposure, and guest verified-boot status. Resolve gaps before claiming protection or admitting real accounts. Exercise low storage and interrupted import without overwriting an existing usable VM.
- Deliver `DriveBridge-OS-0.1.0-BASELINE` only after acceptance. Provide an installable signed ARM64 APK, APK hash and signer fingerprint, a pinned licensed image or authorized import instructions with a verified hash, setup steps, known limitations, and recovery or rollback instructions. Review whether guest image variant, bundled dependencies, firmware and distribution terms meet the release scope. Keep signing material and personal data out of public files.

**Pass** Device evidence covers every baseline check. The exact downloadable APK and authorized image/import path reproduce the accepted build on a clean supported phone. No personal account is required.

### 4. Qualify Google services and native Gemini independently

- Fork from the accepted baseline image into a fresh disposable data disk. Confirm a trusted MindTheGapps release actually supports Android 17 ARM64 and the guest's installation path. Review origin, digest, licenses and allowed use before integrating or distributing it. Follow the applicable install instructions before that image's first boot.
- Validate GSF, Play Services and Play Store separately. Use an authorized disposable test account only after isolation review. Record store sign-in, install, update, sync and notifications. Record Play Protect certification and app-relevant Play Integrity as separate observations. Do not bypass integrity or change device identity. If troubleshooting requires a control, use an official Google GSI with GMS only where compatible with the proven kernel and vendor stack, under its terms. GMS availability and redistribution approval are independent. Missing authorization or unsupported certification can block this deliverable while the account-free baseline remains viable.
- Qualify native Gemini install, update, sign-in and text first. Then validate a consented microphone and audio path from Android host input through the virtual sound device and guest audio stack, with clear playback and intelligible speech. Test start, interruption, denial, revocation and resume. Test foreground, background, phone display off, and secure lock as separate cases under documented Android permission and microphone foreground-service rules. Report original widget and default assistant as separate capabilities, subject to actual availability. A successful text test cannot satisfy Gemini Live.

**Outputs** `0.2.0-GMS` after Google acceptance and a permitted distribution path, then `0.3.0-GEMINI` after sustained, real two-way Live and capability reporting. Record the test account type, region/device eligibility, and app versions. Keep account identifiers out of the record. [LineageOS Google apps](https://wiki.lineageos.org/gapps/) · [Google GSI releases](https://developer.android.com/topic/generic-system-image/releases) · [Play Integrity](https://developer.android.com/google/play/integrity/overview) · [Android foreground service types](https://developer.android.com/develop/background-work/services/fgs/service-types).

### 5. Harden a supported product and validate the vehicle

- Customize the guest only after the preceding functions are verified. Introduce the guest Home role, branding, supported layouts, signed updates, backup and recovery in reviewable steps. Preserve stable package IDs, signing and update paths. Verify upgrade, interrupted update, incompatible version rejection, recovery from a known-good version and app data integrity. Require production non-debuggable builds within the new release scope.
- Profile and tune identical workloads. Compare cold/warm launch, active FPS and frame age, p95 input, CPU/GPU where measurable, PSS/peak, power, thermal state and recovery. Remove or disable a component only after dependency review, reversible testing and regression across security, base functions and supported Google/Gemini paths. Approve a supported device/profile matrix before optional performance modes.
- Publish a reviewed customization build after upgrade and recovery pass, then an optimization build after matched regression passes. Give each deliverable a signed APK, pinned authorized image/import instructions, and compatibility and rollback notes.
- Before release candidate approval, demonstrate 30 of 30 cold boots and 30 of 30 data recovery trials on the supported target configuration. Run staged 2-hour and 8-hour sessions, pass the supported app matrix, and record critical crashes, ANRs, memory trend, privacy, and security results.
- Begin vehicle integration only after standalone release candidate acceptance and the relevant joint program gates. DriveBridge Core owns existing USB/Wi-Fi CarLife transport, supported authentication, video/audio/input routing, session state and OEM priority. Launcher owns the independent user experience and guest entry. Reconcile production lifecycle, isolation and resource ownership with Core through the reviewed SDK boundary in §05A. Keep exact paired SDK revisions, authenticate the session and negotiate capabilities. Validate reconnect, guest continuity across USB detach, safe fallback, OEM precedence, and physical Honda e:NS1 behavior under approved conditions. Release using the paired signed build and rollback process. [Master Engineering Plan](MASTER_PLAN.md).

## CI, ownership, and evidence

| Work | Owner and trigger | Evidence |
| --- | --- | --- |
| Manifest, matcher, disk and packaging checks | Runtime/Launcher maintainers. Run fast checks on relevant diffs and replay reviewed frames before promoting automation. | Exact refs, hashes and results. |
| Full reference boot | Runtime maintainer. Manual or explicitly scoped dispatch after a causal change or a documented infrastructure failure. Serialize by image/runtime/profile. Use bounded runtime and small logs, and cancel superseded runs. | First failed gate, selected captures, bounded serial and metadata, artifact link and digest. |
| Phone feasibility, baseline and soak | Target-device tester. Run on shortlisted exact builds after the prior gate. | Model/build, settings, workload, counters, clips and reproducible instructions. |
| Google, distribution and vehicle release decisions | Release owner and relevant maintainers. Apply the approved capability and licensing gates. | Reviewed qualifications, source/notices, signing and release records, paired evidence when applicable. |

For every material result, record the hypothesis, exact repository refs, APK/image/firmware hashes, test environment, change from the control, first missing observation, measurements with units, and next action. Store sanitized summaries in the [evidence ledger](EVIDENCE.md) and link them from the relevant phase issue and both master trackers. Use synthetic fixtures and redact identifiers. Preserve failed results. Repeat a long run only when the experiment changes, transient infrastructure failure is identified, or an accepted test protocol calls for repeated samples.

Once work is authorized under the active roadmap, start by classifying the last verified frame and post-tap state in runs 48492525943 and 48539206517. Compare them against one manual run of the pinned ARM64 configuration. Use that control to choose whether the first corrective change belongs in display/input automation or in guest runtime stability. Keep vehicle, branding, and Google work gated.
