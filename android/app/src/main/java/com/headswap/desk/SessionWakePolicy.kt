package com.headswap.desk

/**
 * DB-P12: the bridge session's partial wake lock. Android requires a timeout, so the lock is
 * acquired for [TIMEOUT_MS] and renewed every [RENEW_MS] while the service owns a session.
 * Before this, the 4 h timeout was never renewed, so sessions longer than 4 h ran without it.
 * The lock is not reference counted, so a renewal only extends the timeout and one release ends it.
 */
internal object SessionWakePolicy {
    const val TIMEOUT_MS = 4 * 60 * 60 * 1000L
    const val RENEW_MS = 60 * 60 * 1000L

    /** True when the lock, acquired at 0 and renewed every [renewMs], would lapse before [sessionMs] ends. */
    fun lapses(sessionMs: Long, renewMs: Long = RENEW_MS, timeoutMs: Long = TIMEOUT_MS): Boolean {
        require(sessionMs >= 0 && renewMs > 0 && timeoutMs > 0)
        var heldUntil = timeoutMs
        var nextRenewal = renewMs
        while (heldUntil < sessionMs) {
            if (nextRenewal > heldUntil) return true
            heldUntil = nextRenewal + timeoutMs
            nextRenewal += renewMs
        }
        return false
    }
}
