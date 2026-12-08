package com.headswap.desk.dex

/** Main-thread diagnostic state, without media identity or playback content. */
internal class MusicResumeObservation {
    enum class Stage { PAUSE_REQUESTED, PAUSE_ACKNOWLEDGED, RESUME_AUTHORIZED, PLAY_RETURNED, PLAY_THROWN, CANCELLED }
    data class Snapshot(val attempt: Long, val stage: Stage, val pauseAckMs: Long?,
        val authorizationMs: Long?, val playCallMs: Long?)
    private var sequence = 0L
    private var stage: Stage? = null
    private var requestAt: Long? = null
    private var authorizeAt: Long? = null
    private var ackMs: Long? = null
    private var authorizedMs: Long? = null
    private var callMs: Long? = null
    private var changed = false

    fun requested(now: Long) {
        sequence++
        requestAt = now.takeIf { it >= 0 }; authorizeAt = null
        ackMs = null; authorizedMs = null; callMs = null
        transition(Stage.PAUSE_REQUESTED)
    }
    fun acknowledged(now: Long) {
        if (stage != Stage.PAUSE_REQUESTED) return
        ackMs = elapsed(requestAt, now)
        transition(Stage.PAUSE_ACKNOWLEDGED)
    }
    fun authorized(now: Long) {
        if (stage != Stage.PAUSE_ACKNOWLEDGED) return
        authorizeAt = now.takeIf { it >= 0 }
        authorizedMs = elapsed(requestAt, now)?.takeIf { ackMs == null || it >= ackMs!! }
        transition(Stage.RESUME_AUTHORIZED)
    }
    fun authorizedAttempt(): Long? = sequence.takeIf { stage == Stage.RESUME_AUTHORIZED }
    fun playFinished(attempt: Long?, returned: Boolean, callStartedAt: Long, now: Long) {
        if (stage != Stage.RESUME_AUTHORIZED || attempt != sequence) return
        callMs = elapsed(callStartedAt.takeIf { it >= 0 && authorizeAt != null && it >= authorizeAt!! }, now)
        transition(if (returned) Stage.PLAY_RETURNED else Stage.PLAY_THROWN)
    }
    fun cancelPending() {
        if (stage == Stage.PAUSE_REQUESTED || stage == Stage.PAUSE_ACKNOWLEDGED) transition(Stage.CANCELLED)
    }
    fun takeChanged(): Snapshot? {
        val current = stage ?: return null
        if (!changed) return null
        changed = false
        return Snapshot(sequence, current, ackMs, authorizedMs, callMs)
    }
    private fun transition(next: Stage) { stage = next; changed = true }
    private fun elapsed(start: Long?, now: Long): Long? = start?.let { if (now >= it) now - it else null }
}
