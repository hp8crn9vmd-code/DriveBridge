# DriveBridge & DriveBridge Launcher — Master Engineering Plan

**Program:** DB-P01–DB-P14 | **Revision:** 1.4 | **Established:** 2026-12-07 | **Status:** Active

[Host master tracker](https://github.com/hp8crn9vmd-code/DriveBridge/issues/2) · [Launcher master tracker](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/issues/2)

## 01 — Mission and evidence baseline

Build an independent, interoperable Android projection host and car launcher that outperform HSD and DriveDeck in real user experience, responsiveness, resource efficiency, stability, recovery and verified compatibility. Superiority is a measured outcome, not a marketing assumption. Preserve the working transport and authentication architecture, the original author credits, licenses, package identities and signing continuity.

Scope: DriveBridge Core and DriveBridge Launcher remain separate applications with an exact shared versioned SDK. Initial target is USB CarLife; optional supported wireless paths remain compatible. Honda e:NS1 receiver allocation is a separate investigation. No claim of OEM full-screen, physical vehicle compatibility, or driving safety certification is made by emulator success. Current work excludes mandatory Android 12 compatibility and physical vehicle trials at this stage; any later road release requires appropriate vehicle/OEM validation.

Verified candidates are recorded in [EVIDENCE.md](EVIDENCE.md). Integration of the feature branches into a new verified baseline is still pending. Published stable releases remain available for rollback.

## 02 — Priority and architectural ownership

Order of decisions: (1) safety and OEM priority; (2) reliability; (3) user experience; (4) performance; (5) efficiency; (6) compatibility; (7) intelligent adaptation. Never improve one metric by silently regressing a higher-priority property.

| Layer | Owner and responsibility |
|---|---|
| DriveBridge Core | USB/CarLife protocol, supported authentication, session and capability discovery, display/surface composition, input, audio, application task placement, power, resources, recovery and diagnostics. |
| Shared SDK | Exact common contract, capability negotiation, authenticated session/UID/parent ownership, revisioned requests, observed state, backward compatibility and explicit fallback. |
| DriveBridge Launcher | Home, dock, app catalog, smart workspaces, widget editor, profiles, gestures, voice/search entry points, visual system and real settings. |
| Head unit | Receiver-provided geometry, transport and OEM functions; OEM overlays/reverse camera retain priority. |

Do not duplicate host engines in Launcher. Treat asynchronous request acceptance as queued, not applied. Preserve legacy transaction IDs and use additive capability flags. Only advertise an implemented capability; check actual authorization and session ownership. Use stale-revision rejection and fail closed.

## 03 — Connection and compatibility

Develop Connection, Protocol, Authentication, Capability Discovery, Screen Identity, Smart Configuration, Transport and Session engines. Use actual receiver negotiation for resolution, FPS, input, audio and available features. Separate advertised, verified and unsupported capabilities; select safe automatic defaults with observable manual overrides. Keep supported authentication paths and licensing documented. Avoid unsupported credentials or bypasses. Support portrait, landscape, square, split and ultrawide viewports. Distinguish the owned projection from the physical display and vehicle allocation.

## 04 — Display and video

Display Engine: native negotiated resolution; adaptive DPI; dynamic viewport; multi-window; bounded surface lifecycle and compatible resource pooling; correct coordinate mapping; OEM priority. Minimize owned displays and avoid unnecessary relaunch/recreation. A display lease is not proof of an independent Android task or released process memory.

Video Engine: one final hardware encode where supported; adaptive FPS/bitrate; frame pacing; encoder scheduler; low-latency queues; frame integrity; separate capture, composition, encoding, queue, transport and receiver measurements. Preserve quality, no stale frames, and bounded backpressure. Idle FPS may be low intentionally: static home 4–10, static reading 10–15, scrolling/moving map/resize 25–30 FPS, parked video up to the negotiated supported ceiling. These are provisional targets, not mandatory duplicate-frame rates. Measure active-motion scenarios separately.

## 05 — Smart Application Manager

Observe real app/task identity and state (not running, launching, visible, background, suspended where supported, failed, recovered). Maintain per-app lifecycle, instance/task management, compatibility, warm start, priority, continuity, recovery and performance profiling. Separate request, task placement, first rendered frame and usable interaction. Preserve navigation/media/calls when switching. Support Gemini as an ordinary installed app and approved assistant/voice entry point; do not intercept private functions or assume a background always-listening microphone. Multiple independent instances, internal app state and process suspension are subject to Android/app capabilities and permissions; report unsupported explicitly.

### 05A — Independent application runtime (owner-approved direction, 2026-12-08)

The owner approved independent application execution as the primary development goal for both DriveBridge and DriveBridge Launcher. Keep the current native projection path available as a production-safe fallback; do not switch the production default or remove it until the independent path meets the acceptance gates below. No Work Profile or Private Space dependency. The implementation may be a rootless guest or another reviewed isolation architecture; Wayondroid is a research candidate, not a mandatory engine selection.

- DriveBridge owns protocol negotiation, vehicle transport, projection media and input routing, and connection recovery. Reuse the current single final video encode where supported. Keep guest failures from disrupting native sessions.
- Launcher owns the guest workspace lifecycle, verified app installation and updates, storage and identity isolation, and resource limits. Guest apps, settings and account management are available from the Android 17 interface. Preserve native entry points and existing SDK compatibility. Any fallback maintains distinct account and app identities.
- Use documented host permissions, no root requirement, no bypass of device security, no fabricated Google authentication, no credential transfer or unreviewed Google package redistribution. Guest data separation is not proof of security isolation. No personal account until threat model and isolation gates pass. Gemini native text, voice, Live and original widget are separately gated; phone panel off and secure lock are separate cases.
- Avoid idle guest resource costs; retain bounded warm sessions only when justified by measurement. Fall back on unsupported capability, startup failure, resource pressure or explicit user choice, subject to safe driving and OEM priority. No silent data/identity migration.

**Owner-approved engineering note — simplified setup and ADB-independent operation (2026-12-08).** The independent runtime should eliminate the need for USB Debugging, Wireless Debugging, KADB, Shizuku, root, Developer Options, a computer for activation, and recurring ADB reactivation during normal use. Target user journey: install DriveBridge and DriveBridge Launcher, complete initial setup with documented Android permissions and explicit user consent, select and install independent apps, connect the phone to the vehicle, then start automatically and recover sessions when permitted by Android. USB CarLife transport remains separate from USB debugging; supported Wi-Fi transport is not Wireless Debugging. Preserve device security, OEM priority, and platform restrictions. Retain existing activation and native projection paths as a safe fallback until the replacement is verified; never conceal a fallback's requirements.

Verification: for V02/V03/V04/V05/V06, demonstrate clean installation, consented initial setup, app launch, rendering, touch/IME, audio, USB connection, reconnect, process-death recovery and phone reboot recovery on a stock unrooted supported ARM64 device with Developer Options, USB Debugging and Wireless Debugging disabled, without KADB/Shizuku or computer-based activation. Test screen-off and secure-lock behavior separately and report any platform-required user interaction. Record setup steps/time, activation-related failures, reconnection/recovery success and resource costs against the current native baseline. No production default switch or removal of current activation until paired host/launcher evidence passes the applicable gates. ADB may be used in a separate development/test environment, but its presence or privileges must not be a prerequisite for the accepted normal-use path. These are design and acceptance targets, not verified capabilities.

**Owner-approved resource note — 2 GB RAM budget (2026-12-08).** The independent automotive workspace is intended to replace active use of the phone's native applications during a driving session, rather than require the user to operate both workspaces in parallel. Approximately 2 GB of RAM for the independent runtime is acceptable to the owner as an initial engineering budget, not a requirement to allocate or consume that amount constantly. Prioritize functional completeness, responsiveness, reliability and safe resource management over minimizing RAM at the expense of those goals. Measure whole-runtime PSS (including guest, helper and rendering processes), peak boot memory, host available memory, energy and thermal behavior on the actual supported device. Retain OS/OEM priority and sufficient headroom for system functions; adapt or fall back safely under memory pressure. The budget is not proof of device compatibility, not permission to disable Android process monitoring, and does not resolve process-count restrictions or native crashes. V05 must evaluate resource use against this approved budget and report measured exceptions. No change to security or ADB-independent requirements.

**Owner-approved resource clarification — up to half of available device capacity and phone panel off (2026-12-08).** The owner accepts use of up to approximately 50% of the phone's total RAM capacity for the independent automotive workspace when needed; the earlier 2 GB budget is a starting target, not a hard ceiling. CPU/GPU use may increase dynamically to deliver reliable responsive operation, with approximately half of available compute capacity as a planning allowance rather than a fixed reservation, a mandatory utilization target, or a battery/thermal threshold. Measure whole-workspace costs including DriveBridge, Launcher, guest and encoding; preserve system headroom, thermal limits, battery health, communication and emergency functions, OEM precedence, and safe fallback. Prefer keeping the phone's physical display off during active vehicle sessions while the car display, navigation, permitted audio, input and independent apps remain functional. Validate panel-off and secure-lock separately using documented Android mechanisms; never prevent normal security locking or bypass platform permission/lifecycle restrictions. No claim of support before actual target-device evidence. The owner accepts higher resource usage, not weaker isolation, disabled process monitoring, or reduced reliability. V05 comparison must include sustained screen-off workloads and measured resource/thermal impact.

**Owner-approved sequencing note — complete Android first, specialize after functional proof (2026-12-08).** Prioritize a genuine bootable Android guest with its normal required system services and working application lifecycle before attempting automotive-specific service removal or aggressive resource optimization. A full service baseline is acceptable for the initial feasibility build; approximately 2 GB RAM is a provisional budget, not a hard cap. First establish boot completion, visible interactive UI, consented app installation/launch, storage, input, audio, networking and recovery. Then integrate the paired DriveBridge/Launcher and profile a matched workload. Only after functional proof, remove or tune demonstrably unnecessary services one change at a time with dependency review, regression evidence, rollback, and explicit preservation of security, application compatibility, OEM priority and genuine Gemini requirements. No unauthorized proprietary Google package redistribution or credential use. No weakening of Android security or host process monitoring, no root or ADB-dependent production path, no simulated success. Build success alone is not boot success. Retain native fallback and the existing acceptance gates.

**Owner clarification — Android 17 workspace and projection roles (2026-12-09).** DriveBridge manages the vehicle connection, protocol negotiation, and projection. DriveBridge Launcher provides the separately managed Android 17 workspace and opens its actual home. The guest owns its app catalog, settings, accounts, and persistent app data. The phone user's apps, account sessions, and storage are separate. The car display presents the guest's rendered interface. DriveBridge receives the projection media and routes supported vehicle input through an authenticated session. Guest account setup and management take place within the guest.

Verify the paired roles on the same supported, unrooted ARM64 phone. Start Launcher, verify the guest OS is Android 17, and install and configure a test app in the guest. Connect through DriveBridge and verify the actual guest home, the test app's content, and input on the car display. Reconnect and power-cycle the phone, then verify the app and its setting persist. Check that guest app and account storage is isolated from the phone user's environment. Use approved disposable test accounts only after the isolation requirements are verified.

**Stage 1 — Full Android 17.** Use the pinned, complete Android 17 guest image with its normal system services. Complete ordinary setup and preserve the guest's application and account model. Establish a working Launcher and DriveBridge pair and record the resource baseline on the target hardware.

**Stage 2 — Android 17 resource optimization.** After the full-system behavior is verified, modify the guest incrementally to improve measured memory, CPU/GPU, energy, and thermal costs. Compare against the Stage 1 baseline with the same apps and workload, validate isolation and car-display behavior after each change, and keep a rollback path.

The paired projection session must work with the independently signed production packages. Preserve both signing identities on upgrade. Authorize media and input by the exact installed package, signing identity, caller UID, and active projection session, following the existing profile SDK trust model. The projection channel carries only the media and input needed for the connected display. Validate both directions with the actual release signers and reject a replaced package, an unexpected signer, and a stale session.

| Gate | Acceptance |
|---|---|
| V01 — Feasibility | Pinned upstream, license/source/dependency review, reproducible APK and ROM, actual guest boot and visible interactive screen; real screenshot with no private content. |
| V02 — Isolation | Review shared UID/storage and guest permission boundaries; demonstrate separate app data, consented install/update/uninstall, and safe failure handling on unrooted ARM64 Android 17. |
| V03 — Integration | Launcher opens the isolated Android 17 guest home. DriveBridge manages the vehicle connection and projects the real guest UI. Authenticated versioned SDK, independent catalog and task identity, single final encode where supported, real touch/IME/audio, lifecycle and reconnect, OEM precedence, native fallback without account confusion. |
| V04 — Gemini | Authorized genuine app/service; independently verify text, voice, Live, original widget availability and behavior under panel-off versus secure lock; no unsupported behavior represented as working. |
| V05 — Comparative evidence | Matched native/independent workloads on same device, settings and quality; measure cold/warm start, switch, FPS/frame age, p95 touch, memory, CPU/GPU, energy, heat, stability and recovery. No safety, security or reliability regression; demonstrable user-value benefit and agreed resource budget. No superiority claim without comparable evidence. |
| V06 — Release | Paired reviewed host/launcher builds, regression, signing and upgrade continuity, rollback, and all applicable existing release gates. Retain native path. Promote independent default only after explicit acceptance. |

Research branch: [research/virtual-wayondroid](https://github.com/hp8crn9vmd-code/DriveBridge/tree/research/virtual-wayondroid). Current evidence EV-140–146: reproducible upstream debug APK, real ARM64 and x86 ROM preparation, installation kit, real x86 emulator import; corrected launch retry pending. No guest boot, ARM64 runtime, production integration, security isolation or comparative performance verified. The existing DB-P01–DB-P14 gates remain in force; DB-P03 leads this scope, with DB-P04/05/06/07/08/09/10/12/13/14 dependencies. Do not skip baseline and safety gates.

## 06 — Memory, resource and thermal management

Implement Memory Monitor, Memory Pressure Manager, Resource Registry, Surface Pool, Bitmap Cache, Buffer Pool, Leak Detection, Thermal Governor, CPU Monitor and Resource Budget. Measure PSS/RSS (never sum these), Java/native/graphics allocations where available, CPU/GPU load, available system memory, active displays, buffer sizes and thermal/power state. Record unknown when access is unavailable. Bound cache size, use ownership-safe leases, release unused surfaces/encoders/buffers and verify teardown. Profile foreground, background, multi-app, resize and reconnect. Keep navigation and media active where needed. Under pressure release owned disposable resources first, then reduce nonessential work; let Android manage unrelated processes. No arbitrary process kills, hidden memory hacks or claims of zero leaks from a short test.

## 07 — Input, audio, calls and voice

Input Engine: multi-touch, gestures, drag/drop, accurate coordinate transforms across viewports, wheel/hard keys where supported, explicit IME ownership, accessible keyboard and safe focus routing. Measure ingress, queue, injection, app rendering and video egress independently. Distinguish touch-to-wire from touch-to-photon.

Audio Engine: measured routing, media/navigation separation where supported, audio focus, ducking, A/V sync, interruptions, recovery and microphone capability. Validate with non-silent content, not merely PCM traffic. Call Engine and Smart Overlay: authorized Android call state and supported accept/reject controls, minimal overlay, no loss of current workspace; respect default dialer/telecom/notification roles and vehicle priorities. Do not imply voice microphone transport when receiver advertises VOICE_MIC=0. Use documented assistant interactions and explicit user permissions.

## 08 — Power and continuity

Maintain projection with physical phone display off/locked where supported without defeating device security. Preserve task/workspace records with ownership and freshness checks; resume compatible tasks after USB disconnect/reconnect, phone or head unit restart where possible. Separate task restore from app-internal playback/route restore; do not fabricate continuity. Recover audio and input, release resources, prevent duplicate sessions and stale callbacks. Test short and long disconnects, low memory, crashes and locked-phone scenarios. Use verified update checks and Android's permitted installation flow.

## 09 — Launcher premium UX

Minimal glass-inspired design with calm neutral colors and restrained animations; use real original app icons, legible typography and adequate touch targets despite small visual icons. Thin dock on any of four edges, six user-selected favorites, compact 12-hour clock by default, numeric date, configurable layout, no duplicate controls or fake settings. Reduce movement during driving and low-power/thermal conditions. First connection: short guided setup; subsequent sessions: auto-start where supported. Clear loading, permission, unsupported and failure states. Do not replace standard app workflows with intrusive overlays. Provide safe accessible settings, intuitive gestures, optional themes, reduced-motion mode and automatic updates.

## 10 — Smart Workspace and widgets

Six modes: Minimal, Full App, Dual Apps, App + Catalog, App + Widgets, Custom Workspace. Support all dock edges, saved app pairs, configurable ratios, live app beside responsive catalog, direct divider drag with bounded rate and observed bounds, transitions without unnecessary task relaunch, and restore. Keep the catalog controls accessible and correct under scaling. Existing divider applies on release; continuous resize remains an explicit future task.

Workspace Editor: versioned saved layouts, real preview, grid alignment, collision avoidance, add/remove, drag/drop, resize, undo, reset, cancel/save and multiple presets/profiles. Support real clock/date, navigation, music, weather, phone, favorites, voice entry, connectivity and optional performance widgets. Investigate native Android AppWidget hosting with permissions and provider support; no placeholder fake widgets. Current grid editor does not yet prove free-form placement or runtime drag acceptance. Use safe stationary contexts for editing and entertainment video. Unknown driving state must not be treated as verified parked.

## 11 — Smart overlays and verified user settings

Priority: OEM/camera and essential vehicle events first; calls/critical alerts; navigation; permitted voice; notifications; music/decorative UI. Minimize interruptions, restore prior view, and preserve device security. Vehicle OEM priority is not controlled by the launcher alone.

Every meaningful setting reports Requested, Supported, Applied, Observed, Measured and Fallback (or Unknown/Unavailable). Requested FPS is not actual FPS. Supported resolution is not OEM full-screen. Accepted launch is not a rendered task. Expose useful status to the user, not fake toggles. Use verified capability negotiation and avoid claims beyond measured support.

## 12 — Competitive benchmark and provisional performance targets

HSD 0.8.5 (238), DriveDeck 0.7.5 (392), Android 16 API 36, Xiaomi/Redmi phone, USB AOA to Stream HU emulator; 1280x688, 30 FPS requested, 8 Mbps target. From the user-supplied 2026-12-07 log: 29 reported FPS samples (mean 14.64, range 4–26.1), mean reported frame age 35.7 ms, first video 963 ms from link start, observed max touch-to-next-wire-frame 165 ms, reported zero drops/errors in observed windows. Historical exit-only HSD PSS 114 MB/RSS 226 MB; not session memory. CPU/GPU/energy and per-app memory are unknown. Audio packets were silent; no playback quality claim. These are a limited reference, not a controlled comparative test.

| Metric | Provisional engineering target / acceptance |
|---|---|
| First video from same USB link start | <900 ms in comparable repeated tests |
| Active-motion FPS | 28–30 when negotiated 30; inspect frame pacing and quality |
| Mean reported frame age | <25 ms with identical definition |
| Touch-to-wire | p95 <80 ms as a design target; compare equal quantiles, not HSD max against our p95 |
| Input errors and frame drops | Zero in defined reference runs; report counts and exposure |
| Memory, CPU, GPU, energy | Establish paired baseline; lower resource cost at equal quality and functionality |
| Stability | 2h resource soak, 8h extended test; no unexplained growth/crashes or unbounded resources |
| UX | Better task completion, errors, interaction count, accessibility and observed satisfaction; evaluate same tasks |

DriveDeck comparison: visual coherence, personalization, task switching, window resize without relaunch, all dock edges, confirmed session restore, real settings/widgets, animation smoothness, stability, compatibility, diagnostics. Do not declare superiority until paired evidence exists; report trade-offs and regressions.

## 13 — Benchmark Suite

| ID | Scenario |
|---|---|
| B01 | USB link/handshake/first usable video |
| B02 | Cold/warm launch; first usable app frame |
| B03 | Switch among five apps |
| B04 | Two concurrent live apps |
| B05 | 100 resize operations, identity/state and resources |
| B06 | Continuous scrolling/motion, frame pacing |
| B07 | 1,000 input events, routing and latency |
| B08 | Non-silent media + navigation |
| B09 | Call and notification interruptions |
| B10 | PSS/RSS, CPU/GPU where available, resources and power |
| B11 | Phone lock/unlock and projection continuity |
| B12 | 50 disconnect/reconnect cycles |
| B13 | Two-hour stability and memory trend |
| B14 | Eight-hour extended soak |
| B15 | Orientation, aspect ratio, all dock edges |
| B16 | Thermal and memory pressure |
| B17 | Widget edit/save/cancel/undo/restore |
| B18 | OEM priority/reverse overlay and recovery (vehicle stage) |

Pin host/launcher/competitor versions, exact device, OS, receiver, workload, power, codec settings and resolution; repeat comparable scenarios, separate cold/warm and static/active. Record run counts, p50/p95/max, units, sampling interval and raw sanitized evidence. Where unavailable, explicitly say unavailable; never estimate a fake measurement. Emulator evidence cannot certify vehicle behavior.

## 14 — Diagnostics, privacy and improvement

Versioned event schema with session-scoped pseudonymous ID, app lifecycle timing, allowed package/task identity, resource/thermal statistics, display count and owned lease lifecycle, encoder metrics, queues, input stages, audio routes, disconnects, failures, recoveries and requested/supported/applied/observed/measured settings. Keep collection minimal, bounded and opt-in for export; redact secrets, authentication responses, device identifiers, locations, call/message contents and credentials. Do not upload the private HSD log; publish only the sanitized aggregate benchmark reference above. Use the evidence to diagnose bottlenecks and prioritize improvements.

## 15 — Execution order and phase ownership

[Host master tracker](https://github.com/hp8crn9vmd-code/DriveBridge/issues/2) · [Launcher master tracker](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/issues/2)

| ID | Phase | Tracking issue | Initial status |
|---|---|---|---|
| DB-P01 | Verified Baseline | [DriveBridge #3](https://github.com/hp8crn9vmd-code/DriveBridge/issues/3) | Integration pending; candidate evidence exists |
| DB-P02 | Diagnostics & Benchmark | [DriveBridge #4](https://github.com/hp8crn9vmd-code/DriveBridge/issues/4) | IN_PROGRESS — scoped runtime evidence, matched benchmark incomplete |
| DB-P03 | Application Manager | [DriveBridge #5](https://github.com/hp8crn9vmd-code/DriveBridge/issues/5) | Planned |
| DB-P04 | Memory & Resources | [DriveBridge #6](https://github.com/hp8crn9vmd-code/DriveBridge/issues/6) | Planned |
| DB-P05 | Display & Compatibility | [DriveBridge #7](https://github.com/hp8crn9vmd-code/DriveBridge/issues/7) | Partial historical evidence; new scope planned |
| DB-P06 | Video Performance | [DriveBridge #8](https://github.com/hp8crn9vmd-code/DriveBridge/issues/8) | Baseline only |
| DB-P07 | Input Performance | [DriveBridge #9](https://github.com/hp8crn9vmd-code/DriveBridge/issues/9) | Partial emulator evidence |
| DB-P08 | Audio & Calls | [DriveBridge #10](https://github.com/hp8crn9vmd-code/DriveBridge/issues/10) | Planned; non-silent validation pending |
| DB-P09 | Smart Workspace | [DriveBridge-Launcher #3](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/issues/3) | Partial runtime evidence; not complete |
| DB-P10 | Advanced Widgets | [DriveBridge-Launcher #4](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/issues/4) | Partial unit/build evidence |
| DB-P11 | Premium UX | [DriveBridge-Launcher #5](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/issues/5) | Partial implementation; UX validation pending |
| DB-P12 | Power & Recovery | [DriveBridge #11](https://github.com/hp8crn9vmd-code/DriveBridge/issues/11) | Partial emulator evidence |
| DB-P13 | Competitive Testing | [DriveBridge #12](https://github.com/hp8crn9vmd-code/DriveBridge/issues/12) | Planned |
| DB-P14 | Stable Release | [DriveBridge #13](https://github.com/hp8crn9vmd-code/DriveBridge/issues/13) | Planned |

DB-P01 and DB-P02 precede performance claims and major optimization. Core and Launcher may proceed in parallel only with pinned contract versions and preserved regression coverage. Cross-repository changes must link both exact commits and their paired test evidence. Integration branches must not be merged solely because individual builds pass. Do not silently move unfinished scope to a later phase.

## 16 — Quality, governance and release gates

See [GOVERNANCE.md](GOVERNANCE.md). Each phase must have a tracked issue, defined scope, acceptance criteria, exact commits, evidence, blockers and a clear next action. No false completion, no unsupported claims, no hidden regression. Use English in source, documentation, issues and UI as previously required; preserve licenses and original author attribution. Batch CI and reuse artifacts/caches to reduce cost, but never skip required code/security/runtime gates. Retain rollback releases and signing continuity. No official APK until both exact builds, unit tests, paired integration, performance/resource/safety scope, UX, security and regression requirements pass or an explicitly scoped exception is approved and recorded. Sign official APKs, verify SHA-256 and upgrade path; no debug artifact masquerading as a release. Physical vehicle validation remains an explicit separate gate.

The next step is DB-P01: reconcile the tested feature branches into a pinned joint baseline and verify the SDK; then DB-P02: establish measurement before optimizing.
