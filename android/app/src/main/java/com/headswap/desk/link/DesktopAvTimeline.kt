package com.headswap.desk.link

/**
 * DB-P06: stage times of one desktop frame written within its age budget, in microseconds on the
 * capture clock. [encodedUs]: capture to the encoded frame reaching the timeline (composition and
 * encoding together); [queuedUs]: to the start of its first write; [writeUs]: to the end of its
 * last fragment's write. [ageUs] is their sum, capture to the end of the write.
 */
data class FrameTiming(val encodedUs: Long, val queuedUs: Long, val writeUs: Long) {
    init { require(encodedUs >= 0 && queuedUs >= 0 && writeUs >= 0) { "stage" } }
    val ageUs: Long get() = encodedUs + queuedUs + writeUs
}

/** One access unit can span multiple writes. Once it begins, finish every fragment. */
interface VideoWrite {
    fun begin(): Boolean
    fun written()
}

/**
 * One MONOTONIC capture timeline per projection. Learn the actual capture-to-wire time of a
 * whole video frame, not the (second-resolution) CarLife header or the encoder queue size.
 * All callbacks only enqueue into the transport; no I/O or bridge callbacks under this lock.
 */
internal class DesktopAvTimeline(private val nowUs: () -> Long,
                                 private val adjustmentMs: () -> Int = { 0 },
                                 /**
                                  * DB-P06: the judgement of each video frame, called outside this lock: its
                                  * [FrameTiming] for a frame written within budget, or null for a frame retired as
                                  * stale (too old, or behind a broken reference chain). Frames discarded by a
                                  * reset are not judged.
                                  */
                                 private val observe: (FrameTiming?) -> Unit = {},
                                 /**
                                  * DB-P08: each PCM packet's outcome, called outside this lock: its capture to
                                  * hand-off age in microseconds when handed to the transport, or null when it was
                                  * skipped or dropped as stale or over budget. Packets cleared by a reset or a
                                  * receiver calibration change are not judged.
                                  */
                                 private val observeAudio: (ageUs: Long?) -> Unit = {},
                                 private val emit: (Int, ByteArray, Long) -> Unit) {
    private data class Pcm(val pts: Long, val chan: Int, val bytes: ByteArray)
    private val audio = ArrayDeque<Pcm>()
    private var audioBytes = 0
    private var epoch = 0L
    private var seq = 0L
    private var retired = 0L
    private var lastPicture: Long? = null
    private var decoding = false
    private var needKey = false
    private var projecting = false
    private var closed = false
    private var period = 33_334L
    private var trim = 0L
    private var lag = 0L
    private var expiredVideo = 0L
    /** PCM outcomes gathered under the lock and reported by [reportAudio] after it; -1 marks stale. */
    private val audioOutcomes = ArrayList<Long>()
    private var skippedAudio = 0L
    // Allow ordinary codec/transport latency plus jitter. A fixed cutoff measured from
    // capture would repeatedly break a healthy reference chain on slower encoders.
    private val videoBudget get() = (maxOf(AUDIO_SLACK, 2 * period) + lag).coerceAtMost(MAX_FRAME_AGE)
    // A reference frame can establish a new baseline after a mode change or a stall.
    // Comparing it only to the *old* latency can reject every recovery frame forever.
    private fun admissionBudget(key: Boolean) = if (key) MAX_FRAME_AGE else videoBudget

    @Synchronized fun reset(active: Boolean) {
        epoch++; seq = 0; retired = 0; lastPicture = null; decoding = false; needKey = false
        projecting = active; lag = 0; clearAudio()
    }
    @Synchronized fun close() { closed = true; reset(false) }
    @Synchronized fun clearAudio() { audio.clear(); audioBytes = 0 }

    fun frame(pts: Long, key: Boolean, fps: Int): VideoWrite? {
        var stale = false
        val write = synchronized(this) { admit(pts, key, fps) { stale = true } }
        if (stale) observe(null)
        return write
    }

    private fun admit(pts: Long, key: Boolean, fps: Int, rejected: () -> Unit): VideoWrite? {
        if (closed || !projecting) return null
        period = 1_000_000L / fps.coerceIn(1, 60)
        val handedUs = nowUs()
        val age = handedUs - pts
        if (age > admissionBudget(key) || (needKey && !key)) { needKey = true; expiredVideo++; rejected(); return null }
        val generation = epoch
        val number = ++seq
        if (key) needKey = false
        return object : VideoWrite {
            private var accepted: Boolean? = null
            private var beganUs = 0L
            override fun begin(): Boolean {
                var stale = false
                val ok = synchronized(this@DesktopAvTimeline) {
                    accepted?.let { return@synchronized it }
                    if (generation != epoch || closed) false else {
                        val now = nowUs()
                        beganUs = now
                        val valid = now - pts <= admissionBudget(key) && (key || decoding)
                        if (!valid) { decoding = false; needKey = true; retired = number; expiredVideo++; stale = true }
                        else if (key) { decoding = true; needKey = false }
                        valid
                    }.also { accepted = it }
                }
                if (stale) observe(null)
                return ok
            }
            override fun written() {
                var judged = false
                var timing: FrameTiming? = null
                synchronized(this@DesktopAvTimeline) {
                    if (generation == epoch && !closed && accepted == true) {
                        retired = number
                        val now = nowUs()
                        // A blocked, already-started write cannot be cancelled. Do not use a multi-
                        // second outlier as a new playback delay; recover at a fresh reference frame.
                        if (now - pts > admissionBudget(key)) {
                            decoding = false; needKey = true; expiredVideo++; judged = true
                        } else {
                            val sample = (now - pts).coerceAtLeast(0)
                            lag = if (lastPicture == null || sample > lag) sample else (7 * lag + sample) / 8
                            lastPicture = pts
                            // Monotonic points, each clamped to the one before, so the stages sum to the age.
                            val encoded = handedUs.coerceIn(pts, maxOf(pts, now))
                            val began = beganUs.coerceIn(encoded, maxOf(encoded, now))
                            timing = FrameTiming(encoded - pts, began - encoded, maxOf(began, now) - began)
                            judged = true
                        }
                        flush(now)
                    }
                }
                if (judged) observe(timing)
                reportAudio() // A completed write can release held PCM.
            }
        }
    }

    fun pcm(channel: Int, inner: ByteArray, pts: Long): Boolean {
        val accepted = synchronized(this) { offerPcm(channel, inner, pts) }
        reportAudio()
        return accepted
    }

    private fun reportAudio() {
        val outcomes = synchronized(this) {
            if (audioOutcomes.isEmpty()) return
            audioOutcomes.toLongArray().also { audioOutcomes.clear() }
        }
        for (age in outcomes) observeAudio(age.takeIf { it >= 0 })
    }

    private fun offerPcm(channel: Int, inner: ByteArray, pts: Long): Boolean {
        if (closed) return false
        val now = nowUs()
        val correction = adjustmentMs().coerceIn(0, ReceiverAudioCalibration.MAX_MS) * 1000L
        if (correction != trim) { clearAudio(); trim = correction }
        val budgetBytes = MAX_BYTES + trim * 224 / 1000 // 48 kHz stereo 16-bit, plus packet headers
        val budgetCount = MAX_PACKETS + trim / 500
        if (now - pts >= AUDIO_SLACK + lag + trim || inner.size > budgetBytes) {
            skippedAudio++; audioOutcomes += STALE; return false
        }
        while (audio.isNotEmpty() && (audioBytes + inner.size > budgetBytes || audio.size >= budgetCount)) drop()
        audio.addLast(Pcm(pts, channel, inner)); audioBytes += inner.size
        flush(now)
        return true
    }

    private fun drop() { audioBytes -= audio.removeFirst().bytes.size; skippedAudio++; audioOutcomes += STALE }
    private fun flush(now: Long) {
        while (audio.isNotEmpty()) {
            val first = audio.first()
            val remaining = first.pts + lag + trim + AUDIO_SLACK - now
            if (remaining <= 0) { drop(); continue }
            // If an actual video write is behind or the reference chain broke, do not let an
            // independent audio socket run ahead. A still image with no outstanding writes
            // continues music at its ordinary cadence, as does AUDIO-only / VIDEO_PAUSE.
            if (projecting && lastPicture == null) break
            if (projecting && (seq > retired || needKey || !decoding && seq > 0) &&
                first.pts > (lastPicture?.plus(period) ?: Long.MIN_VALUE)) break
            if (first.pts + lag + trim > now) break
            audio.removeFirst(); audioBytes -= first.bytes.size
            audioOutcomes += (now - first.pts).coerceAtLeast(0)
            emit(first.chan, first.bytes, (remaining + 999) / 1000)
        }
    }
    @Synchronized fun diagnostics() = "captureToWireMs=${lag / 1000} receiverTrimMs=${trim / 1000} staleVideo=$expiredVideo stalePcm=$skippedAudio pendingPcmBytes=$audioBytes"
    companion object {
        private const val MAX_FRAME_AGE = 500_000L
        private const val AUDIO_SLACK = 150_000L
        private const val MAX_BYTES = 128 * 1024
        private const val MAX_PACKETS = 96
        private const val STALE = -1L
    }
}
