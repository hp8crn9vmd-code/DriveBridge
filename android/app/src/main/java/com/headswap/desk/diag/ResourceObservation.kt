package com.headswap.desk.diag

/** Host process only. CPU percent is relative to one core, not device-wide utilization. */
internal class ResourceObservation {
    private var previousElapsedMs: Long? = null
    private var previousCpuMs: Long? = null

    data class Sample(val pssKiB: Long?, val availableSystemKiB: Long?,
        val cpuPercentOfOneCore: Double?, val cpuWindowMs: Long?,
        val rssKiB: Long?, val probeDurationNs: Long?)

    @Synchronized fun reset() {
        previousElapsedMs = null
        previousCpuMs = null
    }

    @Synchronized fun observe(elapsedMs: Long, cpuMs: Long?, pssKiB: Long?,
        availableSystemKiB: Long?, rssKiB: Long? = null, probeDurationNs: Long? = null): Sample {
        val elapsed = elapsedMs.takeIf { it >= 0 }
        val cpu = cpuMs?.takeIf { it >= 0 }
        val oldElapsed = previousElapsedMs
        val oldCpu = previousCpuMs
        val window = if (elapsed != null && oldElapsed != null && elapsed > oldElapsed)
            elapsed - oldElapsed else null
        val percent = if (window != null && window >= MIN_WINDOW_MS && cpu != null &&
            oldCpu != null && cpu >= oldCpu) 100.0 * (cpu - oldCpu).toDouble() / window else null
        // Preserve a valid baseline across samples too close together. Invalid or reset
        // clocks/counters break continuity, never bridge an unavailable observation.
        if (elapsed == null || cpu == null || oldElapsed == null || oldCpu == null ||
            elapsed <= oldElapsed || cpu < oldCpu || window == null || window >= MIN_WINDOW_MS) {
            previousElapsedMs = if (cpu != null) elapsed else null
            previousCpuMs = if (elapsed != null) cpu else null
        }
        return Sample(pssKiB?.takeIf { it > 0 }, availableSystemKiB?.takeIf { it >= 0 },
            percent, if (percent != null) window else null,
            rssKiB?.takeIf { it > 0 }, probeDurationNs?.takeIf { it >= 0 })
    }

    private companion object { const val MIN_WINDOW_MS = 1_000L }
}
