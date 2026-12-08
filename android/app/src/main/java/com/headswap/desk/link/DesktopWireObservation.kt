package com.headswap.desk.link

/** Counts completed timestamped desktop video write tokens, not displayed frames. Owner lock is DesktopAvTimeline. */
internal class DesktopWireObservation {
    private var active = false
    private var startUs = 0L
    private var lastUs = 0L
    private var completed = 0L
    private var staleCompleted = 0L
    private var invalidClock = 0L
    private var invalidAge = 0L
    private var validAges = 0L
    private var ageSumUs = 0.0
    private var maxAgeUs = 0L

    data class Snapshot(val elapsedUs: Long, val completed: Long, val staleCompleted: Long,
        val writesPerSecond: Double?, val validAges: Long, val meanPresentationToWriteUs: Double?,
        val maxPresentationToWriteUs: Long?, val invalidClock: Long, val invalidAge: Long)

    fun reset(enabled: Boolean, nowUs: Long) {
        active = enabled
        startUs = nowUs; lastUs = nowUs
        completed = 0; staleCompleted = 0; invalidClock = 0; invalidAge = 0
        validAges = 0; ageSumUs = 0.0; maxAgeUs = 0
    }

    fun record(ptsUs: Long, nowUs: Long, stale: Boolean) {
        if (!active) return
        completed++
        if (stale) staleCompleted++
        if (nowUs - lastUs < 0 || nowUs - startUs < 0) {
            invalidClock++; invalidAge++
            return
        }
        lastUs = nowUs
        val age = nowUs - ptsUs
        if (age < 0) { invalidAge++; return }
        validAges++
        ageSumUs += age.toDouble()
        if (age > maxAgeUs) maxAgeUs = age
    }

    fun snapshot(nowUs: Long): Snapshot? {
        if (!active || nowUs - lastUs < 0 || nowUs - startUs < 0) return null
        val elapsed = nowUs - startUs
        return Snapshot(elapsed, completed, staleCompleted,
            if (elapsed >= 1_000_000 && invalidClock == 0L) completed * 1_000_000.0 / elapsed else null,
            validAges, if (validAges > 0) ageSumUs / validAges else null,
            maxAgeUs.takeIf { validAges > 0 }, invalidClock, invalidAge)
    }
}
