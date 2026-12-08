package com.headswap.desk.diag

import org.junit.Assert.*
import org.junit.Test

class TouchRepeatObservationTest {
    @Test fun countsAdjacentEqualPacketsAndSeparatesThresholds() {
        val o = TouchRepeatObservation()
        val packet = byteArrayOf(8, 0, 16, 3)
        for (t in listOf(100L, 113L, 172L, 240L)) o.observe(true, packet, t)
        val s = o.snapshot()
        assertEquals(4L, s.rawDowns)
        assertEquals(3L, s.adjacentIdenticalDowns)
        assertEquals(1L, s.within30Ms)
        assertEquals(2L, s.within60Ms)
        assertEquals(13L, s.minGapMs)
        assertEquals(68L, s.maxGapMs)
    }

    @Test fun upMoveCancelOrNewGenerationBreakAdjacency() {
        val o = TouchRepeatObservation()
        val packet = byteArrayOf(8, 0)
        o.observe(true, packet, 10)
        o.observe(false, packet, 11)
        o.observe(true, packet, 12)
        o.resetBoundary()
        o.observe(true, packet, 13)
        assertEquals(3L, o.snapshot().rawDowns)
        assertEquals(0L, o.snapshot().adjacentIdenticalDowns)
        assertNull(o.snapshot().minGapMs)
    }

    @Test fun packetCopyPreventsCallerMutationAndDifferentBytesDoNotMatch() {
        val o = TouchRepeatObservation()
        val packet = byteArrayOf(1)
        o.observe(true, packet, 10)
        packet[0] = 2
        o.observe(true, packet, 11)
        o.observe(true, byteArrayOf(2), 12)
        assertEquals(1L, o.snapshot().adjacentIdenticalDowns)
    }

    @Test fun invalidClockAndOversizedBodiesDoNotBridgeBoundaries() {
        val o = TouchRepeatObservation()
        val packet = byteArrayOf(1)
        o.observe(true, packet, 50)
        o.observe(true, packet, 49)
        o.observe(true, ByteArray(65), 51)
        o.observe(true, packet, 52)
        o.observe(true, packet, -1)
        o.observe(true, packet, 53)
        assertEquals(4L, o.snapshot().rawDowns)
        assertEquals(0L, o.snapshot().adjacentIdenticalDowns)
    }
}
