package com.headswap.desk.diag
import java.util.ArrayDeque

private class FakeClock {
    data class Task(val delay: Long, val action: () -> Unit, var cancelled: Boolean = false)
    val worker = ArrayDeque<Task>()
    val owner = ArrayDeque<() -> Unit>()
    fun schedule(delay: Long, task: () -> Unit): () -> Unit {
        val item = Task(delay, task)
        worker.addLast(item)
        return { item.cancelled = true }
    }
    fun dispatch(task: () -> Unit) { owner.addLast(task) }
    fun runWorker() { val task = worker.removeFirst(); if (!task.cancelled) task.action() }
    fun runOwner() { owner.removeFirst().invoke() }
}

fun main() {
    var checks = 0
    fun verify(ok: Boolean) { check(ok); checks++ }
    val clock = FakeClock()
    val loop = ResourceSamplingLoop<Int>(clock::schedule, clock::dispatch)
    val samples = mutableListOf<Int?>()
    var reads = 0
    loop.start({ ++reads }, samples::add)
    verify(clock.worker.single().delay == 0L)
    clock.runWorker()
    verify(reads == 1 && samples.isEmpty())
    verify(clock.worker.isEmpty() && clock.owner.size == 1)
    clock.runOwner()
    verify(samples == listOf(1))
    verify(clock.worker.single().delay == 15_000L)
    clock.runWorker()
    loop.stop()
    clock.runOwner()
    verify(samples == listOf(1) && clock.worker.isEmpty())
    loop.start({ 7 }, samples::add)
    clock.runWorker()
    loop.start({ 8 }, samples::add)
    clock.runOwner()
    verify(samples == listOf(1))
    clock.runWorker(); clock.runOwner()
    verify(samples == listOf(1, 8))
    loop.stop()
    verify(clock.worker.single().cancelled)
    clock.runWorker()
    verify(clock.owner.isEmpty())
    loop.start({ error("unavailable") }, samples::add)
    clock.runWorker(); clock.runOwner()
    verify(samples.last() == null)
    verify(clock.worker.single().delay == 15_000L)
    loop.close(); clock.runWorker()
    loop.start({ 99 }, samples::add)
    verify(clock.worker.isEmpty() && clock.owner.isEmpty())
    loop.close()
    val second = FakeClock()
    val reentrant = ResourceSamplingLoop<Int>(second::schedule, second::dispatch)
    reentrant.start({ 3 }) { reentrant.stop() }
    second.runWorker(); second.runOwner()
    verify(second.worker.isEmpty())
    val third = FakeClock()
    val replaced = ResourceSamplingLoop<Int>(third::schedule, third::dispatch)
    replaced.start({ 3 }) { replaced.start({ 4 }, samples::add) }
    third.runWorker(); third.runOwner()
    verify(third.worker.size == 1 && third.worker.single().delay == 0L)
    third.runWorker(); third.runOwner()
    verify(samples.last() == 4 && third.worker.single().delay == 15_000L)
    replaced.close()
    println("PASS: $checks assertions")
}
