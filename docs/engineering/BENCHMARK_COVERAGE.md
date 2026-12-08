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
| B07 1,000 input events | Local fixture touch reaches correct app; EV-051/052/053/063/064/065/066 API37 raw input startup rejected; zero samples; EV-066 historical API34 field touch aggregates | 1,000-event routing and latency workload, transport and receiver stages | PARTIAL |
| B08 non-silent media + navigation | EV-050 synthetic category capture and AV fixture | Concurrent real workload, delivered PCM/video, matching receiver | PARTIAL |
| B09 call and notification interruptions | EV-058 disabled notification feature gate/privacy and actual listener receipt | Calls, enabled interaction and interruption/resume | PARTIAL |
| B10 resource/power | EV-039/042/045/049 actual process PSS/RSS/CPU, scoped idle and local split; two exploratory observer pairs | Per-app lifecycle resources, sustained active measurements, thermal/power/GPU when available, matched reference | PARTIAL |
| B11 phone lock/unlock | EV-063–066 API37 group read unavailable (both framework readers); zero secure-lock samples | Successful lock/unlock continuity, live projection and recovery | BLOCKED |
| B12 50 disconnect/reconnect cycles | EV-034/037/039/042/049 local split state restoration; EV-056 ten local sessions passed (nine explicit reconnects); no warm source reuse; EV-058 synthetic player pause/resume on local fd loss | Fifty independent relevant disconnect/reconnect cycles, automatic recovery and restored app/media state | PARTIAL |
| B13 two-hour soak | No duration-matched soak verified in this phase | Two-hour workload, memory trend and failures | NOT_ESTABLISHED |
| B14 eight-hour soak | No duration-matched soak verified in this phase | Eight-hour workload, memory trend and failures | NOT_ESTABLISHED |
| B15 orientation/aspect/all dock edges | Local landscape split fixture; EV-058 density isolation in two profiles; EV-061 catalog resize | All intended aspect ratios/orientations and dock edges with ownership/input validation | PARTIAL |

PARTIAL means scoped evidence exists, not a passed scenario. NOT_ESTABLISHED means the required evidence has not been reconciled for this phase, not necessarily that no historical code or tests exist. No scenario above has full matched benchmark acceptance.

## Metric comparability

Reference: HSD 0.8.5 (238), DriveDeck 0.7.5 (392), physical Android 16 API36 Xiaomi/Redmi, USB AOA, requested 1280x688/30 FPS/8 Mbps. Historical sanitized aggregates in MASTER_PLAN.md only. Candidate: c9a6b7a5d9d36fe9f27a49911476986a6975984c, Launcher 3cda859d65038176aad6747e3aa6dd3013bd307d, pinned debug APKs on x86_64 emulator.

| Metric | Reference historical observation | Candidate evidence | Comparison |
|---|---|---|---|
| First video | 963 ms from link start | No usable first-video timestamp in actual local TCP session | Unavailable |
| FPS | 29 reported samples; mean 14.64 | No matching continuous motion delivered FPS | Unavailable |
| Frame age | Mean 35.7 ms | Source PTS preservation; different metric | Incomparable |
| Touch-to-wire | Max 165 ms | Raw local fixture input, not wire metric; API37 startup rejected; zero samples | Incomparable |
| Memory | Exit-only PSS 114 MB/RSS 226 MB | Mixed lifecycle and idle local TCP process samples | Incomparable |
| CPU/GPU/energy | Unknown | CPU observed, GPU/energy not established | Unavailable |
| Audio | Silent historical packets | Synthetic non-silent capture and AVC/PCM fixture | Incomparable |
| Task placement | Not established | Local submission-to-foreground observation | Unavailable |

Do not assign missing metrics zero, pool different scopes, compare different quantiles or claim superior performance. The paired harness requires matched declared contexts and at least five balanced complete pairs before a repeated descriptive result; p95 requires at least 20 observations per arm. The two observer pairs are not HSD comparisons. Actual matched device, receiver, workload, measurement method, output quality and provenance remain necessary.

## Next gates

1. Reconcile the API37 display-group diagnostic replay; prior TCP-series results recorded.
2. Verify per-app lifecycle/resource and end-to-end timing provenance; select reproducible comparable workload.
3. Execute remaining targeted fixtures and required matched trials, retaining exact build/test evidence.
4. Review all phase acceptance criteria and both trackers before claiming completion. Do not waive scope or release gates.


## Historical field log (EV-066)

Owner-supplied v0.6.20 physical USB AOA/API34 log adds scoped baseline observations, not matched HSD or current candidate evidence. Native request 1024x768/30 versus applied 1280x720; 117 reported FPS windows mean 22.63 (min 5.2); unweighted reported age window mean 64.87 ms; no receiver-rendered timing. Input layer counters overlap; audio source-selection state requires further evidence. See EV-066. Preserve all benchmark acceptance gates. No raw log or device identifiers published.
