package com.headswap.desk.diag

/** Completed nonempty VIDEO_DATA packets, not decoded/presented frames or access units. */
internal class VideoWriteObservation {
    private var startedAt: Long? = null
    private var lastAt: Long? = null
    private var firstAt: Long? = null
    private var packets = 0L
    private var payloadBytes = 0L
    private var invalid = 0L
    private var closed = false

    data class Snapshot(val elapsedMs: Long, val packets: Long, val payloadBytes: Long,
        val firstWriteMs: Long?, val packetsPerSecond: Double?, val payloadBitsPerSecond: Double?,
        val invalidTimestamps: Long)

    @Synchronized fun start(nowMs: Long) {
        if (closed) return
        startedAt = nowMs.takeIf { it >= 0 }
        lastAt = null; firstAt = null; packets = 0; payloadBytes = 0; invalid = 0
    }

    @Synchronized fun completed(bytes: Int, nowMs: Long) {
        val start = startedAt ?: return
        if (closed || bytes <= 0) return
        if (nowMs < (lastAt ?: start)) {
            invalid++
            return
        }
        if (firstAt == null) firstAt = nowMs
        lastAt = nowMs
        packets++
        payloadBytes += bytes.toLong()
    }

    @Synchronized fun snapshot(nowMs: Long): Snapshot? {
        val start = startedAt ?: return null
        if (closed || nowMs < (lastAt ?: start)) return null
        val elapsed = nowMs - start
        val rateAvailable = elapsed >= 1_000 && invalid == 0L
        return Snapshot(elapsed, packets, payloadBytes, firstAt?.minus(start),
            if (rateAvailable) packets * 1000.0 / elapsed else null,
            if (rateAvailable) payloadBytes * 8000.0 / elapsed else null, invalid)
    }

    @Synchronized fun pause() { startedAt = null }
    @Synchronized fun close() { closed = true; startedAt = null }
}
