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
    private val pendingTouchNs = LongArray(MAX_PENDING_TOUCHES)
    private var pendingTouches = 0

    /** True while a measured session is open; used by periodic samplers to skip work. */
    val active: Boolean get() = enabled && synchronized(lock) { owner != null }

    /** Turns collection on or off. Turning it off discards the open session without reporting it. */
    fun setEnabled(on: Boolean, nowNs: Long) {
        synchronized(lock) {
            if (enabled == on) return
            enabled = on
            if (!on) {
                recorder.stop(nowNs)
                owner = null
                lastWriteNs = NONE
                pendingTouches = 0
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
            pendingTouches = 0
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
            pendingTouches = 0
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
            for (i in 0 until pendingTouches) {
                session.record(Metric.TOUCH_TO_NEXT_WRITE, null, nowNs, nowNs - pendingTouchNs[i])
            }
            pendingTouches = 0
            publish(session.drain())
        }
    }

    /**
     * One input event finished on an input worker; the same timestamps the input log uses.
     * [receivedNs], when known, is the receiver message receipt ([Metric.INPUT_INGRESS]).
     */
    fun input(arrivedNs: Long, startedNs: Long, finishedNs: Long, succeeded: Boolean, receivedNs: Long? = null) {
        if (!enabled) return
        synchronized(lock) {
            if (!enabled || owner == null) return
            val session = recorder.current ?: return
            if (receivedNs != null) session.record(Metric.INPUT_INGRESS, null, finishedNs, arrivedNs - receivedNs)
            session.record(Metric.INPUT_QUEUE_WAIT, null, finishedNs, startedNs - arrivedNs)
            session.record(Metric.INPUT_INJECTION, null, finishedNs, finishedNs - startedNs)
            session.record(Metric.INPUT_ERRORS, null, finishedNs, if (succeeded) 0L else 1L)
            publish(session.drain())
        }
    }

    /**
     * A touch message arrived from the receiver. Each touch is paired with the next completed
     * non-empty video write ([Metric.TOUCH_TO_NEXT_WRITE]). At most [MAX_PENDING_TOUCHES] touches
     * wait for one write; further touches before that write are not measured.
     */
    fun touch(sessionOwner: Any, nowNs: Long) {
        if (!enabled) return
        synchronized(lock) {
            if (!enabled || owner !== sessionOwner || pendingTouches == MAX_PENDING_TOUCHES) return
            pendingTouchNs[pendingTouches++] = nowNs
        }
    }

    /** Outcome of one encoded frame: sent to the transport (0) or dropped before sending (1). */
    fun videoFrame(sessionOwner: Any, nowNs: Long, dropped: Boolean) {
        if (!enabled) return
        synchronized(lock) {
            if (!enabled || owner !== sessionOwner) return
            val session = recorder.current ?: return
            session.record(Metric.VIDEO_FRAMES_DROPPED, null, nowNs, if (dropped) 1L else 0L)
            publish(session.drain())
        }
    }

    /**
     * DB-P06: one desktop frame written within its age budget, with its stage times
     * ([Metric.CAPTURE_TO_ENCODED], [Metric.VIDEO_QUEUE_WAIT], [Metric.VIDEO_WRITE_TIME]) and their
     * sum, the capture-to-write age ([Metric.FRAME_AGE_AT_WRITE]). Counts as fresh in
     * [Metric.VIDEO_FRAMES_STALE].
     */
    fun desktopFrameWritten(sessionOwner: Any, nowNs: Long, encodedNs: Long, queuedNs: Long, writeNs: Long) {
        require(encodedNs >= 0 && queuedNs >= 0 && writeNs >= 0) { "stage" }
        if (!enabled) return
        synchronized(lock) {
            if (!enabled || owner !== sessionOwner) return
            val session = recorder.current ?: return
            session.record(Metric.VIDEO_FRAMES_STALE, null, nowNs, 0L)
            session.record(Metric.FRAME_AGE_AT_WRITE, null, nowNs, encodedNs + queuedNs + writeNs)
            session.record(Metric.CAPTURE_TO_ENCODED, null, nowNs, encodedNs)
            session.record(Metric.VIDEO_QUEUE_WAIT, null, nowNs, queuedNs)
            session.record(Metric.VIDEO_WRITE_TIME, null, nowNs, writeNs)
            publish(session.drain())
        }
    }

    /** DB-P06: one desktop frame retired as stale by the A/V timeline ([Metric.VIDEO_FRAMES_STALE]). */
    fun desktopFrameStale(sessionOwner: Any, nowNs: Long) {
        if (!enabled) return
        synchronized(lock) {
            if (!enabled || owner !== sessionOwner) return
            val session = recorder.current ?: return
            session.record(Metric.VIDEO_FRAMES_STALE, null, nowNs, 1L)
            publish(session.drain())
        }
    }

    /**
     * DB-P06: one sample of the session's applied video settings. A null [fps] or [bitrate] means
     * the app runs no encoder of its own (passthrough), recorded as not supported.
     */
    fun videoSettings(sessionOwner: Any, nowNs: Long, fps: Int?, bitrate: Int?, thermalLevel: Int) {
        require((fps == null || fps > 0) && (bitrate == null || bitrate > 0)) { "settings" }
        require(thermalLevel in 0..2) { "thermal" }
        if (!enabled) return
        synchronized(lock) {
            if (!enabled || owner !== sessionOwner) return
            val session = recorder.current ?: return
            if (fps != null) session.record(Metric.APPLIED_FPS_CEILING, null, nowNs, fps.toLong())
            else session.markUnavailable(Metric.APPLIED_FPS_CEILING, null, UnavailableReason.NOT_SUPPORTED)
            if (bitrate != null) session.record(Metric.APPLIED_BITRATE_CEILING, null, nowNs, bitrate.toLong())
            else session.markUnavailable(Metric.APPLIED_BITRATE_CEILING, null, UnavailableReason.NOT_SUPPORTED)
            session.record(Metric.THERMAL_LEVEL, null, nowNs, thermalLevel.toLong())
            publish(session.drain())
        }
    }

    /**
     * DB-P08: one desktop PCM packet judged by the A/V timeline: handed to the transport with its
     * capture age ([Metric.AUDIO_AGE_AT_SEND]), or stale with a null age. Both count in
     * [Metric.AUDIO_PCM_STALE].
     */
    fun audioSent(sessionOwner: Any, nowNs: Long, ageNs: Long?) {
        require(ageNs == null || ageNs >= 0) { "age" }
        if (!enabled) return
        synchronized(lock) {
            if (!enabled || owner !== sessionOwner) return
            val session = recorder.current ?: return
            session.record(Metric.AUDIO_PCM_STALE, null, nowNs, if (ageNs == null) 1L else 0L)
            if (ageNs != null) session.record(Metric.AUDIO_AGE_AT_SEND, null, nowNs, ageNs)
            publish(session.drain())
        }
    }

    /** DB-P08: one captured desktop PCM buffer, non-silent or digital silence ([Metric.AUDIO_NON_SILENT]). */
    fun audioCaptured(nowNs: Long, nonSilent: Boolean) {
        if (!enabled) return
        synchronized(lock) {
            if (!enabled || owner == null) return
            val session = recorder.current ?: return
            session.record(Metric.AUDIO_NON_SILENT, null, nowNs, if (nonSilent) 1L else 0L)
            publish(session.drain())
        }
    }

    /** DB-P08: one desktop audio outage opened ([Metric.AUDIO_INTERRUPTIONS]). */
    fun audioInterrupted(nowNs: Long) {
        if (!enabled) return
        synchronized(lock) {
            if (!enabled || owner == null) return
            val session = recorder.current ?: return
            session.record(Metric.AUDIO_INTERRUPTIONS, null, nowNs, 1L)
            publish(session.drain())
        }
    }

    /** DB-P08: an outage closed by capture recording again ([Metric.AUDIO_RECOVERY]). */
    fun audioRecovered(nowNs: Long, recoveryNs: Long) {
        require(recoveryNs >= 0) { "recovery" }
        if (!enabled) return
        synchronized(lock) {
            if (!enabled || owner == null) return
            val session = recorder.current ?: return
            session.record(Metric.AUDIO_RECOVERY, null, nowNs, recoveryNs)
            publish(session.drain())
        }
    }

    /** DB-P08: one judged navigation prompt's music attenuation ([Metric.AUDIO_GUIDANCE_DUCKING]). */
    fun audioGuidanceDucking(nowNs: Long, centibels: Long) {
        require(centibels >= 0) { "attenuation" }
        if (!enabled) return
        synchronized(lock) {
            if (!enabled || owner == null) return
            val session = recorder.current ?: return
            session.record(Metric.AUDIO_GUIDANCE_DUCKING, null, nowNs, centibels)
            publish(session.drain())
        }
    }

    /** One process memory sample in KiB; a null value is not available on this device. */
    fun processMemory(nowNs: Long, pssKiB: Long?, rssKiB: Long?) {
        if (!enabled) return
        synchronized(lock) {
            if (!enabled || owner == null) return
            val session = recorder.current ?: return
            if (pssKiB != null) session.record(Metric.PROCESS_PSS, null, nowNs, pssKiB)
            else session.markUnavailable(Metric.PROCESS_PSS, null, UnavailableReason.NOT_SUPPORTED)
            if (rssKiB != null) session.record(Metric.PROCESS_RSS, null, nowNs, rssKiB)
            else session.markUnavailable(Metric.PROCESS_RSS, null, UnavailableReason.NOT_SUPPORTED)
            publish(session.drain())
        }
    }

    /**
     * One resource sample (DB-P04), taken with the process memory sample. A null available memory
     * or pressure level was not readable on this device.
     */
    fun resources(nowNs: Long, availableKiB: Long?, pressure: Int?, childDisplays: Int, displayPixels: Long,
        staleLeases: Int = 0) {
        require(pressure == null || pressure in 0..3) { "pressure" }
        require(childDisplays >= 0 && displayPixels >= 0 && staleLeases >= 0) { "resources" }
        if (!enabled) return
        synchronized(lock) {
            if (!enabled || owner == null) return
            val session = recorder.current ?: return
            if (availableKiB != null) session.record(Metric.SYSTEM_AVAILABLE_MEMORY, null, nowNs, availableKiB)
            else session.markUnavailable(Metric.SYSTEM_AVAILABLE_MEMORY, null, UnavailableReason.NOT_SUPPORTED)
            if (pressure != null) session.record(Metric.MEMORY_PRESSURE, null, nowNs, pressure.toLong())
            else session.markUnavailable(Metric.MEMORY_PRESSURE, null, UnavailableReason.NOT_SUPPORTED)
            session.record(Metric.OWNED_CHILD_DISPLAYS, null, nowNs, childDisplays.toLong())
            session.record(Metric.OWNED_DISPLAY_PIXELS, null, nowNs, displayPixels)
            session.record(Metric.OWNED_STALE_LEASES, null, nowNs, staleLeases.toLong())
            publish(session.drain())
        }
    }

    /**
     * One pane launch ended (DB-P03). [placementNs] and [firstFrameNs] are stage durations from
     * the launch request; null when not observed. A failed launch records only the failure.
     */
    fun appLaunch(nowNs: Long, warm: Boolean, placementNs: Long?, firstFrameNs: Long?, failed: Boolean) {
        if (!enabled) return
        synchronized(lock) {
            if (!enabled || owner == null) return
            val session = recorder.current ?: return
            session.record(Metric.APP_LAUNCH_FAILED, null, nowNs, if (failed) 1L else 0L)
            if (!failed) {
                if (placementNs != null && !warm) session.record(Metric.APP_TASK_PLACEMENT, null, nowNs, placementNs)
                if (firstFrameNs != null) session.record(
                    if (warm) Metric.APP_FIRST_FRAME_WARM else Metric.APP_FIRST_FRAME, null, nowNs, firstFrameNs)
            }
            publish(session.drain())
        }
    }

    /** Called with [lock] held, so batches reach [emit] in recording order. */
    private fun publish(out: List<MetricSummary>) {
        if (out.isNotEmpty()) emit(out)
    }

    private companion object {
        const val NONE = Long.MIN_VALUE
        const val MAX_PENDING_TOUCHES = 64
    }
}
