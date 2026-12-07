package com.headswap.desk.dex

import org.junit.Assert.*
import org.junit.Test

class DesktopInputDiagnosticsTest {
    @Test fun accumulatesQueueAndRpcSeparatelyWithoutPerEventReports() {
        val stats = DesktopInputDiagnostics("test")
        assertNull(stats.completed(1, 0, 2_000_000, 5_000_000, 3, true))
        val report = stats.completed(1, 4_999_000_000, 5_003_000_000, 5_008_000_000, 7, false)!!
        assertTrue(report.contains("count=2 errors=1"))
        assertTrue(report.contains("queueMs=3.00/max4.00"))
        assertTrue(report.contains("injectMs=4.00/max5.00"))
        assertTrue(report.contains("observedDepthMax=7"))
        assertNull(stats.completed(1, 5_010_000_000, 5_011_000_000, 5_012_000_000, 1, true))
    }

    @Test fun aNewGenerationCannotInheritOldQueueSpikes() {
        val stats = DesktopInputDiagnostics("test")
        assertNull(stats.completed(1, 0, 4_000_000_000, 4_001_000_000, 128, false))
        assertNull(stats.completed(2, 4_500_000_000, 4_501_000_000, 4_502_000_000, 1, true))
        val report = stats.completed(2, 9_500_000_000, 9_501_000_000, 9_502_000_000, 1, true)!!
        assertTrue(report.contains("generation=2 count=2 errors=0"))
        assertTrue(report.contains("queueMs=1.00/max1.00"))
        assertTrue(report.contains("observedDepthMax=1"))
    }

    @Test fun oneAbnormallyLongCallIsReportedOnCompletion() {
        val report = DesktopInputDiagnostics("test").completed(4, 0, 1_000_000,
            6_001_000_000, 1, false)!!
        assertTrue(report.contains("count=1 errors=1"))
        assertTrue(report.contains("injectMs=6000.00/max6000.00"))
    }

    @Test fun nearestRankP95UsesOnlyCompletedObservationsAndReportsRpcScope() {
        val stats = DesktopInputDiagnostics("test")
        stats.begin(9)
        for (i in 1..20) {
            val arrived = i * 100_000_000L
            val started = arrived + i * 1_000_000L
            assertNull(stats.completed(9, arrived, started, started + 2_000_000L, 1, true))
        }
        val report = stats.retire(9)!!
        assertTrue(report.contains("timed=20 invalidTiming=0"))
        assertTrue(report.contains("queueP95Ms=19.00 injectP95Ms=2.00"))
        assertTrue(report.contains("timingScope=connector_rpc"))
        assertTrue(report.endsWith("windowEnd=retired"))
    }

    @Test fun invalidTimingIsNotReportedAsMeasuredZero() {
        val stats = DesktopInputDiagnostics("test")
        stats.begin(1)
        stats.completed(1, 3, 2, 4, 1, true)
        val report = stats.retire(1)!!
        assertTrue(report.contains("queueMs=unavailable injectMs=unavailable"))
        assertTrue(report.contains("timed=0 invalidTiming=1"))
        assertTrue(report.contains("queueP95Ms=unavailable injectP95Ms=unavailable"))
    }

    @Test fun overflowOfSampleCapacityDisablesPercentilesButPreservesCount() {
        val stats = DesktopInputDiagnostics("test")
        repeat(4097) { assertNull(stats.completed(1, 0, 0, 0, 0, true)) }
        val report = stats.flush(1)!!
        assertTrue(report.contains("count=4097 errors=0"))
        assertTrue(report.contains("timed=4097 invalidTiming=0"))
        assertTrue(report.contains("queueP95Ms=unavailable injectP95Ms=unavailable"))
        assertTrue(report.contains("queueMs=0.00/max0.00"))
    }

    @Test fun eventLimitClosesWindowEvenWithoutElapsedTime() {
        val stats = DesktopInputDiagnostics("test")
        repeat(8191) { assertNull(stats.completed(1, 0, 0, 0, 0, true)) }
        assertTrue(stats.completed(1, 0, 0, 0, 0, true)!!.contains("count=8192"))
        assertNull(stats.flush(1))
    }

    @Test fun retiredGenerationCannotReopenAndReplacementCannotInheritSamples() {
        val stats = DesktopInputDiagnostics("test")
        stats.begin(1)
        stats.completed(1, 0, 2_000_000, 3_000_000, 1, true)
        assertNull(stats.retire(2))
        assertTrue(stats.retire(1)!!.endsWith("windowEnd=retired"))
        assertNull(stats.begin(1))
        assertNull(stats.completed(1, 0, 1, 2, 100, false))
        stats.begin(2)
        stats.completed(2, 0, 3_000_000, 4_000_000, 2, true)
        val replaced = stats.begin(3)!!
        assertTrue(replaced.contains("generation=2 count=1 errors=0"))
        assertTrue(replaced.endsWith("windowEnd=replaced"))
        assertNull(stats.completed(2, 0, 1, 2, 100, false))
        stats.completed(3, 0, 1_000_000, 2_000_000, 1, true)
        assertTrue(stats.close()!!.contains("generation=3 count=1 errors=0"))
    }

    @Test fun terminalCloseBeforeBeginRejectsAllLateCallbacks() {
        val stats = DesktopInputDiagnostics("test")
        assertNull(stats.close())
        assertNull(stats.begin(1))
        assertNull(stats.completed(1, 0, 1, 2, 0, true))
        assertNull(stats.retire(1))
        assertNull(stats.flush(1))
        assertNull(stats.close())
    }

    @Test fun concurrentCompletedCallsCannotLoseCounts() {
        val stats = DesktopInputDiagnostics("test")
        stats.begin(1)
        val workers = (1..4).map {
            Thread { repeat(100) { stats.completed(1, 0, 1, 2, 1, true) } }
        }
        workers.forEach { it.start() }
        workers.forEach { it.join(5000); assertFalse(it.isAlive) }
        assertTrue(stats.retire(1)!!.contains("count=400 errors=0"))
    }
}
