package com.headswap.desk.dex

/**
 * DB-P08: decides when separated desktop navigation guidance is a speech stream on the receiver's
 * TTS channel. The navigation loopback delivers digital silence whenever no guidance plays; sending
 * that would hold the receiver in its guidance state and duck music indefinitely. A stream starts
 * on the first non-silent buffer, carries every buffer (pauses inside a prompt included) while
 * open, and stops after [HANGOVER_MS] of continuous silence. Silence while closed is not sent.
 */
internal class DesktopSpeechGate(private val hangoverMs: Long = HANGOVER_MS) {
    enum class Action { DROP, START_AND_SEND, SEND, SEND_AND_STOP }

    private var open = false
    private var silentSinceMs: Long? = null

    val isOpen: Boolean get() = open

    fun feed(nonSilent: Boolean, nowMs: Long): Action {
        if (!open) {
            if (!nonSilent) return Action.DROP
            open = true
            silentSinceMs = null
            return Action.START_AND_SEND
        }
        if (nonSilent) {
            silentSinceMs = null
            return Action.SEND
        }
        val since = silentSinceMs ?: nowMs.also { silentSinceMs = it }
        if (nowMs - since < hangoverMs) return Action.SEND
        open = false
        silentSinceMs = null
        return Action.SEND_AND_STOP
    }

    /** Capture ending: true when an open stream still needs its STOP. */
    fun close(): Boolean {
        val wasOpen = open
        open = false
        silentSinceMs = null
        return wasOpen
    }

    companion object { const val HANGOVER_MS = 800L }
}
