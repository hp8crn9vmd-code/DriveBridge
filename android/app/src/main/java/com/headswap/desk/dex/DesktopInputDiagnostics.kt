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
        if (wait < 0 || work < 0) {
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
        if (count == 1L && wait >= 0 && work >= 0) beganNs = arrivedNs
        if (elapsed(finishedNs, beganNs) < WINDOW_NS && count < MAX_EVENTS) return null
        return reportAndReset()
    }

    /** Drain only this generation; never publish old samples into a replacement session. */
    @Synchronized fun flush(token: Long): String? = if (!closed && generation == token && count > 0) reportAndReset() else null

    private fun reportAndReset(): String {
        val prefix = "DESKTOP INPUT $backend: generation=$generation count=$count errors=$failures "
        val middle = " observedDepthMax=$depthMax timed=$timed invalidTiming=$invalid "
        val tail = " timingScope=connector_rpc"
        val report = if (timed == 0L) {
            prefix + "queueMs=unavailable injectMs=unavailable" + middle +
                "queueP95Ms=unavailable injectP95Ms=unavailable" + tail
        } else {
            val queueMean = queueNs / timed / 1_000_000.0
            val injectMean = injectNs / timed / 1_000_000.0
            val queueMax = queueMaxNs / 1_000_000.0
            val injectMax = injectMaxNs / 1_000_000.0
            val means = "queueMs=%.2f/max%.2f injectMs=%.2f/max%.2f"
            if (timed in MIN_P95_SAMPLES..MAX_SAMPLES.toLong() && invalid == 0L) {
                val n = timed.toInt()
                val index = ((95 * n + 99) / 100) - 1
                java.util.Arrays.sort(queueSamples, 0, n)
                java.util.Arrays.sort(injectSamples, 0, n)
                String.format(Locale.ROOT, "%s$means%squeueP95Ms=%.2f injectP95Ms=%.2f%s",
                    prefix, queueMean, queueMax, injectMean, injectMax, middle,
                    queueSamples[index] / 1_000_000.0, injectSamples[index] / 1_000_000.0, tail)
            } else {
                prefix + String.format(Locale.ROOT, means, queueMean, queueMax, injectMean, injectMax) +
                    middle + "queueP95Ms=unavailable injectP95Ms=unavailable" + tail
            }
        }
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
        fun elapsed(end: Long, start: Long): Long {
            if (end < start) return -1L
            val difference = end - start
            return if (difference >= 0) difference else -1L
        }
    }
}
