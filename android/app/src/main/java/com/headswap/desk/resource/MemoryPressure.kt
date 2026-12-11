package com.headswap.desk.resource

import android.content.ComponentCallbacks2
import android.content.Context
import android.content.res.Configuration
import android.os.SystemClock

/**
 * DB-P04 step 1: memory pressure as DriveBridge can observe it, never estimated.
 *
 * Two sources:
 * - the system's free memory against its low-memory threshold (ActivityManager.MemoryInfo);
 * - trim callbacks delivered to this process. On current Android only UI_HIDDEN and BACKGROUND
 *   arrive; older platforms also deliver the RUNNING_* levels.
 *
 * A trim signal is held for [TRIM_HOLD_MS], then it expires unless repeated. The reported level is
 * the more severe of the two sources. UNKNOWN means neither source was readable; it is never NORMAL.
 * A trim signal is passed to [PressureResponder.process], which releases owned resources;
 * other apps' processes are left to Android.
 */
object MemoryPressure {
    /** Declaration order is severity, lowest first. */
    enum class Level { UNKNOWN, NORMAL, MODERATE, LOW, CRITICAL }

    const val TRIM_HOLD_MS = 30_000L

    /** Level for a trim callback, or null when the callback is not a memory pressure signal. */
    @Suppress("DEPRECATION")
    fun fromTrim(level: Int): Level? = when {
        level >= ComponentCallbacks2.TRIM_MEMORY_MODERATE -> Level.CRITICAL // 60, 80: process near the kill list.
        level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND -> Level.LOW // 40
        level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> null // 20: UI left the screen, not pressure.
        level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL -> Level.CRITICAL // 15
        level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> Level.LOW // 10
        level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE -> Level.MODERATE // 5
        else -> null
    }

    /**
     * Level from the system's free memory. Thresholds are multiples of the system's own low-memory
     * threshold, not fixed sizes, so they follow the device.
     */
    fun fromSystem(availableBytes: Long, thresholdBytes: Long, lowMemory: Boolean): Level = when {
        availableBytes <= 0 || thresholdBytes <= 0 -> Level.UNKNOWN
        lowMemory || availableBytes <= thresholdBytes -> Level.CRITICAL
        availableBytes <= 2 * thresholdBytes -> Level.LOW
        availableBytes <= 4 * thresholdBytes -> Level.MODERATE
        else -> Level.NORMAL
    }

    fun worst(a: Level, b: Level): Level = if (a.ordinal >= b.ordinal) a else b

    /** Latest trim signal with expiry. Thread-safe. */
    class Tracker(private val holdMs: Long = TRIM_HOLD_MS) {
        private var level: Level? = null
        private var atMs = 0L

        @Synchronized fun trimmed(trimLevel: Int, nowMs: Long) {
            val next = fromTrim(trimLevel) ?: return
            // A stronger signal replaces a weaker one at once; a weaker one waits for expiry.
            val held = heldAt(nowMs)
            if (held == null || next.ordinal >= held.ordinal) { level = next; atMs = nowMs }
        }

        @Synchronized fun heldAt(nowMs: Long): Level? {
            val current = level ?: return null
            if (nowMs - atMs >= holdMs) { level = null; return null }
            return current
        }

        /** Combined level: the system reading with any held trim signal. */
        fun current(nowMs: Long, system: Level): Level {
            val trim = heldAt(nowMs) ?: return system
            return if (system == Level.UNKNOWN) trim else worst(system, trim)
        }
    }

    val tracker = Tracker()
    @Volatile private var installed = false

    private fun trimmed(level: Int) {
        val now = SystemClock.elapsedRealtime()
        tracker.trimmed(level, now)
        // Respond to the trim signal itself: the system reading is sampled only with telemetry on.
        PressureResponder.process.respond(fromTrim(level) ?: return)
    }

    /** Registers the trim callback and the process's own caches once. */
    fun install(ctx: Context) {
        if (installed) return
        synchronized(this) {
            if (installed) return
            ctx.applicationContext.registerComponentCallbacks(object : ComponentCallbacks2 {
                override fun onTrimMemory(level: Int) = trimmed(level)
                override fun onConfigurationChanged(newConfig: Configuration) = Unit
                @Deprecated("Deprecated in Java")
                override fun onLowMemory() = trimmed(ComponentCallbacks2.TRIM_MEMORY_COMPLETE)
            })
            PressureResponder.process.register(PressureResponder.cache(com.headswap.desk.BrandArtwork::release))
            installed = true
        }
    }
}
