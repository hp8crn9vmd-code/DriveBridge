package com.headswap.desk.diag.telemetry

/**
 * Aggregates numeric observations for one projection session into bounded windows.
 *
 * - Time is the caller's monotonic elapsed nanoseconds (for example SystemClock.elapsedRealtimeNanos).
 * - A window opens at its first sample and closes when a sample arrives at or after
 *   start + windowNs, or when the session is closed or replaced. Partial windows are reported.
 * - Samples earlier than the last accepted sample of the same metric and slot are rejected and
 *   counted, never reordered. Negative values are rejected and counted.
 * - Memory is bounded: at most [TelemetrySchema.MAX_SLOTS] + 1 keys per metric and [capacity]
 *   retained samples per window. Beyond capacity, count/sum/min/max stay exact and percentiles
 *   are reported as OVER_CAPACITY.
 * - Percentiles use the nearest-rank definition on the retained samples: the value at 1-based
 *   rank ceil(q * n / 100) of the sorted window. p95 needs [TelemetrySchema.P95_MIN_SAMPLES].
 *
 * Not thread-safe; use it from one worker, as the existing diagnostics do.
 */
class TelemetrySession(
    val scenario: Scenario,
    val ordinal: Int,
    private val windowNs: Long = TelemetrySchema.DEFAULT_WINDOW_NS,
    private val capacity: Int = TelemetrySchema.DEFAULT_WINDOW_CAPACITY,
) {
    init {
        require(ordinal >= 0) { "ordinal" }
        require(windowNs > 0) { "windowNs" }
        require(capacity in 1..65_536) { "capacity" }
    }

    private data class Key(val metric: Metric, val slot: Int?)

    private inner class Window(val key: Key) {
        var startNs = 0L
        var lastNs = Long.MIN_VALUE
        var count = 0L
        var rejectedOutOfOrder = 0L
        var rejectedNegative = 0L
        var sum: Long? = 0L
        var min = Long.MAX_VALUE
        var max = Long.MIN_VALUE
        val samples = LongArray(capacity)
        var retained = 0

        fun reset(start: Long) {
            startNs = start; count = 0; rejectedOutOfOrder = 0; rejectedNegative = 0
            sum = 0L; min = Long.MAX_VALUE; max = Long.MIN_VALUE; retained = 0
        }
    }

    private val windows = LinkedHashMap<Key, Window>()
    private val unavailable = LinkedHashMap<Key, UnavailableReason>()
    private val pending = ArrayList<MetricSummary>()
    private var closed = false

    /** Records one observation. Returns false when the sample was rejected or the session is closed. */
    fun record(metric: Metric, slot: Int?, elapsedNs: Long, value: Long): Boolean {
        check(!closed) { "session closed" }
        val key = Key(metric, checkedSlot(slot))
        var window = windows[key]
        if (window == null) {
            window = Window(key).also { it.reset(elapsedNs) }
            windows[key] = window
        }
        if (window.lastNs != Long.MIN_VALUE && elapsedNs < window.lastNs) {
            window.rejectedOutOfOrder++
            return false
        }
        if (value < 0) {
            window.rejectedNegative++
            return false
        }
        if (window.count > 0 && elapsedNs - window.startNs >= windowNs) {
            pending += summarize(window, elapsedNs, WindowEnd.ELAPSED)
            window.reset(elapsedNs)
        } else if (window.count == 0L) {
            window.startNs = elapsedNs
        }
        window.lastNs = elapsedNs
        window.count++
        window.sum = window.sum?.let { s -> try { Math.addExact(s, value) } catch (_: ArithmeticException) { null } }
        if (value < window.min) window.min = value
        if (value > window.max) window.max = value
        if (window.retained < capacity) window.samples[window.retained++] = value
        unavailable.remove(key)
        return true
    }

    /** Declares that a metric cannot be measured in this session, with a typed reason. */
    fun markUnavailable(metric: Metric, slot: Int?, reason: UnavailableReason) {
        check(!closed) { "session closed" }
        require(reason != UnavailableReason.OVER_CAPACITY && reason != UnavailableReason.INSUFFICIENT_SAMPLES) {
            "statistic-level reason"
        }
        val key = Key(metric, checkedSlot(slot))
        if (windows[key]?.count ?: 0L > 0L) return
        unavailable[key] = reason
    }

    /** Returns and clears the windows completed so far. */
    fun drain(): List<MetricSummary> {
        val out = ArrayList(pending)
        pending.clear()
        return out
    }

    /** Ends the session: reports every partial window and every declared unavailable metric. */
    fun close(nowNs: Long, end: WindowEnd = WindowEnd.SESSION_CLOSED): List<MetricSummary> {
        require(end != WindowEnd.ELAPSED) { "end" }
        if (closed) return emptyList()
        closed = true
        for (window in windows.values) {
            if (window.count > 0 || window.rejectedOutOfOrder > 0 || window.rejectedNegative > 0) {
                pending += summarize(window, maxOf(nowNs, window.lastNs), end)
            }
        }
        for ((key, reason) in unavailable) {
            pending += MetricSummary(TelemetrySchema.VERSION, scenario, ordinal, key.slot, key.metric,
                SummaryStatus.UNAVAILABLE, reason, null, null, end, 0, 0, 0, 0,
                null, null, null, null, null, null, null)
        }
        windows.clear(); unavailable.clear()
        return drain()
    }

    private fun summarize(window: Window, endNs: Long, end: WindowEnd): MetricSummary {
        val n = window.count
        if (n == 0L) {
            return MetricSummary(TelemetrySchema.VERSION, scenario, ordinal, window.key.slot, window.key.metric,
                SummaryStatus.UNAVAILABLE, UnavailableReason.NOT_OBSERVED, window.startNs, endNs, end, 0,
                window.rejectedOutOfOrder, window.rejectedNegative, 0, null, null, null,
                null, UnavailableReason.NOT_OBSERVED, null, UnavailableReason.NOT_OBSERVED)
        }
        val complete = n == window.retained.toLong()
        val sorted = window.samples.copyOf(window.retained).also { it.sort() }
        val p50 = if (complete) nearestRank(sorted, 50) else null
        val p95 = if (complete && n >= TelemetrySchema.P95_MIN_SAMPLES) nearestRank(sorted, 95) else null
        return MetricSummary(TelemetrySchema.VERSION, scenario, ordinal, window.key.slot, window.key.metric,
            SummaryStatus.MEASURED, null, window.startNs, endNs, end, n,
            window.rejectedOutOfOrder, window.rejectedNegative, window.retained,
            window.sum, window.min, window.max,
            p50, if (p50 == null) UnavailableReason.OVER_CAPACITY else null,
            p95, when {
                p95 != null -> null
                !complete -> UnavailableReason.OVER_CAPACITY
                else -> UnavailableReason.INSUFFICIENT_SAMPLES
            })
    }

    private fun checkedSlot(slot: Int?): Int? {
        require(slot == null || slot in 0 until TelemetrySchema.MAX_SLOTS) { "slot" }
        return slot
    }

    companion object {
        /** Nearest-rank percentile of an ascending array: 1-based rank ceil(q * n / 100). */
        fun nearestRank(sorted: LongArray, q: Int): Long {
            require(sorted.isNotEmpty() && q in 1..100)
            val rank = ((q.toLong() * sorted.size + 99) / 100).toInt()
            return sorted[rank - 1]
        }
    }
}

/**
 * Owns the current session. Starting a new session reports the old one's partial windows as
 * SESSION_REPLACED; nothing is inherited by the new ordinal.
 */
class TelemetryRecorder(
    private val windowNs: Long = TelemetrySchema.DEFAULT_WINDOW_NS,
    private val capacity: Int = TelemetrySchema.DEFAULT_WINDOW_CAPACITY,
) {
    private var nextOrdinal = 0
    var current: TelemetrySession? = null
        private set

    fun start(scenario: Scenario, nowNs: Long): List<MetricSummary> {
        val previous = current?.close(nowNs, WindowEnd.SESSION_REPLACED).orEmpty()
        current = TelemetrySession(scenario, nextOrdinal++, windowNs, capacity)
        return previous
    }

    fun stop(nowNs: Long): List<MetricSummary> {
        val out = current?.close(nowNs).orEmpty()
        current = null
        return out
    }
}
