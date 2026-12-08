package com.headswap.desk.diag

import org.junit.Assert.*
import org.junit.Test
import java.util.ArrayDeque

class ResourceSamplingLoopTest {
    private class Clock {
        data class Task(val delay: Long, val action: () -> Unit, var cancelled: Boolean = false)
        val pending = ArrayDeque<Task>()
        val deliveries = ArrayDeque<() -> Unit>()
        fun schedule(delay: Long, action: () -> Unit): () -> Unit {
            val task = Task(delay, action)
            pending.addLast(task)
            return { task.cancelled = true }
        }
        fun dispatch(action: () -> Unit) { deliveries.addLast(action) }
        fun read() { val task = pending.removeFirst(); if (!task.cancelled) task.action() }
        fun deliver() { deliveries.removeFirst().invoke() }
    }

    @Test fun doesNotScheduleNextReadUntilDelivery() {
        val clock = Clock()
        val values = mutableListOf<Int?>()
        val loop = ResourceSamplingLoop<Int>(clock::schedule, clock::dispatch)
        loop.start({ 1 }, values::add)
        assertEquals(0L, clock.pending.single().delay)
        clock.read()
        assertTrue(clock.pending.isEmpty())
        assertTrue(values.isEmpty())
        clock.deliver()
        assertEquals(listOf(1), values)
        assertEquals(15000L, clock.pending.single().delay)
    }

    @Test fun stopCancelsPendingRead() {
        val clock = Clock()
        var count = 0
        val loop = ResourceSamplingLoop<Int>(clock::schedule, clock::dispatch)
        loop.start({ ++count }) {}
        loop.stop()
        assertTrue(clock.pending.single().cancelled)
        clock.read()
        assertEquals(0, count)
        assertTrue(clock.deliveries.isEmpty())
    }

    @Test fun staleDeliveryCannotPublishAfterReplacement() {
        val clock = Clock()
        val values = mutableListOf<Int?>()
        val loop = ResourceSamplingLoop<Int>(clock::schedule, clock::dispatch)
        loop.start({ 1 }, values::add)
        clock.read()
        loop.start({ 2 }, values::add)
        clock.deliver()
        assertTrue(values.isEmpty())
        clock.read()
        clock.deliver()
        assertEquals(listOf(2), values)
    }

    @Test fun closedLoopCannotRestartOrPublishLate() {
        val clock = Clock()
        val values = mutableListOf<Int?>()
        val loop = ResourceSamplingLoop<Int>(clock::schedule, clock::dispatch)
        loop.start({ 1 }, values::add)
        clock.read()
        loop.close()
        loop.start({ 2 }, values::add)
        clock.deliver()
        assertTrue(values.isEmpty())
        assertTrue(clock.pending.isEmpty())
    }

    @Test fun readExceptionPublishesUnavailableAndSchedulesNextSample() {
        val clock = Clock()
        val values = mutableListOf<Int?>()
        val loop = ResourceSamplingLoop<Int>(clock::schedule, clock::dispatch)
        loop.start({ error("test") }, values::add)
        clock.read()
        clock.deliver()
        assertEquals(listOf<Int?>(null), values)
        assertEquals(15000L, clock.pending.single().delay)
    }

    @Test fun reentrantStopDuringDeliveryDoesNotScheduleAgain() {
        val clock = Clock()
        val loop = ResourceSamplingLoop<Int>(clock::schedule, clock::dispatch)
        loop.start({ 1 }) { loop.stop() }
        clock.read()
        clock.deliver()
        assertTrue(clock.pending.isEmpty())
    }
}
