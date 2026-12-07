package com.headswap.desk.aa

/** Transcoder feed queue item: AA frame or feed-thread command. */
sealed class FeedItem {
    class Frame(val annexB: ByteArray, val ptsUs: Long, val idr: Boolean, val atNs: Long) : FeedItem()
    class Config(val annexB: ByteArray) : FeedItem()
    object Reset : FeedItem()
    object Stop : FeedItem()
}

enum class Offer { ACCEPTED, DROPPED_FULL, DROPPED_GATED }

/**
 * Queue between AA thread and decoder feed thread (pure JVM logic). Input never blocks.
 * Frames are limited by [maxFrames]: on overflow a frame is lost and the queue closes until the next IDR
 * (P frames without a reference are useless to the decoder). IDR is self-contained: it replaces all waiting frames
 * (commands retain their positions), reopens the queue and is always accepted. Commands ([post]) are never rejected.
 * One consumer ([take]), multiple producers.
 */
class FeedQueue(private val maxFrames: Int = DEFAULT_MAX_FRAMES) {
    private val items = ArrayDeque<FeedItem>()
    private var frames = 0
    private var gated = false
    private var maxSeen = 0
    private val mon = Object()

    val pendingFrames: Int get() = synchronized(mon) { frames }

    /** Maximum frame depth since last [resetMaxPending] (without resetting). */
    val maxPendingSeen: Int get() = synchronized(mon) { maxSeen }

    /** Returns maximum depth since previous call and restarts the window with current depth. */
    fun resetMaxPending(): Int = synchronized(mon) {
        val m = maxSeen
        maxSeen = frames
        m
    }

    fun offerFrame(f: FeedItem.Frame): Offer = synchronized(mon) {
        if (gated && !f.idr) return Offer.DROPPED_GATED
        if (f.idr) {
            if (frames > 0) {
                items.removeAll { it is FeedItem.Frame }
                frames = 0
            }
            gated = false
        } else if (frames >= maxFrames) {
            gated = true
            return Offer.DROPPED_FULL
        }
        items.addLast(f)
        frames++
        if (frames > maxSeen) maxSeen = frames
        mon.notifyAll()
        Offer.ACCEPTED
    }

    /** Config/Reset/Stop: always append to the tail regardless of fullness. */
    fun post(cmd: FeedItem) {
        require(cmd !is FeedItem.Frame) { "Use offerFrame for frames" }
        synchronized(mon) {
            items.addLast(cmd)
            mon.notifyAll()
        }
    }

    /** Waits up to [timeoutMs] ms for an item; null means timeout or thread interruption. */
    fun take(timeoutMs: Long): FeedItem? = synchronized(mon) {
        val deadline = System.nanoTime() + timeoutMs * 1_000_000L
        while (items.isEmpty()) {
            val leftNs = deadline - System.nanoTime()
            if (leftNs <= 0) return null
            try {
                mon.wait(leftNs / 1_000_000L, (leftNs % 1_000_000L).toInt())
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                return null
            }
        }
        val x = items.removeFirst()
        if (x is FeedItem.Frame) frames--
        x
    }

    /** Discard everything and reopen the queue. */
    fun clear() = synchronized(mon) {
        items.clear()
        frames = 0
        gated = false
    }

    companion object {
        /**
         * About 0.5 s at 30 fps. Decoder creation takes 80–300 ms (up to 18 frames at 60 fps), and these frames must wait
         * for it rather than trigger an AA IDR request at every startup. With a four-frame limit, a ten-frame burst overflowed the queue
         * during createDecoder (transcode_test burst, October 23, 2026).
         */
        const val DEFAULT_MAX_FRAMES = 16
    }
}
