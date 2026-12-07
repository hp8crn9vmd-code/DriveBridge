package com.headswap.desk.aa

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BitratePolicyTest {
    private val ceiling = 6_000_000

    /**
     * Queue model: queue += bitrate/8 * dt - drain * dt (minimum 0). Returns history (time ms -> bitrate)
     * and maximum raw backlog. spikeAtMs/spikeBytes adds a one-time chunk to queue (IDR).
     */
    private class Run(
        val policy: BitratePolicy,
        val drainBps: Double,
        val stepMs: Long = 100,
        val spikeAtMs: Long = -1,
        val spikeBytes: Double = 0.0,
    ) {
        var queue = 0.0
        var now = 0L
        var maxRawMs = 0.0
        val history = ArrayList<Pair<Long, Int>>()
        val changes = ArrayList<Pair<Long, Int>>()

        fun run(untilMs: Long) {
            while (now < untilMs) {
                now += stepMs
                val dt = stepMs / 1000.0
                queue = maxOf(queue + policy.current / 8.0 * dt - drainBps * dt, 0.0)
                if (spikeAtMs in (now - stepMs + 1)..now) queue += spikeBytes
                val raw = queue / drainBps * 1000
                maxRawMs = maxOf(maxRawMs, raw)
                policy.update(now, raw, drainBps)?.let { changes.add(now to it) }
                history.add(now to policy.current)
            }
        }
    }

    @Test
    fun slowDrainConvergesAndDoesNotOscillateWildly() {
        for (step in listOf(100L, 500L)) {
            val r = Run(BitratePolicy(ceiling), 210.0 * 1024, step)
            r.run(30_000)
            val at30 = r.policy.current
            assertTrue("at 30 s bitrate $at30 (step $step ms)", at30 in 1_200_000..1_700_000)
            r.run(150_000)
            val tail = r.history.filter { it.first > 30_000 }.map { it.second }
            val mean = tail.average()
            assertTrue("minimum ${tail.min()} with mean $mean (step $step ms)", tail.min() >= mean * 0.8)
            assertTrue("maximum ${tail.max()} with mean $mean (step $step ms)", tail.max() <= mean * 1.2)
            assertTrue(tail.min() >= BitratePolicy.FLOOR_BPS)
        }
    }

    @Test
    fun fastDrainStaysAtCeiling() {
        val r = Run(BitratePolicy(ceiling), 3.0 * 1024 * 1024)
        r.run(120_000)
        assertEquals(ceiling, r.policy.current)
        assertTrue(r.changes.isEmpty())
    }

    @Test
    fun singleIdrSpikeDoesNotCutBitrate() {
        // drain 500 KB/s, encoder at 3.5 Mbps ceiling: reduction possible (0.8 * 4 Mbps = 3.2 Mbps), 160 KB IDR gives 320 ms raw backlog
        val p = BitratePolicy(3_500_000)
        val r = Run(p, 500.0 * 1000, spikeAtMs = 5_000, spikeBytes = 160.0 * 1000)
        r.run(30_000)
        assertTrue("raw backlog ${r.maxRawMs} ms should exceed 300", r.maxRawMs > 300)
        assertTrue(r.changes.isEmpty())
        assertEquals(3_500_000, p.current)
    }

    @Test
    fun idrSpikeOnKiaDrainDoesNotCutBitrate() {
        // drain 210 KiB/s, encoder 1.2 Mbps, 100 KB IDR = 465 ms backlog
        val p = BitratePolicy(1_200_000)
        val r = Run(p, 210.0 * 1024, spikeAtMs = 5_000, spikeBytes = 100.0 * 1000)
        r.run(20_000)
        assertTrue(r.maxRawMs > 400)
        assertTrue(r.changes.isEmpty())
    }

    @Test
    fun floorIsNotBroken() {
        val r = Run(BitratePolicy(ceiling), 30.0 * 1024)          // drain 30 KiB/s = 245 kbps, 0.8 of that below floor
        r.run(120_000)
        assertTrue(r.history.all { it.second >= BitratePolicy.FLOOR_BPS })
        assertEquals(BitratePolicy.FLOOR_BPS, r.history.last().second)
    }

    @Test
    fun downStepGoesToEightyPercentOfDrainAndIsRateLimited() {
        val p = BitratePolicy(ceiling)
        val drain = 210.0 * 1024
        assertNull(p.update(0, 0.0, drain))
        // sustained backlog 1 s: smoothed value exceeds 300 ms, decrease in one step to 0.8 of drain
        var first: Pair<Long, Int>? = null
        var t = 0L
        while (t < 3000 && first == null) {
            t += 100
            p.update(t, 1000.0, drain)?.let { first = t to it }
        }
        assertNotNull(first)
        assertEquals((drain * 8 * 0.8).toInt(), first!!.second)
        // drain halves: next reduction no sooner than 1 s
        val newDrain = drain * 0.75
        var second: Pair<Long, Int>? = null
        t = first!!.first
        while (t < first!!.first + 5000 && second == null) {
            t += 100
            p.update(t, 1000.0, newDrain)?.let { second = t to it }
        }
        assertNotNull(second)
        assertTrue(second!!.first - first!!.first >= 1000)
        assertEquals((newDrain * 8 * 0.8).toInt(), second!!.second)
    }

    @Test
    fun upStepsOnlyAfterTenCalmSecondsEachAndStopAtCeiling() {
        val p = BitratePolicy(ceiling)
        val drain = 3.0 * 1024 * 1024
        var t = 0L
        // forced reduction: large backlog with slow drain
        while (p.current == ceiling) {
            t += 100
            p.update(t, 2000.0, 100.0 * 1024)
        }
        val cut = t
        val low = p.current
        // calm: increase no sooner than 10 s after reduction, then +10% and another 10 s
        val ups = ArrayList<Pair<Long, Int>>()
        while (t < cut + 60_000) {
            t += 100
            p.update(t, 0.0, drain)?.let { ups.add(t to it) }
        }
        assertTrue(ups.size >= 3)
        // smoothed backlog still falls after reduction, so first step no sooner than 10 s
        assertTrue(ups[0].first - cut >= 10_000)
        assertEquals((low * 1.1).toInt(), ups[0].second)
        for (i in 1 until ups.size) {
            assertTrue(ups[i].first - ups[i - 1].first >= 10_000)
            assertTrue(ups[i].second <= ceiling)
        }
        t += 200_000
        var last = p.current
        var u = t - 200_000
        while (u < t) {
            u += 100
            p.update(u, 0.0, drain)
            last = p.current
        }
        assertEquals(ceiling, last)
    }

    @Test
    fun unknownDrainNeverCuts() {
        val p = BitratePolicy(ceiling)
        for (i in 1..100) assertNull(p.update(i * 100L, 5000.0, 0.0))
        assertEquals(ceiling, p.current)
    }

    @Test
    fun ceilingBelowFloorIsRespected() {
        val p = BitratePolicy(500_000)
        for (i in 1..100) p.update(i * 100L, 5000.0, 10_000.0)
        assertEquals(500_000, p.current)
    }

    @Test
    fun lowerCeilingCutsCurrentAndKeepsUpBelowCeiling() {
        val p = BitratePolicy(8_000_000)
        assertEquals(8_000_000, p.current)
        assertTrue(p.lowerCeiling(4_000_000))
        assertEquals(4_000_000, p.ceilingBps)
        assertEquals(4_000_000, p.current)
        assertEquals(4_000_000, p.minBps)
        // fast drain, long calm: never exceed new ceiling
        for (i in 1..1000) p.update(i * 100L, 0.0, 3.0 * 1024 * 1024)
        assertEquals(4_000_000, p.current)
    }

    @Test
    fun lowerCeilingOnlyLowersAndRespectsFloor() {
        val p = BitratePolicy(3_000_000)
        assertTrue(!p.lowerCeiling(3_000_000))
        assertTrue(!p.lowerCeiling(5_000_000))
        assertEquals(3_000_000, p.ceilingBps)
        assertTrue(p.lowerCeiling(100_000))
        assertEquals(BitratePolicy.FLOOR_BPS, p.ceilingBps)
        assertEquals(BitratePolicy.FLOOR_BPS, p.current)
    }

    @Test
    fun lowerCeilingBelowCurrentLeavesLowerCurrent() {
        val p = BitratePolicy(6_000_000, profile = BitrateProfile.WIFI)   // start at 4.5 Mbps
        assertEquals(4_500_000, p.current)
        assertTrue(p.lowerCeiling(5_000_000))
        assertEquals(4_500_000, p.current)
        assertTrue(p.lowerCeiling(4_000_000))
        assertEquals(4_000_000, p.current)
    }
}
