# DB-P04 Memory & Resources — preflight

Status: IN_PROGRESS (2026-12-11). Tracking: [DriveBridge #6](https://github.com/hp8crn9vmd-code/DriveBridge/issues/6). Source of scope: [MASTER_PLAN](MASTER_PLAN.md) revision 1.0, section 06.

## Scope (master plan section 06)

- Memory Monitor, Memory Pressure Manager, Resource Registry, Surface Pool, Bitmap Cache, Buffer Pool, Leak Detection, Thermal Governor, CPU Monitor and Resource Budget.
- Measure PSS and RSS (never summed), Java, native and graphics allocations where available, CPU and GPU load, available system memory, active displays, buffer sizes, and thermal and power state. Record unknown when access is unavailable.
- Bound cache sizes, use ownership-safe leases, release unused surfaces, encoders and buffers, and verify teardown.
- Profile foreground, background, multi-app, resize and reconnect. Keep navigation and media active where needed.
- Under pressure: release owned disposable resources first, then reduce nonessential work. Let Android manage unrelated processes.
- No arbitrary process kills, no hidden memory hacks, and no claim of zero leaks from a short test.

Acceptance (issue #6):
- Repeated resizing, switching and reconnect, and a 2 h resource soak, with no unexplained growth, leaks or unrelated app termination.
- Exact commits, runs, results and limitations are recorded.

Runtime acceptance runs (resize, switching, reconnect and the 2 h soak) are deferred to the release-candidate batch by the owner decision of 2026-12-11 (see [roadmap](ROADMAP.md)).

## Existing pieces (inventory, not completion)

| Area | Code | Observed today |
| --- | --- | --- |
| Process memory | `diag/telemetry/TelemetryRuntime.kt` | PSS and RSS sampled every 5 s behind the off-by-default switch (EV-174) |
| Thermal | `aa/ThermalThrottle.kt`, `PhoneThermal.kt` | Thermal status and headroom reduce the frame-rate and bitrate ceilings, with hysteresis |
| Owned child displays | `embed/EmbeddedSessionRegistry.kt`, `EmbeddedGatewayPolicy.MAX_LEASES` | Binder-linked leases, at most 2 split leases plus 1 full-screen; release waits for the producer's acknowledgement |
| App profiles | `desktop/AppProfiles.kt` | Roles (calls, navigation, media) recorded for later use under pressure (EV-185) |
| Bitmaps | `BrandArtwork.kt` | One decoded brand bitmap kept for the process |

## Steps

1. **Memory monitor and owned-resource snapshot (EV-187).**
   - `resource/MemoryPressure` reads pressure from two sources:
     - the system's available memory against its own low-memory threshold;
     - trim callbacks, each held for 30 s.
   - It reports NORMAL, MODERATE, LOW, CRITICAL or UNKNOWN. An unreadable source is never reported as NORMAL.
   - `EmbeddedSessionRegistry.ownedResources()` counts the child displays this process holds, and the requested pixels.
   - Behind the telemetry switch, these four are sampled with PSS and RSS:
     - the system's available memory;
     - the pressure level;
     - the owned child displays;
     - the requested pixels.
   - Nothing acts on the pressure level yet.
2. **Pressure responder (EV-188).**
   - On LOW, owned caches are released; on CRITICAL, caches and then idle owned holders. Holders serving calls, navigation or media are never released, and no process of another app is stopped.
   - Registered now: the shared brand bitmap.
   - Idle child displays are not registered: releasing one would move the app's task, which needs runtime evidence first.
   - Encoder load (EV-190): a held CRITICAL memory signal caps the encoder like a warm phone (20 fps, 75 % bitrate ceiling), with the existing 60 s hysteresis. Heat alone selects the hot level.
3. **Leak detection and teardown checks (EV-189).**
   - Owned leases return to zero after a confirmed stop (unit test).
   - Leases of an ended producer that nobody confirmed are counted stale and reclaimed when the next session starts.
   - Encoder and buffer teardown in the producer process, and the 2 h soak, stay in the deferred runtime batch.
4. **Acceptance review** against issue #6.
