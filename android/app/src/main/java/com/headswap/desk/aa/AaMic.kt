package com.headswap.desk.aa

import java.util.Locale

import java.util.ArrayDeque

/** Audio source for AA microphone. */
enum class MicMode(val key: String, val label: String) {
    /** Head unit microphone only (record request through CarLife); keep waiting if no data. */
    CAR("car", "car"),

    /** Phone microphone only. */
    PHONE("phone", "phone"),

    /** Head unit first; use phone microphone if no data within HU_TIMEOUT_MS. */
    AUTO("auto", "auto");

    companion object {
        fun parse(key: String?): MicMode = values().firstOrNull { it.key == key } ?: AUTO
    }
}

/** AA microphone format (MicCaptureFormat in headunit-revived): PCM 16 kHz, 16-bit mono, 2048 samples per frame. */
object AaMicFormat {
    const val SAMPLE_RATE = 16000
    const val BITS = 16
    const val CHANNELS = 1
    const val BYTES_PER_SEC = SAMPLE_RATE * 2
    const val CHUNK_FRAMES = 2048
    const val CHUNK_BYTES = CHUNK_FRAMES * 2

    /** Duration of n PCM bytes in microseconds. */
    fun usForBytes(n: Int): Long = n * 1_000_000L / BYTES_PER_SEC

    /** MEDIA_DATA body on MIC channel: [timestamp u64 BE, us][PCM]. */
    fun dataPayload(tsUs: Long, pcm: ByteArray): ByteArray {
        val out = ByteArray(8 + pcm.size)
        for (i in 0 until 8) out[i] = (tsUs ushr (56 - 8 * i)).toByte()
        System.arraycopy(pcm, 0, out, 8, pcm.size)
        return out
    }
}

/** Phone requests head unit microphone (MicrophoneRequest). Implemented by bridge core. */
interface AaMicSink {
    /** True means accepted, PCM will use AaPeer.sendMicPcm. False means rejected (error sent to phone). */
    fun onMicOpen(): Boolean

    fun onMicClose(why: String)
}

/** Phone audio source (AudioRecord). */
interface PhoneMic {
    /** Start recording; sink receives PCM16 mono 16 kHz. False means startup failed (missing permission, etc.). */
    fun start(sink: (ByteArray) -> Unit): Boolean

    fun stop()
}

/**
 * Microphone stream to phone: split PCM into 4096-byte frames (2048 samples, exactly 128 ms, as required by the
 * Google guide and implemented by headunit-revived), maxUnacked window from MicrophoneRequest, Ack confirmations.
 *
 * Frame transmission is nonblocking: emit only enqueues the AAP message. Frames accumulate until activate()
 * (MicrophoneResponse must precede first DATA). A tail shorter than 4096 bytes is discarded on close
 * (no zero padding). Frames beyond the window wait up to maxPending in the queue, then OVERFLOW:
 * do not accumulate data for a stalled phone; caller closes the session.
 */
class AaMicUplink(
    private val emit: (sessionId: Int, tsUs: Long, pcm: ByteArray) -> Unit,
    private val maxPending: Int = MAX_PENDING_CHUNKS,
) {
    enum class Feed { OK, CLOSED, OVERFLOW }

    class Summary(val sessionId: Int, val bytesIn: Long, val chunksSent: Long, val chunksAcked: Long, val discardedBytes: Long) {
        override fun toString() =
            "session $sessionId: received ${bytesIn} bytes, frames sent $chunksSent, acknowledged $chunksAcked, discarded ${discardedBytes} bytes"
    }

    private class Chunk(val tsUs: Long, val pcm: ByteArray)

    private val lock = Any()
    private var open = false
    private var ready = false
    private var sid = 0
    private var window = 0
    private var inFlight = 0
    private val pending = ArrayDeque<Chunk>()
    private val partial = ByteArray(AaMicFormat.CHUNK_BYTES)
    private var fill = 0
    private var partialTs = 0L
    private var bytesIn = 0L
    private var sent = 0L
    private var acked = 0L
    private var discarded = 0L

    val isOpen: Boolean get() = synchronized(lock) { open }
    val sessionId: Int get() = synchronized(lock) { sid }

    fun open(sessionId: Int, window: Int) {
        require(window in 1..4096) { "maxUnacked $window outside 1..4096" }
        synchronized(lock) {
            check(!open) { "microphone session already open" }
            open = true
            ready = false
            sid = sessionId
            this.window = window
            inFlight = 0
            pending.clear()
            fill = 0
            bytesIn = 0
            sent = 0
            acked = 0
            discarded = 0
        }
    }

    /** MicrophoneResponse(success) enqueued: data may be sent. */
    fun activate() {
        synchronized(lock) {
            if (!open) return
            ready = true
            pump()
        }
    }

    /** pcm = PCM16 LE mono; capturedAtUs = first-byte capture time (us, phone clock). */
    fun feed(pcm: ByteArray, capturedAtUs: Long): Feed {
        synchronized(lock) {
            if (!open) return Feed.CLOSED
            bytesIn += pcm.size
            var i = 0
            while (i < pcm.size) {
                if (fill == 0) partialTs = capturedAtUs + AaMicFormat.usForBytes(i)
                val take = minOf(partial.size - fill, pcm.size - i)
                System.arraycopy(pcm, i, partial, fill, take)
                fill += take
                i += take
                if (fill == partial.size) {
                    fill = 0
                    if (pending.size >= maxPending) {
                        discarded += partial.size + (pcm.size - i)
                        return Feed.OVERFLOW
                    }
                    pending.addLast(Chunk(partialTs, partial.copyOf()))
                    pump()
                }
            }
            return Feed.OK
        }
    }

    /** Phone Ack: count of accepted messages in sessionId. False means wrong or excess ack. */
    fun ack(sessionId: Int, count: Int): Boolean {
        synchronized(lock) {
            if (!open || sessionId != sid || count <= 0 || count > inFlight) return false
            inFlight -= count
            acked += count
            pump()
            return true
        }
    }

    /** Close session; null if not open. Discard unsent data. */
    fun close(): Summary? {
        synchronized(lock) {
            if (!open) return null
            open = false
            ready = false
            discarded += fill + pending.sumOf { it.pcm.size.toLong() }
            pending.clear()
            fill = 0
            return Summary(sid, bytesIn, sent, acked, discarded)
        }
    }

    private fun pump() {
        while (open && ready && inFlight < window && pending.isNotEmpty()) {
            val c = pending.removeFirst()
            inFlight++
            sent++
            emit(sid, c.tsUs, c.pcm)
        }
    }

    companion object {
        /** Four 128 ms frames: stalled phone terminates session instead of increasing latency. */
        const val MAX_PENDING_CHUNKS = 4
    }
}

/** Cancelable delayed task (fallback timer). */
fun interface MicTimerHandle {
    fun cancel()
}

/**
 * AA microphone routing: audio provider and source.
 *  - AA open: CAR/AUTO request head unit recording (CarLife MIC_RECORD_RECOG_START), PHONE records on phone immediately;
 *  - head unit data (VR 0x58001) goes to AA; AUTO falls back to phone microphone after huTimeoutMs without data;
 *  - AA close or CarLife loss: stop recording on head unit (MIC_RECORD_END) or phone.
 * No Android dependencies: external operations supplied as lambdas. Log prefix: MIC.
 */
class AaMicRouter(
    private val log: (String, Boolean) -> Unit,
    private val mode: () -> MicMode,
    /** Live CarLife session exists (after START), head unit recording can be requested. */
    private val huLinkUp: () -> Boolean,
    /** Head unit recording request: true starts, false stops. False result means send failed. */
    private val huRecord: (start: Boolean) -> Boolean,
    private val phone: () -> PhoneMic?,
    /** PCM -> phone (AapSession.sendMicPcm). */
    private val toAa: (pcm: ByteArray, capturedAtUs: Long) -> Unit,
    private val schedule: (delayMs: Long, task: Runnable) -> MicTimerHandle,
    private val nowMs: () -> Long = { System.nanoTime() / 1_000_000 },
    private val nowUs: () -> Long = { System.nanoTime() / 1_000 },
    private val huTimeoutMs: Long = HU_TIMEOUT_MS,
    /** Baidu MD (ReceiveDataThread.FILTER_PAKCAGE_NUM) discards first 20 VR packets after recording starts. */
    private val huSkipPackets: Int = HU_SKIP_PACKETS,
    /**
     * DB-P08: the head unit's FEATURE_CONFIG says it does not support voice (VOICE_MIC=2 in Baidu
     * FeatureConfigManager). Head unit recording is then never requested, so the bridge does not
     * imply microphone transport the receiver has declined.
     */
    private val huVoiceUnsupported: () -> Boolean = { false },
    /**
     * DB-P08 owner decision (2026-12-12): VOICE_MIC=1 means the head unit asks for the phone
     * microphone. Auto mode then opens the phone microphone at once instead of waiting
     * HU_TIMEOUT_MS for head unit audio. Car mode keeps the user's explicit head unit choice.
     */
    private val huPrefersPhone: () -> Boolean = { false },
) {
    enum class State { IDLE, HU_WAIT, HU, PHONE }

    private val lock = Any()
    private var state = State.IDLE
    private var openMode = MicMode.AUTO
    private var gen = 0
    private var timer: MicTimerHandle? = null
    private var openedAt = 0L
    private var huReqAt = 0L
    private var huBytes = 0L
    private var huPackets = 0L
    private var huSkipped = 0
    private var huIgnoredLogged = false
    private var huLastLogAt = 0L
    private var huLastLogBytes = 0L
    private var phoneBytes = 0L
    private var phoneStarted = false
    private var fellBack = false
    private var huSilentLogged = false

    val current: State get() = synchronized(lock) { state }
    val bytesFromHu: Long get() = synchronized(lock) { huBytes }
    val bytesFromPhone: Long get() = synchronized(lock) { phoneBytes }

    /** Phone opened microphone. False means rejection (no CarLife in CAR mode or AudioRecord startup failed in PHONE). */
    fun open(): Boolean {
        synchronized(lock) {
            if (state != State.IDLE) {
                log("MIC open while already open (${state}): closing previous session", true)
                stopLocked("repeated open")
            }
            val m = mode()
            openMode = m
            gen++
            openedAt = nowMs()
            huBytes = 0
            huPackets = 0
            huSkipped = 0
            huIgnoredLogged = false
            huLastLogAt = 0
            huLastLogBytes = 0
            phoneBytes = 0
            phoneStarted = false
            fellBack = false
            huSilentLogged = false
            val link = huLinkUp()
            val declined = huVoiceUnsupported()
            log("MIC open from AA: mode=${m.label}, CarLife ${if (link) "alive" else "not ready"}" +
                if (declined) ", head unit advertises no voice support" else "", true)
            when (m) {
                MicMode.PHONE -> return startPhoneLocked("phone mode")
                MicMode.CAR -> {
                    if (!link) {
                        log("MIC rejected: car mode without CarLife session", true)
                        return false
                    }
                    if (declined) {
                        log("MIC rejected: car mode, head unit advertises no voice support (VOICE_MIC=2)", true)
                        return false
                    }
                    if (!requestHuLocked()) {
                        log("MIC rejected: head unit recording request not sent", true)
                        return false
                    }
                    return true
                }
                MicMode.AUTO -> {
                    if (!declined && huPrefersPhone()) return startPhoneLocked("auto: head unit asks for the phone microphone")
                    if (link && !declined && requestHuLocked()) return true
                    return startPhoneLocked(if (declined) "auto: head unit advertises no voice support"
                        else "auto: head unit unavailable")
                }
            }
        }
    }

    fun close(why: String) {
        synchronized(lock) {
            if (state == State.IDLE) return
            stopLocked(why)
        }
    }

    /** CarLife session closed (USB disconnected): head unit recording lost; AUTO switches to phone. */
    fun onCarlifeLost() {
        synchronized(lock) {
            if (state != State.HU_WAIT && state != State.HU) return
            log("MIC: CarLife closed during head unit recording (received $huBytes bytes)", true)
            timer?.cancel()
            timer = null
            if (openMode == MicMode.AUTO) {
                fellBack = true
                state = State.IDLE
                startPhoneLocked("head unit disconnected")
            }
        }
    }

    /** PCM from head unit (VR 0x58001, message body). */
    fun onHuData(pcm: ByteArray) {
        val captured: Long
        synchronized(lock) {
            when (state) {
                State.HU_WAIT -> {
                    state = State.HU
                    timer?.cancel()
                    timer = null
                    huLastLogAt = nowMs()
                    log("MIC: head unit sent first data: ${pcm.size} bytes ${nowMs() - huReqAt} ms after request", true)
                }
                State.HU -> {}
                else -> {
                    if (!huIgnoredLogged) {
                        huIgnoredLogged = true
                        log("MIC: ignoring head unit data (${pcm.size} bytes) in state $state", false)
                    }
                    return
                }
            }
            huPackets++
            if (huSkipped < huSkipPackets) {
                huSkipped++
                return
            }
            huBytes += pcm.size
            val t = nowMs()
            if (t - huLastLogAt >= 1000) {
                val dt = (t - huLastLogAt) / 1000.0
                log("MIC: from head unit ${huBytes} bytes (+%.0f bytes/s, expected ${AaMicFormat.BYTES_PER_SEC}), packets $huPackets, last ${pcm.size} bytes".format(Locale.ROOT, (huBytes - huLastLogBytes) / dt), true)
                huLastLogAt = t
                huLastLogBytes = huBytes
            }
            captured = nowUs() - AaMicFormat.usForBytes(pcm.size)
        }
        toAa(pcm, captured)
    }

    private fun onPhoneData(pcm: ByteArray) {
        val captured: Long
        synchronized(lock) {
            if (state != State.PHONE) return
            phoneBytes += pcm.size
            captured = nowUs() - AaMicFormat.usForBytes(pcm.size)
        }
        toAa(pcm, captured)
    }

    private fun requestHuLocked(): Boolean {
        if (!huRecord(true)) return false
        state = State.HU_WAIT
        huReqAt = nowMs()
        val g = gen
        log("MIC: requested head unit recording (MIC_RECORD_RECOG_START), waiting ${huTimeoutMs} ms for data", true)
        timer = schedule(huTimeoutMs, Runnable { onHuTimeout(g) })
        return true
    }

    private fun onHuTimeout(g: Int) {
        synchronized(lock) {
            if (g != gen || state != State.HU_WAIT) return
            if (openMode == MicMode.AUTO) {
                log("MIC: no head unit data for ${huTimeoutMs} ms (0 bytes, $huPackets packets): fallback to phone microphone", true)
                huRecord(false)
                fellBack = true
                state = State.IDLE
                startPhoneLocked("fallback: no head unit data")
            } else if (!huSilentLogged) {
                huSilentLogged = true
                log("MIC: no head unit data for ${huTimeoutMs} ms, car mode: fallback disabled, keep waiting", true)
            }
        }
    }

    private fun startPhoneLocked(reason: String): Boolean {
        val p = phone()
        if (p == null) {
            log("MIC: phone microphone unavailable ($reason)", true)
            return false
        }
        state = State.PHONE
        phoneStarted = true
        val ok = try {
            p.start { onPhoneData(it) }
        } catch (e: Exception) {
            log("MIC: phone microphone failed to start: ${e.javaClass.simpleName}: ${e.message}", true)
            false
        }
        if (!ok) {
            state = State.IDLE
            phoneStarted = false
            log("MIC: phone microphone failed to start ($reason)", true)
            return false
        }
        log("MIC: source = phone microphone ($reason)", true)
        return true
    }

    private fun stopLocked(why: String) {
        val was = state
        timer?.cancel()
        timer = null
        gen++
        if (was == State.HU_WAIT || was == State.HU) {
            log("MIC: stopping head unit recording (MIC_RECORD_END)", true)
            huRecord(false)
        }
        if (phoneStarted) {
            try {
                phone()?.stop()
            } catch (_: Exception) {
            }
            phoneStarted = false
        }
        state = State.IDLE
        log(
            "MIC close ($why): was $was, from head unit ${huBytes} bytes ($huPackets packets), from phone ${phoneBytes} bytes, " +
                "duration ${nowMs() - openedAt} ms${if (fellBack) ", fallback occurred" else ""}", true
        )
    }

    companion object {
        const val HU_TIMEOUT_MS = 2000L

        /**
         * Baidu FeatureConfigManager micStatus: 0 head unit microphone (default), 1 phone microphone, 2 no voice support.
         * Owner decision (2026-12-12): this reference governs; the plan's "VOICE_MIC=0" names the no-voice case,
         * which is 2 on the wire. 0 keeps the head unit microphone.
         */
        const val VOICE_MIC_UNSUPPORTED = 2
        const val VOICE_MIC_PHONE = 1

        fun huPrefersPhone(voiceMic: Int?): Boolean = voiceMic == VOICE_MIC_PHONE

        /** Only the explicit "no voice support" value declines; an absent key or other values keep the mode's behaviour. */
        fun huVoiceUnsupported(voiceMic: Int?): Boolean = voiceMic == VOICE_MIC_UNSUPPORTED

        /** 0: do not discard head unit packets. Baidu uses 20, but Honda head unit packet size is unknown (at 4096 bytes this is 2.5 s of speech). */
        const val HU_SKIP_PACKETS = 0
    }
}
