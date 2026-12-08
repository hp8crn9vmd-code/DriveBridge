package com.headswap.desk.diag

/** Session-local counts of completed MD-to-HU audio DATA writes, not audible output. */
internal class AudioWriteObservation(private val startedAtMs: Long) {
    enum class Channel { MEDIA, TTS, VR }
    private class Lane {
        var packets = 0L
        var payloadBytes = 0L
        var empty = 0L
        var invalidLengths = 0L
        var invalidTimestamps = 0L
        var firstAt: Long? = null
        var lastAt: Long? = null
    }
    private val lanes = Array(Channel.entries.size) { Lane() }
    private var closed = false

    data class ChannelSnapshot(val channel: Channel, val packets: Long, val payloadBytes: Long,
        val emptyDataMessages: Long, val invalidLengths: Long, val invalidTimestamps: Long,
        val firstWriteMs: Long?, val packetsPerSecond: Double?, val payloadBitsPerSecond: Double?)
    data class Snapshot(val elapsedMs: Long, val channels: List<ChannelSnapshot>)

    /** Exact outbound channel/type pairs from Ch and CarlifeAudio; never classify by channel alone. */
    @Synchronized fun completed(channel: Int, type: Int, declaredBytes: Int, bodyBytes: Int, nowMs: Long) {
        if (closed) return
        val kind = when {
            channel == 3 && type == 0x00030006 -> Channel.MEDIA
            channel == 4 && type == 0x00040003 -> Channel.TTS
            channel == 5 && type == 0x00050003 -> Channel.VR
            else -> return
        }
        val lane = lanes[kind.ordinal]
        if (declaredBytes < 0 || bodyBytes < 0 || declaredBytes != bodyBytes) { lane.invalidLengths++; return }
        if (bodyBytes == 0) { lane.empty++; return }
        lane.packets++
        lane.payloadBytes += bodyBytes.toLong()
        if (startedAtMs < 0 || nowMs < (lane.lastAt ?: startedAtMs)) { lane.invalidTimestamps++; return }
        if (lane.firstAt == null) lane.firstAt = nowMs
        lane.lastAt = nowMs
    }

    @Synchronized fun snapshot(nowMs: Long): Snapshot? = if (closed) null else collect(nowMs)

    /** Retire this collector and return its final snapshot once. Later callbacks are ignored. */
    @Synchronized fun close(nowMs: Long): Snapshot? {
        if (closed) return null
        closed = true
        return collect(nowMs)
    }

    private fun collect(nowMs: Long): Snapshot? {
        if (startedAtMs < 0 || nowMs < startedAtMs || lanes.any { nowMs < (it.lastAt ?: startedAtMs) }) return null
        val elapsed = nowMs - startedAtMs
        return Snapshot(elapsed, Channel.entries.map { kind ->
            val lane = lanes[kind.ordinal]
            val rateAvailable = elapsed >= 1000 && lane.invalidTimestamps == 0L
            ChannelSnapshot(kind, lane.packets, lane.payloadBytes, lane.empty, lane.invalidLengths,
                lane.invalidTimestamps, lane.firstAt?.minus(startedAtMs),
                if (rateAvailable) lane.packets * 1000.0 / elapsed else null,
                if (rateAvailable) lane.payloadBytes * 8000.0 / elapsed else null)
        })
    }
}
