package com.headswap.desk.aa

/**
 * Touch batch smoothing (h425, VW CNS2 Delphi 20082114). The head unit accumulates MOVE events for about 196 ms and delivers batches of 9–14 events
 * over 5–20 ms: positions are intact but timing is distorted, causing AA scrolling to stutter at about 5 Hz. Send the first MOVE immediately,
 * and distribute the rest evenly over the inter-batch interval: event k at start + k * interval / batch size. Use the size
 * of the current batch, recalculating for every event: usually the whole batch is queued by the first scheduled send, and predicting
 * from the previous batch fails because gesture endpoints have shorter batches. The interval averages batches without finger pauses. The cost is a constant
 * one-batch tracking delay. DOWN / UP / second finger: flush the queue first, then send the event unchanged.
 */
class TouchBurstPacer(
    private val clockMs: () -> Long,
    private val schedule: (Long, Runnable) -> MicTimerHandle,
    private val sink: (action: Int, x: Int, y: Int, px: Int, py: Int) -> Unit,
) {
    private class Ev(val action: Int, val x: Int, val y: Int, val px: Int, val py: Int)

    private val lock = Any()
    private val queue = ArrayDeque<Ev>()
    private var tick: MicTimerHandle? = null
    private var gen = 0
    private var lastArrival = NEVER
    private var burstStart = NEVER
    private var burstSize = 0
    private var sent = 0                       // number of current-batch events already sent
    private var interval = DEFAULT_INTERVAL_MS

    /** Number of smoothed batches (for logging). */
    var bursts = 0
        private set

    fun onTouch(action: Int, x: Int, y: Int, px: Int, py: Int) = synchronized(lock) {
        val act = action and 0xFF
        val single = px == 0 && py == 0 && action ushr 8 == 0
        if (act != AapMessages.TOUCH_MOVE || !single) {
            flushLocked()
            resetBurstLocked()
            sink(action, x, y, px, py)
            return@synchronized
        }
        val now = clockMs()
        val newBurst = now - lastArrival > BURST_GAP_MS
        lastArrival = now
        if (newBurst) {
            if (burstStart != NEVER) {
                if (burstSize > 1) bursts++
                val gap = now - burstStart
                // finger paused (head unit skipped a batch or two): exclude from average
                if (gap <= interval * 3 / 2) interval = ((interval + gap + 1) / 2).coerceIn(MIN_INTERVAL_MS, MAX_INTERVAL_MS)
            }
            // previous batch tail was not sent in time: flush it to avoid accumulating delay
            flushLocked()
            burstStart = now
            burstSize = 1
            sent = 1
            sink(action, x, y, px, py)
            return@synchronized
        }
        burstSize++
        queue.addLast(Ev(action, x, y, px, py))
        armLocked()
    }

    /** Session closed: discard queue and timer. */
    fun reset() = synchronized(lock) {
        queue.clear()
        cancelTickLocked()
        resetBurstLocked()
        interval = DEFAULT_INTERVAL_MS
    }

    /** Timer for the next queued event based on current batch size; a new batch event reschedules it earlier. */
    private fun armLocked() {
        cancelTickLocked()
        if (queue.isEmpty()) return
        val at = burstStart + sent * interval / burstSize
        val g = ++gen
        tick = schedule((at - clockMs()).coerceAtLeast(0), Runnable {
            synchronized(lock) {
                if (g != gen) return@synchronized
                tick = null
                val e = queue.removeFirstOrNull() ?: return@synchronized
                sink(e.action, e.x, e.y, e.px, e.py)
                sent++
                armLocked()
            }
        })
    }

    private fun flushLocked() {
        cancelTickLocked()
        while (queue.isNotEmpty()) {
            val e = queue.removeFirst()
            sink(e.action, e.x, e.y, e.px, e.py)
        }
    }

    private fun cancelTickLocked() {
        gen++
        tick?.cancel()
        tick = null
    }

    private fun resetBurstLocked() {
        lastArrival = NEVER
        burstStart = NEVER
        burstSize = 0
        sent = 0
    }

    companion object {
        // h425 log Oct 22 (66 batches): intra-batch gaps 0–4 ms, inter-batch gaps from 176 ms, median interval 196 ms, p10–p90 191–199
        const val BURST_GAP_MS = 7L
        const val DEFAULT_INTERVAL_MS = 196L
        const val MIN_INTERVAL_MS = 30L
        const val MAX_INTERVAL_MS = 300L
        private const val NEVER = Long.MIN_VALUE / 4
    }
}
