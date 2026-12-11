package com.headswap.desk.dex

/**
 * DB-P08: one desktop audio outage at a time, on the capture owner's thread. A running capture
 * released for a receiver-side reason (no completed transport write within the output lease, the
 * receiver asking for Bluetooth audio, or a capture error) opens an outage; the next capture that
 * starts recording closes it with its recovery time. A user, access or session change ends the
 * outage without a recovery, so a time is never measured across a reconnection or a setting.
 */
internal class DesktopAudioInterruptions {
    private var sinceNs: Long? = null

    val pending: Boolean get() = sinceNs != null

    /** True when this opens a new outage; a second stop within the same outage is not counted. */
    fun interrupted(nowNs: Long): Boolean {
        if (sinceNs != null) return false
        sinceNs = nowNs
        return true
    }

    /** Capture recording again: the recovery time of an open outage, else null. */
    fun running(nowNs: Long): Long? {
        val since = sinceNs ?: return null
        sinceNs = null
        return (nowNs - since).coerceAtLeast(0)
    }

    fun abandon() { sinceNs = null }

    companion object {
        /** Receiver-side reasons only; every user and access opt-in still holds. */
        fun receiverSide(enabled: Boolean, delegated: Boolean, accessReady: Boolean, permission: Boolean,
            usb: Boolean, carlifeStarted: Boolean, outputFresh: Boolean, routeAllowed: Boolean): Boolean =
            enabled && delegated && accessReady && permission && usb && carlifeStarted && (!outputFresh || !routeAllowed)
    }
}
