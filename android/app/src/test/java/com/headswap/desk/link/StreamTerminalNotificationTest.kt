package com.headswap.desk.link

import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

class StreamTerminalNotificationTest {
    @Test fun concurrentReadAndWriteFailureNotifyOnlyOnce() {
        val workers = Executors.newFixedThreadPool(2)
        try {
            repeat(50) {
                val reports = AtomicInteger()
                val ready = CountDownLatch(2)
                val release = CountDownLatch(1)
                val gate = StreamTerminalNotification({ false }) { reports.incrementAndGet() }
                val futures = listOf("read EOF", "write error").map { reason ->
                    workers.submit {
                        ready.countDown()
                        check(release.await(5, TimeUnit.SECONDS))
                        gate.report(reason)
                    }
                }
                try {
                    assertTrue(ready.await(5, TimeUnit.SECONDS))
                } finally {
                    release.countDown()
                }
                futures.forEach { it.get(5, TimeUnit.SECONDS) }
                assertEquals(1, reports.get())
            }
        } finally {
            workers.shutdownNow()
        }
    }

    @Test fun explicitCloseSuppressesNewTerminalNotification() {
        val closed = AtomicBoolean(false)
        val gate = StreamTerminalNotification(closed::get) { fail("Explicit close must suppress new notifications") }
        closed.set(true)
        gate.report("read EOF")
        gate.report("write error")
    }

    @Test fun callbackFailureDoesNotAllowDuplicateNotification() {
        val reports = AtomicInteger()
        val gate = StreamTerminalNotification({ false }) {
            reports.incrementAndGet()
            throw IllegalStateException("fixture failure")
        }
        assertTrue(runCatching { gate.report("read EOF") }.isFailure)
        gate.report("write error")
        assertEquals(1, reports.get())
    }
}
