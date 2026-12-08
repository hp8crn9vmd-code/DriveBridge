package com.headswap.desk.aa

/** CarLife video queue snapshot for bridge statistics (CarlifeLink.videoStats). */
class LinkVideoStats(
    /** Queue drain rate over USB, bytes/s (0 = not yet measured). */
    val drainBytesPerSec: Double,
    /** Queued video bytes / drain rate, ms. */
    val backlogMs: Long,
    val queueFrames: Int,
    val queueBytes: Long,
)

/**
 * USB video queue drain rate: video frame bytes per write+flush time in roughly one-second windows, EWMA smoothing.
 * Count write time for ALL packets (audio and commands share the video channel), but count only video bytes: this gives
 * actual video throughput for the current traffic mix. One writer thread, any reader thread.
 */
class DrainMeter(private val windowMs: Long = WINDOW_MS) {
    /** Bytes/s, 0 = not yet measured. */
    @Volatile var bytesPerSec = 0.0
        private set

    /** Rate and monotonic update time published together for diagnostics only. */
    data class Sample(val bytesPerSec: Double, val sampledAtMs: Long)
    @Volatile var diagnosticSample: Sample? = null
        private set

    private var winStartMs = NEVER
    private var winVideoBytes = 0L
    private var winBusyNs = 0L

    fun onWrite(nowMs: Long, video: Boolean, bytes: Int, durNs: Long) {
        if (winStartMs == NEVER) winStartMs = nowMs
        if (video) winVideoBytes += bytes
        winBusyNs += durNs
        if (nowMs - winStartMs < windowMs) return
        if (winVideoBytes > 0 && winBusyNs >= MIN_BUSY_NS) {
            val sample = winVideoBytes * 1e9 / winBusyNs
            val old = bytesPerSec
            bytesPerSec = if (old <= 0) sample else ALPHA * sample + (1 - ALPHA) * old
            diagnosticSample = Sample(bytesPerSec, nowMs)
        }
        winStartMs = nowMs
        winVideoBytes = 0
        winBusyNs = 0
    }

    private companion object {
        const val WINDOW_MS = 1000L
        const val ALPHA = 0.5
        const val MIN_BUSY_NS = 50_000_000L     // too little writing in the window: estimate is noisy, retain previous value
        const val NEVER = Long.MIN_VALUE
    }
}

/** CarLife video queue limit and conversion of queue size to time. Pure functions. */
object VideoQueueLimit {
    const val MAX_FRAMES = 30
    const val MAX_BACKLOG_MS = 500L

    /** Until drain rate is measured. */
    const val UNMEASURED_MAX_BYTES = 512 * 1024L

    /** Lower byte-limit bound: at very slow drain rates a single IDR must not itself count as overflow. */
    const val MIN_BYTES = 64 * 1024L

    /** How long overflow counts as bitrate pressure and the associated backlog (see [policyBacklogMs]). */
    const val OVERFLOW_HOLD_MS = 1500L
    const val OVERFLOW_BACKLOG_MS = 1000.0

    /** Queue backlog in ms; 0 until drain rate is measured. */
    fun backlogMs(queueBytes: Long, drainBytesPerSec: Double): Long =
        if (drainBytesPerSec > 0) (queueBytes * 1000 / drainBytesPerSec).toLong() else 0L

    /**
     * Queue overflow: more than 30 existing video frames or bytes exceeding about 500 ms of drain time. The incoming frame is
     * not counted: an empty queue always accepts any frame (160 KB IDR), otherwise the head unit would receive none.
     */
    fun overflow(queueFrames: Int, queueBytes: Long, drainBytesPerSec: Double): Boolean {
        if (queueFrames > MAX_FRAMES) return true
        val limit = if (drainBytesPerSec > 0) maxOf((drainBytesPerSec * MAX_BACKLOG_MS / 1000).toLong(), MIN_BYTES) else UNMEASURED_MAX_BYTES
        return queueBytes > limit
    }

    /**
     * Backlog for bitrate policy. The queue limit itself clips backlog (overflow frames are not queued,
     * backlog oscillates from zero to IDR), so its EWMA does not reach 300 ms. Therefore recent overflow
     * ([sinceOverflowMs] < [OVERFLOW_HOLD_MS]) is treated as backlog of at least [OVERFLOW_BACKLOG_MS].
     */
    fun policyBacklogMs(realMs: Long, sinceOverflowMs: Long): Double =
        if (sinceOverflowMs in 0 until OVERFLOW_HOLD_MS) maxOf(realMs.toDouble(), OVERFLOW_BACKLOG_MS) else realMs.toDouble()
}

/** Encoder IDR request limiter during queue overflow: at most once per [minIntervalMs]. */
class IdrThrottle(private val minIntervalMs: Long = MIN_INTERVAL_MS) {
    private var lastMs = NEVER

    /** True permits the request and records its time; false waits for the requested or next natural IDR. */
    fun tryRequest(nowMs: Long): Boolean {
        if (lastMs != NEVER && nowMs - lastMs < minIntervalMs) return false
        lastMs = nowMs
        return true
    }

    fun reset() {
        lastMs = NEVER
    }

    companion object {
        const val MIN_INTERVAL_MS = 1500L
        private const val NEVER = Long.MIN_VALUE
    }
}
