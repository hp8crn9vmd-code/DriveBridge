package com.headswap.desk.aa

import com.headswap.desk.R

/**
 * Frame rate setting: Auto (as requested by the head unit in VIDEO_ENCODER_INIT) or fixed; default 15.
 * Read once per connection (SessionConfig); not effective in passthrough.
 */
enum class FpsSetting(val titleRes: Int, val subRes: Int, val fixed: Int?) {
    AUTO(R.string.fps_auto_title, R.string.fps_auto_sub, null),
    FPS15(R.string.fps_15_title, R.string.fps_15_sub, 15),
    FPS30(R.string.fps_30_title, R.string.fps_30_sub, 30),
    FPS60(R.string.fps_60_title, R.string.fps_60_sub, 60);

    companion object {
        val DEFAULT = FPS15

        /** By name from preferences; unknown or empty values use the default. */
        fun parse(key: String?): FpsSetting = values().firstOrNull { it.name == key } ?: DEFAULT
    }
}

/**
 * Frame gate before the encoder: timestamps determine whether to forward a frame. A Surface-input encoder encodes
 * each swap, so KEY_FRAME_RATE does not limit frame rate; only this gate does.
 * By default a target >= 30 (or <= 0) passes everything; direct Surface sets limitHighFps=true.
 * For AA: input never exceeds 30 fps, and timestamp gating at 30/30 would lose frames
 * due to input jitter. Below 30, use a slot grid: a slot every period, accepting frames from half a period before the slot onward.
 * Called from one thread (GL relay); targetFps can be changed from any thread.
 */
class FrameGate(initialFps: Int, private val limitHighFps: Boolean = false) {
    @Volatile var targetFps: Int = initialFps
    private var nextNs = NONE

    /** True forwards the frame; false skips it. */
    fun shouldEmit(nowNs: Long): Boolean {
        val fps = targetFps
        if (fps <= 0 || (!limitHighFps && fps >= PASS_ALL_FPS)) {
            nextNs = NONE           // switching to a lower target resets the slot grid
            return true
        }
        val period = 1_000_000_000L / fps
        if (nextNs == NONE) {
            nextNs = nowNs + period
            return true
        }
        // High-refresh desktop input needs a narrow rounding tolerance, not AA's
        // half-period jitter allowance (which can emit adjacent fast frames).
        val tolerance = if (limitHighFps) minOf(1_000_000L, period / 2) else period / 2
        if (nowNs < nextNs - tolerance) return false
        nextNs += period
        if (nowNs - nextNs > period) nextNs = nowNs + period     // more than one period behind (input slower than target): reset grid
        return true
    }

    /** Target frame-rate period in ns (0 = unlimited). */
    fun periodNs(): Long = targetFps.let { if (it <= 0) 0L else 1_000_000_000L / it }

    /** New AA session: forward the first frame immediately. */
    fun reset() {
        nextNs = NONE
    }

    private companion object {
        const val NONE = Long.MIN_VALUE
        const val PASS_ALL_FPS = 30
    }
}
