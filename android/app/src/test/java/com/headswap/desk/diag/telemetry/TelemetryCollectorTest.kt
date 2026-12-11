package com.headswap.desk.diag.telemetry

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class TelemetryCollectorTest {
    private val out = ArrayList<MetricSummary>()
    private fun collector(windowNs: Long = 1_000L) =
        TelemetryCollector(emit = { synchronized(out) { out += it } }, windowNs = windowNs)
    private fun of(metric: Metric) = out.filter { it.metric == metric }

    @Test fun offByDefaultRecordsNothing() {
        val c = collector()
        assertFalse(c.enabled)
        val owner = Any()
        c.sessionStarted(owner, 0)
        c.videoWrite(owner, 10)
        c.input(0, 1, 2, true)
        c.sessionEnded(owner, 20)
        assertTrue(out.isEmpty())
    }

    @Test fun firstWriteIsMeasuredFromSessionStartThenIntervals() {
        val c = collector(windowNs = 1_000_000)
        c.setEnabled(true, 0)
        val owner = Any()
        c.sessionStarted(owner, 100)
        c.videoWrite(owner, 350)
        c.videoWrite(owner, 400)
        c.videoWrite(owner, 470)
        c.sessionEnded(owner, 500)
        val first = of(Metric.FIRST_VIDEO_WRITE_FROM_SESSION_START).single()
        assertEquals(1L, first.count); assertEquals(250L, first.min)
        assertEquals(Scenario.FIELD, first.scenario)
        val interval = of(Metric.VIDEO_WRITE_INTERVAL).single()
        assertEquals(2L, interval.count); assertEquals(50L, interval.min); assertEquals(70L, interval.max)
        assertEquals(WindowEnd.SESSION_CLOSED, interval.windowEnd)
    }

    @Test fun sessionWithoutVideoReportsFirstWriteNotObserved() {
        val c = collector()
        c.setEnabled(true, 0)
        val owner = Any()
        c.sessionStarted(owner, 0)
        c.sessionEnded(owner, 10)
        val s = out.single()
        assertEquals(Metric.FIRST_VIDEO_WRITE_FROM_SESSION_START, s.metric)
        assertEquals(SummaryStatus.UNAVAILABLE, s.status)
        assertEquals(UnavailableReason.NOT_OBSERVED, s.unavailable)
    }

    @Test fun staleOwnerCannotFeedOrEndNewerSession() {
        val c = collector(windowNs = 1_000_000)
        c.setEnabled(true, 0)
        val old = Any(); val new = Any()
        c.sessionStarted(old, 0)
        c.sessionStarted(new, 10) // Replaces the old session (reported, no video seen).
        out.clear()
        c.videoWrite(old, 20)
        c.sessionEnded(old, 30)
        assertTrue(out.isEmpty())
        c.videoWrite(new, 40)
        c.sessionEnded(new, 50)
        val first = of(Metric.FIRST_VIDEO_WRITE_FROM_SESSION_START).single()
        assertEquals(30L, first.min); assertEquals(1, first.sessionOrdinal)
    }

    @Test fun enablingMidSessionWaitsForNextSessionStart() {
        val c = collector()
        val owner = Any()
        c.sessionStarted(owner, 0)
        c.setEnabled(true, 5)
        c.videoWrite(owner, 10)
        c.input(6, 7, 9, true)
        c.sessionEnded(owner, 20)
        assertTrue(out.isEmpty())
    }

    @Test fun disablingDiscardsOpenSession() {
        val c = collector(windowNs = 1_000_000)
        c.setEnabled(true, 0)
        val owner = Any()
        c.sessionStarted(owner, 0)
        c.videoWrite(owner, 10)
        c.setEnabled(false, 20)
        c.sessionEnded(owner, 30)
        assertTrue(out.isEmpty())
    }

    @Test fun inputUsesSameTimestampsAsInputLog() {
        val c = collector(windowNs = 1_000_000)
        c.setEnabled(true, 0)
        val owner = Any()
        c.sessionStarted(owner, 0)
        c.input(arrivedNs = 100, startedNs = 130, finishedNs = 200, succeeded = true)
        c.input(arrivedNs = 210, startedNs = 215, finishedNs = 300, succeeded = false)
        c.sessionEnded(owner, 400)
        val wait = of(Metric.INPUT_QUEUE_WAIT).single()
        assertEquals(30L, wait.max); assertEquals(5L, wait.min)
        val inject = of(Metric.INPUT_INJECTION).single()
        assertEquals(70L, inject.min); assertEquals(85L, inject.max)
        val errors = of(Metric.INPUT_ERRORS).single()
        assertEquals(2L, errors.count); assertEquals(1L, errors.sum)
    }

    @Test fun inputWithoutSessionIsIgnored() {
        val c = collector()
        c.setEnabled(true, 0)
        c.input(0, 1, 2, true)
        assertTrue(out.isEmpty())
    }

    @Test fun completedWindowsAreEmittedBeforeSessionEnds() {
        val c = collector(windowNs = 100)
        c.setEnabled(true, 0)
        val owner = Any()
        c.sessionStarted(owner, 0)
        for (t in 10L..250L step 10) c.videoWrite(owner, t)
        val elapsed = of(Metric.VIDEO_WRITE_INTERVAL).filter { it.windowEnd == WindowEnd.ELAPSED }
        assertEquals(2, elapsed.size)
        assertNull(of(Metric.VIDEO_WRITE_INTERVAL).firstOrNull { it.windowEnd == WindowEnd.SESSION_CLOSED })
    }

    @Test fun concurrentHooksStayConsistent() {
        val c = collector(windowNs = Long.MAX_VALUE / 4)
        c.setEnabled(true, 0)
        val owner = Any()
        c.sessionStarted(owner, 0)
        val pool = Executors.newFixedThreadPool(4)
        val done = CountDownLatch(4)
        repeat(4) {
            pool.execute {
                repeat(500) { c.input(1, 1, 1, true) }
                done.countDown()
            }
        }
        assertTrue(done.await(10, TimeUnit.SECONDS))
        pool.shutdown()
        c.sessionEnded(owner, 2)
        assertEquals(2_000L, of(Metric.INPUT_ERRORS).single().count)
    }
}
