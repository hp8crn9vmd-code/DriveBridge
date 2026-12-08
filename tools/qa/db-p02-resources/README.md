# DB-P02 resource observation preparation

Host-process PSS in KiB, available system memory in KiB, and CPU time delta divided by elapsed monotonic time are separate metrics. CPU percent is relative to one logical core, can exceed 100%, and is unavailable until a valid window of at least 1000 ms exists. A missing or invalid observation is not zero. Counter and clock resets invalidate the prior CPU baseline. No identifiers, raw logs, permissions, process killing, or upload.

ResourceObservation.kt is pure Kotlin; standalone Check.kt compiled locally with kotlinc and executed on JVM: 21 assertions PASS. ResourceProbe.kt is an Android API adapter, not compiled or executed against Android yet, and not wired to a scheduler. Do not call it from the UI/input/video threads. PSS is the host process only (not helper processes, per-app memory, RSS, GPU or total application footprint). Sampling overhead and lifecycle isolation require device validation. RSS, GPU, per-app memory and energy remain unavailable.

Next: implement bounded session-owned background scheduling with cancellation and no stale results; run Android tests and measure sampling cost. No change to DB-P01 candidate or new CI.
