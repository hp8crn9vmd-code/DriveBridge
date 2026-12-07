package com.headswap.desk.diag

import org.junit.Assert.*
import org.junit.Test

class ResourceObservationTest {
    @Test fun cpuUsesElapsedWindowAndKeepsShortIntervalBaseline() {
        val observation = ResourceObservation()
        assertNull(observation.observe(0, 0, null, null).cpuPercentOfOneCore)
        assertNull(observation.observe(100, 20, null, null).cpuPercentOfOneCore)
        val result = observation.observe(1000, 500, null, null)
        assertEquals(50.0, result.cpuPercentOfOneCore!!, 0.0)
        assertEquals(1000L, result.cpuWindowMs!!)
    }

    @Test fun cpuAboveOneCoreAndMeasuredZeroRemainValid() {
        val observation = ResourceObservation()
        observation.observe(0, 0, null, null)
        assertEquals(200.0, observation.observe(1000, 2000, null, null).cpuPercentOfOneCore!!, 0.0)
        assertEquals(0.0, observation.observe(2000, 2000, null, null).cpuPercentOfOneCore!!, 0.0)
    }

    @Test fun missingCounterBreaksContinuity() {
        val observation = ResourceObservation()
        observation.observe(0, 0, null, null)
        assertNull(observation.observe(1000, null, null, null).cpuPercentOfOneCore)
        assertNull(observation.observe(2000, 100, null, null).cpuPercentOfOneCore)
        assertEquals(50.0, observation.observe(3000, 600, null, null).cpuPercentOfOneCore!!, 0.0)
    }

    @Test fun counterAndClockResetDoNotProduceNegativeCpu() {
        val observation = ResourceObservation()
        observation.observe(1000, 1000, null, null)
        assertNull(observation.observe(2000, 10, null, null).cpuPercentOfOneCore)
        assertEquals(50.0, observation.observe(3000, 510, null, null).cpuPercentOfOneCore!!, 0.0)
        assertNull(observation.observe(10, 520, null, null).cpuPercentOfOneCore)
        assertEquals(50.0, observation.observe(1010, 1020, null, null).cpuPercentOfOneCore!!, 0.0)
        observation.reset()
        assertNull(observation.observe(2010, 1520, null, null).cpuPercentOfOneCore)
    }

    @Test fun pssRssAvailableMemoryAndDurationAreIndependent() {
        val observation = ResourceObservation()
        val result = observation.observe(0, 0, 150, 0, 240, 50000)
        assertEquals(150L, result.pssKiB!!)
        assertEquals(240L, result.rssKiB!!)
        assertEquals(0L, result.availableSystemKiB!!)
        assertEquals(50000L, result.probeDurationNs!!)
        val next = observation.observe(1000, 0, null, null, 300, 0)
        assertNull(next.pssKiB)
        assertEquals(300L, next.rssKiB!!)
        assertNull(next.availableSystemKiB)
        assertEquals(0L, next.probeDurationNs!!)
    }

    @Test fun invalidMemoryAndDurationRemainUnavailable() {
        val observation = ResourceObservation()
        val result = observation.observe(0, 0, 0, -1, -1, -1)
        assertNull(result.pssKiB)
        assertNull(result.rssKiB)
        assertNull(result.availableSystemKiB)
        assertNull(result.probeDurationNs)
    }

    @Test fun extremeValidCountersDoNotOverflow() {
        val observation = ResourceObservation()
        observation.observe(0, 0, null, null)
        assertEquals(100.0, observation.observe(Long.MAX_VALUE, Long.MAX_VALUE, null, null).cpuPercentOfOneCore!!, 0.0)
    }
}
