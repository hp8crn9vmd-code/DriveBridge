package com.headswap.desk.aa

import com.headswap.desk.resource.MemoryPressure

/** Phone thermal source (PhoneThermal over PowerManager on device; stub in JVM tests). */
interface ThermalSource {
    /** PowerManager.THERMAL_STATUS_* (0 = NONE). */
    fun status(): Int

    /** 10-second getThermalHeadroom forecast (1.0 = SEVERE), NaN = unavailable. */
    fun headroom(): Float

    object NONE : ThermalSource {
        override fun status() = 0
        override fun headroom() = Float.NaN
    }
}

/**
 * Transcoding load reduction level based on phone temperature. [fpsCap] is the encoder frame-rate ceiling (null = unlimited),
 * [bitrateFraction] is the fraction of the mode's bitrate ceiling.
 */
enum class ThermalLevel(val fpsCap: Int?, val bitrateFraction: Double) {
    NORMAL(null, 1.0),
    WARM(20, 0.75),
    HOT(15, 0.5),
}

/**
 * Thermal transcoding load reduction (reports of phone overheating during trips). Input is PowerManager status
 * (getCurrentThermalStatus: 0 NONE .. 6 SHUTDOWN) and getThermalHeadroom forecast (1.0 = SEVERE, NaN = unknown).
 * MODERATE or forecast >= [WARM_HEADROOM] selects [ThermalLevel.WARM]; SEVERE and above selects [ThermalLevel.HOT].
 * Reduce load immediately; restore one level at a time only after the lower state persists for [RELAX_MS],
 * to prevent frame-rate oscillation at status boundaries. Pure logic: time is a parameter. [update] runs on one thread.
 */
class ThermalThrottle(private val relaxMs: Long = RELAX_MS) {
    /** Readable from any thread ([capFps] during FRAME_RATE_CHANGE handling and transcoder creation). */
    @Volatile var level = ThermalLevel.NORMAL
        private set

    /** Highest level in session and time at that level/above NORMAL, for summary. */
    var maxLevel = ThermalLevel.NORMAL
        private set
    var throttledMs = 0L
        private set

    private var lowerSinceMs = NEVER
    private var lastMs = NEVER

    /**
     * Level from a single measurement without hysteresis. DB-P04: a held CRITICAL memory pressure
     * signal also reduces encoder load to [ThermalLevel.WARM], never further; heat alone selects HOT.
     */
    fun levelFor(status: Int, headroom: Float,
        memory: MemoryPressure.Level = MemoryPressure.Level.UNKNOWN): ThermalLevel = when {
        status >= STATUS_SEVERE -> ThermalLevel.HOT
        status == STATUS_MODERATE -> ThermalLevel.WARM
        !headroom.isNaN() && headroom >= WARM_HEADROOM -> ThermalLevel.WARM
        memory == MemoryPressure.Level.CRITICAL -> ThermalLevel.WARM
        else -> ThermalLevel.NORMAL
    }

    /** Next measurement. Returns new level if changed, otherwise null. */
    fun update(nowMs: Long, status: Int, headroom: Float,
        memory: MemoryPressure.Level = MemoryPressure.Level.UNKNOWN): ThermalLevel? {
        if (lastMs != NEVER && level != ThermalLevel.NORMAL) throttledMs += maxOf(nowMs - lastMs, 0L)
        lastMs = nowMs
        val want = levelFor(status, headroom, memory)
        if (want > level) {
            level = want
            lowerSinceMs = NEVER
            if (want > maxLevel) maxLevel = want
            return want
        }
        if (want == level) {
            lowerSinceMs = NEVER
            return null
        }
        if (lowerSinceMs == NEVER) lowerSinceMs = nowMs
        if (nowMs - lowerSinceMs < relaxMs) return null
        level = ThermalLevel.values()[level.ordinal - 1]
        lowerSinceMs = if (want < level) nowMs else NEVER      // another level remains before want: wait relaxMs again
        return level
    }

    /** Thermally adjusted frame rate: no higher than level ceiling. */
    fun capFps(fps: Int): Int = level.fpsCap?.let { minOf(fps, it) } ?: fps

    /** Thermally adjusted bitrate ceiling. */
    fun capBitrate(ceilingBps: Int): Int = (ceilingBps * level.bitrateFraction).toInt()

    companion object {
        /** PowerManager.THERMAL_STATUS_* values. */
        const val STATUS_MODERATE = 2
        const val STATUS_SEVERE = 3

        /** 10-second forecast: at this fraction of SEVERE threshold, reduce load without waiting for MODERATE. */
        const val WARM_HEADROOM = 0.85f
        const val RELAX_MS = 60_000L
        private const val NEVER = Long.MIN_VALUE
    }
}
