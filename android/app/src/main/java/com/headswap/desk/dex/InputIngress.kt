package com.headswap.desk.dex

/**
 * DB-P07: the receipt time of the receiver input message being handled on this thread, so the
 * desktop input worker can measure ingress (receipt to its task being queued). Set only for the
 * synchronous handling of one message. An event held and released later keeps its own receipt time
 * (MOVE decimation); input that batch pacing may defer carries none and is not measured.
 * Elapsed-realtime nanoseconds, like the worker's timestamps.
 */
internal object InputIngress {
    private val receivedNs = ThreadLocal<Long?>()

    /** Runs [block] with [ns] (null: unknown) as this thread's receipt time, restoring the previous one after. */
    fun <T> receivedAt(ns: Long?, block: () -> T): T {
        val previous = receivedNs.get()
        receivedNs.set(ns)
        try {
            return block()
        } finally {
            receivedNs.set(previous)
        }
    }

    /** The receipt time of the message being handled on this thread, or null outside one. */
    fun current(): Long? = receivedNs.get()
}
