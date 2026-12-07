package com.headswap.desk.link.bt

/** How to handle the next TARGET_INFO from the head unit. */
enum class P2pOnTarget { START, RESTART, SKIP }

/** Pure head unit P2P group join logic without android.*: covered by JVM tests. */
object P2pPolicy {
    /**
     * New TARGET_INFO (sent by the head unit on each Bluetooth connection): if already in group, skip; IP is resent on
     * IP_REQUEST; if attempting but not joined (BUSY, peer missing, Wi-Fi enabled late, head unit name changed), restart
     * with new parameters (h126). If parameters are unchanged and attempt age is below [freshMs], leave it alone: rejoin requests
     * TARGET_INFO every 5–10 seconds, and restarting on each reply interrupted discovery and pending invitations (h211, Ravil, Oct 21).
     */
    fun onTarget(active: Boolean, joined: Boolean, same: Boolean = false, ageMs: Long = Long.MAX_VALUE, freshMs: Long = 30_000L): P2pOnTarget = when {
        joined -> P2pOnTarget.SKIP
        active && same && ageMs < freshMs -> P2pOnTarget.SKIP
        active -> P2pOnTarget.RESTART
        else -> P2pOnTarget.START
    }

    /**
     * Head unit group dissolved but Bluetooth remains alive (h211, Mazda G6S: reverse longer than about 25 seconds): head unit does not send TARGET_INFO
     * until Bluetooth reconnects, which may occur only after vehicle sleep. Request it after 2 seconds, 5 seconds, then
     * every 10 seconds; null means stop (about 10 minutes without joining).
     */
    fun rejoinDelayMs(attempt: Int): Long? = when {
        attempt < 0 -> null
        attempt == 0 -> 2_000L
        attempt == 1 -> 5_000L
        attempt < REJOIN_ATTEMPTS -> 10_000L
        else -> null
    }

    /**
     * Head unit answers TARGET_INFO requests at 2, 7, 17 and 27 seconds, but the peer never appears (the first 30-second
     * join attempt ended at about 32 seconds): Desay G6S starts Wi-Fi Direct only on a new Bluetooth connection (h211,
     * S23 Oct 23: two minutes of rejoin without peer, peer appeared 1.5 seconds after Bluetooth reconnection; h185). Close RFCOMM at about 37 seconds.
     */
    fun rejoinDropBt(attempt: Int): Boolean = attempt >= REJOIN_DROP_BT_AFTER

    const val REJOIN_ATTEMPTS = 60
    const val REJOIN_DROP_BT_AFTER = 4
}
