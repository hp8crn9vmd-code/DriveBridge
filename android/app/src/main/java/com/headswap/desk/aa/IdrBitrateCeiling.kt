package com.headswap.desk.aa

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Encoder bitrate based on keyframe size (Hyundai Tucson, Mobis CCNC, h242): on a moving map, IDR from
 * c2.qti.avc.encoder (VBR, 3.84 Mbps) grew each second from 200 to 712 KB, and beyond about 600 KB the head unit entered a loop
 * of repeated VIDEO_ENCODER_START followed by EIO. IDR exceeding [limitBytes] reduces bitrate by ×[downFactor] (not below [minBps]) for
 * each such IDR; [calmCount] consecutive IDRs below [calmBytes] increase it by ×[upFactor] (not above [maxBps]).
 * Pure logic: does not access the codec. Called from encoder threads (transcoder and placeholder), so synchronized.
 */
class IdrBitrateCeiling(
    private val maxBps: Int,
    private val minBps: Int = MIN_BPS,
    private val limitBytes: Int = LIMIT_BYTES,
    private val calmBytes: Int = CALM_BYTES,
    private val calmCount: Int = CALM_COUNT,
    private val downFactor: Double = DOWN_FACTOR,
    private val upFactor: Double = UP_FACTOR,
) {
    /** Current target bitrate, bits/s. */
    @Volatile var current = maxBps
        private set

    private var calm = 0

    /** Consecutive IDRs exceeding the limit while bitrate is at its floor (for one log line, not per frame). */
    var stuckAtFloor = 0
        private set

    /** Next IDR of [size] bytes. Returns new bitrate if changed, otherwise null. */
    @Synchronized
    fun onKeyFrame(size: Int): Int? {
        if (size > limitBytes) {
            calm = 0
            val target = max(minBps, (current * downFactor).roundToInt())
            if (target >= current) {
                stuckAtFloor++
                return null
            }
            stuckAtFloor = 0
            current = target
            return target
        }
        stuckAtFloor = 0
        if (size >= calmBytes) {
            calm = 0
            return null
        }
        if (++calm < calmCount) return null
        calm = 0
        if (current >= maxBps) return null
        val target = min(maxBps, max(current + 1, (current * upFactor).roundToInt()))
        current = target
        return target
    }

    companion object {
        const val LIMIT_BYTES = 300 * 1024
        const val CALM_BYTES = 150 * 1024
        const val CALM_COUNT = 5
        const val MIN_BPS = 1_000_000
        const val DOWN_FACTOR = 0.7
        const val UP_FACTOR = 1.15
    }
}
