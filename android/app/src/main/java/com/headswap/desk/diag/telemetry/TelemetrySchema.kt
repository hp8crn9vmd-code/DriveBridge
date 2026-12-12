package com.headswap.desk.diag.telemetry

/**
 * DB-P02 version-1 measurement contract (docs/engineering/DB-P02_DIAGNOSTICS_PREFLIGHT.md).
 *
 * Privacy by construction: no type in this schema carries a String. Apps are identified only by
 * a session-local slot number, sessions only by an ephemeral ordinal, and all values are numbers
 * with a fixed unit. Package names, coordinates, payloads, route names, network or device
 * identifiers and exception text cannot be represented.
 */
object TelemetrySchema {
    const val VERSION = 1

    /** Session-local app slots 0 until MAX_SLOTS; there is no mapping back to a package here. */
    const val MAX_SLOTS = 8

    /** Exact percentiles are kept only up to this many samples per window. */
    const val DEFAULT_WINDOW_CAPACITY = 1024

    /** Master plan: p95 is reported only with at least 20 observations. */
    const val P95_MIN_SAMPLES = 20

    const val DEFAULT_WINDOW_NS = 5_000_000_000L
}

/**
 * Benchmark Suite scenario IDs from master plan section 13, plus FIELD for an ordinary user session
 * with no controlled workload. FIELD data is never a benchmark result.
 */
enum class Scenario {
    B01, B02, B03, B04, B05, B06, B07, B08, B09, B10, B11, B12, B13, B14, B15, B16, B17, B18, FIELD
}

enum class MetricUnit { NANOSECONDS, COUNT, KIBIBYTES, FRAMES_PER_SECOND, BITS_PER_SECOND, CENTIBELS }

/**
 * Each metric has exactly one unit and one stage, so values of different definitions cannot be
 * pooled (for example touch-to-wire is never touch-to-photon).
 */
enum class Metric(val unit: MetricUnit, val stage: Stage) {
    /**
     * CarLife session start (after the transport is connected) to the first completed video data
     * write. Not USB link start and not a decoded or displayed picture.
     */
    FIRST_VIDEO_WRITE_FROM_SESSION_START(MetricUnit.NANOSECONDS, Stage.TRANSPORT),
    /** Interval between consecutive completed video writes. */
    VIDEO_WRITE_INTERVAL(MetricUnit.NANOSECONDS, Stage.TRANSPORT),
    /**
     * Capture timestamp to the completed write of a frame's last fragment, for a frame written
     * within the age budget. Desktop path only (DB-P06): the Android Auto path has no capture time.
     */
    FRAME_AGE_AT_WRITE(MetricUnit.NANOSECONDS, Stage.TRANSPORT),
    /**
     * Receiver touch message received (hard keys excluded) to the next completed non-empty video
     * data write. Write completion, not a displayed picture (never touch-to-photon).
     */
    TOUCH_TO_NEXT_WRITE(MetricUnit.NANOSECONDS, Stage.TRANSPORT),
    /**
     * DB-P07: receiver input message handled to its desktop input task being queued (parsing,
     * MOVE decimation and coordinate mapping on the receiving thread). Input deferred to another
     * thread by batch pacing is not measured. Then [INPUT_QUEUE_WAIT] and [INPUT_INJECTION].
     */
    INPUT_INGRESS(MetricUnit.NANOSECONDS, Stage.INPUT),
    INPUT_QUEUE_WAIT(MetricUnit.NANOSECONDS, Stage.INPUT),
    INPUT_INJECTION(MetricUnit.NANOSECONDS, Stage.INPUT),
    INPUT_ERRORS(MetricUnit.COUNT, Stage.INPUT),
    /** One observation per encoded frame: 0 sent to the transport, 1 dropped before sending. */
    VIDEO_FRAMES_DROPPED(MetricUnit.COUNT, Stage.ENCODER),
    /** In-session samples, every [TelemetrySchema.DEFAULT_WINDOW_NS]; not an exit-only value. */
    PROCESS_PSS(MetricUnit.KIBIBYTES, Stage.PROCESS),
    PROCESS_RSS(MetricUnit.KIBIBYTES, Stage.PROCESS),
    PROCESS_CPU_TIME(MetricUnit.NANOSECONDS, Stage.PROCESS),
    /**
     * Cold launch in a desktop pane: launch request to the first frame drawn on the pane after the
     * app's task was observed on the owned display (DB-P03). Not touch-to-photon.
     */
    APP_FIRST_FRAME(MetricUnit.NANOSECONDS, Stage.APP),
    /** As [APP_FIRST_FRAME] for a warm launch: the app's task was already in the pane at request. */
    APP_FIRST_FRAME_WARM(MetricUnit.NANOSECONDS, Stage.APP),
    /** Cold launch request to the app's task observed on the owned display. */
    APP_TASK_PLACEMENT(MetricUnit.NANOSECONDS, Stage.APP),
    /** One observation per ended launch attempt: 0 completed, 1 failed (rejected, timed out or lost). */
    APP_LAUNCH_FAILED(MetricUnit.COUNT, Stage.APP),
    /** DB-P04: the system's available memory (ActivityManager.MemoryInfo.availMem), sampled with PSS. */
    SYSTEM_AVAILABLE_MEMORY(MetricUnit.KIBIBYTES, Stage.RESOURCE),
    /** DB-P04: observed memory pressure, 0 normal, 1 moderate, 2 low, 3 critical; unreadable is unavailable. */
    MEMORY_PRESSURE(MetricUnit.COUNT, Stage.RESOURCE),
    /** DB-P04: child displays this process holds. */
    OWNED_CHILD_DISPLAYS(MetricUnit.COUNT, Stage.RESOURCE),
    /** DB-P04: sum of the requested child display sizes in pixels; not the producers' buffer sizes. */
    OWNED_DISPLAY_PIXELS(MetricUnit.COUNT, Stage.RESOURCE),
    /** DB-P04: held leases whose native producer has ended; expected 0, anything else is a teardown leak. */
    OWNED_STALE_LEASES(MetricUnit.COUNT, Stage.RESOURCE),
    /**
     * DB-P06: one observation per desktop frame the A/V timeline judged: 0 written within the age
     * budget, 1 retired as stale (too old at admission, write start or write end, or behind a
     * broken reference chain). Not counted in [VIDEO_FRAMES_DROPPED], which ends at the transport.
     */
    VIDEO_FRAMES_STALE(MetricUnit.COUNT, Stage.TRANSPORT),
    /**
     * DB-P06 stage split of [FRAME_AGE_AT_WRITE] for the same frames; the three stages sum to it.
     * Capture timestamp to the encoded frame reaching the A/V timeline: composition and encoding
     * together (the encoder's input time is not observed).
     */
    CAPTURE_TO_ENCODED(MetricUnit.NANOSECONDS, Stage.ENCODER),
    /** Encoded frame reaching the A/V timeline to the start of its first transport write. */
    VIDEO_QUEUE_WAIT(MetricUnit.NANOSECONDS, Stage.TRANSPORT),
    /** Start of a frame's first transport write to the end of its last fragment's write. */
    VIDEO_WRITE_TIME(MetricUnit.NANOSECONDS, Stage.TRANSPORT),
    /**
     * DB-P06 applied settings, sampled every [TelemetrySchema.DEFAULT_WINDOW_NS] in a session so
     * latency can be read against them. The frame-rate ceiling applied to the app's own encoder
     * (desktop or transcoding), after thermal and receiver limits; unavailable in passthrough.
     */
    APPLIED_FPS_CEILING(MetricUnit.FRAMES_PER_SECOND, Stage.ENCODER),
    /** As [APPLIED_FPS_CEILING] for the encoder's bitrate ceiling. */
    APPLIED_BITRATE_CEILING(MetricUnit.BITS_PER_SECOND, Stage.ENCODER),
    /** Encoder throttle level: 0 normal, 1 warm, 2 hot (heat, or held critical memory pressure as warm). */
    THERMAL_LEVEL(MetricUnit.COUNT, Stage.RESOURCE),
    /**
     * DB-P08: desktop PCM capture time to the packet being handed to the transport by the A/V
     * timeline (it is held to the video timeline first). Not receiver playback.
     */
    AUDIO_AGE_AT_SEND(MetricUnit.NANOSECONDS, Stage.TRANSPORT),
    /** One observation per judged desktop PCM packet: 0 handed to the transport, 1 skipped or dropped as stale. */
    AUDIO_PCM_STALE(MetricUnit.COUNT, Stage.TRANSPORT),
    /**
     * One observation per captured desktop PCM buffer: 1 when any sample is non-zero, 0 when the
     * buffer is digital silence (for example nothing playing, or an app that forbids capture).
     */
    AUDIO_NON_SILENT(MetricUnit.COUNT, Stage.AUDIO),
    /**
     * One observation (value 1) per desktop audio outage: a running capture released for a
     * receiver-side reason (no completed transport write within the output lease, the receiver
     * asking for Bluetooth audio) or a capture error. User, access and session changes are not
     * outages. Outages minus [AUDIO_RECOVERY] observations did not recover in the session.
     */
    AUDIO_INTERRUPTIONS(MetricUnit.COUNT, Stage.AUDIO),
    /** Outage start to the next desktop capture recording again in the same attachment. Not receiver playback. */
    AUDIO_RECOVERY(MetricUnit.NANOSECONDS, Stage.AUDIO),
    /**
     * One observation per judged navigation prompt with separated guidance (EV-209): attenuation
     * of the captured music while guidance was audible, against the second before the prompt;
     * 0 is none or louder, 600 is silenced. Prompts over music quieter than -50 dBFS are not
     * judged. This is Android's own ducking as captured, not the receiver's.
     */
    AUDIO_GUIDANCE_DUCKING(MetricUnit.CENTIBELS, Stage.AUDIO),
}

enum class Stage { TRANSPORT, ENCODER, INPUT, PROCESS, APP, RESOURCE, AUDIO }

enum class SummaryStatus { MEASURED, UNAVAILABLE }

/** Typed reasons. Zero is a measured value only; "not measured" is always one of these. */
enum class UnavailableReason {
    NOT_SUPPORTED,
    PERMISSION_DENIED,
    NOT_OBSERVED,
    INSUFFICIENT_SAMPLES,
    OVER_CAPACITY,
}

/** Why a window ended. A replaced session reports its partial window instead of dropping it. */
enum class WindowEnd { ELAPSED, SESSION_CLOSED, SESSION_REPLACED }

/**
 * One aggregated window for one metric and slot. Percentile fields are null when status of that
 * statistic is unavailable; [p50Unavailable] and [p95Unavailable] then give the reason.
 */
data class MetricSummary(
    val schemaVersion: Int,
    val scenario: Scenario,
    val sessionOrdinal: Int,
    val slot: Int?,
    val metric: Metric,
    val status: SummaryStatus,
    val unavailable: UnavailableReason?,
    val windowStartNs: Long?,
    val windowEndNs: Long?,
    val windowEnd: WindowEnd,
    val count: Long,
    val rejectedOutOfOrder: Long,
    val rejectedNegative: Long,
    val retainedSamples: Int,
    val sum: Long?,
    val min: Long?,
    val max: Long?,
    val p50: Long?,
    val p50Unavailable: UnavailableReason?,
    val p95: Long?,
    val p95Unavailable: UnavailableReason?,
)
