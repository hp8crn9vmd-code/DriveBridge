package com.headswap.desk.diag

/** Local session milestones only; no receiver display or successful authentication claim. */
internal class SessionMilestones(private val startedAtMs: Long, private val clockMs: () -> Long) {
    enum class Event { TRANSPORT_START_INVOKED, PROTOCOL_ACCEPTED, PROTOCOL_REPEATED,
        PROTOCOL_REJECTED, AUTH_RESULT_PARSED, AUTH_RESULT_UNPARSED, VIDEO_START, VIDEO_PAUSE,
        FIRST_NONEMPTY_VIDEO_DATA_WRITE }
    data class Milestone(val event: Event, val count: Long, val firstOffsetMs: Long?)
    data class Snapshot(val elapsedMs: Long?, val invalidClockSamples: Long, val milestones: List<Milestone>)
    private val counts = LongArray(Event.entries.size)
    private val first = arrayOfNulls<Long>(Event.entries.size)
    private var lastMs = startedAtMs
    private var invalid = 0L
    @Volatile private var closed = false
    @Volatile private var firstVideoObserved = false

    @Synchronized fun record(event: Event) {
        if (closed) return
        if (event == Event.FIRST_NONEMPTY_VIDEO_DATA_WRITE) {
            if (firstVideoObserved) return
            firstVideoObserved = true
        }
        val now = clockMs()
        val i = event.ordinal
        val isFirst = counts[i]++ == 0L
        if (startedAtMs < 0 || now < lastMs) { invalid++; return }
        lastMs = now
        if (isFirst) first[i] = now - startedAtMs
    }

    /** Fast path after the first matching completed write, or retirement. */
    fun videoWritten() {
        if (!closed && !firstVideoObserved) record(Event.FIRST_NONEMPTY_VIDEO_DATA_WRITE)
    }

    @Synchronized fun snapshot(): Snapshot? = if (closed) null else collect()
    @Synchronized fun close(): Snapshot? {
        if (closed) return null
        closed = true
        return collect()
    }
    private fun collect(): Snapshot {
        val now = clockMs()
        val elapsed = if (startedAtMs >= 0 && now >= lastMs) now - startedAtMs else null
        return Snapshot(elapsed, invalid, Event.entries.map { Milestone(it, counts[it.ordinal], first[it.ordinal]) })
    }
}
