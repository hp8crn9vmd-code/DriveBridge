package com.headswap.desk.aa

/** Diagnostic estimate only. Never feeds overflow, pacing, or bitrate policy. */
internal object VideoQueueObservation {
    const val MAX_SAMPLE_AGE_MS = 5_000L
    enum class RateStatus { UNAVAILABLE, INVALID, STALE, FRESH }

    data class Snapshot(val pendingInnerBytes: Long?, val pendingVideoPackets: Int?,
        val drainBytesPerSec: Double?, val drainSampleAgeMs: Long?, val rateStatus: RateStatus,
        val estimatedBacklogMs: Double?)

    /** Queue counters are independently sampled, not one atomic queue transaction. */
    fun snapshot(nowMs: Long, bytes: Long, packets: Int, sample: DrainMeter.Sample?): Snapshot {
        val validBytes = bytes.takeIf { it >= 0 }
        val validPackets = packets.takeIf { it >= 0 }
        val age = sample?.sampledAtMs?.takeIf { it >= 0 && nowMs >= it }?.let { nowMs - it }
        val rate = sample?.bytesPerSec?.takeIf { it.isFinite() && it > 0 }
        val status = when {
            sample == null -> RateStatus.UNAVAILABLE
            age == null || rate == null -> RateStatus.INVALID
            age > MAX_SAMPLE_AGE_MS -> RateStatus.STALE
            else -> RateStatus.FRESH
        }
        val consistent = validBytes != null && validPackets != null && ((validBytes == 0L) == (validPackets == 0))
        val estimate = when {
            !consistent -> null
            validBytes == 0L -> 0.0
            status == RateStatus.FRESH -> (validBytes!!.toDouble() * 1000.0 / rate!!).takeIf { it.isFinite() }
            else -> null
        }
        return Snapshot(validBytes, validPackets, rate, age, status, estimate)
    }
}
