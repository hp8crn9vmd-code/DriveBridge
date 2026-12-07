package com.headswap.desk.dex

import java.util.Locale

/** Synchronized, bounded numeric aggregates; no touch payloads. */
internal class DesktopInputDiagnostics(private val backend: String) {
    private var generation = Long.MIN_VALUE
    private var beganNs = 0L
    private var managed = false
    private var closed = false
    private var active = false
    private var count = 0L
    private var failures = 0L
    private var timed = 0L
    private var invalid = 0L
    private var queueNs = 0.0
    private var injectNs = 0.0
    private var queueMaxNs = 0L
    private var injectMaxNs = 0L
    private var depthMax = 0
    private val queueSamples = LongArray(MAX_SAMPLES)
    private val injectSamples = LongArray(MAX_SAMPLES)

    /** Called by the owning connector before accepting input for a new surface. */
    @Synchronized fun begin(token: Long): String? {
        if (closed || (managed && generation == token)) return null
        val previous = if (managed && active && count > 0) reportAndReset() + " windowEnd=replaced" else null
        managed = true
        active = true
        reset()
        generation = token
        return previous
    }

    /** A stopped connector is one-shot; no late surface callback may reopen it. */
    @Synchronized fun close(): String? {
        if (closed) return null
        closed = true
        active = false
        return if (count > 0) reportAndReset() + " windowEnd=closed" else null
    }

    /** Retire only the matching surface; late RPC completions are intentionally excluded. */
    @Synchronized fun retire(token: Long): String? {
        if (!managed || !active || generation != token) return null
        active = false
        return if (count > 0) reportAndReset() + " windowEnd=retired" else null
    }

    /** Uses the worker's existing timestamps; no per-event sample object. */
    @Synchronized fun completed(token: Long, arrivedNs: Long, startedNs: Long, finishedNs: Long,
        observedDepth: Int, succeeded: Boolean): String? {
        if (closed || (managed && (!active || generation != token))) return null
        if (generation != token) {
            reset()
            generation = token
        }
        if (count == 0L) beganNs = finishedNs
        count++
        if (!succeeded) failures++
        depthMax = maxOf(depthMax, observedDepth.coerceAtLeast(0))
        val wait = elapsed(startedNs, arrivedNs)
        val work = elapsed(finishedNs, startedNs)
        if (wait == null || work == null) {
            invalid++
        } else {
            if (timed < MAX_SAMPLES) {
                queueSamples[timed.toInt()] = wait
                injectSamples[timed.toInt()] = work
            }
            timed++
            queueNs += wait.toDouble(); injectNs += work.toDouble()
            queueMaxNs = maxOf(queueMaxNs, wait); injectMaxNs = maxOf(injectMaxNs, work)
        }
        // Include the first event's latency so a single long operation is observable.
        if (count == 1L && wait != null && work != null) beganNs = arrivedNs
        if ((elapsed(finishedNs, beganNs) ?: 0L) < WINDOW_NS && count < MAX_EVENTS) return null
        return reportAndReset()
    }

    /** Drain only this generation; never publish old samples into a replacement session. */
    @Synchronized fun flush(token: Long): String? = if (!closed && generation == token && count > 0) reportAndReset() else null

    private fun reportAndReset(): String {
        fun meanMax(sum: Double, max: Long): String = if (timed == 0L) "unavailable" else
            String.format(Locale.ROOT, "%.2f/max%.2f", sum / timed / 1_000_000.0, max / 1_000_000.0)
        fun percentile(values: LongArray): String {
            if (timed < MIN_P95_SAMPLES || timed > MAX_SAMPLES || invalid != 0L) return "unavailable"
            val n = timed.toInt()
            java.util.Arrays.sort(values, 0, n)
            val index = ((95 * n + 99) / 100) - 1
            return String.format(Locale.ROOT, "%.2f", values[index] / 1_000_000.0)
        }
        val report = "DESKTOP INPUT $backend: generation=$generation count=$count errors=$failures " +
            "queueMs=${meanMax(queueNs, queueMaxNs)} injectMs=${meanMax(injectNs, injectMaxNs)} " +
            "observedDepthMax=$depthMax timed=$timed invalidTiming=$invalid " +
            "queueP95Ms=${percentile(queueSamples)} injectP95Ms=${percentile(injectSamples)} " +
            "timingScope=connector_rpc"
        reset()
        return report
    }

    private fun reset() {
        count = 0; failures = 0; timed = 0; invalid = 0
        queueNs = 0.0; injectNs = 0.0
        queueMaxNs = 0; injectMaxNs = 0; depthMax = 0
    }

    private companion object {
        const val WINDOW_NS = 5_000_000_000L
        const val MAX_SAMPLES = 4096
        const val MIN_P95_SAMPLES = 20L
        const val MAX_EVENTS = 8192L
        fun elapsed(end: Long, start: Long): Long? {
            if (end < start) return null
            val difference = end - start
            return difference.takeIf { it >= 0 }
        }
    }
}
