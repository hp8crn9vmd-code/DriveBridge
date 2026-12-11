package com.headswap.desk.diag.telemetry

/**
 * Thread-safe bridge from runtime hooks to [TelemetryRecorder] (DB-P02 contract step 3).
 *
 * - Off by default. While off, every hook returns after one volatile read and records nothing.
 * - A session is owned by the object that started it; a stale owner cannot end or feed a newer
 *   session. Turning collection on mid-session does not start measuring until the next session
 *   start, so a first-video value is never measured from an unknown origin.
 * - Hooks take primitive timestamps only; no payloads, package names, coordinates or text.
 * - Completed windows are handed to [emit] under the lock, in order, on the hook's thread; [emit]
 *   must only enqueue (the app hands them to a single background file writer).
 */
class TelemetryCollector(
    private val emit: (List<MetricSummary>) -> Unit,
    private val scenario: Scenario = Scenario.FIELD,
    windowNs: Long = TelemetrySchema.DEFAULT_WINDOW_NS,
    capacity: Int = TelemetrySchema.DEFAULT_WINDOW_CAPACITY,
) {
    @Volatile
    var enabled = false
        private set

    private val lock = Any()
    private val recorder = TelemetryRecorder(windowNs, capacity)
    private var owner: Any? = null
    private var startNs = 0L
    private var lastWriteNs = NONE

    /** Turns collection on or off. Turning it off discards the open session without reporting it. */
    fun setEnabled(on: Boolean, nowNs: Long) {
        synchronized(lock) {
            if (enabled == on) return
            enabled = on
            if (!on) {
                recorder.stop(nowNs)
                owner = null
                lastWriteNs = NONE
            }
        }
    }

    /** A projection session started; replaces any open session. */
    fun sessionStarted(sessionOwner: Any, nowNs: Long) {
        if (!enabled) return
        synchronized(lock) {
            if (!enabled) return
            owner = sessionOwner
            startNs = nowNs
            lastWriteNs = NONE
            publish(recorder.start(scenario, nowNs))
        }
    }

    /** The session of [sessionOwner] ended; reports its partial windows. */
    fun sessionEnded(sessionOwner: Any, nowNs: Long) {
        if (!enabled) return
        synchronized(lock) {
            if (!enabled || owner !== sessionOwner) return
            if (lastWriteNs == NONE) {
                recorder.current?.markUnavailable(Metric.FIRST_VIDEO_WRITE_FROM_SESSION_START, null,
                    UnavailableReason.NOT_OBSERVED)
            }
            owner = null
            lastWriteNs = NONE
            publish(recorder.stop(nowNs))
        }
    }

    /** One completed video data write with a non-empty payload. */
    fun videoWrite(sessionOwner: Any, nowNs: Long) {
        if (!enabled) return
        synchronized(lock) {
            if (!enabled || owner !== sessionOwner) return
            val session = recorder.current ?: return
            if (lastWriteNs == NONE) {
                session.record(Metric.FIRST_VIDEO_WRITE_FROM_SESSION_START, null, nowNs, nowNs - startNs)
            } else {
                session.record(Metric.VIDEO_WRITE_INTERVAL, null, nowNs, nowNs - lastWriteNs)
            }
            if (lastWriteNs == NONE || nowNs >= lastWriteNs) lastWriteNs = nowNs
            publish(session.drain())
        }
    }

    /** One input event finished on an input worker; the same timestamps the input log uses. */
    fun input(arrivedNs: Long, startedNs: Long, finishedNs: Long, succeeded: Boolean) {
        if (!enabled) return
        synchronized(lock) {
            if (!enabled || owner == null) return
            val session = recorder.current ?: return
            session.record(Metric.INPUT_QUEUE_WAIT, null, finishedNs, startedNs - arrivedNs)
            session.record(Metric.INPUT_INJECTION, null, finishedNs, finishedNs - startedNs)
            session.record(Metric.INPUT_ERRORS, null, finishedNs, if (succeeded) 0L else 1L)
            publish(session.drain())
        }
    }

    /** Called with [lock] held, so batches reach [emit] in recording order. */
    private fun publish(out: List<MetricSummary>) {
        if (out.isNotEmpty()) emit(out)
    }

    private companion object { const val NONE = Long.MIN_VALUE }
}
