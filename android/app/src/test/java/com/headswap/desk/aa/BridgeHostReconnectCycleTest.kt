package com.headswap.desk.aa

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.Delayed
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * DB-P12 code-level stand-in for the deferred runtime reconnect gate (50 reconnects).
 * Drives BridgeHost through 50 short and long USB disconnects with explicit deadlines and
 * stale (already dequeued) grace callbacks, and checks that a live source is adopted within
 * grace, torn down once after it, never started twice, and that each new host starts only
 * after the previous one acknowledged closure.
 */
class BridgeHostReconnectCycleTest {
    private class Deadline(private val callback: Runnable, val millis: Long) : ScheduledFuture<Unit> {
        private var cancelled = false
        private var done = false
        fun runDequeued() { callback.run(); done = true }
        override fun cancel(mayInterruptIfRunning: Boolean): Boolean { cancelled = true; return true }
        override fun isCancelled() = cancelled
        override fun isDone() = done || cancelled
        override fun get() { check(isDone) }
        override fun get(timeout: Long, unit: TimeUnit) = get()
        override fun getDelay(unit: TimeUnit) = unit.convert(millis, TimeUnit.MILLISECONDS)
        override fun compareTo(other: Delayed) = getDelay(TimeUnit.MILLISECONDS).compareTo(other.getDelay(TimeUnit.MILLISECONDS))
    }

    private class Scheduler : ScheduledThreadPoolExecutor(1) {
        val deadlines = mutableListOf<Deadline>()
        override fun schedule(command: Runnable, delay: Long, unit: TimeUnit): ScheduledFuture<*> =
            Deadline(command, unit.toMillis(delay)).also(deadlines::add)
    }

    private class Source : AaLifecycle {
        var starts = 0
        var stops = 0
        override fun start() { starts++ }
        override fun stop(onDone: () -> Unit) { stops++; onDone() } // acknowledges closure at once
    }

    private fun host(source: Source, scheduler: Scheduler, previous: BridgeHost? = null) =
        BridgeHost(AaBridgeCore({ _, _ -> }), source, scheduler, { _, _ -> }, previous = previous)

    @Test fun fiftyShortReconnectsReuseOneLiveSource() {
        val scheduler = Scheduler()
        val source = Source()
        val host = host(source, scheduler)
        try {
            assertTrue(host.onUsbSessionStarted())
            repeat(50) { cycle ->
                host.onUsbSessionClosed(false)
                assertTrue("cycle $cycle in grace", host.isInGrace)
                val deadline = scheduler.deadlines.last()
                assertEquals(BridgeHost.GRACE_MS, deadline.millis)
                assertTrue(host.onUsbSessionStarted()) // USB returned within grace
                deadline.runDequeued()                 // a stale callback must not tear the adopted source down
                // Every earlier deadline may still fire late; none may expire the live session.
                scheduler.deadlines.forEach { it.runDequeued() }
                assertFalse("cycle $cycle", host.isDead)
                assertFalse(host.isInGrace)
            }
            assertEquals("never started twice", 1, source.starts)
            assertEquals("never stopped while adopted", 0, source.stops)
            assertEquals(50, scheduler.deadlines.size)
        } finally { host.shutdown("test cleanup"); scheduler.shutdownNow() }
    }

    @Test fun fiftyMixedCyclesTearDownOnceAndStartEachHostOnce() {
        val scheduler = Scheduler()
        val sources = mutableListOf(Source())
        var current = host(sources.last(), scheduler)
        assertTrue(current.onUsbSessionStarted())
        try {
            repeat(50) { cycle ->
                current.onUsbSessionClosed(false)
                val deadline = scheduler.deadlines.last()
                if (cycle % 3 == 2) {
                    // Long disconnect: grace expires, the source closes once, and a new host is created.
                    deadline.runDequeued()
                    assertTrue("cycle $cycle", current.isDead)
                    assertTrue(current.isTornDown)
                    assertFalse("a dead host cannot adopt", current.reserveSession())
                    deadline.runDequeued()                 // a repeated expiry is ignored
                    val previous = current
                    sources += Source()
                    current = host(sources.last(), scheduler, previous)
                    assertTrue(current.onUsbSessionStarted())
                } else {
                    assertTrue(current.onUsbSessionStarted())
                    deadline.runDequeued()
                    assertFalse("cycle $cycle", current.isDead)
                }
            }
            val retired = sources.dropLast(1)
            assertEquals("cycles 2, 5, ..., 47 are long", (0 until 50).count { it % 3 == 2 }, retired.size)
            retired.forEach { assertEquals(1, it.starts); assertEquals("closed exactly once", 1, it.stops) }
            assertEquals(1, sources.last().starts)
            assertEquals(0, sources.last().stops)
        } finally { current.shutdown("test cleanup"); scheduler.shutdownNow() }
        assertEquals(1, sources.last().stops)
    }

    @Test fun stopByUserClosesAtOnceWithoutGrace() {
        val scheduler = Scheduler()
        val source = Source()
        val host = host(source, scheduler)
        try {
            assertTrue(host.onUsbSessionStarted())
            host.onUsbSessionClosed(true)
            assertTrue(host.isDead)
            assertTrue(scheduler.deadlines.isEmpty())
            assertEquals(1, source.stops)
            assertFalse(host.onUsbSessionStarted())
            assertFalse(host.setPhoneScreenOff(true))
            assertEquals(1, source.starts)
        } finally { scheduler.shutdownNow() }
    }
}
