package com.headswap.desk.diag

/** Per-session observation only: never changes touch dispatch or retains coordinates in logs. */
internal class TouchRepeatObservation {
    data class Snapshot(val rawDowns: Long, val adjacentIdenticalDowns: Long,
        val within30Ms: Long, val within60Ms: Long, val minGapMs: Long?, val maxGapMs: Long?)
    private var previous: ByteArray? = null
    private var previousAt = -1L
    private var rawDowns = 0L
    private var repeats = 0L
    private var within30 = 0L
    private var within60 = 0L
    private var minGap: Long? = null
    private var maxGap: Long? = null

    @Synchronized fun observe(singleRawDown: Boolean, body: ByteArray, nowMs: Long) {
        if (!singleRawDown || nowMs < 0 || body.isEmpty() || body.size > 64) {
            resetBoundary()
            return
        }
        rawDowns++
        val prior = previous
        if (prior != null && nowMs >= previousAt && prior.contentEquals(body)) {
            val gap = nowMs - previousAt
            repeats++
            if (gap <= 30) within30++
            if (gap <= 60) within60++
            minGap = minGap?.let { minOf(it, gap) } ?: gap
            maxGap = maxGap?.let { maxOf(it, gap) } ?: gap
        }
        previous = body.copyOf()
        previousAt = nowMs
    }

    @Synchronized fun resetBoundary() {
        previous = null
        previousAt = -1L
    }

    @Synchronized fun snapshot() = Snapshot(rawDowns, repeats, within30, within60, minGap, maxGap)
}
