# DB-P02 benchmark coverage — 2026-12-08

Status: IN_PROGRESS. This is a coverage map, not acceptance or a performance ranking. The [master plan](MASTER_PLAN.md) defines unchanged requirements. The [evidence ledger](EVIDENCE.md) is the authoritative record of scoped observations.

## Scenario coverage

| Scenario | Existing scoped evidence | Missing acceptance evidence | Status |
|---|---|---|---|
| B01 USB link/handshake/first usable video | EV-045/047 actual local TCP session and pre-auth negotiation | USB AOA, full authentication, first decoded usable video, matched reference | PARTIAL |
| B02 cold/warm launch; first usable app frame | EV-034/037/039/042/049 local split fixture, task placement timings | Cold/warm controlled launch and first usable frame timestamp, matched workload | PARTIAL |
| B03 switch among five apps | Local Launcher and fixture task placement evidence | Five-app switching workload, correctness and matched timings | PARTIAL |
| B04 two concurrent apps | EV-034/037/039/042/049 real split and touch; 489 total stability observations | Matched live-app workload and independent repeated trials | PARTIAL |
| B05 100 resize operations | EV-058 child density resize; EV-061 actual catalog divider drag, same task/display and state retained | Full 100-operation workload, identity/state/resource tracking | PARTIAL |
| B06 continuous motion/frame pacing | EV-050 local EGL/GL/MediaCodec source timestamp and idle repeat | Continuous scroll workload, delivered FPS, drops and frame pacing | PARTIAL |
| B07 1,000 input events | EV-089 signed API37 secure-lock local replay; EV-091 exact signed APK 1,000 DOWN/UP events (500 sequential tap pairs), zero missing/cancel counts, 20 windows with descriptive p95 | Gestures/multitouch, transport and receiver stages, matched workload/reference | PARTIAL |
| B08 non-silent media + navigation | EV-050 synthetic category capture and AV fixture | Concurrent real workload, delivered PCM/video, matching receiver | PARTIAL |
| B09 call and notification interruptions | EV-058 disabled notification feature gate/privacy and actual listener receipt | Calls, enabled interaction and interruption/resume | PARTIAL |
| B10 resource/power | EV-039/042/045/049 actual process PSS/RSS/CPU, scoped idle and local split; two exploratory observer pairs | Per-app lifecycle resources, sustained active measurements, thermal/power/GPU when available, matched reference | PARTIAL |
| B11 phone lock/unlock | EV-083/085/089 API37 secure lock through 180s; EV-091 ten nonsecure OFF/ON cycles, same child display ON, 1,000 local events | Repeated secure unlock continuity, physical projection and recovery | PARTIAL |
| B12 50 disconnect/reconnect cycles | EV-034/037/039/042/049 local split state restoration; EV-056 nine explicit local reconnects; EV-058 synthetic player pause/resume on local fd loss; EV-095 API36 debug 51/51 local pre-auth sessions (50 explicit reconnects), no unexpected duplicate terminal events | Physical USB detach/attach, automatic recovery, restored app/media state, matched HSD workload; local helper reconnect is a separate pending probe (EV-102) | PARTIAL |
| B13 two-hour soak | No duration-matched soak verified in this phase | Two-hour workload, memory trend and failures | NOT_ESTABLISHED |
| B14 eight-hour soak | No duration-matched soak verified in this phase | Eight-hour workload, memory trend and failures | NOT_ESTABLISHED |
| B15 orientation/aspect/all dock edges | Local landscape split fixture; EV-058 density isolation in two profiles; EV-061 catalog resize | All intended aspect ratios/orientations and dock edges with ownership/input validation | PARTIAL |

PARTIAL means scoped evidence exists, not a passed scenario. NOT_ESTABLISHED means the required evidence has not been reconciled for this phase, not necessarily that no historical code or tests exist. No scenario above has full matched benchmark acceptance.

## Metric comparability

Reference: HSD 0.8.5 (238), DriveDeck 0.7.5 (392), physical Android 16 API36 Xiaomi/Redmi, USB AOA, requested 1280x688/30 FPS/8 Mbps. Historical sanitized aggregates in MASTER_PLAN.md only. Historical candidate: c9a6b7a5d9d36fe9f27a49911476986a6975984c, Launcher 3cda859d65038176aad6747e3aa6dd3013bd307d, pinned debug APKs on x86_64 emulator.

| Metric | Reference historical observation | Candidate evidence | Comparison |
|---|---|---|---|
| First video | 963 ms from link start | No usable first-video timestamp in actual local TCP session | Unavailable |
| FPS | 29 reported samples; mean 14.64 | No matching continuous motion delivered FPS | Unavailable |
| Frame age | Mean 35.7 ms | Source PTS preservation; different metric | Incomparable |
| Touch-to-wire | Max 165 ms | EV-083/085 successful API37 raw local input/frame observations, not wire metric | Incomparable |
| Memory | Exit-only PSS 114 MB/RSS 226 MB | Mixed lifecycle and idle local TCP process samples | Incomparable |
| CPU/GPU/energy | Unknown | CPU observed, GPU/energy not established | Unavailable |
| Audio | Silent historical packets | Synthetic non-silent capture and AVC/PCM fixture | Incomparable |
| Task placement | Not established | Local submission-to-foreground observation | Unavailable |

Do not assign missing metrics zero, pool different scopes, compare different quantiles or claim superior performance. The paired harness requires matched declared contexts and at least five balanced complete pairs before a repeated descriptive result; p95 requires at least 20 observations per arm. The two observer pairs are not HSD comparisons. Actual matched device, receiver, workload, measurement method, output quality and provenance remain necessary.

## Next gates

1. Signed 0.6.22 API37 replay passed (EV-089); next verify unlock continuity and remaining local and transport workloads. Prior TCP-series results recorded.
2. Verify per-app lifecycle/resource and end-to-end timing provenance; select reproducible comparable workload.
3. Execute remaining targeted fixtures and required matched trials, retaining exact build/test evidence.
4. Review all phase acceptance criteria and both trackers before claiming completion. Do not waive scope or release gates.


## Historical field log (EV-066)

Owner-supplied v0.6.20 physical USB AOA/API34 log adds scoped baseline observations, not matched HSD or current candidate evidence. Native request 1024x768/30 versus applied 1280x720; 117 reported FPS windows mean 22.63 (min 5.2); unweighted reported age window mean 64.87 ms; no receiver-rendered timing. Input layer counters overlap; audio source-selection state requires further evidence. See EV-066. Preserve all benchmark acceptance gates. No raw log or device identifiers published.


## Updated candidate evidence (EV-083 through EV-087)

Combined debug source e2e414c20ed636eed58351b642404c981ed00b26 passed 1481 tests, 28 skipped, zero failures/errors and all 18 named regression gates. API37 local replay [48058500257](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48058500257) passed; at locked180s, raw local frame median 36.065 ms, RPC median 4.878 ms, framework dispatch median 3 ms. Awake raw frame maximum 695.361 ms; no phase p95 (12 observations per phase). Do not pool three replays or count raw local samples as physical CarLife input or B07 acceptance. Signed 0.6.22 draft source 9c1e52bb74f528867cba013e885ee170ec171159 passed production signing and API36 upgrade (EV-086); its exact API37 replay [48061975289](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48061975289) was in progress, pinned host artifact and dependency gates passed at inspection. No signed API37 runtime, matched HSD benchmark, or full scenario acceptance claimed yet. No change to requirements.


## Exact signed APK runtime (EV-089)

[Run 48062727417](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48062727417) passed all 18 steps with the exact pinned production-signed 0.6.22 APK, SHA-256 matched before and after installation. The 72 local observations through 180s secure lock include a locked180s raw-frame median of 36.969ms, RPC median 6.231ms and framework dispatch median 3ms. B11 remains PARTIAL: unlock continuity and real projection not tested. B07 remains PARTIAL: local raw input is not the 1000-event transport workload. No full benchmark scenario accepted, no matched HSD comparison. Release remains draft. See EV-089 for scope and artifact provenance.


## Signed local input stress (EV-091)

[Run 48064862977](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48064862977) passed the scoped 1,000-event local workload and ten nonsecure panel cycles. At cycle10 OFF/ON, raw frame medians 40.916/41.457 ms and descriptive per-window p95 45.676/45.164 ms; maximum across windows 334.294 ms. These are not physical touch-to-wire/photon measurements or secure unlock evidence. No full scenario acceptance or comparable HSD ranking. See EV-091 and the [field review protocol](DB-P02_FIELD_REVIEW_0.6.22.md).


### Cross-version runtime scope (2026-12-08)

EV-098: candidate debug API37 native-owner IME functional and audio probes passed, 1481 unit passes, 28 skips, all 18 required named regression tests. EV-101: same candidate production source on API33–36 passed 24/28 existing probes; each API passed setup, density, authenticated helper IME route/visibility readback, hardware input, synthetic playback capture and nonsecure panel isolation. All four offline IME probes failed because the direct API was unavailable. These are scoped results, not full OS compatibility or signed-candidate acceptance. EV-105/108: activated local keyboard text entry, single-Back retention and display ownership gates verified on API33–37 (API33/34 both awake and asleep; API35–37 phone OFF). API33/34 direct fixture-insets readback discrepancy was resolved in QA using independently confirmed child window and compositor evidence; original matrix remains 25/32, not retroactively relabeled. Authenticated helper socket recovery passed 4/4 on API33–36, one observation per API (118/201/411/276 ms). This is not helper process restart or physical USB recovery. EV-109: API34 repeated audio route test 17/20, media/navigation/assistant 5/5 each, alarm exclusion 2/5 with possible prior-fixture overlap. Distinct-frequency isolated 20-trial repeat is pending (48093707039). EV-089/091 signed 0.6.22 evidence remains attributable only to that earlier APK. Do not combine debug repair results with signed release acceptance or count the 50 local TCP reconnects as physical USB cycles. B07/B11/B12 remain PARTIAL.


### Explicit remaining acceptance boundaries

- The authenticated display helper communicates over device-local loopback. Absence of Internet access, absence of an attached computer after legitimate activation, and absence of the helper process are distinct conditions. The tested helper socket recovery is not proof that the direct in-app private API works without a helper. Never treat an unavailable capability as a pass or weaken ownership checks. Keep all four failed offline-IME gates in the ledger.
- The next signed candidate must be pinned to its own hash, source and signer and must rerun functional IME, audio and upgrade gates. Debug results cannot be transferred to the earlier signed 0.6.22 APK.
- The physical test must establish actual receiver image, text entry/Back, audible audio, no unintended playback, OEM priority and USB reconnect/app state on the owner's real vehicle. Use the existing stationary field protocol; retain privacy and no-downgrade constraints.
