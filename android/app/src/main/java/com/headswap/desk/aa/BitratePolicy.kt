package com.headswap.desk.aa

import java.util.Locale

import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

/**
 * Transport-specific [BitratePolicy] parameters. [USB] retains previous behavior (cable: start at ceiling, decrease to 0.8 of drain rate,
 * increase by 10% every 10 seconds). [WIFI] is wireless (plan E3, 5.3): start at 0.75 of ceiling, decrease by at least a ×0.7 step,
 * increase by 20% every five seconds after ten seconds of calm; exceed startup rate only after 60 seconds without decreases.
 */
data class BitrateProfile(
    val name: String,
    /** Session start: fraction of ceiling. */
    val startFraction: Double,
    /** Minimum decrease step: target no higher than current * downStep (1.0 = drain rate only). */
    val downStep: Double,
    /** Decrease even without measured drain rate (using [downStep] alone). */
    val downWithoutDrain: Boolean,
    val upFactor: Double,
    /** Calm period after decrease before increasing. */
    val upWaitMs: Long,
    /** Interval between increase steps. */
    val upIntervalMs: Long,
    /** Exceed startup bitrate only after this many ms without decreases (since session start or last decrease). */
    val aboveStartAfterMs: Long,
) {
    companion object {
        val USB = BitrateProfile("usb", 1.0, 1.0, false, 1.1, 10_000L, 10_000L, 0L)
        val WIFI = BitrateProfile("wifi", 0.75, 0.7, true, 1.2, 10_000L, 5_000L, 60_000L)
    }
}

/**
 * Encoder target bitrate based on CarLife video queue: the head unit accepts video at a limited rate
 * (Kia Seltos ~210 KiB/s); a 6 Mbps encoder fills the queue and latency grows to seconds. Decrease to 0.8 of drain rate,
 * increase in steps after calm (see [BitrateProfile]). Pure logic: time is a parameter; no codec access.
 * [update] runs on one thread, [lowerCeiling] on any thread; [current] is readable from any thread.
 */
class BitratePolicy(ceilingBps: Int, floorBps: Int = FLOOR_BPS, val profile: BitrateProfile = BitrateProfile.USB) {
    val floorBps = min(floorBps, ceilingBps)

    /** Ceiling in bits/s. Live decreases only via [lowerCeiling] (head unit frame size limit). */
    @Volatile var ceilingBps = ceilingBps
        private set

    /**
     * Phone thermal ceiling in bits/s (Int.MAX_VALUE = none). Unlike [ceilingBps], it is restored when
     * the phone cools; subsequent increases use normal steps.
     */
    @Volatile var thermalCapBps = Int.MAX_VALUE
        private set

    /** Session startup bitrate: ceiling (USB) or fraction of it (wireless). */
    val startBps = max(this.floorBps, (ceilingBps * profile.startFraction).toInt())

    /** Current target, bits/s. */
    @Volatile var current = startBps
        private set

    /** Smoothed backlog, ms (for logs and tests). */
    var smoothedMs = 0.0
        private set

    /** Description of last change (for one caller log line). */
    var lastReason = ""
        private set

    var downs = 0
        private set
    var ups = 0
        private set
    var minBps = startBps
        private set

    private var lastSampleMs = NEVER
    private var lastDownMs = NEVER
    private var calmSinceMs = NEVER
    private var upNotBeforeMs = NEVER
    private var cleanSinceMs = NEVER

    /**
     * Next measurement: queue backlog (ms) and drain rate (bytes/s, 0 = not measured). Returns new bitrate
     * if changed, otherwise null. Backlog uses time-based EWMA (tau one second), so a single 160 KB IDR
     * does not trigger reduction and results are independent of call frequency.
     */
    @Synchronized
    fun update(nowMs: Long, backlogMs: Double, drainBytesPerSec: Double): Int? {
        smoothedMs = if (lastSampleMs == NEVER) backlogMs else {
            val dt = max(nowMs - lastSampleMs, 0L)
            smoothedMs + (1 - exp(-dt / TAU_MS)) * (backlogMs - smoothedMs)
        }
        lastSampleMs = nowMs
        if (cleanSinceMs == NEVER) cleanSinceMs = nowMs

        if (smoothedMs < UP_BACKLOG_MS) {
            if (calmSinceMs == NEVER) calmSinceMs = nowMs
        } else {
            calmSinceMs = NEVER
        }

        val drainOk = drainBytesPerSec > 0 || profile.downWithoutDrain
        if (smoothedMs > DOWN_BACKLOG_MS && drainOk && (lastDownMs == NEVER || nowMs - lastDownMs >= DOWN_INTERVAL_MS)) {
            var target = current
            if (drainBytesPerSec > 0) target = min(target, (drainBytesPerSec * 8 * DOWN_FACTOR).toInt())
            if (profile.downStep < 1.0) target = min(target, (current * profile.downStep).toInt())
            target = max(floorBps, target)
            if (target < current) {
                lastReason = "backlog %.0f ms (smoothed) > %d ms, drain %.0f KiB/s".format(Locale.ROOT, smoothedMs, DOWN_BACKLOG_MS, drainBytesPerSec / 1024)
                current = target
                lastDownMs = nowMs
                cleanSinceMs = nowMs
                calmSinceMs = NEVER
                upNotBeforeMs = nowMs + profile.upWaitMs
                downs++
                if (target < minBps) minBps = target
                return target
            }
        }

        val limit = min(ceilingBps, thermalCapBps)
        if (calmSinceMs != NEVER && nowMs - calmSinceMs >= profile.upWaitMs && nowMs >= upNotBeforeMs && current < limit) {
            val cap = if (nowMs - cleanSinceMs >= profile.aboveStartAfterMs) limit else min(startBps, limit)
            if (current >= cap) return null
            val target = min(cap, max(current + 1, (current * profile.upFactor).toInt()))
            lastReason = "backlog < %d ms for %d s".format(Locale.ROOT, UP_BACKLOG_MS, (nowMs - calmSinceMs) / 1000)
            current = target
            upNotBeforeMs = nowMs + profile.upIntervalMs
            ups++
            return target
        }
        return null
    }

    /**
     * Lower ceiling (not below [floorBps]); never raise it. If [current] exceeds new ceiling, it
     * is clipped to it. True means ceiling changed (caller checks [current] and applies it to encoder).
     */
    @Synchronized
    fun lowerCeiling(newCeilingBps: Int): Boolean {
        val c = max(floorBps, newCeilingBps)
        if (c >= ceilingBps) return false
        ceilingBps = c
        if (current > c) {
            current = c
            lastReason = "ceiling lowered to %d kbps".format(Locale.ROOT, c / 1000)
            if (c < minBps) minBps = c
        }
        return true
    }

    /**
     * Thermal ceiling (not below [floorBps]; Int.MAX_VALUE removes it). Clip [current] immediately if above ceiling.
     * True means [current] changed (caller applies it to encoder).
     */
    @Synchronized
    fun setThermalCap(capBps: Int): Boolean {
        thermalCapBps = if (capBps == Int.MAX_VALUE) capBps else max(floorBps, capBps)
        if (current <= thermalCapBps) return false
        current = thermalCapBps
        lastReason = "thermal ceiling %d kbps".format(Locale.ROOT, thermalCapBps / 1000)
        if (current < minBps) minBps = current
        return true
    }

    companion object {
        const val FLOOR_BPS = 800_000
        const val DOWN_BACKLOG_MS = 300L
        const val UP_BACKLOG_MS = 100L
        const val DOWN_INTERVAL_MS = 1000L
        const val UP_WAIT_MS = 10_000L
        const val DOWN_FACTOR = 0.8
        const val UP_FACTOR = 1.1
        private const val TAU_MS = 1000.0
        private const val NEVER = Long.MIN_VALUE
    }
}
