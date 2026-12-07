package com.headswap.desk.aa

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoPacingTest {
    @Test
    fun idrThrottleLimitsRequestsToOncePerInterval() {
        val t = IdrThrottle()
        assertTrue(t.tryRequest(0))                  // first request succeeds even at zero time
        assertFalse(t.tryRequest(10))
        assertFalse(t.tryRequest(1499))
        assertTrue(t.tryRequest(1500))
        assertFalse(t.tryRequest(2999))              // rejection does not shift time: measure from last issued request
        assertTrue(t.tryRequest(3000))
        t.reset()
        assertTrue(t.tryRequest(3001))
    }

    @Test
    fun idrRequestsOverTenSecondsOfConstantOverflow() {
        val t = IdrThrottle()
        var n = 0
        for (ms in 0 until 10_000 step 33) if (t.tryRequest(ms.toLong())) n++
        assertTrue("requests $n", n in 6..7)         // 10 s / 1.5 s
    }

    @Test
    fun drainMeterMeasuresVideoBytesOverBusyTime() {
        val m = DrainMeter()
        assertEquals(0.0, m.bytesPerSec, 0.0)
        // 210 KiB/s: consecutive 7 KB frames take 32.5 ms each to write
        var now = 0L
        repeat(40) {
            now += 33
            m.onWrite(now, true, 7 * 1024, 32_500_000L)
        }
        assertEquals(215_000.0, m.bytesPerSec, 8_000.0)
    }

    @Test
    fun drainMeterCountsAudioTimeButNotAudioBytes() {
        val m = DrainMeter()
        var now = 0L
        repeat(60) {
            now += 20
            m.onWrite(now, true, 2000, 10_000_000L)   // video: 200 KB/s while writing
            now += 20
            m.onWrite(now, false, 2000, 10_000_000L)  // audio shares the channel
        }
        assertEquals(100_000.0, m.bytesPerSec, 5_000.0)
    }

    @Test
    fun drainMeterIgnoresWindowsWithoutVideoOrBusyTime() {
        val m = DrainMeter()
        var now = 0L
        repeat(30) {
            now += 100
            m.onWrite(now, false, 100, 1_000_000L)
        }
        assertEquals(0.0, m.bytesPerSec, 0.0)
        repeat(5) {
            now += 400
            m.onWrite(now, true, 100, 1_000_000L)      // 5 ms writing per window: too noisy
        }
        assertEquals(0.0, m.bytesPerSec, 0.0)
    }

    @Test
    fun overflowByFramesBytesAndUnmeasuredDrain() {
        val drain = 210.0 * 1024                         // ~105 KB = 500 ms
        assertFalse(VideoQueueLimit.overflow(0, 0, drain))
        assertFalse(VideoQueueLimit.overflow(30, 100_000, drain))
        assertTrue(VideoQueueLimit.overflow(31, 1_000, drain))
        assertTrue(VideoQueueLimit.overflow(5, 110_000, drain))
        // 512 KB until drain is measured
        assertFalse(VideoQueueLimit.overflow(5, 500_000, 0.0))
        assertTrue(VideoQueueLimit.overflow(5, 540_000, 0.0))
        // very slow drain: limit at least 64 KB
        assertFalse(VideoQueueLimit.overflow(5, 60_000, 10_000.0))
        // empty queue accepts any frame
        assertFalse(VideoQueueLimit.overflow(0, 0, 10_000.0))
    }

    @Test
    fun backlogMsAndPolicyBacklog() {
        assertEquals(500L, VideoQueueLimit.backlogMs(105_000, 210_000.0))
        assertEquals(0L, VideoQueueLimit.backlogMs(105_000, 0.0))
        assertEquals(100.0, VideoQueueLimit.policyBacklogMs(100, -1), 0.0)
        assertEquals(100.0, VideoQueueLimit.policyBacklogMs(100, VideoQueueLimit.OVERFLOW_HOLD_MS), 0.0)
        assertEquals(VideoQueueLimit.OVERFLOW_BACKLOG_MS, VideoQueueLimit.policyBacklogMs(100, 200), 0.0)
        assertEquals(1500.0, VideoQueueLimit.policyBacklogMs(1500, 200), 0.0)
    }

    @Test
    fun overflowPressureMakesPolicyCutOnSawtoothBacklog() {
        // bounded queue clips backlog into a sawtooth (up to 500 ms then zero every 1.5 s, dropping overflow frames): smoothed backlog about 100 ms; no reduction without overflow accounting
        val drain = 210.0 * 1024
        fun run(withPressure: Boolean): Int {
            val p = BitratePolicy(6_000_000)
            var lastOverflow = Long.MIN_VALUE
            p.update(0, 0.0, drain)
            var t = 0L
            while (t < 10_000) {
                t += 100
                val phase = t % 1500
                val raw = if (phase < 500) 500.0 - phase else 0.0
                if (phase == 0L) lastOverflow = t           // queue reached limit; frame dropped
                val since = if (lastOverflow == Long.MIN_VALUE) -1L else t - lastOverflow
                p.update(t, if (withPressure) VideoQueueLimit.policyBacklogMs(raw.toLong(), since) else raw, drain)
            }
            return p.current
        }
        val without = run(false)
        assertEquals("without pressure: $without", 6_000_000, without)
        assertTrue(run(true) < 2_000_000)
    }
}
