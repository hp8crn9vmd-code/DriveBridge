package com.headswap.desk.dex

import kotlin.math.log10
import kotlin.math.roundToLong

/**
 * DB-P08: how much the captured music is attenuated while separated navigation guidance speaks.
 * Android ducks media players itself when a navigation app takes transient "may duck" focus, and
 * the loopback captures the player output after that ducking; DriveBridge adds no focus logic of
 * its own. The meter compares the music level in the [windowMs] before a prompt with the level
 * while guidance is audible: a music buffer counts only when audible guidance came within
 * [speechHoldMs] before it and audible guidance follows it, so the prompt's trailing silence and
 * hangover (when Android may already restore the music) are excluded. A prompt over quiet or absent
 * music is not judged. Only levels are kept, never samples.
 */
internal class DesktopDuckMeter(
    private val windowMs: Long = 1_000L,
    private val speechHoldMs: Long = 60L,
    private val floorDbfs: Double = FLOOR_DBFS,
) {
    private class Level(val atMs: Long, val sumSquares: Double, val samples: Long)

    private val before = ArrayDeque<Level>()
    private var inPrompt = false
    private var preSum = 0.0
    private var preSamples = 0L
    private var duringSum = 0.0
    private var duringSamples = 0L
    private var pendingSum = 0.0
    private var pendingSamples = 0L
    private var lastSpeechMs = Long.MIN_VALUE

    /** One captured music buffer (signed little-endian PCM16, any channel count). */
    fun media(nowMs: Long, pcm: ByteArray) {
        var sum = 0.0
        var n = 0L
        for (i in 0 until pcm.size - 1 step 2) {
            val s = ((pcm[i].toInt() and 0xff) or (pcm[i + 1].toInt() shl 8)).toDouble()
            sum += s * s
            n++
        }
        if (n == 0L) return
        if (!inPrompt) {
            before.addLast(Level(nowMs, sum, n))
            while (before.isNotEmpty() && nowMs - before.first().atMs > windowMs) before.removeFirst()
        } else if (lastSpeechMs != Long.MIN_VALUE && nowMs - lastSpeechMs <= speechHoldMs) {
            pendingSum += sum
            pendingSamples += n
        }
    }

    /** One guidance buffer while a prompt is open. */
    fun speech(nowMs: Long, nonSilent: Boolean) {
        if (!inPrompt || !nonSilent) return
        duringSum += pendingSum          // Music between two audible guidance buffers.
        duringSamples += pendingSamples
        pendingSum = 0.0
        pendingSamples = 0L
        lastSpeechMs = nowMs
    }

    fun promptStarted(nowMs: Long) {
        inPrompt = true
        preSum = before.sumOf { it.sumSquares }
        preSamples = before.sumOf { it.samples }
        duringSum = 0.0
        duringSamples = 0L
        pendingSum = 0.0
        pendingSamples = 0L
        lastSpeechMs = nowMs
    }

    /** Attenuation in centibels (0 = none or louder), or null when the prompt cannot be judged. */
    fun promptEnded(): Long? {
        if (!inPrompt) return null
        inPrompt = false
        before.clear()
        lastSpeechMs = Long.MIN_VALUE
        if (preSamples == 0L || duringSamples == 0L) return null
        val pre = dbfs(preSum / preSamples)
        if (pre < floorDbfs) return null
        val during = dbfs(duringSum / duringSamples)
        return ((pre - during) * 10).roundToLong().coerceIn(0L, MAX_CENTIBELS)
    }

    fun reset() {
        inPrompt = false
        before.clear()
        lastSpeechMs = Long.MIN_VALUE
    }

    companion object {
        /** Music quieter than this before a prompt is not judged. */
        const val FLOOR_DBFS = -50.0
        /** Silenced music reads as 60 dB. */
        const val MAX_CENTIBELS = 600L
        private const val FULL_SCALE_SQUARED = 32768.0 * 32768.0

        fun dbfs(meanSquare: Double): Double =
            if (meanSquare <= 0.0) -200.0 else 10 * log10(meanSquare / FULL_SCALE_SQUARED)
    }
}
