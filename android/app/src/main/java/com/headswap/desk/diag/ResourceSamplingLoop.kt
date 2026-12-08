package com.headswap.desk.diag

/** Lifecycle and delivery callbacks must run on the same owner thread. Sampling runs elsewhere.
 * At most one outstanding sample per session; no catch-up ticks after slow sampling. */
internal class ResourceSamplingLoop<T : Any>(
    private val schedule: (Long, () -> Unit) -> (() -> Unit),
    private val dispatch: (() -> Unit) -> Unit,
    private val intervalMs: Long = 15_000L
) {
    init { require(intervalMs >= 1_000L) }
    private class Session<T>(val read: () -> T, val publish: (T?) -> Unit) {
        var cancel: (() -> Unit)? = null
    }
    private var current: Session<T>? = null
    private var closed = false

    fun start(read: () -> T, publish: (T?) -> Unit) {
        if (closed) return
        stop()
        val session = Session(read, publish)
        current = session
        enqueue(session, 0L)
    }

    fun stop() {
        val old = current
        current = null
        old?.cancel?.invoke()
    }

    fun close() {
        closed = true
        stop()
    }

    private fun enqueue(session: Session<T>, delayMs: Long) {
        session.cancel = schedule(delayMs) {
            val value = try { session.read() } catch (_: Exception) { null }
            dispatch {
                if (current === session && !closed) {
                    session.cancel = null
                    session.publish(value)
                    if (current === session && !closed) enqueue(session, intervalMs)
                }
            }
        }
    }
}
