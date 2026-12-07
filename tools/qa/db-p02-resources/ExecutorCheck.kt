package com.headswap.desk.diag

import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/** Real JVM executor test: no Android or device measurements. */
fun main() {
    val owner = Executors.newSingleThreadExecutor { r -> Thread(r, "resource-test-owner") }
    val worker = ScheduledThreadPoolExecutor(1) { r -> Thread(r, "resource-test-worker") }
        .apply { removeOnCancelPolicy = true }
    var checks = 0
    fun verify(ok: Boolean) { check(ok); checks++ }
    fun onOwner(action: () -> Unit) { owner.submit { action() }.get(5, TimeUnit.SECONDS) }
    fun await(latch: CountDownLatch) { check(latch.await(5, TimeUnit.SECONDS)) { "Timed out" } }
    val firstEntered = CountDownLatch(1)
    val releaseFirst = CountDownLatch(1)
    val lastEntered = CountDownLatch(1)
    val releaseLast = CountDownLatch(1)
    val publications = LinkedBlockingQueue<Pair<Int?, String>>()
    val running = AtomicInteger()
    val maxRunning = AtomicInteger()
    val readCount = AtomicInteger()
    val workerThreads = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    fun read(value: Int, entered: CountDownLatch? = null, release: CountDownLatch? = null): Int {
        workerThreads.add(Thread.currentThread().name)
        readCount.incrementAndGet()
        maxRunning.accumulateAndGet(running.incrementAndGet(), ::maxOf)
        try {
            entered?.countDown()
            if (release != null) await(release)
            return value
        } finally { running.decrementAndGet() }
    }
    val loop = ResourceSamplingLoop<Int>(
        schedule = { delay, task ->
            val future = worker.schedule(Runnable { task() }, delay, TimeUnit.MILLISECONDS)
            val cancel: () -> Unit = { future.cancel(false); Unit }
            cancel
        },
        dispatch = { task -> owner.execute { task() } },
        intervalMs = 60_000L
    )
    fun publish(value: Int?) { publications.add(value to Thread.currentThread().name) }
    try {
        onOwner { loop.start({ read(1, firstEntered, releaseFirst) }, ::publish) }
        await(firstEntered)
        onOwner { loop.stop(); loop.start({ read(2) }, ::publish) }
        verify(readCount.get() == 1)
        verify(publications.isEmpty())
        releaseFirst.countDown()
        verify(publications.poll(5, TimeUnit.SECONDS) == (2 to "resource-test-owner"))
        onOwner { verify(worker.queue.size == 1); loop.stop() }
        verify(worker.queue.isEmpty())
        verify(publications.isEmpty())
        verify(maxRunning.get() == 1)
        verify(workerThreads == setOf("resource-test-worker"))
        onOwner { loop.start({ read(3, lastEntered, releaseLast) }, ::publish) }
        await(lastEntered)
        onOwner { loop.close(); loop.start({ read(4) }, ::publish) }
        releaseLast.countDown()
        worker.submit {}.get(5, TimeUnit.SECONDS)
        onOwner { verify(publications.isEmpty()); verify(worker.queue.isEmpty()) }
        verify(readCount.get() == 3)
        verify(running.get() == 0)
        println("PASS: $checks real executor assertions")
    } finally {
        releaseFirst.countDown(); releaseLast.countDown()
        worker.shutdownNow(); owner.shutdownNow()
        check(worker.awaitTermination(5, TimeUnit.SECONDS))
        check(owner.awaitTermination(5, TimeUnit.SECONDS))
    }
}
