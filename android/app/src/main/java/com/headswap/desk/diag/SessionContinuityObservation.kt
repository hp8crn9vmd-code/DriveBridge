package com.headswap.desk.diag

/** Service-lifetime observations, owned by the service main thread. Never decides recovery. */
internal class SessionContinuityObservation<T : Any> {
    enum class Transport { USB_AOA, TCP_DEBUG, TCP6, UNKNOWN }
    data class Start(val ordinal: Long, val transport: Transport, val previousTransport: Transport?,
        val previousCloseToAssignmentMs: Long?, val hostReservationReused: Boolean)
    private data class End(val transport: Transport, val atMs: Long)
    private var active: T? = null
    private var activeTransport: Transport? = null
    private var previous: End? = null
    private var ordinal = 0L

    fun assigned(owner: T, transport: Transport, nowMs: Long, reused: Boolean): Start? {
        if (active === owner) return null
        val end = previous.takeIf { active == null }
        previous = null
        active = owner
        activeTransport = transport
        ordinal++
        val gap = end?.atMs?.let { if (nowMs >= it) nowMs - it else null }
        return Start(ordinal, transport, end?.transport, gap, reused)
    }

    fun ended(owner: T, nowMs: Long, eligible: Boolean): Boolean {
        if (active !== owner) return false
        val kind = activeTransport
        previous = if (eligible && nowMs >= 0 && kind != null) End(kind, nowMs) else null
        active = null
        activeTransport = null
        return true
    }

    /** Explicit stop/destroy breaks correlation; no owner retained. */
    fun forget() { active = null; activeTransport = null; previous = null }
}
