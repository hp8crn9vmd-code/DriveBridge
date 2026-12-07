package com.headswap.desk.aa

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Wireless profile (plan E3, 5.3). USB profile is verified by unchanged BitratePolicyTest. */
class BitratePolicyWifiTest {
    private val ceiling = 4_000_000

    /** Queue model as in BitratePolicyTest, but drain rate changes over time (shaper). */
    private class Run(val policy: BitratePolicy, val stepMs: Long = 100, val drainBpsAt: (Long) -> Double) {
        var queue = 0.0
        var now = 0L
        val changes = ArrayList<Pair<Long, Int>>()

        fun run(untilMs: Long) {
            while (now < untilMs) {
                now += stepMs
                val dt = stepMs / 1000.0
                val drain = drainBpsAt(now)
                queue = maxOf(queue + policy.current / 8.0 * dt - drain * dt, 0.0)
                val raw = queue / drain * 1000
                policy.update(now, raw, drain)?.let { changes.add(now to it) }
            }
        }
    }

    private fun wifi(c: Int = ceiling) = BitratePolicy(c, profile = BitrateProfile.WIFI)

    @Test
    fun startsAtThreeQuartersOfCeiling() {
        assertEquals(3_000_000, wifi().current)
        assertEquals(6_000_000, wifi(8_000_000).current)
        assertEquals(BitratePolicy.FLOOR_BPS, wifi(900_000).current)
    }

    @Test
    fun cleanChannelReachesCeilingOnlyAfterSixtySeconds() {
        val r = Run(wifi()) { 10.0 * 1024 * 1024 }
        r.run(59_000)
        assertEquals("do not exceed startup rate before 60 s", 3_000_000, r.policy.current)
        r.run(80_000)
        assertEquals(ceiling, r.policy.current)
        assertEquals(0, r.policy.downs)
    }

    @Test
    fun shaperDipReactsFastAndRecoversToStartWithinSixtySeconds() {
        // 6 Mbps bandwidth falls to 1 Mbps for 5 seconds at 20 seconds (test scenario 6->1)
        val mbps = 1_000_000 / 8.0
        val r = Run(wifi()) { t -> if (t in 20_000 until 25_000) 1 * mbps else 6 * mbps }
        r.run(20_000)
        assertEquals(0, r.policy.downs)
        r.run(25_000)
        val firstDown = r.changes.first { it.second < 3_000_000 }.first
        assertTrue("first response after ${firstDown - 20_000} ms", firstDown - 20_000 <= 1_000)
        val low = r.changes.filter { it.first in 20_000..25_000 }.minOf { it.second }
        assertTrue("bitrate fell to $low during drop", low <= 1_000_000)
        r.run(85_000)
        assertTrue("60 seconds after drop ${r.policy.current}", r.policy.current >= 3_000_000)
    }

    @Test
    fun stepDownIsAtLeastThirtyPercentEvenIfDrainLooksHigh() {
        val p = wifi()
        // large backlog but stale drain estimate indicates fast channel: still use ×0.7 step
        assertEquals((3_000_000 * 0.7).toInt(), p.update(0, 2_000.0, 10.0 * 1024 * 1024))
        assertEquals("at most once per second", null, p.update(500, 2_000.0, 10.0 * 1024 * 1024))
        assertEquals((3_000_000 * 0.7 * 0.7).toInt(), p.update(1_000, 2_000.0, 10.0 * 1024 * 1024))
    }

    @Test
    fun goesDownWithoutMeasuredDrain() {
        val p = wifi()
        assertEquals((3_000_000 * 0.7).toInt(), p.update(0, 1_000.0, 0.0))
        assertEquals(1, p.downs)
    }
}
