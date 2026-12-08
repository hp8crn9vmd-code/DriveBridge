package com.headswap.desk.aa

import com.headswap.desk.AnnexB
import com.headswap.desk.Hex
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

/** What the bridge requires from the CarLife side (implemented by CarLifeSession). */
interface CarlifeLink {
    /** One CarLife video message (0x20001, Annex-B). false = rejected (queue full, session closed). */
    fun sendVideo(payload: ByteArray): Boolean

    /**
     * First IDR from AA replaces the placeholder: send and disable placeholder frames atomically. Otherwise a placeholder P-frame
     * passing between sendVideo and hidePlaceholder overlays the AA IDR, and HU displays stripes until next IDR.
     * The placeholder must still be stopped through hidePlaceholder.
     */
    fun sendVideoTakeover(payload: ByteArray): Boolean = sendVideo(payload)
    fun sendVideoAt(payload: ByteArray, presentationUs: Long?): Boolean = sendVideo(payload)
    fun sendVideoTakeoverAt(payload: ByteArray, presentationUs: Long?): Boolean = sendVideoTakeover(payload)

    /** Wireless connection (six TCP sockets), rather than USB / tcp-debug. */
    val isAir: Boolean get() = false

    /** Current placeholder frame (null = absent): transcoding begins its transition to AA image from it. */
    fun placeholderSnapshot(): android.graphics.Bitmap? = null

    /** Display text placeholder on HU (encoded by VideoSource); may call before CarLife START, which retains it. */
    fun showPlaceholder(text: String)

    /** Stop placeholder: subsequent video comes from AA (sendVideo). */
    fun hidePlaceholder()

    /** CarLife audio message: channel 3 MEDIA / 4 TTS, type (INIT/DATA/STOP), body. false = dropped. */
    fun sendAudio(channel: Int, type: Int, payload: ByteArray): Boolean

    /** Monotonic capture PTS, used by native desktop PCM. Legacy sinks retain their protocol behavior. */
    fun sendAudioAt(channel: Int, type: Int, payload: ByteArray, capturedAtUs: Long): Boolean =
        sendAudio(channel, type, payload)

    /** MODULE_STATUS for one CarLife module (CarlifeAudio.MODULE_NAVI / MODULE_MUSIC / ...), as Baidu ModuleStatusManage. false = not sent. */
    fun sendModuleStatus(module: Int, status: Int): Boolean

    /** Create and start transcoder (AA H.264 -> decoder -> encoder). null = MediaCodec failed to start, use passthrough. */
    fun createTranscoder(out: TranscodeOutput): VideoTranscoder? = null

    /** Native desktop surface -> GL pacing -> the same CarLife encoder, without an input decoder. */
    fun createSurfaceEncoder(out: TranscodeOutput): VideoTranscoder? = null

    /**
     * Ask HU to start (true) / finish (false) microphone recording, as Baidu MD (VrManager): CMD
     * MIC_RECORD_RECOG_START / MIC_RECORD_END (+ MODULE_STATUS VR). Data arrives at AaBridgeCore.onCarlifeMicData.
     * false = message not sent (session closed).
     */
    fun requestMicRecord(start: Boolean): Boolean = false

    /** Encoder keyframe (size in bytes) sent to CarLife; called only for HUs with IDR size limit (VW ID, h196; Mobis CCNC, h242). */
    fun onEncodedKeyFrame(size: Int) {}

    /** Video queue state (drain, backlog, length) for bridge statistics; null = unavailable. */
    fun videoStats(): LinkVideoStats? = null

    /** CMD MEDIA_INFO (0x10035); implementation transcodes artwork (PNG from AA) without delaying caller. false = not sent. */
    fun sendMediaInfo(info: CarlifeMediaInfo): Boolean = false

    /** CMD MEDIA_PROGRESS_BAR (0x10036). */
    fun sendMediaProgress(progressBar: Int): Boolean = false

    /** CMD NAVI_NEXT_TURN_INFO (0x10030); field 6 (icon / time) according to implementation setting. */
    fun sendNaviTurn(info: NaviTurnInfo): Boolean = false

    /** CMD GO_TO_DESKTOP (0x10021): HU goes to its own desktop (Exit tile in AA). */
    fun goToDesktop() {}

    /** Drop MEDIA_DATA not yet written from transport queue (retain INIT/PAUSE/STOP, video, TTS and commands); return dropped count. */
    fun dropQueuedMedia(): Int = 0
}

/** Reference to dead CarLife session (USB disconnected): drops everything. */
private object NoLink : CarlifeLink {
    override fun sendVideo(payload: ByteArray) = false
    override fun showPlaceholder(text: String) {}
    override fun hidePlaceholder() {}
    override fun sendAudio(channel: Int, type: Int, payload: ByteArray) = false
    override fun sendModuleStatus(module: Int, status: Int) = false
    override fun goToDesktop() {}
}

/** Phone call: IDLE = none, RINGING = incoming call ringing, ACTIVE = conversation (AudioManager MODE_IN_CALL). */
enum class PhoneCall { IDLE, RINGING, ACTIVE }

/**
 * AA -> CarLife bridge logic without Android or sockets: receive video from AA as AaVideoSink, first-message rules
 * for CarLife (SPS+PPS+IDR together), placeholder/AA switching, touch mapping and keyframe requests.
 */
class AaBridgeCore(
    private val log: (String, Boolean) -> Unit,
    private val clockMs: () -> Long = { System.nanoTime() / 1_000_000 },
    private val clockUs: () -> Long = { System.nanoTime() / 1_000 },
    micSchedule: ((Long, Runnable) -> MicTimerHandle)? = null,
    audioSchedule: ((Long, Runnable) -> MicTimerHandle)? = null,
    private val connectingText: String = TEXT_CONNECTING,
    private val waitingText: String = TEXT_WAIT_FRAME,
    private val disconnectedText: String = TEXT_AA_LOST,
) : AaVideoSink, AaAudioSink, AaMicSink, AaMetaSink, TranscodeOutput, RefPictureSink {
    enum class Source { PLACEHOLDER, AA }

    @Volatile var peer: AaPeer? = null
        set(v) {
            synchronized(touchLock) {
                field = v
                fingers.clear()
            }
            v?.sendNightMode(huTheme == THEME_DARK)
        }
    @Volatile private var link: CarlifeLink = NoLink

    /** Last CHANGE_MD_THEME from HU (0 light, 1 dark, 2 auto); initially light. */
    @Volatile var huTheme: Int = THEME_LIGHT
        private set

    @Volatile private var carlifeStarted = false
    private var aaConfig: ByteArray? = null
    private var aaVideoSeen = false
    private var gotIdr = false
    private var active = Source.PLACEHOLDER
    private var placeholderText = connectingText
    private var waitSince = 0L
    private var lastKeyframeRequest = NEVER
    private var lastIdrSentMs = NEVER              // Last passthrough IDR sent to CarLife (h295)
    private var h295TouchAt = NEVER                // Touch requested keyframe cycle; NEVER = not awaiting post-touch IDR
    private var h295LastTrigger = NEVER
    private var h295LastTouchAt = NEVER            // Last HU touch of any action

    var dropped = 0L
        private set
    var sent = 0L
        private set
    var idrSent = 0L
        private set
    var keyframeRequests = 0
        private set
    private var dropLogged = 0L
    private var touchDown = false

    // --- Video: transcoding (app default) or passthrough ---
    /** Bridge video mode: true = AA -> decoder -> encoder (repeat static frames), false = unchanged H.264. */
    @Volatile var transcodeEnabled = false

    /**
     * Video resolution captured once at host creation (including passthrough): used to build AA (SDR),
     * also used by CarLife session (INIT_DONE, encoder) and touch mapping. Prefs are not read here.
     */
    @Volatile var videoMode: VideoGeometry = VideoMode.DEFAULT

    /** Manual AA UI DPI captured with videoMode (AaDensity.AUTO = mode density). SDR only, does not affect crop or touch. */
    @Volatile var densityOverride: Int = AaDensity.AUTO

    /** Desktop sources handle CarLife HOME themselves; AA leaves that key to the head unit. */
    @Volatile var mapHomeKey: Boolean = false

    /** Desktop input accepts explicit CANCEL and releases contacts when CarLife disconnects. */
    @Volatile var desktopInputEnabled: Boolean = false

    /** Desktop source bitrate exceeds CarLife's limit, so encoder failure must never bypass it. */
    @Volatile var desktopVideoError: String? = null
        private set

    @Volatile var desktopSurfaceEnabled: Boolean = false
        private set
    private var desktopSurfaceListener: DesktopSurfaceListener? = null
    private var desktopSurfaceExecutor: ExecutorService? = null
    private var desktopSurfaceSequence = 0L
    private var desktopSurfaceGeneration = 0L
    private var desktopSurfaceReady = false
    private var desktopSurfaceFirstFrame = false
    private var desktopSurfaceCsdVerified = false
    private var desktopSurfaceCreating = false
    private var desktopSurfaceStopped = false
    private var desktopSurfaceStopComplete = false
    private val desktopSurfaceStopCallbacks = ArrayList<() -> Unit>()
    private data class RetiredSurfaceEncoder(val encoder: VideoTranscoder, val listener: DesktopSurfaceListener?)
    private val retiredSurfaceEncoders = LinkedHashMap<Long, RetiredSurfaceEncoder>()
    private val closedSurfaceProducers = HashSet<Long>()

    /** Register before CarLife START. The source receives a new lease after every USB reconnect. */
    @Synchronized
    fun enableDesktopSurface(listener: DesktopSurfaceListener) {
        check(!desktopSurfaceStopped) { "Desktop surface source was already stopped" }
        check(desktopSurfaceListener == null || desktopSurfaceListener === listener) { "Desktop surface source is already registered" }
        check(transcoder == null || desktopSurfaceEnabled) { "Compressed source encoder is already active" }
        desktopSurfaceListener = listener
        desktopSurfaceEnabled = true
        desktopInputEnabled = true
        transcodeEnabled = true
        if (carlifeStarted) startTranscoder()
    }

    /** Call only after the source has created and verified its own native desktop display. */
    @Synchronized
    fun desktopSurfaceReady(generation: Long): Boolean {
        if (!desktopSurfaceEnabled || desktopSurfaceStopped || generation != desktopSurfaceGeneration ||
            generation == 0L || transcoder == null || !carlifeStarted || desktopVideoError != null) return false
        desktopSurfaceReady = true
        aaVideoSeen = true
        gotIdr = true // No compressed source IDR exists in this mode.
        outputEnabled = !carlifePaused
        outGotIdr = false
        waitSince = 0L
        transcoder?.requestSyncFrame()
        return true
    }

    @Synchronized
    fun desktopSurfaceFailed(generation: Long, message: String) {
        if (generation != 0L && generation == desktopSurfaceGeneration && !desktopSurfaceStopped) stopDesktopVideo(message)
    }

    /** Callback runs after source closure and encoder disposal, outside the bridge monitor. */
    @Synchronized
    fun stopDesktopSurface(onDone: () -> Unit) {
        if (desktopSurfaceStopComplete) {
            Thread(onDone, "dex-surface-stopped").start()
            return
        }
        desktopSurfaceStopCallbacks.add(onDone)
        if (desktopSurfaceStopped) return
        desktopSurfaceStopped = true
        stopTranscoderAsync()
        desktopSurfaceWorker().execute { finishDesktopSurfaceStop() }
    }

    /** Keep the current CarLife handshake, but never reuse a producer/encoder generation.
     * The owner may call this only after its source stop callback has completed. */
    @Synchronized
    fun rearmDesktopSurfaceAfterStop(): Boolean {
        if (!desktopSurfaceEnabled || !desktopSurfaceStopped || !desktopSurfaceStopComplete ||
            desktopSurfaceCreating || transcoder != null || desktopSurfaceGeneration != 0L ||
            retiredSurfaceEncoders.isNotEmpty() || desktopSurfaceStopCallbacks.isNotEmpty() || link === NoLink) return false
        desktopSurfaceEnabled = false
        desktopSurfaceStopped = false
        desktopSurfaceStopComplete = false
        desktopSurfaceListener = null
        desktopSurfaceExecutor = null
        desktopVideoError = null
        closedSurfaceProducers.clear()
        // desktopSurfaceSequence deliberately survives: old codec/death callbacks stay stale.
        return true
    }

    /** Proof from the producer's Binder death recipient. Safe before, during, or after a failed close. */
    @Synchronized
    fun desktopSurfaceProducerClosed(generation: Long) {
        if (generation <= 0L || generation > desktopSurfaceSequence || desktopSurfaceStopComplete) return
        closedSurfaceProducers.add(generation)
        if (generation in retiredSurfaceEncoders) {
            desktopSurfaceWorker().execute { disposeRetiredSurfaceEncoder(generation) }
        }
    }

    /** Lifecycle-worker only. A failed source close never authorizes releasing its consumer surface. */
    private fun disposeRetiredSurfaceEncoder(generation: Long) {
        val retired = synchronized(this) {
            if (generation in closedSurfaceProducers) retiredSurfaceEncoders[generation] else null
        } ?: return
        try { retired.encoder.stop() } finally {
            synchronized(this) { retiredSurfaceEncoders.remove(generation); closedSurfaceProducers.remove(generation) }
            finishDesktopSurfaceStop()
        }
    }

    private fun finishDesktopSurfaceStop() {
        val (callbacks, worker) = synchronized(this) {
            if (!desktopSurfaceStopped || desktopSurfaceStopComplete || retiredSurfaceEncoders.isNotEmpty() || desktopSurfaceCreating) return
            desktopSurfaceStopComplete = true
            desktopSurfaceStopCallbacks.toList().also { desktopSurfaceStopCallbacks.clear() } to desktopSurfaceExecutor
        }
        // Capture/retire the old worker before callbacks can rearm the same live CarLife link.
        worker?.shutdown()
        callbacks.forEach { runCatching { it() } }
    }

    private fun desktopSurfaceWorker(): ExecutorService {
        return desktopSurfaceExecutor ?: Executors.newSingleThreadExecutor { task ->
            Thread(task, "dex-surface-lifecycle").also { it.isDaemon = true }
        }.also { desktopSurfaceExecutor = it }
    }

    /** SDR sent with margins entirely on right and bottom (h529, ui_config): SPS crop cuts only right and bottom. Captured with videoMode. */
    @Volatile var marginsAtBottom = false

    /**
     * Local IDR in passthrough ([IdrSplice]): every specified ms HU receives a keyframe from the AA image decoded on phone,
     * without transcoding or VideoFocus cycle. 0 = off. BridgeService sets it on CarLife session startup.
     */
    @Volatile var spliceMs = 0L

    /**
     * Number of AA frames before local IDR image not sent to HU during motion: IDR replaces drop + 1 AA frames,
     * shortening constant-rate HU display queue by drop frames. P-frame after IDR references only its image.
     * Tests only: 0 = IDR replaces one AA frame without dropping.
     */
    internal var spliceDrop = 1

    /** Reference-picture decoder for local IDR (MediaCodec, set by BridgeService); null = no insertion. */
    @Volatile var refDecoderFactory: ((RefPictureSink) -> RefPictureDecoder?)? = null
    private var transcoder: VideoTranscoder? = null
    private var encCsd: ByteArray? = null
    private var outGotIdr = false
    private val idrThrottle = IdrThrottle()            // IDR requests when CarLife queue overflows
    private var overflowIdrRequests = 0L
    private var lastStatsIdrRequests = 0L
    private var outputEnabled = false
    private var lastAaFrameAt = 0L
    private var lastStatsAt = 0L
    private var lastStatsSent = 0L
    private var lastStatsAaFrames = 0L
    private var aaFrames = 0L
    private var encDropped = 0L
    val isTranscoding: Boolean @Synchronized get() = transcoder != null

    // --- AA audio -> CarLife ---
    /** USB audio UI switch. */
    @Volatile var usbAudioEnabled = true

    /** Whether to wait for HU FEATURE_CONFIG before connecting to AA (to decide which audio sinks to advertise). */
    @Volatile var expectFeatureConfig = false
    @Volatile var featureConfigSeen = false
    @Volatile private var btAudio = false
    @Volatile var huDesayG6S = false           // Desay G6S HU (Mazda CX-5): NAVI=1 mutes factory radio; do not send route NAVI
        private set
    @Volatile var huHonda = false              // Honda (STATISTIC_INFO channel 2077xxxx/2083xxxx, empty HU_INFO): cluster roadName limited by bytes and cells
        private set
    private var naviRaisedAt = NEVER          // Honda: last MODULE_STATUS NAVI=1 sent
    private var naviShownSinceRaise = false   // Honda: SHOW already sent after last NAVI=1 (cluster consumed 0->1 transition)
    @Volatile var huVwBt1420 = false           // VW BT 1420 (Pavel, channel 20082138): wireless CarLife breaks after ~1 min without PAUSE heartbeat
    @Volatile var huVwCns2Delphi = false       // VW CNS2 Delphi 20082114 (h425): AA speech silent in TTS during voice session; send via VR
    @Volatile var huIdleVideoHeartbeat = false // 20082114 (h425), Skoda CNS3 21290002 (h625): 5–6 s without video breaks USB even outside PAUSE
    private var vrReply = false                // Assistant reply stream open on VR channel (VR_INIT sent)
    @Volatile var huVw20082120 = false        // VW (STATISTIC_INFO channel 20082120 h93, 20082122 h222): USB breaks after 3.7–5.6 s PAUSE without heartbeat
        private set
    @Volatile var huVw20082138 = false         // VW ID (channel 20082138 except "VW BT 1420"; ID.6 Crozz: 20082128 + "VW BT 9491"; ID. UNYX preset): IDR > ~600 KiB breaks USB with EIO
        private set
    @Volatile var huHyundaiCn7 = false         // Hyundai CN7 HU (product wp_cn7cpe_cn, h218): Auto music at 32 kHz with 48→32 resampling
        private set
    @Volatile var huPioneerRm56 = false        // Pioneer RM56E8B HU (Dongfeng DF6, h277): 4–5 Mbps breaks USB with EIO in 25–30 s; survives at ~1 Mbps and fps ≤ 15
        private set
    @Volatile var huHonda20772121 = false      // Honda Civic 11 (channel 20772121, h295): HU silently resets decoder after camera/menu, passthrough awaits IDR
        private set
    @Volatile var huMazda20622111 = false      // China Mazda Connect 2 (channel 20622111, h238/h359): VIDEO_DATA > ~16 KiB stalls USB reads
        private set
    @Volatile var huMobisNx4c = false          // Hyundai Tucson NX4 (Mobis CCNC, channel 20022188, h242): Baidu behavior (AOA writes, keepalive, MIC, 20 fps encoder)
        private set
    @Volatile var musicRateProvider: () -> MusicRate = { MusicRate.DEFAULT }
    private var resampler: MusicResampler? = null    // null at 48000: PCM passes unchanged
    private var mediaRateLogged = MEDIA_RATE
    @Volatile var mediaChunkProvider: () -> MediaChunk = { MediaChunk.DEFAULT }
    private var mediaChunkLogged = CarlifeAudio.MAX_CHUNK
    @Volatile var voiceChunkProvider: () -> VoiceChunk = { VoiceChunk.DEFAULT }
    private var voiceChunkLogged = CarlifeAudio.MAX_CHUNK
    @Volatile var ttsPrerollProvider: () -> TtsPreroll = { TtsPreroll.DEFAULT }
    private val audioInited = HashMap<Int, Boolean>()
    private val audioLogged = HashMap<Int, Long>()

    /** Music equalizer (CarLife MEDIA only); read settings each buffer, change live from UI. */
    private val equalizer = Equalizer(48000, 2)
    var eqProvider: () -> EqSettings = { EqLive.settings }
    private var eqLogged: EqSettings? = null
    var audioBytes = 0L
        private set
    var audioDropped = 0L
        private set

    // Audio sequencing as Baidu MD: NAVI before TTS, release MEDIA with PAUSE, delayed TTS_STOP.
    private val audioTimer: ScheduledExecutorService by lazy {
        Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "aa-audio-timer").also { it.isDaemon = true } }
    }
    private val audioSched: (Long, Runnable) -> MicTimerHandle = audioSchedule ?: { delayMs, task ->
        val f = audioTimer.schedule(task, delayMs, TimeUnit.MILLISECONDS)
        MicTimerHandle { f.cancel(false) }
    }

    /** One-shot cancellable timer; task runs under core lock, canceled tasks (even queued) do not execute. */
    private inner class AudioTimer {
        private var gen = 0
        private var handle: MicTimerHandle? = null
        val pending: Boolean get() = handle != null

        fun start(delayMs: Long, task: () -> Unit) {
            cancel()
            val g = gen
            handle = audioSched(delayMs, Runnable {
                synchronized(this@AaBridgeCore) {
                    if (g == gen && handle != null) {
                        handle = null
                        task()
                    }
                }
            })
        }

        fun cancel(): Boolean {
            val h = handle ?: return false
            handle = null
            gen++
            h.cancel()
            return true
        }
    }

    private val ttsStopTimer = AudioTimer()

    /** h425: Delphi swallows TTS_INIT in same millisecond as NAVI=1; buffer speech, send INIT after [TTS_INIT_AFTER_NAVI_MS]. */
    private val ttsInitTimer = AudioTimer()
    private val ttsPending = ArrayList<ByteArray>()
    private var ttsPendingChan = 0
    private var ttsPendingStop = false          // AA STOP arrived while speech awaited INIT: repeat after delivery

    /** h425: VW CNS2 Delphi buffers MOVE for ~190 ms and sends a burst; distribute evenly. Only with [huVwCns2Delphi]. */
    private val touchPacer = TouchBurstPacer(clockMs, audioSched) { a, x, y, px, py -> dispatchTouch(a, x, y, px, py) }
    @Volatile private var touchPacerLogged = false

    /** MOVE decimation ([TouchDecimation]) precedes pacer and direct forwarding. */
    @Volatile var touchDecimationProvider: () -> TouchDecimation = { TouchDecimation.DEFAULT }
    private val touchDecimator = TouchDecimator { a, x, y, px, py -> routeTouch(a, x, y, px, py) }
    @Volatile private var touchDecimationLogged = 1
    private val mediaReleaseTimer = AudioTimer()
    private val voiceExitTimer = AudioTimer()
    private var carlifePaused = false          // VIDEO_ENCODER_PAUSE after last START
    private var exitPending = false            // AA Exit: GO_TO_DESKTOP sent, await HU PAUSE before returning AA NATIVE
    private var huPausedAa = false             // AA player paused when HU switched to own source; do not forward MEDIA until play
    private var callPausedAa = false           // Call (muteMediaOnCall), not HU radio, set huPausedAa; clear ourselves at call end
    private var resumeOnHuMusic = false        // We paused (127 while AA played); HU MUSIC=1 can restore play
    private var lastHuResumeMs = NEVER         // Last AA KEYCODE 126 sent on HU MUSIC=1
    @Volatile private var lastUserInputMs = NEVER   // Last HU touch DOWN / key / rotary / voice
    @Volatile private var lastVoiceKeyMs = NEVER    // Last AA KEYCODE_SEARCH (h425 debounce)
    private var lastHfpConnectMs = NEVER       // HU sent BT_HFP_CONNECTION=connected (AA starts BT autoplay afterward)
    private var lastPauseKeyMs = NEVER         // Last AA KEYCODE 127 sent
    private var naviSent = false               // MODULE_STATUS NAVI=1 sent (held by TTS and/or route)
    private var naviSubscriptionControlSeen = false // Distinguish waiting for first START from explicit STOP
    private var naviEndPending = false           // Route ended while TTS held NAVI=1; send NAVI=0 after TTS STOP
    private var ttsNaviHeld = false            // NAVI=1 required for TTS (until stopAllAudio)
    private var routeNaviHeld = false          // NAVI=1 required for route (MetaRelay)
    private var mediaPaused = false            // HU MEDIA paused (STOP not yet sent)
    private var mediaGuard = false             // TTS_STOP already sent, wait +300 ms before MEDIA control packets
    private var pendingMediaPause = false      // Desired MEDIA state = pause, apply after TTS
    private var voice = false
    private var mediaGateDrops = 0L
    private var ttsPackets = 0

    /** MEDIA initialized on HU and playing (for MODULE_CONTROL MUSIC response). */
    val isMediaInited: Boolean @Synchronized get() = audioInited[CarlifeAudio.CH_MEDIA] == true

    /** MODULE_CONTROL MUSIC response: USB audio uses MEDIA INIT, otherwise AA player state (ch9). */
    val musicActive: Boolean @Synchronized get() = isMediaInited || (!audioViaUsb && meta.playing)

    // --- AA metadata (ch9/ch10) -> CarLife MEDIA_INFO / PROGRESS / NAVI_NEXT_TURN_INFO ---
    private val meta = MetaRelay(
        log = log,
        clockMs = clockMs,
        link = { link },
        ready = { carlifeStarted && link !== NoLink },
        navHold = { on -> routeNavi(on) },
        musicState = { on -> musicByState(on) },
        navRearm = { rearmNavi() },
    )

    val metaRelay: MetaRelay get() = meta

    /** Audio via USB: enabled in UI and HU does not request Bluetooth. AapOptions.sdProvider reads this (which sinks to advertise). */
    val audioViaUsb: Boolean get() = usbAudioEnabled && !btAudio

    val activeSource: Source @Synchronized get() = active
    val currentPlaceholderText: String @Synchronized get() = placeholderText
    val isCarlifeStarted: Boolean @Synchronized get() = carlifeStarted

    /** Live (not closed) CarLife session: USB connected. Read without locking. */
    val hasCarlifeLink: Boolean get() = link !== NoLink

    /**
     * Change HU placeholder text (Starting server..., Unlock phone); leave unchanged when AA video already active.
     * Retained for future CarLife sessions too.
     */
    @Synchronized
    fun showStatus(text: String) {
        if (active == Source.AA || text == placeholderText) return
        placeholderText = text
        link.showPlaceholder(text)
        log("BRIDGE placeholder: '$text'", true)
    }

    // --- AA microphone: phone opened request, audio from HU (CarLife VR) or phone mic ---
    /** Microphone mode read on each open: UI switch applies immediately. */
    @Volatile var micModeProvider: () -> MicMode = { MicMode.AUTO }
    /** Phone call state (AudioManager.mode): on [huVwCns2Delphi], steering-wheel seek during call = answer/hang up. */
    @Volatile var phoneCallProvider: () -> PhoneCall = { PhoneCall.IDLE }

    /** Call state from TelephonyManager (CarLifeSession.onCallState); null = no telephony report (no READ_PHONE_STATE), then use [phoneCallProvider]. */
    @Volatile private var telephonyCall: PhoneCall? = null

    /** Call: telephony takes priority over AudioManager.mode (RINGING arrives before mode becomes RINGTONE). */
    private fun currentCall(): PhoneCall = telephonyCall ?: phoneCallProvider()

    /** Phone microphone (AudioRecord); null = absent. One instance throughout: router invokes start/stop sequentially. */
    @Volatile var phoneMic: PhoneMic? = null

    private val micTimer: ScheduledExecutorService by lazy {
        Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "aa-mic-timer").also { it.isDaemon = true } }
    }

    private val mic = AaMicRouter(
        log = log,
        mode = { micModeProvider() },
        huLinkUp = { carlifeStarted && link !== NoLink },
        huRecord = { start -> link.requestMicRecord(start) },
        phone = { phoneMic },
        toAa = { pcm, ts -> peer?.sendMicPcm(pcm, ts) },
        schedule = micSchedule ?: { delayMs, task ->
            val f = micTimer.schedule(task, delayMs, TimeUnit.MILLISECONDS)
            MicTimerHandle { f.cancel(false) }
        },
        nowMs = clockMs,
        nowUs = clockUs,
    )

    override fun onMicOpen(): Boolean = mic.open()

    override fun onMicClose(why: String) = mic.close(why)

    /** HU microphone PCM (VR 0x00058001, message body) -> AA. */
    fun onCarlifeMicData(pcm: ByteArray) = mic.onHuData(pcm)

    /**
     * Call at CarLife session startup: placeholder. If AA already alive and playing (USB returned within grace window),
     * text waits for frame rather than asking to start server, and keyframe is sent on CarLife START.
     */
    @Synchronized
    fun attach(link: CarlifeLink) {
        if (desktopSurfaceEnabled && this.link !== link) stopTranscoderAsync()
        this.link = link
        active = Source.PLACEHOLDER
        carlifeStarted = false
        carlifePaused = false
        exitPending = false
        huPausedAa = false
        callPausedAa = false
        telephonyCall = null                   // CarLifeSession.calls will resend current state
        resumeOnHuMusic = false
        lastHuResumeMs = NEVER
        gotIdr = false
        huDesayG6S = false                    // HU_INFO / STATISTIC_INFO arrive again in this session
        huVw20082120 = false                   // HU_INFO / STATISTIC_INFO arrive again in this session
        huHonda = false                        // STATISTIC_INFO arrives again in this session
        naviSubscriptionControlSeen = false
        huVwBt1420 = false                     // HU_INFO arrives again in this session
        huVw20082138 = false                   // HU_INFO / STATISTIC_INFO arrive again in this session
        vwIdName = null
        vwIdChannel = null
        huHyundaiCn7 = false                   // HU_INFO arrives again in this session
        huPioneerRm56 = false                  // HU_INFO arrives again in this session
        huHonda20772121 = false                // HU_INFO / STATISTIC_INFO arrive again in this session
        huMazda20622111 = false                // STATISTIC_INFO arrives again in this session
        huMobisNx4c = false                    // HU_INFO / STATISTIC_INFO arrive again in this session
        huVwCns2Delphi = false                 // STATISTIC_INFO arrives again in this session
        huIdleVideoHeartbeat = false           // STATISTIC_INFO arrives again in this session
        vrReply = false
        touchDecimator.reset()
        touchDecimationLogged = 1
        touchPacer.reset()
        touchPacerLogged = false
        h295TouchAt = NEVER
        h295LastTrigger = NEVER
        h295LastTouchAt = NEVER
        sessionKickDone = false
        spliceCancel("new CarLife session")
        latStats.resetSession()
        mediaRateLogged = MEDIA_RATE
        mediaChunkLogged = CarlifeAudio.MAX_CHUNK
        voiceChunkLogged = CarlifeAudio.MAX_CHUNK
        resampler?.reset()
        if (aaVideoSeen) placeholderText = waitingText
        meta.onAttach()
        link.showPlaceholder(placeholderText)
        log("BRIDGE CarLife session attached: source = placeholder '$placeholderText' (AA ${if (aaVideoSeen) "alive" else "no video"})", true)
    }

    // --- CarLife events ---
    @Synchronized
    fun onCarlifeStart() {
        // Desay G6S (Mazda) sends START without PAUSE on every NAVI/MEDIA press: audio already playing; repeated INIT
        // mid-track interrupts playback on HU (2026-10-11 log). Reset audio only on first START and after PAUSE.
        val warm = carlifeStarted && !carlifePaused
        // Wireless, return after PAUSE: decoder consumed AA frames throughout pause (gate discarded only encoder output),
        // so decoder state is alive. Do not wait for AA IDR (VideoFocus cycle, 0.2–2 s silence); take encoder IDR immediately.
        // VW BT 1420 (Pavel's 2026-10-16 log) closed socket 0.16–0.42 s after such START. Only for that HU:
        // Other HUs (wireless Mazda G6S, reversing) retain previous behavior, using AA IDR.
        val resume = AIR_WARM_RESUME_ENABLED && huVwBt1420 && link.isAir && carlifeStarted && carlifePaused &&
            transcodeEnabled && transcoder != null && gotIdr && active == Source.AA
        // START after PAUSE is same live session: send deferred TTS STOP immediately, otherwise resetAudio consumes it,
        // and HU keeps guidance channel open and mutes music until next guidance (h482, ix35 HSAE).
        if (carlifeStarted && carlifePaused && ttsStopTimer.pending) {
            log("BRIDGE CarLife START after PAUSE: sending deferred TTS STOP immediately", true)
            stopAudio(CarlifeAudio.CH_TTS)
        }
        carlifeStarted = true
        carlifePaused = false
        if (warm) log("BRIDGE CarLife START without PAUSE: leaving audio unchanged, not repeating INIT", true)
        else resetAudio()                      // New START: initialize MEDIA/TTS again on first packet
        if (desktopSurfaceEnabled) {
            startTranscoder()
            if (!warm) meta.onCarlifeStart()
            return
        }
        if (resume) {
            lastKeyframeRequest = NEVER
            log("BRIDGE CarLife START after PAUSE (wireless): decoder alive, immediate encoder IDR, not waiting for AA", true)
            startTranscoder()
            outputEnabled = true
            if (!warm) meta.onCarlifeStart()
            if (huPausedAa) log("BRIDGE CarLife START: AA paused after HU switched to its own source, not starting music", true)
            return
        }
        gotIdr = false
        h295TouchAt = NEVER
        spsCropKickAt = NEVER
        waitSince = if (aaVideoSeen) clockMs() - KEYFRAME_WAIT_MS else 0L
        lastKeyframeRequest = NEVER
        log("BRIDGE CarLife START: source=$active, AA video ${if (aaVideoSeen) "active, requesting keyframe" else "not yet available"}", true)
        if (transcodeEnabled) startTranscoder()
        else log("BRIDGE video: passthrough mode (AA H.264 unchanged)", true)
        if (aaVideoSeen) {
            // AA already playing (warm session): immediately cycle NATIVE -> PROJECTED, without waiting for tick (decoder needs AA IDR).
            lastKeyframeRequest = clockMs()
            keyframeRequests++
            peer?.requestKeyFrame()
        }
        if (!warm) meta.onCarlifeStart()
        // Do not send play on START: CarLife audio immediately takes radio away from HU; listening to radio under navigation is a use case (h33).
        // Restore music only on explicit HU MUSIC=1 (onCarlifeMusicControl).
        if (huPausedAa) log("BRIDGE CarLife START: AA paused after HU switched to its own source, not starting music", true)
    }

    /**
     * HU MODULE_CONTROL MUSIC; reply MODULE_STATUS MUSIC. status=0 means HU switched to own source (radio): Desay G6S
     * (Mazda) sends it after PAUSE, other HUs without PAUSE. Pause AA player, do not forward its buffered tail until
     * next play, reply MUSIC=0; otherwise HU sees CarLife music as active and competes with radio.
     * Suppress tail even when AA already paused (Honda: MUSIC=0 after assistant pause, buffered tail caused MEDIA INIT
     * after 40 ms), and reply MUSIC=0 even if MEDIA PAUSE deferred until TTS ends (Yegor's 2026-10-13 log).
     *
     * status=1 means Desay G6S returned to CarLife music (burst of 10–20 MUSIC=1 near START). After our pause this is
     * user selection on HU: AA KEYCODE 126 and MUSIC=1 for entire burst (h214 log 2026-10-17). Simply returning to map
     * (NAVI) arrives without MUSIC=1; leave radio alone. Fresh session also sends MUSIC=1, but has no pause initiated by us.
     */
    @Synchronized
    fun onCarlifeMusicControl(status: Int?): Boolean {
        if (HU_MUSIC_FOLLOW_ENABLED && status == 0 && carlifeStarted) {
            val p = peer
            if (meta.playing && !huPausedAa && p != null) {
                log("BRIDGE HU switched to its own source (MUSIC=0${if (carlifePaused) " after PAUSE" else ""}): AA KEYCODE $KEYCODE_MEDIA_PAUSE, pausing MEDIA", true)
                sendPauseKey(p)
                resumeOnHuMusic = true
            } else if (!huPausedAa) {
                log("BRIDGE HU switched to its own source (MUSIC=0), AA is not playing: suppressing MEDIA tail until play", true)
                resumeOnHuMusic = false
            }
            huPausedAa = true
            requestMediaPause("HU MODULE_CONTROL MUSIC=0")
            return false
        }
        // Field receiver 20772115 uses explicit MUSIC=1 to return to CarLife.
        // The desktop playback capture is continuous, unlike the AA player: there
        // may be no subsequent MEDIA START to release the previous MUSIC=0 gate.
        // Reopen the sink only; do not command a player to play or fabricate MUSIC=1.
        if (HU_MUSIC_FOLLOW_ENABLED && HU_MUSIC_RESUME_ENABLED && status == 1 &&
            huHonda && vwIdChannel == "20772115" && desktopInputEnabled &&
            audioViaUsb && !link.isAir && carlifeStarted && !carlifePaused &&
            huPausedAa && !callPausedAa) {
            huPausedAa = false
            resumeOnHuMusic = false
            log("BRIDGE Honda desktop: HU requested CarLife music; MEDIA gate reopened without automatic PLAY", false)
            return musicActive
        }
        if (HU_MUSIC_RESUME_ENABLED && status == 1 && huDesayG6S) {
            val now = clockMs()
            val p = peer
            if (huPausedAa && resumeOnHuMusic && p != null) {
                huPausedAa = false
                callPausedAa = false
                resumeOnHuMusic = false
                lastHuResumeMs = now
                lastUserInputMs = now              // HU source selection is user input; BT guard does not override it
                log("BRIDGE HU returned to CarLife music (MUSIC=1) after our pause: AA KEYCODE $KEYCODE_MEDIA_PLAY", true)
                p.sendKey(KEYCODE_MEDIA_PLAY)
                return true
            }
            if (now - lastHuResumeMs < HU_RESUME_ANSWER_MS) return true   // MUSIC=1 burst while AA starts up
        }
        return musicActive
    }

    private fun sendPauseKey(p: AaPeer) {
        lastPauseKeyMs = clockMs()
        p.sendKey(KEYCODE_MEDIA_PAUSE)
    }

    /** HU BT_HFP_CONNECTION: state=2 means phone connected to HU via Bluetooth (0 = disconnected). */
    @Synchronized
    fun onHuBtHfpConnection(state: Int?) {
        if (state == 2) {
            lastHfpConnectMs = clockMs()
            log("BRIDGE HU: BT HFP connected (AA autoplay within next $BT_AUTOPLAY_WINDOW_MS ms will not clear pause)", true)
        } else {
            log("BRIDGE HU: BT HFP state=$state", true)
        }
    }

    /** AA resumed itself (user play): forward audio again. After BT HFP without HU input this is autoplay; keep pause. */
    private fun releaseHuPause(why: String) {
        if (!huPausedAa) return
        val now = clockMs()
        val p = peer
        if (BT_AUTOPLAY_GUARD_ENABLED && p != null && now - lastHfpConnectMs < BT_AUTOPLAY_WINDOW_MS &&
            now - lastUserInputMs > USER_INPUT_WINDOW_MS) {
            if (now - lastPauseKeyMs >= REPAUSE_MIN_MS) {
                log("BRIDGE $why ${now - lastHfpConnectMs} ms after BT HFP without user input: autoplay, KEYCODE $KEYCODE_MEDIA_PAUSE again", true)
                sendPauseKey(p)
            }
            return
        }
        huPausedAa = false
        callPausedAa = false
        resumeOnHuMusic = false
        log("BRIDGE $why: forwarding MEDIA again", true)
    }

    private fun ago(t: Long): String = if (t == NEVER) "never" else "${clockMs() - t} ms ago"

    /** Queue DONE under the same lock as route changes. Honda starts TBT only on a subsequent NAVI=1. */
    @Synchronized
    fun onCarlifeSubscribeDone(from: CarlifeLink, moduleIds: List<Int>, sendDone: () -> Unit) {
        sendDone()
        if (from !== link || !huHonda || MetaRelay.SUB_NAVI !in moduleIds || naviSubscriptionControlSeen) return
        if (carlifeStarted && meta.routeActive && routeNaviHeld && naviSent &&
            from.sendModuleStatus(CarlifeAudio.MODULE_NAVI, 1)) {
            naviRaised()
            log("BRIDGE Honda: repeating NAVI=1 after navigation support confirmed, waiting for START", false)
        }
    }

    /** CARLIFE_DATA_SUBSCRIBE_START (on=true) / STOP from HU; subscription moduleID: 0 navigation, 2 music. */
    @Synchronized
    fun onCarlifeSubscribe(moduleIds: List<Int>, on: Boolean, from: CarlifeLink = link) {
        if (from !== link) return
        if (MetaRelay.SUB_NAVI in moduleIds) naviSubscriptionControlSeen = true
        for (id in moduleIds) meta.onSubscribe(id, on)
    }

    /** HU CHANGE_MD_THEME (h294): dark -> AA night mode, light -> day; auto (2) and other -> day. */
    fun onCarlifeTheme(mode: Int?) {
        val m = mode ?: return log("BRIDGE CHANGE_MD_THEME without themeModes, leaving theme unchanged", true)
        val prev = huTheme
        huTheme = m
        val night = m == THEME_DARK
        log("BRIDGE HU theme $prev -> $m (${themeName(m)}): AA night=$night${if (peer == null) ", AA disconnected, will send on connection" else ""}", true)
        peer?.sendNightMode(night)
    }

    /** HU VIDEO_ENCODER_PAUSE: next START is full, including audio reset. */
    @Synchronized
    fun onCarlifePause() {
        carlifePaused = true
        if (desktopSurfaceEnabled) outputEnabled = false
        if (exitPending) {
            // HU left CarLife after our GO_TO_DESKTOP: tell AA projection is absent (NATIVE), return via START.
            exitPending = false
            log("BRIDGE HU exited CarLife (PAUSE) after Exit: AA VideoFocus NATIVE", true)
            peer?.sendVideoFocusNative()
        }
    }

    /** AA Exit tile: VIDEO_FOCUS_REQUEST NATIVE. Ask HU to show desktop; send AA NATIVE when HU sends PAUSE. */
    @Synchronized
    override fun onAaNativeFocusRequest() {
        if (link === NoLink || !carlifeStarted) {
            log("BRIDGE AA: Exit (VIDEO_FOCUS NATIVE) ignored: CarLife ${if (link === NoLink) "not connected" else "not yet STARTed"}", true)
            return
        }
        log("BRIDGE AA: Exit (VIDEO_FOCUS NATIVE) -> CarLife GO_TO_DESKTOP", true)
        exitPending = true
        link.goToDesktop()
        // AA awaits NATIVE reply with black launcher area. Desay G6S (Mazda) sends neither PAUSE on exit nor START
        // on return (2026-10-12 log), so reply immediately: NATIVE -> PROJECTED cycle returns AA to home screen.
        lastKeyframeRequest = clockMs()
        keyframeRequests++
        peer?.requestKeyFrame()
    }

    /** HU FEATURE_CONFIG parsed; mode = AUDIO_TRANSMISSION_MODE value (null = key absent). */
    fun onHuFeatureConfig(audioTransmissionMode: Int?) {
        featureConfigSeen = true
        if (audioTransmissionMode == CarlifeAudio.AUDIO_MODE_BT) {
            btAudio = true
            log("BRIDGE !!!!!! HU: AUDIO_TRANSMISSION_MODE=1 (Bluetooth audio). NOT sending USB audio, AA audio remains on phone (MEDIA/SPEECH sinks not advertised)", true)
        } else {
            log("BRIDGE AUDIO_TRANSMISSION_MODE=${audioTransmissionMode ?: "not listed"}: USB audio ${if (usbAudioEnabled) "enabled" else "disabled in UI"}", true)
        }
    }

    /**
     * HU_INFO parsed: identify Desay G6S by manufacturer and model (other Desay SV HUs not restricted),
     * Hyundai CN7 by product.
     */
    fun onHuInfo(manufacturer: String?, model: String?, product: String? = null, board: String? = null) {
        if (board == MOBIS_BOARD || model == MOBIS_BOARD) enableMobisNx4c()
        if (manufacturer == DESAY_MANUFACTURER && model == DESAY_G6S_MODEL) huDesayG6S = true
        vwIdName = manufacturer
        if (manufacturer == VW_BT_1420_MANUFACTURER) huVwBt1420 = true
        updateVwId()
        if (product == HYUNDAI_CN7_PRODUCT) huHyundaiCn7 = true
        if (manufacturer == PIONEER_MANUFACTURER && model == PIONEER_RM56_MODEL) {
            if (!huPioneerRm56) log("BRIDGE Pioneer RM56E8B HU: ceiling ${PIONEER_RM56_CEILING_BPS / 1000} kbps, fps ≤ $PIONEER_RM56_MAX_FPS", true)
            huPioneerRm56 = true
            // Passthrough does not enforce ceiling and fps (h277 test1); BridgeService restores setting on next session.
            if (!transcodeEnabled) {
                transcodeEnabled = true
                log("BRIDGE Pioneer RM56E8B HU: disabling passthrough, forcing transcoding", true)
            }
        }
    }

    /**
     * Hyundai Tucson NX4 (Mobis CCNC, h242). Enable flag as early as possible (HU_INFO, fallback channel in
     * STATISTIC_INFO), because some actions (AOA writes, auth, BT) are needed before STATISTIC_INFO. Do not use
     * passthrough with flag: Baidu encoder (20 fps, VBR, 3.84 Mbps) exists only in transcoding mode.
     */
    private fun enableMobisNx4c() {
        if (huMobisNx4c) return
        huMobisNx4c = true
        log("MOBIS CCNC: Baidu mode enabled", true)
        if (!transcodeEnabled) {
            transcodeEnabled = true
            log("BRIDGE Mobis CCNC HU: disabling passthrough, forcing transcoding", true)
        }
    }

    private var vwIdName: String? = null       // HU_INFO manufacturer = HU BT name ("VW BT NNNN", digits specific to each vehicle)
    private var vwIdChannel: String? = null    // STATISTIC_INFO channel = HU firmware

    /** My vehicle = VW ID. UNYX: IDR size ceiling without HU identification. BridgeService sets per session. */
    @Volatile var carVwId = false

    /**
     * VW ID: firmware 20082138 with any BT name except VW BT 1420 (Pavel: 8 Mbps wireless and USB without breaks,
     * 2026-10-16 log); wait for name to distinguish Pavel. Observed "VW BT 1538" (h196) and "VW BT 4370" (ID. UNYX, 26.10.2026).
     * Other firmware must match exact pair from [VW_ID_IDR_LIMIT_HUS]: 20082128 + "VW BT 9491" (ID.6 Crozz, 24.10.2026).
     * [carVwId] preset enables ceiling itself.
     */
    private fun updateVwId() {
        val was = huVw20082138
        val name = vwIdName
        val channel = vwIdChannel
        huVw20082138 = carVwId || (name != null && channel != null && name != VW_BT_1420_MANUFACTURER &&
            (channel == VW_20082138_CHANNEL || channel == VW_ID_IDR_LIMIT_HUS[name]))
        if (huVw20082138 && !was) {
            val why = if (carVwId) "VW ID. UNYX preset" else "$channel, $name"
            log("BRIDGE VW ID HU ($why): bitrate ceiling based on IDR size", true)
        }
    }

    /** HU STATISTIC_INFO parsed: firmware build channel provides fallback Desay G6S and VW 20082120 indicators. */
    fun onHuStatistic(channel: String?) {
        if (channel == MOBIS_NX4C_CHANNEL) enableMobisNx4c()
        if (channel == DESAY_G6S_CHANNEL) huDesayG6S = true
        if (channel == HONDA_20772121_CHANNEL || channel == HONDA_20832125_CHANNEL) huHonda20772121 = true
        if (channel == MAZDA_20622111_CHANNEL && !huMazda20622111) {
            huMazda20622111 = true
            log("BRIDGE Mazda 20622111 HU: splitting VIDEO_DATA into chunks ≤ $MAZDA_20622111_MAX_VIDEO_PACKET bytes, ceiling ${MAZDA_20622111_CEILING_BPS / 1000} kbps", true)
        }
        if (channel == VW_20082120_CHANNEL || channel == VW_CNS3_20082122_CHANNEL || channel == VW_CNS3_20082134_CHANNEL ||
            channel == VW_CNS2_20082114_CHANNEL || channel == SKODA_CNS3_21290002_CHANNEL) huVw20082120 = true
        if (channel == VW_CNS2_20082114_CHANNEL || channel == SKODA_CNS3_21290002_CHANNEL) huIdleVideoHeartbeat = true
        if (channel == VW_CNS2_20082114_CHANNEL && !huVwCns2Delphi) {
            huVwCns2Delphi = true
            log("BRIDGE VW CNS2 Delphi 20082114 HU: assistant reply on VR channel, voice button debounce", true)
        }
        if (isHondaChannel(channel) && !huHonda) {
            huHonda = true
            log("BRIDGE Honda HU (channel $channel): cluster roadName, arrows after SUBSCRIBE_START, NAVI 0->1 rearm", true)
        }
        vwIdChannel = channel
        updateVwId()
    }

    /** MODULE_STATUS NAVI=1 sent (route / TTS / rearm). Honda: HU replies SUBSCRIBE_START; arrows wait for it. */
    private fun naviRaised() {
        naviRaisedAt = clockMs()
        naviShownSinceRaise = false
        if (huHonda) meta.awaitSubscribe()
    }

    /**
     * Honda: before first SHOW (new route, rerouting) and repeat after silence, cluster needs MODULE_STATUS
     * NAVI 0->1 transition (h137, 2026-10-16 20:43:45: TTS held NAVI=1, new route SHOW sent without transition; arrows absent until
     * end of the trip). Leave a fresh NAVI=1 (younger than NAVI_REARM_FRESH_MS, with no arrows since it) alone: the transition has already occurred.
     */
    @Synchronized
    private fun rearmNavi() {
        if (!huHonda || huDesayG6S || !ROUTE_NAVI_STATUS_ENABLED) return
        if (naviSent && !naviShownSinceRaise && clockMs() - naviRaisedAt < NAVI_REARM_FRESH_MS) {
            naviShownSinceRaise = true
            return
        }
        if (naviSent) link.sendModuleStatus(CarlifeAudio.MODULE_NAVI, 0)
        if (link.sendModuleStatus(CarlifeAudio.MODULE_NAVI, 1)) {
            naviSent = true
            naviRaised()
            log("BRIDGE CarLife MODULE_STATUS NAVI 0->1 (Honda: rearm instrument cluster before SHOW)", true)
        }
    }

    /** CarLife session closed (USB EIO / detach / Stop). Leave AA untouched; from is the closing link, never detach another one. */
    fun onCarlifeClosed(from: CarlifeLink? = null) {
        if (closeCarlife(from)) mic.onCarlifeLost()      // outside the core lock: the microphone router takes its own lock
    }

    @Synchronized
    private fun closeCarlife(from: CarlifeLink?): Boolean {
        if (from != null && from !== link) {
            log("BRIDGE old CarLife session closing, another session is current: ignored", false)
            return false
        }
        // Capture the retiring generation before stopTranscoderAsync resets its state.
        // A queued source IDR is not a completed USB write or a receiver-visible frame.
        if (desktopInputEnabled) {
            log("DB RECOVERY v1 scope=retiring_desktop_source " +
                "videoStarted=$carlifeStarted paused=$carlifePaused " +
                "surfaceBackend=$desktopSurfaceEnabled generation=$desktopSurfaceGeneration " +
                "surfaceReady=$desktopSurfaceReady codecConfigVerified=$desktopSurfaceCsdVerified " +
                "sourceIdrQueued=${if (desktopSurfaceEnabled) desktopSurfaceFirstFrame else active == Source.AA} " +
                "encoderRetirementPending=${transcoder != null || desktopSurfaceCreating}", false)
        }
        carlifeStarted = false
        exitPending = false
        gotIdr = false
        telephonyCall = null                   // telephony subscription closes with the session
        callPausedAa = false
        spliceCancel("CarLife closed")
        resetAudio()
        stopTranscoderAsync()
        active = Source.PLACEHOLDER
        link = NoLink
        if (desktopInputEnabled) {
            // A reconnect obtains new Android source snapshots. Do not replay a route which
            // ended or a media session which disappeared while the USB cable was unplugged.
            meta.onAaEnded()
            touchDecimator.reset()
            touchPacer.reset()
        }
        synchronized(touchLock) {
            if (desktopInputEnabled && fingers.isNotEmpty()) peer?.let { sendFingers(it, 3, 0, "CANCEL") }
            fingers.clear()
        }
        log("BRIDGE CarLife closed (AA ${if (aaVideoSeen) "alive" else "no video"}, keeping it)", true)
        return true
    }

    /** CarLife touch finger: AA ID and last HU frame coordinates. */
    private class Finger(val id: Int, var x: Int, var y: Int) {
        fun set(nx: Int, ny: Int) {
            x = nx
            y = ny
        }
    }

    private val touchLock = Any()

    /** Active fingers in HU MotionEvent index order: x,y TOUCH_ACTION is index 0, pointerx/pointery is index 1. */
    private val fingers = ArrayList<Finger>(2)

    /**
     * HU TOUCH_ACTION -> AA. Action follows MotionEvent: action&255 = 0 DOWN, 1 UP, 2 MOVE, 5 POINTER_DOWN, 6 POINTER_UP,
     * action>>8 = finger index. Second finger at (px, py); 0,0 = coordinates unavailable (use last known values).
     * Up to two fingers; the remaining finger ID stays unchanged after POINTER_UP. HU frame coordinates -> AA frame via
     * [VideoMode.mapTouch] (1:1 without margins). Single-finger events go to AA as before multitouch (id 0, action_index 0).
     */
    fun onCarlifeTouch(action: Int, x: Int, y: Int, px: Int = 0, py: Int = 0) {
        if (desktopInputEnabled && action and 0xFF == 3) {
            // Discard delayed MOVE events instead of replaying them into an already cancelled gesture.
            touchDecimator.reset()
            touchPacer.reset()
            dispatchTouch(action, x, y, px, py)
            return
        }
        val every = touchDecimationProvider().every
        if (every != touchDecimationLogged) {
            touchDecimationLogged = every
            log("BRIDGE touch: MOVE decimation ${if (every > 1) "×$every" else "off"} (setting)", true)
        }
        touchDecimator.onTouch(action, x, y, px, py, every)
        onHuTouch(action and 0xFF)                                            // outside touchLock: no nested locks
    }

    /** Decimator output: through the batch pacer on Delphi, directly to AA on other HUs. */
    private fun routeTouch(action: Int, x: Int, y: Int, px: Int, py: Int) {
        if (huVwCns2Delphi) {
            touchPacer.onTouch(action, x, y, px, py)
            if (touchPacer.bursts == 1 && !touchPacerLogged) {
                touchPacerLogged = true
                log("BRIDGE touch: HU sends MOVE in batches, pacing evenly between batches (h425)", true)
            }
        } else {
            dispatchTouch(action, x, y, px, py)
        }
    }

    /**
     * h295, Honda Civic 11 (20772121): after the rear camera / vehicle menu, the HU silently resets the decoder and sends nothing
     * (neither PAUSE nor START), while AA in passthrough provides an IDR only every few minutes. The camera/menu pauses CarLife touches; during normal
     * use, taps are more frequent. DOWN after an idle period >= [H295_TOUCH_IDLE_MS] with an old IDR suggests a black screen: immediately request
     * an AA keyframe through a full NATIVE -> PROJECTED cycle (soft PROJECTED did not produce an IDR on Samsung); keep the gate open,
     * P-frames continue. The incoming IDR in [onFrame] receives SPS/PPS from CODEC_CONFIG: the HU may reject a bare IDR after a decoder reset.
     * Read the previous touch time before updating it, so the second duplicate HU DOWN (~2 ms) does not retrigger.
     */
    @Synchronized
    private fun onHuTouch(act: Int) {
        val now = clockMs()
        val firstTouch = h295LastTouchAt == NEVER
        val sinceTouch = now - h295LastTouchAt
        h295LastTouchAt = now
        if (act != AapMessages.TOUCH_DOWN) return
        if (!huHonda20772121 || transcoder != null || !carlifeStarted || !gotIdr) return
        if (spliceWorks) return     // our own IDR already arrives every 2 s; NATIVE -> PROJECTED only disrupts the image under the finger
        val sinceIdr = now - lastIdrSentMs
        if (sinceIdr <= H295_IDR_STALE_MS || sinceTouch < H295_TOUCH_IDLE_MS || now - h295LastTrigger < H295_TRIGGER_MIN_MS) return
        h295LastTrigger = now
        h295TouchAt = now
        lastKeyframeRequest = now
        keyframeRequests++
        log("BRIDGE h295: touch after $sinceIdr ms without IDR, ${if (firstTouch) "first touch in session" else "touch idle for $sinceTouch ms"} -> keyframe cycle", true)
        peer?.requestKeyFrame()
    }

    /** h295: if no IDR arrived within [H295_WAIT_GIVEUP_MS] after the cycle, do not associate an unrelated IDR in logs or splicing. */
    private fun h295GiveUp(now: Long) {
        if (h295TouchAt == NEVER || now - h295TouchAt <= H295_WAIT_GIVEUP_MS) return
        log("BRIDGE h295: no IDR after touch within ${H295_WAIT_GIVEUP_MS / 1000} s", true)
        h295TouchAt = NEVER
    }

    /** h295: the IDR awaited after touch is sent with SPS/PPS from CODEC_CONFIG if absent from the frame; otherwise unchanged. */
    private fun h295Prepare(b: ByteArray, types: List<Int>): ByteArray {
        if (h295TouchAt == NEVER || 5 !in types || (AnnexB.startsWithSps(b) && 8 in types)) return b
        val cfg = aaConfig ?: return b
        return AnnexB.glue(cfg, b)
    }

    private var spsCropKickAt = NEVER              // h529: when to request another IDR after the first one in the CarLife session
    private var spsCropKickBase = NEVER            // when the first IDR was sent: our own IDR after it replaces the repeat
    private var spsCropKickDeferred = false        // repeat already deferred once while waiting for our own IDR
    private var sessionKickDone = false            // repeat IDR already scheduled in this CarLife session; after PAUSE/START the bridge sends a cycle anyway
    private var spsCropSrc: ByteArray? = null      // last original AA SPS and its rewritten version (null = failed)
    private var spsCropDst: ByteArray? = null

    /**
     * Passthrough with margins (WIDE*, R1024 with SPS cropping enabled, h529): AA margins are added to each SPS crop,
     * then removed by the HU decoder. If SPS parsing fails, send the original (HU shows the margins), logging the reason once.
     * Called only in the branch without a transcoder, so it also works when transcoder creation fails and falls back.
     */
    private fun spsCrop(au: ByteArray): ByteArray {
        if (videoMode.crop.isNone) return au
        return SpsCrop.mapSps(au) { sps ->
            if (!sps.contentEquals(spsCropSrc)) {
                spsCropSrc = sps
                spsCropDst = cropSps(sps, "")
            }
            spsCropDst ?: sps
        }
    }

    /** Log SPS from AU: POC, reference frames, VUI (bitstream_restriction determines whether the HU decoder holds frames in DPB). */
    private fun logSps(who: String, au: ByteArray) {
        for (nal in IdrSplicer.nals(au)) {
            if (nal[0].toInt() and 0x1F != 7) continue
            val d = try {
                SpsVui.parse(nal).toString()
            } catch (e: RuntimeException) {
                "parse failed: ${e.message}"
            }
            log("BRIDGE SPS $who: $d (${Hex.compact(nal, 48)})", true)
        }
    }

    private fun cropSps(sps: ByteArray, who: String): ByteArray? {
        val g = videoMode
        return try {
            val r = if (marginsAtBottom) SpsCrop.rewrite(sps, 0, g.marginW, 0, g.marginH)
            else SpsCrop.rewrite(sps, g.marginW / 2, g.marginW / 2, g.marginH / 2, g.marginH / 2)
            if (r.after.visibleW != g.outW || r.after.visibleH != g.outH) {
                throw SpsCrop.SpsException("visible area ${r.after.visibleW}x${r.after.visibleH}, HU expects ${g.outW}x${g.outH}")
            }
            log("BRIDGE SPS crop$who: ${r.before} -> ${r.after}, ${sps.size} -> ${r.sps.size} bytes", true)
            r.sps
        } catch (e: SpsCrop.SpsException) {
            log("BRIDGE SPS crop$who not applied (${e.message}), sending SPS ${sps.joinToString("") { "%02x".format(it) }} unchanged", true)
            null
        }
    }

    /**
     * In passthrough with SPS cropping, the placeholder is encoded at AA frame size (aaW×aaH) and cropped identically (h529, Mazda 20622116):
     * HU configures its decoder from the first SPS after START and cannot handle a midstream frame size change;
     * after a 1728x648 placeholder, the 1920x1088 AA stream appeared as scrambled dots until the next PAUSE/START.
     */
    val stubInAaGeometry: Boolean get() = !transcodeEnabled && !videoMode.crop.isNone

    /** Top-left corner of the visible AA frame with SPS cropping: where the placeholder draws text. */
    val spsCropOrigin: Pair<Int, Int> get() = if (marginsAtBottom) 0 to 0 else videoMode.marginW / 2 to videoMode.marginH / 2

    private var stubCropSrc: ByteArray? = null     // same as spsCropSrc/Dst, for placeholder encoder SPS (encoder drain thread)
    private var stubCropDst: ByteArray? = null

    /** Placeholder encoder SPS with the same margins as AA ([stubInAaGeometry]). */
    fun stubSpsCrop(au: ByteArray): ByteArray = SpsCrop.mapSps(au) { sps ->
        if (!sps.contentEquals(stubCropSrc)) {
            stubCropSrc = sps
            stubCropDst = cropSps(sps, " placeholder")
        }
        stubCropDst ?: sps
    }

    private fun h295IdrSeen(before: ByteArray, after: ByteArray) {
        if (h295TouchAt == NEVER) return
        log("BRIDGE h295: IDR ${lastIdrSentMs - h295TouchAt} ms after touch, nal=${AnnexB.nalTypes(before)} -> ${AnnexB.nalTypes(after)}", true)
        h295TouchAt = NEVER
    }

    private fun dispatchTouch(action: Int, x: Int, y: Int, px: Int, py: Int) = synchronized(touchLock) {
        val act = action and 0xFF
        val idx = action ushr 8
        if (act == AapMessages.TOUCH_DOWN || act == AapMessages.TOUCH_POINTER_DOWN) lastUserInputMs = clockMs()
        val name = if (desktopInputEnabled && act == 3) "CANCEL" else TOUCH_NAMES[act]
        if (name == null) {
            log("BRIDGE touch action=$action x=$x y=$y not forwarded (no AA equivalent)", false)
            return@synchronized
        }
        val p = peer
        if (p == null) {
            log("BRIDGE touch $name $x,$y ignored: AA not connected", false)
            fingers.clear()
            return@synchronized
        }
        val second = px != 0 || py != 0
        when (act) {
            3 -> {
                if (fingers.isNotEmpty()) sendFingers(p, act, 0, name)
                fingers.clear()
            }
            AapMessages.TOUCH_DOWN -> {
                fingers.clear()
                fingers.add(Finger(0, x, y))
                sendFingers(p, act, 0, name)
            }
            AapMessages.TOUCH_MOVE -> {
                if (fingers.isEmpty()) fingers.add(Finger(0, x, y))   // DOWN lost: as before, one finger with id 0
                fingers[0].set(x, y)
                if (fingers.size > 1 && second) fingers[1].set(px, py)
                sendFingers(p, act, 0, name)
            }
            AapMessages.TOUCH_POINTER_DOWN -> {
                if (fingers.size >= 2 || idx > 1) {
                    log("BRIDGE touch $name action=$action: more than two fingers, not forwarded", false)
                    return@synchronized
                }
                if (fingers.isEmpty()) fingers.add(Finger(0, x, y))
                val pos = idx.coerceAtMost(fingers.size)
                val fresh = Finger(if (fingers[0].id == 0) 1 else 0, x, y)
                fingers.add(pos, fresh)
                fingers[0].set(x, y)
                if (second) fingers[1].set(px, py) else if (fingers[1] === fresh) fresh.set(x, y)
                sendFingers(p, act, pos, name)
            }
            AapMessages.TOUCH_POINTER_UP -> {
                if (fingers.size < 2 || idx > 1) {
                    log("BRIDGE touch $name action=$action: ${fingers.size} fingers, not forwarded", false)
                    return@synchronized
                }
                fingers[0].set(x, y)
                if (second) fingers[1].set(px, py)
                sendFingers(p, act, idx, name)
                fingers.removeAt(idx)
            }
            else -> {                                              // UP of the last finger
                if (fingers.size > 1) {                            // POINTER_UP lost: release the second finger first
                    sendFingers(p, AapMessages.TOUCH_POINTER_UP, 1, "POINTER_UP")
                    fingers.removeAt(1)
                }
                if (fingers.isEmpty()) fingers.add(Finger(0, x, y))
                fingers[0].set(x, y)
                sendFingers(p, act, 0, name)
                fingers.clear()
            }
        }
    }

    /** All active fingers -> AA in one event; single-finger log remains as before multitouch. */
    private fun sendFingers(p: AaPeer, act: Int, index: Int, name: String) {
        val mode = videoMode
        val points = fingers.map { f ->
            val (ax, ay) = mode.mapTouch(f.x, f.y)
            TouchPoint(f.id, ax, ay)
        }
        val ui = act != AapMessages.TOUCH_MOVE
        if (points.size == 1) {
            val f = fingers[0]
            val a = points[0]
            if (a.x == f.x && a.y == f.y) log("BRIDGE touch $name ${f.x},${f.y} -> AA", ui)
            else log("BRIDGE touch $name HU ${f.x},${f.y} -> AA ${a.x},${a.y} (${mode.label})", ui)
        } else {
            val gu = fingers.joinToString(" ") { "#${it.id} ${it.x},${it.y}" }
            val aa = points.joinToString(" ") { "#${it.id} ${it.x},${it.y}" }
            log("BRIDGE touch $name[$index] fingers ${points.size}: HU $gu -> AA $aa (${mode.label})", ui)
        }
        p.sendTouch(act, index, points)
    }

    /** HU TOUCH_CAR_HARD_KEY_CODE (steering wheel buttons) -> AA: Android KeyEvent press using [HARD_KEY_TO_ANDROID]. */
    fun onCarlifeHardKey(code: Int) {
        lastUserInputMs = clockMs()
        HARD_KEY_TO_ROTARY[code]?.let { delta ->
            val p = peer
            if (p == null) {
                log("BRIDGE rotary keycode=$code ignored: AA not connected", true)
                return
            }
            log("BRIDGE rotary keycode=$code -> AA rotary $delta", true)
            p.sendRotary(delta)
            return
        }
        val call = if (huVwCns2Delphi) currentCall() else PhoneCall.IDLE
        if (code == HARD_KEY_MEDIA_STOP) muteMediaOnCall("HU sent keycode=$code")
        val android = if (mapHomeKey && code == 0x01) 3 else delphiKey(code, call) ?: HARD_KEY_TO_ANDROID[code]
        if (call == PhoneCall.ACTIVE && code == HARD_KEY_SEEK_SUB) {
            log("BRIDGE steering wheel keycode=$code: call active, not sending back", true)
            return
        }
        if (android == null) {
            log("BRIDGE steering wheel keycode=$code: no AA equivalent, ignored", true)
            return
        }
        val p = peer
        if (p == null) {
            log("BRIDGE steering wheel keycode=$code ignored: AA not connected", true)
            return
        }
        if (android == KEYCODE_SEARCH && voiceKeyBounce("steering wheel keycode=$code")) return
        val note = if (call != PhoneCall.IDLE) " (call ${call.name})" else ""
        log("BRIDGE steering wheel keycode=$code -> AA KEYCODE $android$note", true)
        p.sendKey(android)
    }

    /**
     * New VW steering wheels lack a handset button: while ringing or on a call, track-skip buttons control the call.
     * As on a phone: green on the left, red on the right. Ringing: previous = answer (CALL), next = decline (ENDCALL).
     * During a call: next = hang up.
     * No pause button either: HU sends a held track-skip as keycode 0; outside calls it toggles pause/play.
     * Only VW CNS2 Delphi 20082114 ([huVwCns2Delphi], Dmitry); other HUs remain unchanged.
     */
    private fun delphiKey(code: Int, call: PhoneCall): Int? = when {
        !huVwCns2Delphi -> null
        call == PhoneCall.IDLE && code == HARD_KEY_SEEK_HOLD -> KEYCODE_MEDIA_PLAY_PAUSE
        call == PhoneCall.RINGING && code == HARD_KEY_SEEK_SUB -> KEYCODE_CALL
        call != PhoneCall.IDLE && code == HARD_KEY_SEEK_ADD -> KEYCODE_ENDCALL
        else -> null
    }

    /**
     * VW CNS2 Delphi (h425) sends VR_START twice within 1–2 ms: the second KEYCODE_SEARCH closes the just-opened
     * assistant. Suppress repeated voice button presses within [VOICE_KEY_DEBOUNCE_MS].
     */
    private fun voiceKeyBounce(what: String): Boolean {
        val now = clockMs()
        val dup = now - lastVoiceKeyMs < VOICE_KEY_DEBOUNCE_MS
        if (dup) log("BRIDGE $what: repeated voice button after ${now - lastVoiceKeyMs} ms, ignored", true)
        else lastVoiceKeyMs = now
        return dup
    }

    /** HU MODULE_CONTROL VR=1 (voice button) -> AA KEYCODE_SEARCH: AA opens the assistant and requests the microphone itself. */
    fun onCarlifeVoiceKey() {
        lastUserInputMs = clockMs()
        val p = peer
        if (p == null) {
            log("BRIDGE voice button ignored: AA not connected", true)
            return
        }
        if (voiceKeyBounce("voice button (MODULE_CONTROL VR=1)")) return
        log("BRIDGE voice button (MODULE_CONTROL VR=1) -> AA KEYCODE $KEYCODE_SEARCH", true)
        p.sendKey(KEYCODE_SEARCH)
    }

    // --- AA events ---
    @Synchronized
    fun onAaConnecting() {
        resetTranscodeForAa()
        spliceReset()
        gotIdr = false
        aaConfig = null
        aaVideoSeen = false
    }

    @Synchronized
    fun onAaEnded(established: Boolean) {
        meta.onAaEnded()
        stopAllAudio("AA ended")
        resetTranscodeForAa()
        spliceReset()
        val wasAa = active == Source.AA
        gotIdr = false
        aaConfig = null
        aaVideoSeen = false
        if (established || wasAa) placeholderText = disconnectedText
        if (wasAa || established) {
            active = Source.PLACEHOLDER
            log("BRIDGE AA ended: source -> placeholder '$placeholderText'", true)
            link.showPlaceholder(placeholderText)
        }
    }

    // --- AA audio ---
    private fun carlifeChannel(aaChan: Int): Int? = when (aaChan) {
        AapMessages.CH_AUDIO_MEDIA -> CarlifeAudio.CH_MEDIA
        AapMessages.CH_AUDIO_SPEECH -> CarlifeAudio.CH_TTS      // navigation prompts / voice
        else -> null                                              // SYSTEM (5): do not forward AA sounds to the HU
    }

    private fun chName(ch: Int) = if (ch == CarlifeAudio.CH_MEDIA) "MEDIA" else "TTS"

    @Synchronized
    override fun onAudioStart(chan: Int) {
        log("BRIDGE AA audio START ch$chan (${AapMessages.channelName(chan)}) -> CarLife ${carlifeChannel(chan)?.let { chName(it) } ?: "not forwarded"}", true)
        if (carlifeChannel(chan) == CarlifeAudio.CH_MEDIA) releaseHuPause("AA MEDIA START")
        if (carlifeChannel(chan) == CarlifeAudio.CH_TTS) ttsPendingStop = false
        if (carlifeChannel(chan) == CarlifeAudio.CH_TTS && ttsStopTimer.cancel()) {
            log("BRIDGE TTS STOP canceled: SPEECH START before ${TTS_STOP_DELAY_MS} ms elapsed, not repeating INIT", true)
        }
    }

    @Synchronized
    override fun onAudioData(chan: Int, pcm: ByteArray, ptsUs: Long) {
        val ch = carlifeChannel(chan)
        if (ch == null || !audioViaUsb || !carlifeStarted) {
            audioDropped++
            if (audioDropped <= 2 || audioDropped % 500 == 0L) {
                val why = when {
                    ch == null -> "SYSTEM channel"
                    !audioViaUsb -> "USB audio disabled/BT"
                    else -> "CarLife not started yet"
                }
                log("BRIDGE AA audio ch$chan ${pcm.size} B not forwarded ($why), total dropped $audioDropped", false)
            }
            return
        }
        if (ch == CarlifeAudio.CH_TTS && (vrReply || (huVwCns2Delphi && voice && micModeProvider() != MicMode.PHONE))) {
            sendVrReply(chan, pcm)
            return
        }
        if (ch == CarlifeAudio.CH_TTS) {
            if (ttsStopTimer.cancel()) log("BRIDGE TTS STOP canceled: ch$chan data before ${TTS_STOP_DELAY_MS} ms elapsed, not repeating INIT", true)
        } else if (!admitMedia()) {
            return
        }
        if (audioInited[ch] != true) {
            val setting = if (ch == CarlifeAudio.CH_MEDIA) musicRateProvider() else MusicRate.AUTO
            val rate = when {
                ch != CarlifeAudio.CH_MEDIA -> 16000
                huPioneerRm56 -> MEDIA_RATE_PIONEER_RM56    // regardless of setting: HU USB cannot handle video and music together
                else -> setting.hz ?: if (huHyundaiCn7) MEDIA_RATE_CN7 else MEDIA_RATE
            }
            val channels = if (ch == CarlifeAudio.CH_MEDIA) 2 else 1
            if (ch == CarlifeAudio.CH_TTS && NAVI_STATUS_ENABLED) {
                ttsNaviHeld = true
                // like MD: send MODULE_STATUS NAVI=1 before TTS and keep it active
                if (!naviSent && link.sendModuleStatus(CarlifeAudio.MODULE_NAVI, 1)) {
                    naviSent = true
                    naviRaised()
                    log("BRIDGE CarLife MODULE_STATUS NAVI=1 (before TTS INIT)", true)
                }
            }
            if (ch == CarlifeAudio.CH_TTS && huVwCns2Delphi && naviSent) {
                val wait = TTS_INIT_AFTER_NAVI_MS - (clockMs() - naviRaisedAt)
                if (ttsInitTimer.pending || wait > 0) {
                    if (!ttsInitTimer.pending) {
                        log("BRIDGE TTS INIT $wait ms after NAVI=1 (h425), buffering speech", true)
                        ttsInitTimer.start(wait) { flushTtsPending() }
                    }
                    ttsPendingChan = chan
                    ttsPending.add(pcm.copyOf())
                    return
                }
            }
            if (!link.sendAudio(ch, CarlifeAudio.initType(ch), CarlifeAudio.initBody(rate, channels, 16))) {
                audioDropped++
                return
            }
            audioInited[ch] = true
            log("BRIDGE CarLife ${chName(ch)} INIT ${rate} Hz ${channels} ch 16-bit (0x%08x)".format(CarlifeAudio.initType(ch)), true)
            if (ch == CarlifeAudio.CH_TTS) {
                val prerollMs = ttsPrerollProvider().ms ?: if (huVw20082120) TTS_PREROLL_MS else 0
                if (prerollMs > 0) sendTtsPreroll(prerollMs)
                ttsPackets = 0
                mediaGuard = false
                mediaReleaseTimer.cancel()
            } else {
                mediaPaused = false
                mediaGateDrops = 0
                // rate is fixed at MEDIA INIT; each new INIT starts a fresh stream
                resampler = if (rate == MEDIA_RATE) null else resampler?.takeIf { it.outRate == rate }?.also { it.reset() } ?: MusicResampler(rate)
                if (rate != MEDIA_RATE && rate != mediaRateLogged) {
                    val why = when {
                        huPioneerRm56 -> "auto: Pioneer RM56E8B"
                        setting.hz != null -> "setting"
                        else -> "auto: Hyundai CN7"
                    }
                    log("BRIDGE music $rate Hz, resampling $MEDIA_RATE→$rate ($why)", true)
                }
                mediaRateLogged = rate
                musicStatus(1)
            }
        }
        var out = pcm
        if (ch == CarlifeAudio.CH_MEDIA) {
            val eq = eqProvider()
            if (eq != eqLogged) {
                eqLogged = eq
                log("BRIDGE EQ: ${if (eq.isFlat) "no processing" else "bands ${eq.bandsCsv()} dB, preamp ${eq.preamp} dB"}", false)
            }
            equalizer.update(eq)
            equalizer.process(pcm)
            val rs = resampler
            if (rs != null) {
                out = rs.process(pcm)
                if (out.isEmpty()) return
            }
        }
        val chunkMax = when (ch) {
            CarlifeAudio.CH_MEDIA -> mediaChunkProvider().bytes ?: CarlifeAudio.MAX_CHUNK
            CarlifeAudio.CH_TTS -> voiceChunkMax()
            else -> CarlifeAudio.MAX_CHUNK
        }
        if (ch == CarlifeAudio.CH_MEDIA && chunkMax != mediaChunkLogged) {
            mediaChunkLogged = chunkMax
            log("BRIDGE music: packets of $chunkMax B (setting)", true)
        }
        var off = 0
        while (off < out.size) {
            val n = minOf(chunkMax, out.size - off)
            val chunk = if (off == 0 && n == out.size) out else out.copyOfRange(off, off + n)
            val sent = if (desktopInputEnabled && ch == CarlifeAudio.CH_MEDIA)
                link.sendAudioAt(ch, CarlifeAudio.dataType(ch), chunk, ptsUs + off * 1_000_000L / (mediaRateLogged * 4L))
            else link.sendAudio(ch, CarlifeAudio.dataType(ch), chunk)
            if (!sent) {
                audioDropped++
            } else {
                audioBytes += n
                AaState.audioBytes = audioBytes
            }
            off += n
        }
        val c = (audioLogged[ch] ?: 0L) + 1
        audioLogged[ch] = c
        if (c <= 2 || c % 200 == 0L) log("BRIDGE AA audio ch$chan ${pcm.size} B -> CarLife ${chName(ch)} (#$c, total ${audioBytes / 1024} KiB)", false)
        if (ch == CarlifeAudio.CH_TTS && ++ttsPackets <= TTS_DIAG_PACKETS) {
            val (peak, rms) = CarlifeAudio.pcm16Stats(pcm)
            log("BRIDGE TTS packet #$ttsPackets: ${pcm.size} B, peak=$peak rms=%.1f${if (peak == 0) " (ALL ZEROS)" else ""}".format(rms), false)
        }
    }

    @Synchronized
    override fun onAudioStop(chan: Int) {
        val ch = carlifeChannel(chan) ?: return
        log("BRIDGE AA audio STOP ch$chan", true)
        if (ch == CarlifeAudio.CH_TTS && ttsInitTimer.pending) {
            ttsPendingStop = true
            log("BRIDGE TTS STOP after flushing buffered speech (${ttsPending.sumOf { it.size }} B)", true)
            return
        }
        if (vrReply && ch == CarlifeAudio.CH_TTS) {
            vrReply = false
            link.sendAudio(CarlifeAudio.CH_VR, CarlifeAudio.VR_STOP, ByteArray(0))
            log("BRIDGE CarLife VR STOP (0x%08x)".format(CarlifeAudio.VR_STOP), true)
            vrModuleOff("last VR STOP after voice session")
            return
        }
        if (ch == CarlifeAudio.CH_MEDIA) {
            requestMediaPause("AA STOP ch$chan")
        } else if (TTS_DEBOUNCE_ENABLED) {
            if (audioInited[ch] == true && !ttsStopTimer.pending) {
                log("BRIDGE CarLife TTS STOP deferred by ${TTS_STOP_DELAY_MS} ms", true)
                ttsStopTimer.start(TTS_STOP_DELAY_MS) { ttsStopNow() }
            }
        } else {
            stopAudio(ch)
        }
    }

    /**
     * AA speech during a voice session -> VR channel (VR_INIT 16 kHz mono, VR_DATA), like the Baidu assistant response.
     * VW CNS2 Delphi (h425) does not play assistant speech received on TTS immediately after microphone recording.
     */
    private fun sendVrReply(chan: Int, pcm: ByteArray) {
        if (!vrReply) {
            if (audioInited[CarlifeAudio.CH_TTS] == true) stopAudio(CarlifeAudio.CH_TTS)
            if (!link.sendAudio(CarlifeAudio.CH_VR, CarlifeAudio.VR_INIT, CarlifeAudio.initBody(16000, 1, 16))) {
                audioDropped++
                return
            }
            vrReply = true
            ttsPackets = 0
            log("BRIDGE CarLife VR INIT 16000 Hz 1 ch 16-bit (0x%08x): AA speech ch$chan in voice session".format(CarlifeAudio.VR_INIT), true)
        }
        val chunkMax = voiceChunkMax()
        var off = 0
        while (off < pcm.size) {
            val n = minOf(chunkMax, pcm.size - off)
            val chunk = if (off == 0 && n == pcm.size) pcm else pcm.copyOfRange(off, off + n)
            if (!link.sendAudio(CarlifeAudio.CH_VR, CarlifeAudio.VR_DATA, chunk)) audioDropped++ else audioBytes += n
            off += n
        }
        AaState.audioBytes = audioBytes
        if (++ttsPackets <= TTS_DIAG_PACKETS) log("BRIDGE VR packet #$ttsPackets: ${pcm.size} B", false)
    }

    /**
     * h425: after a VR channel response, VW CNS2 Delphi leaves volume controls on the voice channel until the cable
     * is reconnected. MODULE_STATUS VR=0 is sent when the microphone closes, but the VR response follows it: repeat VR=0
     * once both the AA voice session has ended and the VR stream has closed.
     */
    private fun vrModuleOff(why: String) {
        if (!huVwCns2Delphi || voice || vrReply) return
        if (link.sendModuleStatus(CarlifeAudio.MODULE_VR, 0)) log("BRIDGE CarLife MODULE_STATUS VR=0 ($why)", true)
    }

    // --- Assistant voice session: pause MEDIA, do not forward data; exit with batch smoothing 2/2/1/2/2 ---
    @Synchronized
    override fun onVoiceSession(status: Int) {
        if (!VOICE_SESSION_ENABLED) return
        when (status) {
            1 -> {
                val cancelled = voiceExitTimer.cancel()
                if (!voice) {
                    voice = true
                    log("BRIDGE voice session: start, MEDIA paused, not forwarding MEDIA data", true)
                    requestMediaPause("voice session")
                } else if (cancelled) {
                    log("BRIDGE voice session: exit canceled (status=1 again)", true)
                }
            }
            2 -> if (voice && !voiceExitTimer.pending) {
                voiceExitTimer.start(VOICE_EXIT_DELAY_MS) {
                    voice = false
                    log("BRIDGE voice session: exit, MEDIA will restart via INIT on first data", true)
                    vrModuleOff("voice session exit")
                }
            }
            else -> log("BRIDGE voice session: unknown status=$status, ignored", false)
        }
    }

    // --- MEDIA control packets (PAUSE) are queued: not while TTS is initialized or before TTS_STOP+300 ms ---
    private fun mediaBlocked() = TTS_DEBOUNCE_ENABLED && (audioInited[CarlifeAudio.CH_TTS] == true || mediaGuard)

    /** Desired MEDIA state = paused: immediately, or after TTS_STOP+300 ms if TTS is busy. */
    private fun requestMediaPause(why: String) {
        if (audioInited[CarlifeAudio.CH_MEDIA] != true) {
            pendingMediaPause = false
            return
        }
        if (mediaBlocked()) {
            pendingMediaPause = true
            log("BRIDGE MEDIA pause deferred ($why): TTS busy, applying after TTS_STOP+${MEDIA_AFTER_TTS_MS} ms", true)
            return
        }
        pendingMediaPause = false
        pauseMedia(why)
    }

    private fun pauseMedia(why: String) {
        if (!MEDIA_PAUSE_ENABLED) {
            stopAudio(CarlifeAudio.CH_MEDIA)
            return
        }
        audioInited[CarlifeAudio.CH_MEDIA] = false
        mediaPaused = true
        link.sendAudio(CarlifeAudio.CH_MEDIA, CarlifeAudio.MEDIA_PAUSE, ByteArray(0))
        log("BRIDGE CarLife MEDIA PAUSE (0x%08x), $why".format(CarlifeAudio.MEDIA_PAUSE), true)
        musicStatus(0)
    }

    /** Speech packet size explicitly configured or selected for the HU; null = as supplied by AA (Auto on other HUs). */
    private fun voiceChunkOverride(): Int? = voiceChunkProvider().bytes ?: if (huVwCns2Delphi) VOICE_CHUNK_DELPHI else null

    /** Speech packet size (VR response and TTS) for the current send; log value changes once. */
    private fun voiceChunkMax(): Int {
        val size = voiceChunkOverride() ?: CarlifeAudio.MAX_CHUNK
        if (size != voiceChunkLogged) {
            voiceChunkLogged = size
            log("BRIDGE voice: packets of $size B (${if (voiceChunkProvider().bytes != null) "setting" else "HU auto"})", true)
        }
        return size
    }

    /**
     * Silence immediately after TTS_INIT (VW CNS3 20082122, h222: hiss at the start of a prompt). Baidu buffers a phrase
     * and sends it in 4096 B chunks faster than real time (NaviTTSController.splitAndSendTTSData), giving the HU
     * a buffer reserve; AA sends speech in real time from the first packet, with no reserve. Zeros let the HU open
     * the audio path in silence and keep the buffer [ms] ahead until the phrase ends. Zero chunks use the speech
     * packet size when specified (setting or auto-1024 on Delphi), otherwise TTS_PREROLL_CHUNK.
     */
    private fun sendTtsPreroll(ms: Int) {
        val zeros = ByteArray((ms * TTS_BYTES_PER_SEC / 1000) and 1.inv())
        val chunkMax = voiceChunkOverride() ?: TTS_PREROLL_CHUNK
        var off = 0
        while (off < zeros.size) {
            val n = minOf(chunkMax, zeros.size - off)
            if (!link.sendAudio(CarlifeAudio.CH_TTS, CarlifeAudio.TTS_DATA, zeros.copyOfRange(off, off + n))) {
                log("BRIDGE TTS pre-roll: queue full, sent ${off * 1000 / TTS_BYTES_PER_SEC} of $ms ms", true)
                return
            }
            off += n
        }
        log("BRIDGE TTS pre-roll $ms ms of silence (${zeros.size} B) after INIT", true)
    }

    /** Timer [ttsInitTimer] expired: buffered speech follows the normal path (INIT, pre-roll, data), then deferred STOP. */
    private fun flushTtsPending() {
        val chunks = ttsPending.toList()
        ttsPending.clear()
        val stop = ttsPendingStop
        ttsPendingStop = false
        log("BRIDGE TTS: flushing buffered speech ${chunks.sumOf { it.size }} B (${chunks.size} packets)", true)
        for (c in chunks) onAudioData(ttsPendingChan, c, 0)
        if (stop) onAudioStop(ttsPendingChan)
    }

    private fun dropTtsPending() {
        ttsInitTimer.cancel()
        ttsPending.clear()
        ttsPendingStop = false
    }

    /** Actual TTS_STOP (debounce timer); MEDIA packets wait another MEDIA_AFTER_TTS_MS afterward. */
    private fun ttsStopNow() {
        stopAudio(CarlifeAudio.CH_TTS)
        mediaGuard = true
        mediaReleaseTimer.start(MEDIA_AFTER_TTS_MS) {
            mediaGuard = false
            if (pendingMediaPause) {
                pendingMediaPause = false
                if (audioInited[CarlifeAudio.CH_MEDIA] == true) pauseMedia("deferred pause after TTS")
            }
        }
    }

    /**
     * VW CNS2 Delphi (h425): on an incoming call the HU switches to its own call and stops accepting MEDIA. Remaining AA music (~3 s before
     * MEDIA_STOP) clogged the shared USB stream: video and audio stalled for ~20 s, sometimes EIO. If music was paused beforehand,
     * no problem occurred (Dmitry, log 24.10 22:13). Therefore pause MEDIA immediately on a call and do not forward trailing data until AA plays.
     */
    @Synchronized
    private fun muteMediaOnCall(why: String) {
        if (!huVwCns2Delphi || huPausedAa || !carlifeStarted) return
        val call = currentCall()
        if (call == PhoneCall.IDLE) return
        muteMedia(call, why)
    }

    /** Core of [muteMediaOnCall]: call already recognized; discard remaining MEDIA_DATA from the USB queue before it clogs the HU. */
    private fun muteMedia(call: PhoneCall, why: String) {
        huPausedAa = true
        callPausedAa = true
        resumeOnHuMusic = false
        val dropped = link.dropQueuedMedia()
        log("BRIDGE call ${call.name} ($why): MEDIA paused, not forwarding trailing AA music, MEDIA_DATA discarded from USB queue: $dropped (h425)", true)
        requestMediaPause("phone call")
    }

    /**
     * Call state from TelephonyManager (CALL_STATE_*: 0 IDLE, 1 RINGING, 2 OFFHOOK), called by CarLifeSession before
     * the HU reports a call. On Delphi, RINGING/OFFHOOK immediately mutes MEDIA without waiting for AA player or AudioManager.mode changes.
     * IDLE after our call-induced pause: if AA is playing, release the pause ourselves; a play event may never arrive
     * if the call ended before the player stopped.
     */
    @Synchronized
    fun onPhoneCallState(state: Int) {
        val call = when (state) {
            CallStateSource.RINGING -> PhoneCall.RINGING
            CallStateSource.OFFHOOK -> PhoneCall.ACTIVE
            else -> PhoneCall.IDLE
        }
        val prev = telephonyCall
        telephonyCall = call
        if (prev == call) return
        if (call != PhoneCall.IDLE) {
            when {
                !huVwCns2Delphi -> log("BRIDGE call ${call.name} (telephony): not VW CNS2 Delphi, leaving MEDIA unchanged", true)
                !carlifeStarted -> log("BRIDGE call ${call.name} (telephony): CarLife not started yet, nothing to mute", true)
                huPausedAa -> log("BRIDGE call ${call.name} (telephony): MEDIA already paused", true)
                else -> muteMedia(call, "telephony")
            }
        } else if (callPausedAa) {
            if (meta.playing) releaseHuPause("call ended, AA player is playing")
            else log("BRIDGE call ended: AA player stopped, keeping MEDIA paused until play", true)
        } else if (prev != null) {
            log("BRIDGE call ended (telephony): MEDIA pause was not caused by the call, leaving unchanged", false)
        }
    }

    /** Whether to forward MEDIA_DATA; false = data discarded (voice / waiting for INIT after TTS). */
    private fun admitMedia(): Boolean {
        val why = when {
            VOICE_SESSION_ENABLED && voice -> "voice session active"
            huPausedAa -> "HU on its own source, AA paused (buffer tail)"
            audioInited[CarlifeAudio.CH_MEDIA] != true && mediaBlocked() -> "TTS busy, MEDIA waiting for INIT"
            else -> null
        }
        if (why != null) {
            mediaGateDrops++
            if (mediaGateDrops == 1L || mediaGateDrops % 500 == 0L) log("BRIDGE AA audio MEDIA data dropped: $why (#$mediaGateDrops)", false)
            return false
        }
        if (pendingMediaPause) {
            pendingMediaPause = false
            log("BRIDGE deferred MEDIA pause canceled: data flowing again", true)
        }
        return true
    }

    private fun musicStatus(status: Int) {
        if (MODULE_MUSIC_ENABLED) link.sendModuleStatus(CarlifeAudio.MODULE_MUSIC, status)
    }

    /** AA player state changed (ch9). Use it for MUSIC only when audio is not via USB; otherwise MEDIA INIT/PAUSE owns it. */
    private fun musicByState(playing: Boolean) {
        if (playing) releaseHuPause("AA started playing")
        else {
            log("BRIDGE AA player stopped: our KEYCODE $KEYCODE_MEDIA_PAUSE ${ago(lastPauseKeyMs)}, user input ${ago(lastUserInputMs)}, BT HFP ${ago(lastHfpConnectMs)}", true)
            muteMediaOnCall("AA player stopped")
        }
        if (audioViaUsb || !MODULE_MUSIC_ENABLED || !carlifeStarted) return
        if (link.sendModuleStatus(CarlifeAudio.MODULE_MUSIC, if (playing) 1 else 0)) {
            log("BRIDGE CarLife MODULE_STATUS MUSIC=${if (playing) 1 else 0} (AA player, audio not via USB)", true)
        }
    }

    /** Route holds/releases NAVI. NAVI=0 is sent only when TTS is no longer holding it either. */
    private fun routeNavi(on: Boolean) {
        if (!ROUTE_NAVI_STATUS_ENABLED) {
            routeNaviHeld = false
            if (on) log("BRIDGE route: not sending MODULE_STATUS NAVI=1 (only around TTS)", false)
            return
        }
        if (huDesayG6S) {
            routeNaviHeld = false
            if (on) log("BRIDGE route: not sending MODULE_STATUS NAVI=1 (Desay G6S: mutes radio)", false)
            return
        }
        routeNaviHeld = on
        if (on) naviEndPending = false
        if (on && !naviSent) {
            if (link.sendModuleStatus(CarlifeAudio.MODULE_NAVI, 1)) {
                naviSent = true
                naviRaised()
                log("BRIDGE CarLife MODULE_STATUS NAVI=1 (route)", true)
            }
        } else if (!on && naviSent && !ttsNaviHeld) {
            naviSent = false
            link.sendModuleStatus(CarlifeAudio.MODULE_NAVI, 0)
            log("BRIDGE CarLife MODULE_STATUS NAVI=0 (route ended)", true)
        } else if (!on && naviSent) {
            naviEndPending = true
            log("BRIDGE route ended, TTS holding NAVI=1", false)
        }
    }

    private fun stopAudio(ch: Int) {
        if (ch == CarlifeAudio.CH_TTS) {
            ttsStopTimer.cancel()
            dropTtsPending()
        }
        val wasInited = audioInited[ch] == true
        if (wasInited || (ch == CarlifeAudio.CH_MEDIA && mediaPaused)) {
            audioInited[ch] = false
            if (ch == CarlifeAudio.CH_MEDIA) {
                mediaPaused = false
                if (wasInited) musicStatus(0)
            }
            link.sendAudio(ch, CarlifeAudio.stopType(ch), ByteArray(0))
            log("BRIDGE CarLife ${chName(ch)} STOP (0x%08x)".format(CarlifeAudio.stopType(ch)), true)
        }
        if (ch == CarlifeAudio.CH_TTS) releaseTtsNavi()
    }

    /**
     * TTS ended: it no longer needs NAVI. If the route already ended (the final "You have arrived" played
     * after INACTIVE), send NAVI=0 here; otherwise the instrument cluster stays in navigation until the session ends.
     */
    private fun releaseTtsNavi() {
        ttsNaviHeld = false
        if (naviEndPending && naviSent && !routeNaviHeld) {
            naviEndPending = false
            naviSent = false
            link.sendModuleStatus(CarlifeAudio.MODULE_NAVI, 0)
            log("BRIDGE CarLife MODULE_STATUS NAVI=0 (TTS ended, no route)", true)
        }
    }

    /** Reset CarLife session audio state (START / close): link is already new or dead, do not send anything. */
    private fun resetAudio() {
        audioInited.clear()
        ttsStopTimer.cancel()
        dropTtsPending()
        mediaReleaseTimer.cancel()
        naviSent = false
        naviEndPending = false
        ttsNaviHeld = false
        mediaPaused = false
        mediaGuard = false
        pendingMediaPause = false
        mediaGateDrops = 0
    }

    private fun stopAllAudio(why: String) {
        ttsStopTimer.cancel()
        mediaReleaseTimer.cancel()
        voiceExitTimer.cancel()
        voice = false
        mediaGuard = false
        pendingMediaPause = false
        if (audioInited.values.any { it } || mediaPaused) log("BRIDGE stopping CarLife audio: $why", true)
        stopAudio(CarlifeAudio.CH_MEDIA)
        stopAudio(CarlifeAudio.CH_TTS)
        ttsNaviHeld = false
        if (naviSent && !routeNaviHeld) {
            naviSent = false
            link.sendModuleStatus(CarlifeAudio.MODULE_NAVI, 0)
            log("BRIDGE CarLife MODULE_STATUS NAVI=0", true)
        }
    }

    // --- AA metadata ---
    @Synchronized
    override fun onMediaStatus(s: AaMediaStatus) = meta.onMediaStatus(s)

    @Synchronized
    override fun onMediaMetadata(m: AaMediaMetadata) = meta.onMediaMetadata(m)

    @Synchronized
    override fun onNavCluster(start: Boolean) = meta.onNavCluster(start)

    @Synchronized
    override fun onNavStatus(status: Int) = meta.onNavStatus(status)

    @Synchronized
    override fun onNavTurn(t: AaNavTurn) = meta.onNavTurn(t)

    @Synchronized
    override fun onNavDistance(d: AaNavDistance) = meta.onNavDistance(d)

    @Synchronized fun onMusicSourceSelected(from: CarlifeLink) {
        if (link === from && huHonda && carlifeStarted) meta.replayActiveMusic()
    }

    @Synchronized fun onDesktopMedia(from: CarlifeLink, status: AaMediaStatus?, metadata: AaMediaMetadata?) {
        if (link === from) meta.onDesktopMedia(status, metadata)
    }

    @Synchronized fun onDesktopNavigation(from: CarlifeLink, turn: AaNavTurn?, distance: AaNavDistance?) {
        if (link === from) meta.onDesktopNavigation(turn, distance)
    }

    @Synchronized fun onNavigationStreetNames(from: CarlifeLink, enabled: Boolean) {
        if (link === from) meta.setStreetNamesEnabled(enabled)
    }

    @Synchronized fun refreshDesktopNavigation(from: CarlifeLink) {
        if (link === from && carlifeStarted) meta.refreshDesktopNavigation()
    }

    // --- AA video ---
    @Synchronized
    override fun onCodecConfig(annexB: ByteArray) {
        if (desktopSurfaceEnabled) return
        aaVideoSeen = true
        aaConfig = AnnexB.normalize(annexB)
        log("BRIDGE AA CODEC_CONFIG ${annexB.size} B nal=${AnnexB.nalTypes(aaConfig!!)}", true)
        logSps("AA", aaConfig!!)
        if (carlifeStarted) transcoder?.feedConfig(aaConfig!!)
        splicer?.onConfig(aaConfig!!)
        refDecoder?.feedConfig(aaConfig!!)
    }

    @Synchronized
    override fun onFrame(annexB: ByteArray, ptsUs: Long) {
        if (desktopSurfaceEnabled) return
        aaVideoSeen = true
        AaState.frames.incrementAndGet()
        AaState.bytes += annexB.size
        if (splicePendingSeq != 0L && spliceHold) {
            spliceHeld.add(annexB)              // local IDR is built from the last picture: new frames wait for it
            return
        }
        aaFrame(annexB, ptsUs)
    }

    private fun aaFrame(annexB: ByteArray, ptsUs: Long) {
        if (desktopInputEnabled && desktopVideoError != null) {
            drop("desktop video stopped after encoder failure")
            return
        }
        // local IDR: reference-picture decoder and header parser see every AA frame, even before START
        val spliced = if (spliceOn) spliceTrack(AnnexB.normalize(annexB)) else null
        if (!carlifeStarted) {
            drop("CarLife has not sent START yet")
            return
        }
        val b = spliced ?: AnnexB.normalize(annexB)
        val types = AnnexB.nalTypes(b)
        val frameAt = clockMs()
        aaFrameGapMs = if (lastAaFrameAt > 0) frameAt - lastAaFrameAt else Long.MAX_VALUE
        lastAaFrameAt = frameAt
        aaFrames++
        val t = transcoder
        if (t != null) {
            feedTranscoder(t, b, types, ptsUs)
            return
        }
        if (spliceOn && spliceReplaceNow(b, types)) return
        passthroughFrame(b, types)
        if (spliceOn) spliceRequest(fromFrame = true)
    }

    /**
     * When a local IDR is due and AA is sending frames, withhold this frame and send the local IDR built from its picture instead.
     * Otherwise the IDR adds an extra frame after its own picture, accumulating in an HU that displays frames at a fixed rate.
     * During motion, also withhold [spliceDrop] frames before the IDR picture ([spliceDropped]); the IDR replaces
     * all of them. On failure (static image, rejection, timeout), send them unchanged before the remaining frames.
     */
    private fun spliceReplaceNow(b: ByteArray, types: List<Int>): Boolean {
        if (!gotIdr || 5 in types || splicePendingSeq != 0L) {
            spliceFlushDropped()
            return false
        }
        if (spliceDropped.size < spliceDrop) {
            if (spliceDropped.isEmpty()) {
                if (aaFrameGapMs >= SPLICE_QUIET_MS || !spliceDue(clockMs())) return false
                spliceDroppedAt = clockMs()
            } else if (aaFrameGapMs >= SPLICE_QUIET_MS) {
                spliceFlushDropped()
                return false
            }
            spliceDropped.add(b)
            return true
        }
        spliceRequest(fromFrame = true)
        if (splicePendingSeq == 0L || !spliceHold || splicePendingSeq != spliceLastSeq) {
            spliceFlushDropped()
            return false
        }
        spliceReplaced = b
        return true
    }

    /** AA frames dropped for a local IDR still go to the HU if there will be no IDR: in order, already processed by the splicer. */
    private fun spliceFlushDropped() {
        if (spliceDropped.isEmpty()) return
        val frames = ArrayList(spliceDropped)
        spliceDropped.clear()
        latStats.dropUndone++
        if (carlifeStarted) for (f in frames) passthroughFrame(f, AnnexB.nalTypes(f))
    }

    private fun passthroughFrame(b: ByteArray, types: List<Int>) {
        if (!gotIdr) {
            if (5 !in types) {
                drop("P-frame before IDR nal=$types")
                return
            }
            val payload = spsCrop(if (AnnexB.startsWithSps(b) && 8 in types) b else {
                val cfg = aaConfig
                if (cfg == null) {
                    drop("IDR without SPS/PPS or CODEC_CONFIG")
                    return
                }
                AnnexB.glue(cfg, b)
            })
            val takeover = active != Source.AA
            if (!(if (takeover) link.sendVideoTakeover(payload) else link.sendVideo(payload))) {
                drop("first IDR rejected by CarLife (queue full/closed)")
                return
            }
            gotIdr = true
            waitSince = 0
            sent++
            idrSent++
            lastIdrSentMs = clockMs()
            latStats.sent(lastIdrSentMs, own = false)
            // h529 (Vezel): HU sometimes loses the first AA IDR immediately after the placeholder IDR, leaving a black screen until the next AA IDR (~60 s).
            // Log 211335: also occurs without cropping (R1080), so repeat IDR in every passthrough mode and on every HU,
            // but only once per CarLife session: after PAUSE/START it would cause unnecessary disruption (0.9 s freeze).
            // With local IDR no repeat is needed, but tick decides this: the decoder has not produced any pictures yet.
            if (!sessionKickDone) {
                sessionKickDone = true
                spsCropKickAt = lastIdrSentMs + SPS_CROP_KICK_MS
                spsCropKickBase = lastIdrSentMs
                spsCropKickDeferred = false
            }
            h295IdrSeen(b, payload)
            if (active != Source.AA) {
                active = Source.AA
                log("BRIDGE source -> AA (first IDR ${payload.size} B, nal=${AnnexB.nalTypes(payload)})", true)
                link.hidePlaceholder()
            } else {
                log("BRIDGE IDR -> CarLife ${payload.size} B nal=${AnnexB.nalTypes(payload)} (SPS/PPS ${if (payload.size != b.size) "prepended" else "in frame"})", true)
            }
            AaState.status = "bridge: AA -> CarLife"
            return
        }
        val out = h295Prepare(b, types).let { if (5 in types) spsCrop(it) else it }
        if (!link.sendVideo(out)) {
            // frame lost: HU decoder will lose synchronization; wait for a new IDR
            gotIdr = false
            waitSince = clockMs()
            drop("frame rejected by CarLife, waiting for new IDR")
            return
        }
        sent++
        latStats.sent(clockMs(), own = false)
        if (5 in types) {
            idrSent++
            lastIdrSentMs = clockMs()
            h295IdrSeen(b, out)
        }
        AaState.bridgeSent = sent
    }

    private fun drop(why: String) {
        dropped++
        AaState.bridgeDropped = dropped
        dropLogged++
        if (dropLogged <= 3 || dropLogged % 100 == 0L) log("BRIDGE AA frame dropped (#$dropped): $why", false)
    }

    /** Every 0.5 s: request a keyframe if no IDR arrives long after START; local IDR on a static screen. */
    fun tick() {
        tickLocked()
        spliceRun()                                    // build IDR outside the core lock
    }

    @Synchronized
    private fun tickLocked() {
        logStats()
        if (!carlifeStarted) return
        if (desktopSurfaceEnabled) return // Direct input has no upstream compressed stream to recover.
        val now = clockMs()
        if (spliceOn) spliceTick(now)
        latStats.logIfDue(now)
        h295GiveUp(now)
        if (spsCropKickAt != NEVER && now >= spsCropKickAt && spliceKickNeeded(now)) {
            spsCropKickAt = NEVER
            lastKeyframeRequest = now
            keyframeRequests++
            log("BRIDGE repeat keyframe ${SPS_CROP_KICK_MS} ms after the first (HU may have lost it during placeholder -> AA transition)", true)
            peer?.requestKeyFrame()
        }
        if (gotIdr || !aaVideoSeen) return
        if (waitSince == 0L) waitSince = now
        if (now - waitSince >= KEYFRAME_WAIT_MS && now - lastKeyframeRequest >= KEYFRAME_RETRY_MS) {
            lastKeyframeRequest = now
            keyframeRequests++
            log("BRIDGE waiting for AA IDR ${(now - waitSince) / 1000.0} s: requesting keyframe (VideoFocus NATIVE -> PROJECTED) #$keyframeRequests", true)
            peer?.requestKeyFrame()
        }
    }

    /**
     * h529 repeat IDR from AA or local IDR. If a local IDR was already sent after the session's first IDR, no repeat is needed. If insertion works
     * (decoder produces pictures) but no local IDR has been sent yet, wait another [SPLICE_KICK_GRACE_MS] once. Otherwise repeat as in h529.
     */
    private fun spliceKickNeeded(now: Long): Boolean {
        if (spliceLastSentAt != NEVER && spliceLastSentAt > spsCropKickBase) {
            log("BRIDGE repeat keyframe from AA not needed: local IDR already sent", true)
            spsCropKickAt = NEVER
            return false
        }
        if (spliceWorks && !spsCropKickDeferred) {
            spsCropKickDeferred = true
            spsCropKickAt = now + SPLICE_KICK_GRACE_MS
            return false
        }
        return true
    }

    // --- local IDR in passthrough (IdrSplice) ---
    private var splicer: IdrSplicer? = null
    private var refDecoder: RefPictureDecoder? = null
    private var refDecoderFailed = false
    @Volatile private var spliceLastSeq = 0L           // sequence number of the last AA picture processed by the splicer
    @Volatile private var refOutSeq = 0L               // last picture at decoder output (copied or not)
    @Volatile private var refPic: IdrSplice.Picture? = null
    @Volatile private var refPicSeq = 0L
    @Volatile private var splicePendingSeq = 0L        // picture for local IDR: waiting for decoder or building; 0 = none
    private var splicePendingAt = 0L
    private var spliceHold = false                     // AA frames wait for IDR (AA sending frames); otherwise build in background
    private var spliceBuilding = false
    private var spliceNotBefore = NEVER                // earliest next attempt (after failure, miss or timeout)
    private var spliceBlockLogged: String? = null
    private val spliceHeld = ArrayList<ByteArray>()     // AA frames received while building a local IDR (spliceHold)
    private var spliceReplaced: ByteArray? = null       // AA frame to be replaced by local IDR, already processed by splicer
    private val spliceDropped = ArrayList<ByteArray>()  // AA frames before the local IDR picture that it replaces (spliceDrop), already spliced
    private var spliceDroppedAt = 0L
    private val guModel = GuQueueModel()
    private val latStats = LatencyStats()
    private var spliceLastSentAt = NEVER               // when the last local IDR was sent to the HU
    private var spliceMisses = 0                       // consecutive missing decoder pictures
    private var spliceBackoffUntil = NEVER             // pause after [SPLICE_MAX_MISSES] misses: do not attempt local IDR until then
    private var spliceBackoffs = 0                     // number of such pauses in the AA session
    private var refLagSince = NEVER                    // when decoder started lagging AA frames by more than 2 without progress
    private var refLagOutSeq = 0L                      // refOutSeq at start of lag: if it advances, decoder is alive
    private var spliceDisabled: String? = null          // insertion unavailable until AA session ends (reason)
    private var aaFrameGapMs = Long.MAX_VALUE          // gap before the last AA frame
    private var builder: IdrBuilder? = null
    private val spliceStats = SpliceStats()

    /** Local IDR build thread; null = own thread, created on first build. Tests use an executor on the same thread. */
    var spliceExecutor: Executor? = null

    /** Pool for IDR slices; null = own pool of [SPLICE_SLICES] threads. */
    var spliceSlicePool: ExecutorService? = null

    private val spliceOn: Boolean get() = spliceMs > 0 && !transcodeEnabled

    /**
     * Local IDR is actually possible: decoder has produced a picture, stream is suitable, and the pause after misses has ended. Then
     * no repeat AA IDR (disruption) is needed. During a pause or decoder stall return false: h529 and h295 act as fallback.
     */
    internal val spliceWorks: Boolean
        get() = spliceOn && spliceDisabled == null && refDecoder != null && refPicSeq > 0 &&
            clockMs() >= spliceBackoffUntil && splicer?.blocker() == null

    /** AA frame through splicer (frame_num/POC after local IDR) and into the reference-picture decoder. */
    private fun spliceTrack(b: ByteArray): ByteArray {
        val sp = splicer ?: IdrSplicer().also { s ->
            splicer = s
            aaConfig?.let { s.onConfig(it) }
        }
        val out = sp.process(b)
        spliceLastSeq = sp.seq
        var d = refDecoder
        if (d == null && !refDecoderFailed) {
            d = refDecoderFactory?.invoke(this)
            if (d == null) {
                refDecoderFailed = true
                log("BRIDGE local IDR: reference picture decoder unavailable, insertion disabled", true)
            } else {
                refDecoder = d
                aaConfig?.let { d.feedConfig(it) }
                log("BRIDGE local IDR: enabled, every ${spliceMs} ms (passthrough)", true)
            }
        }
        d?.feed(b, sp.seq)
        return out
    }

    /**
     * Whether to replace the last AA picture with local IDR: periodically, or immediately if HU has no IDR (with a pause between attempts).
     * IDR must directly follow its own picture; otherwise HU continues AA P-frames from a different frame and the moving picture becomes corrupted.
     * Therefore, if AA sends frames (gap before frame less than [SPLICE_QUIET_MS]), frames wait for the build (no longer than
     * [SPLICE_HOLD_MAX_MS]); on a static screen IDR is built in background, and any frame arriving meanwhile makes it stale.
     */
    private fun spliceRequest(fromFrame: Boolean) {
        if (spliceDropped.isNotEmpty() && !fromFrame) return     // dropping started: IDR will be built from next AA frame
        val now = clockMs()
        if (!spliceDue(now)) return
        val sp = splicer ?: return
        splicePendingSeq = sp.seq
        splicePendingAt = now
        spliceHold = if (fromFrame) aaFrameGapMs < SPLICE_QUIET_MS else now - lastAaFrameAt < SPLICE_QUIET_MS
    }

    /** Time to build local IDR: interval elapsed, decoder not lagging, stream suitable. */
    private fun spliceDue(now: Long): Boolean {
        if (splicePendingSeq != 0L || spliceDisabled != null || !carlifeStarted || active != Source.AA) return false
        val sp = splicer ?: return false
        if (refDecoder == null || sp.seq == 0L || sp.seq - refOutSeq > 2) return false     // decoder lagging or waiting for IDR
        if (now < spliceNotBefore || now < spliceBackoffUntil) return false
        if (gotIdr && now - lastIdrSentMs < spliceMs) return false
        val why = sp.blocker()
        if (why != null) {
            if (why != spliceBlockLogged) log("BRIDGE local IDR unavailable: $why", true)
            spliceBlockLogged = why
            spliceNotBefore = now + SPLICE_RETRY_MS
            return false
        }
        return true
    }

    /**
     * Every 0.5 s. Missing decoder pictures ([SPLICE_MAX_MISSES] consecutive) do not disable insertion: pause [SPLICE_BACKOFF_MS]
     * and retry (phone may simply have slowed down); during pause [spliceWorks] is false. Restart a stalled decoder.
     */
    private fun spliceTick(now: Long) {
        spliceCheckStall(now)
        // dropping started but no next AA frame (screen static): send dropped frames; HU queue drains on a static screen anyway
        if (spliceDropped.isNotEmpty() && now - spliceDroppedAt > SPLICE_QUIET_MS) spliceFlushDropped()
        val seq = splicePendingSeq
        if (seq != 0L && !spliceBuilding && refPicSeq != seq && now - splicePendingAt > SPLICE_WAIT_MS) {
            log("BRIDGE local IDR: picture #$seq did not arrive from decoder within $SPLICE_WAIT_MS ms, skipping", true)
            spliceStats.noPicture++
            spliceNotBefore = now + SPLICE_RETRY_MS
            spliceCancel(null)
            if (++spliceMisses >= SPLICE_MAX_MISSES) {
                spliceBackoffs++
                log("BRIDGE local IDR: decoder picture missing $spliceMisses times in a row, pause $SPLICE_BACKOFF_MS ms, then retry " +
                    "(pauses this session $spliceBackoffs)", true)
                spliceMisses = 0
                spliceBackoffUntil = now + SPLICE_BACKOFF_MS
                spliceNotBefore = spliceBackoffUntil
            }
        } else if (seq != 0L && spliceHold && now - splicePendingAt > SPLICE_HOLD_MAX_MS) {
            // build timed out: send AA frames and discard IDR when ready (splicePendingSeq reset)
            spliceStats.holdTimeout++
            spliceNotBefore = now + SPLICE_RETRY_MS
            spliceCancel(null)
        } else {
            spliceRequest(fromFrame = false)
        }
        spliceStats.logIfDue(now, builder?.qp)
    }

    /**
     * Decoder stalled: AA frames arrive but decoder output does not advance and lags by more than 2 for longer than [SPLICE_STALL_MS]. Without this,
     * no local IDR is produced, but [spliceWorks] (a picture existed earlier) would suppress h295. Stop the decoder; [spliceTrack] creates
     * a new one on the next AA frame; it needs an AA IDR, with no pictures until then ([refPicSeq] 0, [spliceWorks] false).
     * Until the new decoder has output ([refOutSeq] 0), it is merely waiting for IDR, not stalled; do not restart again.
     * If AA is silent longer than [SPLICE_STALL_IDLE_MS] (static screen, decoder holds last frames), restart the timer.
     */
    private fun spliceCheckStall(now: Long) {
        val sp = splicer
        if (sp == null || refDecoder == null || spliceDisabled != null || refOutSeq == 0L || sp.seq - refOutSeq <= 2) {
            refLagSince = NEVER
            return
        }
        if (refLagSince == NEVER || refOutSeq != refLagOutSeq || now - lastAaFrameAt > SPLICE_STALL_IDLE_MS) {
            refLagSince = now
            refLagOutSeq = refOutSeq
            return
        }
        if (now - refLagSince < SPLICE_STALL_MS) return
        log("BRIDGE local IDR: decoder stalled for ${now - refLagSince} ms, restarting", true)
        refDecoder?.stop()
        refDecoder = null                       // leave refDecoderFailed alone: if factory returns null it becomes true, as at startup
        refPicSeq = 0
        refOutSeq = 0
        refPic = null
        refLagSince = NEVER
        spliceCancel(null)
    }

    override fun wantsRefPicture(seq: Long): Boolean {
        refOutSeq = seq
        return seq == spliceLastSeq
    }

    override fun onRefUnavailable(why: String) = synchronized(this) { spliceDisable(why) }

    /**
     * Insertion unavailable until AA session ends: stop decoder, no longer hold AA frames, repeat AA IDR (h529)
     * and h295 cycle work as when disabled. Keep frame_num offset after a local IDR until AA sends an IDR.
     */
    private fun spliceDisable(why: String) {
        if (spliceDisabled != null) return
        spliceDisabled = why
        log("BRIDGE local IDR: !!!!!! disabled until AA session ends: $why", true)
        refDecoder?.stop()
        refDecoder = null
        refDecoderFailed = true
        spliceCancel(null)
    }

    override fun onRefPicture(seq: Long, pic: IdrSplice.Picture) {
        refPic = pic
        refPicSeq = seq
        if (seq == splicePendingSeq) spliceRun()
    }

    /** Submit local IDR build to its thread if picture is ready. Called outside the core lock. */
    private fun spliceRun() {
        val task = synchronized(this) {
            val seq = splicePendingSeq
            val ready = refPicSeq == seq                // read sequence first, then picture: it is not older than sequence
            val pic = refPic
            val sp = splicer
            if (seq == 0L || spliceBuilding || !ready || pic == null || sp == null) return
            val job = sp.prepare()
            if (job == null || job.seq != seq) {
                // in background: AA sent a frame before decoder produced the picture
                spliceStats.stale++
                spliceNotBefore = clockMs() + SPLICE_RETRY_MS
                spliceCancel(null)
                return
            }
            spliceBuilding = true
            val b = builder ?: IdrBuilder(spliceSlicePool ?: newSlicePool(), SPLICE_SLICES).also { builder = it }
            val exec = spliceExecutor ?: newBuildThread()
            BuildTask(job, b, exec, pic)
        }
        val job = task.job
        val b = task.builder
        // copy: decoder may write next picture into the same buffer in background (this IDR would become stale anyway)
        val pic = task.pic.copy()
        val exec = task.exec
        exec.execute {
            val t0 = clockMs()
            val r = try {
                b.build(job, pic)
            } catch (e: RuntimeException) {
                log("BRIDGE local IDR: !!!!!! build failed: ${e.javaClass.simpleName}: ${e.message}", true)
                null
            }
            spliceComplete(job, r, clockMs() - t0)
        }
    }

    private class BuildTask(val job: IdrSplicer.Job, val builder: IdrBuilder, val exec: Executor, val pic: IdrSplice.Picture)

    private fun newBuildThread(): Executor =
        Executors.newSingleThreadExecutor { r -> Thread(r, "aa-idr-build").also { it.isDaemon = true } }.also { spliceExecutor = it }

    private fun newSlicePool(): ExecutorService =
        Executors.newFixedThreadPool(SPLICE_SLICES) { r -> Thread(r, "aa-idr-slice").also { it.isDaemon = true } }.also { spliceSlicePool = it }

    @Synchronized
    private fun spliceComplete(job: IdrSplicer.Job, r: IdrSplice.Result?, buildMs: Long) {
        spliceBuilding = false
        if (splicePendingSeq != job.seq) return        // canceled (held beyond limit, new session): frames already released
        val now = clockMs()
        spliceNotBefore = now + SPLICE_RETRY_MS
        spliceMisses = 0
        spliceStats.build(buildMs)
        val sp = splicer
        when {
            r == null || sp == null || !carlifeStarted || active != Source.AA -> {}
            sp.seq != job.seq -> spliceStats.stale++    // in background: AA sent a frame during build
            r.nal.size > SPLICE_MAX_BYTES -> {
                spliceStats.big++
                if (gotIdr) spliceNotBefore = now + spliceMs      // same or similar picture: do not build every second
            }
            else -> spliceSend(sp, job, r, buildMs, now)
        }
        spliceCancel(null)
    }

    private fun spliceSend(sp: IdrSplicer, job: IdrSplicer.Job, r: IdrSplice.Result, buildMs: Long, now: Long) {
        // SPS/PPS every other time: Honda expects them in frame after reset (h295), Java CarLife HU in reset accepts only bare IDR
        val cfg = aaConfig
        val recovered = !gotIdr
        val glued = cfg != null && sp.spliced % 2 == 0L
        val payload = if (glued) spsCrop(AnnexB.glue(cfg!!, r.nal)) else r.nal
        if (!link.sendVideo(payload)) {
            log("BRIDGE local IDR ${payload.size} bytes rejected by CarLife (queue/closed)", true)
            return
        }
        sp.commit(job)
        spliceStats.sent++
        spliceLastSentAt = now
        val replaced = spliceReplaced != null
        spliceReplaced = null                           // HU will not receive AA frame for this picture: IDR took its place
        val dropped = spliceDropped.size
        spliceDropped.clear()                           // and frames before it (spliceDrop)
        latStats.sent(now, own = true, replaced = replaced, holdMs = if (spliceHold) now - splicePendingAt else -1, held = spliceHeld.size, dropped = dropped)
        gotIdr = true
        waitSince = 0
        sent++
        idrSent++
        lastIdrSentMs = now
        if (recovered || sp.spliced <= 5 || sp.spliced % 30 == 0L) {
            log("BRIDGE local IDR #${sp.spliced}${if (recovered) " (head unit had no IDR)" else ""}: ${payload.size} bytes, " +
                (if (r.qp < 0) "lossless (PCM ${r.pcm})" else "QP ${r.qp}") + ", build $buildMs ms, " +
                (if (spliceHold) "AA frames waited ${now - splicePendingAt} ms" else "in background") + ", ${if (glued) "with SPS/PPS" else "bare"}" +
                (if (!replaced) "" else if (dropped == 0) ", in place of AA frame" else ", in place of ${dropped + 1} AA frames"), true)
        }
    }

    /** No longer waiting for picture: held AA frames follow normal path (may queue behind another IDR). */
    private fun spliceCancel(why: String?) {
        if (splicePendingSeq == 0L) {
            spliceFlushDropped()
            return
        }
        if (why != null) log("BRIDGE local IDR canceled: $why", false)
        splicePendingSeq = 0
        spliceHold = false
        spliceFlushDropped()
        // frame replaced by expected IDR already passed through splicer: send unchanged to HU before held frames
        spliceReplaced?.let { b ->
            spliceReplaced = null
            if (carlifeStarted) passthroughFrame(b, AnnexB.nalTypes(b))
        }
        while (spliceHeld.isNotEmpty() && splicePendingSeq == 0L) aaFrame(spliceHeld.removeAt(0), 0)
    }

    /** New AA session: stream starts fresh, recreate decoder. Discard held frames from old stream. */
    private fun spliceReset() {
        splicePendingSeq = 0
        spliceHold = false
        spliceHeld.clear()
        spliceReplaced = null
        spliceDropped.clear()
        splicer = null
        refDecoder?.stop()
        refDecoder = null
        refDecoderFailed = false
        spliceDisabled = null
        spliceMisses = 0
        spliceBackoffUntil = NEVER
        spliceBackoffs = 0
        refLagSince = NEVER
        spliceLastSentAt = NEVER
        spliceLastSeq = 0
        refOutSeq = 0
        refPic = null
        refPicSeq = 0
        spliceBlockLogged = null
    }

    /**
     * HU stream every [SPLICE_STATS_MS] (passthrough): AA frames and local IDRs, how many are extra (beyond AA frames),
     * AA frame holds and latency of fixed-rate HU display model ([GuQueueModel]). Used to detect accumulating latency.
     */
    private inner class LatencyStats {
        private var aa = 0
        private var own = 0
        private var replaced = 0
        private var holds = 0
        private var holdSum = 0L
        private var holdMax = 0L
        private var heldMax = 0
        private var extraTotal = 0L
        private var dropped = 0
        private var droppedTotal = 0L
        var dropUndone = 0                          // dropping started but IDR not sent: frames sent unchanged
        private var since = NEVER

        fun sent(now: Long, own: Boolean, replaced: Boolean = false, holdMs: Long = -1, held: Int = 0, dropped: Int = 0) {
            if (own) {
                this.own++
                if (replaced) this.replaced++ else extraTotal++
                this.dropped += dropped
                droppedTotal += dropped
                if (holdMs >= 0) {
                    holds++
                    holdSum += holdMs
                    holdMax = maxOf(holdMax, holdMs)
                    heldMax = maxOf(heldMax, held)
                }
            } else aa++
            guModel.onFrame(now)                    // IDR replacing AA frame takes its place; extra IDR adds a frame
        }

        fun logIfDue(now: Long) {
            if (since == NEVER) since = now
            if (now - since < SPLICE_STATS_MS) return
            val sec = (now - since) / 1000.0
            if (aa + own > 0 && transcoder == null) {
                log("BRIDGE head unit stream over ${sec.toInt()} s: AA frames $aa (${"%.1f".format(aa / sec)} fps), local IDRs $own " +
                    "(in place of AA frame $replaced, extra ${own - replaced}, extra this session $extraTotal)" +
                    (if (spliceDrop > 0) "; dropped AA frames $dropped (this session $droppedTotal), drop undone $dropUndone times" else "") +
                    (if (holds > 0) "; AA frames waited for IDR avg ${holdSum / holds} ms, max $holdMax ms, batch up to $heldMax" else "") +
                    "; HU model ${guModel.fps} fps without drops: current delay ${guModel.delayMs(now)} ms, max ${guModel.maxMs} ms", true)
            }
            aa = 0; own = 0; replaced = 0; holds = 0; holdSum = 0; holdMax = 0; heldMax = 0; dropped = 0; dropUndone = 0
            guModel.resetMax()
            since = now
        }

        fun resetSession() {
            extraTotal = 0
            droppedTotal = 0
            guModel.reset()
        }
    }

    /** Local IDR summary every [SPLICE_STATS_MS]: log every summary, not just every Nth line. */
    private inner class SpliceStats {
        var sent = 0
        var stale = 0
        var big = 0
        var holdTimeout = 0
        var noPicture = 0
        private var builds = 0
        private var buildSum = 0L
        private var buildMax = 0L
        private var since = NEVER

        fun build(ms: Long) {
            builds++
            buildSum += ms
            buildMax = maxOf(buildMax, ms)
        }

        fun logIfDue(now: Long, qp: Int?) {
            if (since == NEVER) since = now
            if (now - since < SPLICE_STATS_MS) return
            if (sent + stale + big + holdTimeout + noPicture > 0) {
                log("BRIDGE local IDR over ${(now - since) / 1000} s: sent $sent, stale (AA sent a frame) $stale, above $SPLICE_MAX_BYTES bytes $big, " +
                    "held frames longer than $SPLICE_HOLD_MAX_MS ms $holdTimeout, no picture $noPicture; build " +
                    (if (builds > 0) "avg ${buildSum / builds} ms, max $buildMax ms" else "-") + (if (qp != null) ", QP $qp" else ""), true)
            }
            sent = 0; stale = 0; big = 0; holdTimeout = 0; noPicture = 0
            builds = 0; buildSum = 0; buildMax = 0
            since = now
        }
    }

    // --- transcoding ---
    private fun startTranscoder() {
        if (desktopSurfaceEnabled) {
            startDesktopSurfaceEncoder()
            return
        }
        if (desktopInputEnabled && desktopVideoError != null) return
        outGotIdr = false
        outputEnabled = false
        var t = transcoder
        if (t == null) {
            t = link.createTranscoder(this)
            transcoder = t
            if (t == null) {
                if (desktopInputEnabled) {
                    stopDesktopVideo("Failed to create CarLife encoder")
                    return
                }
                log("BRIDGE !!!!!! transcoder failed to start (MediaCodec), fallback to passthrough", true)
                val g = videoMode
                if (g is CustomVideoMode) {
                    // TODO: fall back to R720 by recreating host; for now HU expects output frame but will receive AA canvas with margins
                    log("BRIDGE !!!!!! custom resolution ${g.outW}x${g.outH} is unavailable without transcoder: HU expects ${g.outW}x${g.outH}, " +
                        "but AA frame ${g.aaResolution} with margins ${g.marginW}x${g.marginH} will be sent. Disable Custom resolution or choose another size", true)
                }
                return
            }
        }
        log("BRIDGE video: transcoding mode (AA -> decoder -> encoder, repeat frame every 100 ms)", true)
        aaConfig?.let { t.feedConfig(it) }
        t.requestSyncFrame()        // encoder: keyframe on START as soon as frames arrive
    }

    private fun stopTranscoderAsync() {
        val t = transcoder
        if (t == null && !desktopSurfaceCreating) return
        transcoder = null
        encCsd = null
        outGotIdr = false
        outputEnabled = false
        if (desktopSurfaceEnabled) {
            val generation = desktopSurfaceGeneration
            val listener = desktopSurfaceListener
            desktopSurfaceGeneration = 0L // Invalidate late codec callbacks before publishing a new encoder.
            desktopSurfaceReady = false
            desktopSurfaceFirstFrame = false
            desktopSurfaceCsdVerified = false
            desktopSurfaceCreating = false
            if (t != null && generation != 0L) {
                retiredSurfaceEncoders[generation] = RetiredSurfaceEncoder(t, listener)
                desktopSurfaceWorker().execute {
                    try {
                        listener?.onSurfaceClosing(generation)
                        synchronized(this) { closedSurfaceProducers.add(generation) }
                    } catch (e: Exception) {
                        val confirmed = synchronized(this) { generation in closedSurfaceProducers }
                        if (!confirmed) synchronized(this) {
                            stopDesktopVideo("DeX display closure not confirmed; Surface retained until service shutdown")
                        }
                        log("DEX surface close failed: ${e.javaClass.simpleName}; consumer retained until producer death is confirmed", true)
                    }
                    disposeRetiredSurfaceEncoder(generation)
                }
            }
        } else Thread({ t?.stop() }, "aa-transcoder-stop").start()
    }

    /** Called once before START after the previous transport's encoder has been retired. */
    @Synchronized fun configureDesktopVideo(owner: CarlifeLink, mode: VideoGeometry, density: Int) {
        check(link === owner && !carlifeStarted && transcoder == null && !desktopSurfaceCreating) { "Desktop video already started or session retired" }
        require(DesktopVideoGeometry.matchesNative(mode))
        DesktopGeometryPolicy.requireDensity(density)
        videoMode = mode
        densityOverride = density
    }

    /** Caller holds the core monitor; source work is deferred to the ordered lifecycle worker. */
    private fun startDesktopSurfaceEncoder() {
        if (desktopSurfaceStopped || desktopVideoError != null) return
        if (!DesktopVideoGeometry.matchesNative(videoMode)) {
            stopDesktopVideo("Direct DeX display requires ${DesktopVideoGeometry.outLabel} without cropping or scaling")
            return
        }
        val listener = desktopSurfaceListener ?: return
        outGotIdr = false
        outputEnabled = desktopSurfaceReady && !carlifePaused
        transcoder?.let { it.requestSyncFrame(); return }
        if (desktopSurfaceCreating) return
        val generation = ++desktopSurfaceSequence
        val sourceLink = link
        val sourceMode = videoMode
        val sourceDensity = sourceMode.densityFor(densityOverride)
        desktopSurfaceGeneration = generation
        desktopSurfaceCreating = true
        desktopSurfaceReady = false
        desktopSurfaceFirstFrame = false
        desktopSurfaceCsdVerified = false
        outputEnabled = false
        encCsd = null
        desktopSurfaceWorker().execute {
            val valid = synchronized(this) {
                val current = !desktopSurfaceStopped && desktopSurfaceGeneration == generation && link === sourceLink &&
                    desktopVideoError == null && retiredSurfaceEncoders.isEmpty()
                if (!current && desktopSurfaceGeneration == generation) desktopSurfaceCreating = false
                current
            }
            if (!valid) return@execute
            // This runs after the previous source and encoder have both closed. Creating
            // codecs under the core monitor would also block USB while GL initializes.
            val t = try { sourceLink.createSurfaceEncoder(DesktopEncoderOutput(generation)) } catch (e: Exception) {
                log("DEX surface encoder creation failed: ${e.javaClass.simpleName}", true)
                null
            }
            val input = runCatching { t?.surfaceInput }.getOrNull()
            var disposalQueued = false
            val adopted = synchronized(this) {
                if (desktopSurfaceStopped || desktopSurfaceGeneration != generation || link !== sourceLink || desktopVideoError != null) false
                else {
                    desktopSurfaceCreating = false
                    transcoder = t
                    if (input == null) {
                        disposalQueued = t != null
                        stopDesktopVideo("Failed to create CarLife encoder Surface")
                    }
                    input != null
                }
            }
            if (!adopted) {
                // A failed/null-input codec already queued by stopDesktopVideo is disposed
                // there; a codec created after cancellation has never been published.
                if (!disposalQueued) t?.stop()
                return@execute
            }
            log("DEX video: native ${videoMode.outW}x${videoMode.outH} Surface -> GL -> H.264 CarLife; one encode, generation=$generation", true)
            try {
                listener.onSurfaceAvailable(generation, object : SurfaceVideoInput {
                    override val surface get() = input!!.surface
                    override val width = sourceMode.outW
                    override val height = sourceMode.outH
                    override val density = sourceDensity
                })
            } catch (e: Exception) {
                log("DEX surface source failed: ${e.javaClass.simpleName}", true)
                desktopSurfaceFailed(generation, "Failed to connect DeX display to CarLife encoder")
            }
        }
    }

    /** A retired codec may emit a final callback while the next USB session is starting. */
    private inner class DesktopEncoderOutput(private val generation: Long) : TranscodeOutput {
        private inline fun current(block: () -> Unit) = synchronized(this@AaBridgeCore) {
            if (generation == desktopSurfaceGeneration && !desktopSurfaceStopped && desktopVideoError == null) block()
        }
        override fun onEncoderConfig(csd: ByteArray) = current { this@AaBridgeCore.onEncoderConfig(csd) }
        override fun onEncoderFrame(data: ByteArray, key: Boolean) = current { this@AaBridgeCore.onEncoderFrame(data, key) }
        override fun onEncoderFrameAt(data: ByteArray, key: Boolean, presentationUs: Long) = current { this@AaBridgeCore.onEncoderFrameAt(data, key, presentationUs) }
        override fun onTranscodeError(msg: String) = current { this@AaBridgeCore.onTranscodeError(msg) }
        override fun onNeedAaKeyFrame() {} // There is no decoder in direct-surface mode.
    }

    private fun resetTranscodeForAa() {
        outputEnabled = false
        outGotIdr = false
        transcoder?.resetDecoder()
    }

    /** AA frame -> decoder. Discard frames until first IDR after START/recreation (decoder requires IDR). */
    private fun feedTranscoder(t: VideoTranscoder, b: ByteArray, types: List<Int>, ptsUs: Long) {
        if (!gotIdr) {
            if (5 !in types) {
                drop("P-frame before IDR (decoder waiting) nal=$types")
                return
            }
            val payload = if (AnnexB.startsWithSps(b) && 8 in types) b else {
                val cfg = aaConfig
                if (cfg == null) {
                    drop("IDR without SPS/PPS or CODEC_CONFIG")
                    return
                }
                AnnexB.glue(cfg, b)
            }
            gotIdr = true
            waitSince = 0
            outputEnabled = true
            log("BRIDGE AA IDR -> decoder (${payload.size} B, nal=${AnnexB.nalTypes(payload)})", true)
            // transition from placeholder: encoder starts with its frame and fades into AA (before feedFrame so GL thread arms it before first frame)
            if (active != Source.AA) link.placeholderSnapshot()?.let { t.startIntro(it) }
            t.feedFrame(payload, ptsUs)
            t.requestSyncFrame()    // first encoder frame after enabling output is immediately IDR, without waiting up to ~1 s
            return
        }
        t.feedFrame(b, ptsUs)
    }

    @Synchronized
    override fun onEncoderConfig(csd: ByteArray) {
        if (desktopSurfaceEnabled && (desktopSurfaceStopped || desktopVideoError != null)) return
        encCsd = csd
        log("BRIDGE encoder: SPS+PPS ${csd.size} B nal=${AnnexB.nalTypes(csd)}", false)
        if (desktopSurfaceEnabled && !AnnexB.nalTypes(csd).containsAll(listOf(7, 8))) {
            stopDesktopVideo("CarLife encoder did not produce SPS/PPS")
            return
        }
        if (desktopInputEnabled) for (nal in IdrSplicer.nals(csd)) {
            if (nal[0].toInt() and 0x1f != 7) continue
            try {
                val info = SpsCrop.parse(nal)
                val matches = info.visibleW == videoMode.outW && info.visibleH == videoMode.outH
                log("DEX geometry stage=carlife-encoder-sps coded=${info.codedW}x${info.codedH} visible=${info.visibleW}x${info.visibleH} " +
                    "expected=${videoMode.outW}x${videoMode.outH} crop=${info.left},${info.right},${info.top},${info.bottom} matches=$matches", true)
                if (!matches) {
                    stopDesktopVideo("CarLife encoder produced ${info.visibleW}×${info.visibleH} instead of ${videoMode.outW}×${videoMode.outH}")
                    return
                }
                if (desktopSurfaceEnabled) desktopSurfaceCsdVerified = true
            } catch (e: Exception) {
                log("DEX geometry stage=carlife-encoder-sps unverified=${e.javaClass.simpleName}", true)
                stopDesktopVideo("Failed to verify CarLife H.264 dimensions")
                return
            }
        }
    }

    /** Encoder frame -> CarLife. First source message = SPS+PPS+IDR (prepend SPS/PPS); discard P-frames before IDR. */
    override fun onEncoderFrame(data: ByteArray, key: Boolean) = forwardEncoderFrame(data, key, null)

    override fun onEncoderFrameAt(data: ByteArray, key: Boolean, presentationUs: Long) =
        forwardEncoderFrame(data, key, presentationUs.takeIf { desktopSurfaceEnabled })

    @Synchronized
    private fun forwardEncoderFrame(data: ByteArray, key: Boolean, presentationUs: Long?) {
        if (desktopSurfaceEnabled && (!desktopSurfaceReady || !desktopSurfaceCsdVerified || desktopVideoError != null)) {
            encDropped++
            return
        }
        if (!outputEnabled || !carlifeStarted) {
            encDropped++
            return
        }
        if (desktopSurfaceEnabled) {
            lastAaFrameAt = clockMs()
            aaFrames++
        }
        val types = AnnexB.nalTypes(data)
        val idr = 5 in types
        if (!outGotIdr) {
            if (!idr) {
                encDropped++
                return
            }
            val payload = if (AnnexB.startsWithSps(data) && 8 in types) data else {
                val cfg = encCsd
                if (cfg == null) {
                    encDropped++
                    return
                }
                AnnexB.glue(cfg, data)
            }
            val takeover = active != Source.AA
            if (!(if (takeover) link.sendVideoTakeoverAt(payload, presentationUs) else link.sendVideoAt(payload, presentationUs))) {
                encDropped++
                requestIdrOnOverflow()
                return
            }
            outGotIdr = true
            sent++
            idrSent++
            if (active != Source.AA) {
                active = Source.AA
                log("BRIDGE source -> ${if (desktopSurfaceEnabled) "DeX Surface" else "AA"} (first IDR ${payload.size} B, nal=${AnnexB.nalTypes(payload)})", true)
                link.hidePlaceholder()
            } else {
                log("BRIDGE encoder IDR -> CarLife ${payload.size} B nal=${AnnexB.nalTypes(payload)}", true)
            }
            AaState.status = if (desktopSurfaceEnabled) "bridge: DeX -> CarLife (${videoMode.outLabel}, single encode)" else "bridge: AA -> CarLife (transcoding)"
            if (desktopSurfaceEnabled && !desktopSurfaceFirstFrame) {
                desktopSurfaceFirstFrame = true
                val generation = desktopSurfaceGeneration
                val listener = desktopSurfaceListener
                desktopSurfaceWorker().execute {
                    val valid = synchronized(this) {
                        generation != 0L && generation == desktopSurfaceGeneration && !desktopSurfaceStopped
                    }
                    if (valid) listener?.onFirstFrame(generation)
                }
            }
            if (huVw20082138 || huMobisNx4c) link.onEncodedKeyFrame(payload.size)
            return
        }
        if (!link.sendVideoAt(data, presentationUs)) {
            // frame rejected (CarLife queue full): no subsequent P-frames allowed; discard everything above until next IDR
            outGotIdr = false
            encDropped++
            requestIdrOnOverflow()
            return
        }
        sent++
        if (idr) idrSent++
        AaState.bridgeSent = sent
        if (idr && (huVw20082138 || huMobisNx4c)) link.onEncodedKeyFrame(data.size)
    }

    /**
     * Request encoder IDR after CarLife queue rejection no more than once per 1.5 s (IdrThrottle). Otherwise large IDRs (30-160 KB)
     * clog the slow channel themselves. On rejection, wait for already requested or next natural IDR (1 s interval).
     */
    private fun requestIdrOnOverflow() {
        val t = transcoder ?: return
        if (!idrThrottle.tryRequest(clockMs())) return
        overflowIdrRequests++
        t.requestSyncFrame()
    }

    /** Adjust encoder bitrate on the fly (adapt to HU drain rate). false = no transcoder (passthrough or not yet created). */
    @Synchronized
    fun setEncoderBitrate(bps: Int): Boolean {
        val t = transcoder ?: return false
        t.setBitrate(bps)
        return true
    }

    /** Adjust transcoder target fps on the fly (FRAME_RATE_CHANGE from HU). false = no transcoder (passthrough or not yet created). */
    @Synchronized
    fun setTargetFps(fps: Int): Boolean {
        val t = transcoder ?: return false
        t.setTargetFps(fps)
        return true
    }

    /** Sample current policies only after owning the encoder, and ignore an obsolete link's timer. */
    @Synchronized
    fun applyVideoTuning(owner: CarlifeLink, bitrate: (() -> Int)? = null, fps: (() -> Int)? = null): Boolean {
        if (link !== owner) return false
        val t = transcoder ?: return false
        bitrate?.let { t.setBitrate(it()) }
        fps?.let { t.setTargetFps(it()) }
        return true
    }

    @Synchronized
    override fun onNeedAaKeyFrame() {
        gotIdr = false
        waitSince = clockMs()
        log("BRIDGE decoder lost a frame: waiting for new AA IDR", true)
    }

    @Synchronized
    override fun onTranscodeError(msg: String) {
        if (desktopInputEnabled) {
            stopDesktopVideo("CarLife encoder error: $msg")
            return
        }
        log("BRIDGE !!!!!! transcoder error: $msg. Fallback to passthrough", true)
        stopTranscoderAsync()
        gotIdr = false
        waitSince = clockMs()
    }

    /** Called under the core monitor; block frames before the connector observes the failure. */
    private fun stopDesktopVideo(message: String) {
        if (desktopVideoError != null) return
        desktopVideoError = message
        outputEnabled = false
        gotIdr = false
        stopTranscoderAsync()
        active = Source.PLACEHOLDER
        placeholderText = "DeX: $message"
        link.showPlaceholder(placeholderText)
        log("DEX video stopped: $message; passthrough disabled", true)
    }

    /** HU requests a keyframe (VIDEO_ENCODER_RESET, etc.). */
    @Synchronized
    fun onCarlifeKeyFrameRequest() {
        val t = transcoder
        if (t != null) {
            t.requestSyncFrame()
        } else if (carlifeStarted) {
            gotIdr = false
            waitSince = clockMs() - KEYFRAME_WAIT_MS
        }
        log("BRIDGE HU requests keyframe (${if (t != null) "encoder sync frame" else "waiting for AA IDR"})", true)
    }

    /** Every 5 s: mode, output fps, transcoder stats; in passthrough, AA idle duration (no keepalive sent). */
    private fun logStats() {
        if (!carlifeStarted) return
        val now = clockMs()
        if (lastStatsAt == 0L) {
            lastStatsAt = now
            lastStatsSent = sent
            lastStatsAaFrames = aaFrames
            return
        }
        if (now - lastStatsAt < 5000) return
        val sec = (now - lastStatsAt) / 1000.0
        val fps = (sent - lastStatsSent) / sec
        val aaFps = (aaFrames - lastStatsAaFrames) / sec
        val t = transcoder
        val idle = if (lastAaFrameAt > 0 && now - lastAaFrameAt > 1000) " AA idle ${(now - lastAaFrameAt) / 1000.0} s" else ""
        val target = if (t != null) "target ${t.targetFps} fps" else "fps not regulated"
        val idrReq = overflowIdrRequests - lastStatsIdrRequests
        val ls = link.videoStats()
        val channel = if (ls == null) "" else
            "; channel: ${if (t != null) "encoder ${t.currentBitrate / 1000} kbps, " else ""}drain %.0f KiB/s, backlog ${ls.backlogMs} ms, queue ${ls.queueFrames} frames/${ls.queueBytes / 1024} KB, IDR requests due to overflow $idrReq per window"
                .format(ls.drainBytesPerSec / 1024)
        val summary = if (desktopSurfaceEnabled)
            "BRIDGE video[Surface, single encode]: CarLife output %.1f fps ($target), dropped encoder/gate $encDropped/$dropped".format(fps)
        else
            "BRIDGE video[${if (t != null) "transcoding" else "passthrough"}]: AA input %.1f fps, CarLife output %.1f fps ($target), dropped encoder/gate $encDropped/$dropped$idle".format(aaFps, fps)
        log(summary + channel + (if (t != null) "; ${t.statsLine()}" else ""), true)
        lastStatsAt = now
        lastStatsSent = sent
        lastStatsAaFrames = aaFrames
        lastStatsIdrRequests = overflowIdrRequests
    }

    companion object {
        /** CarlifeThemeState.themeModes (SkinDisplayModeManager in CarLife 8.6.7). */
        const val THEME_LIGHT = 0
        const val THEME_DARK = 1
        const val THEME_AUTO = 2

        fun themeName(mode: Int) = when (mode) {
            THEME_LIGHT -> "light"; THEME_DARK -> "dark"; THEME_AUTO -> "auto"; else -> "?"
        }

        /** TOUCH_ACTION action&255 values forwarded to AA (same PointerAction codes in AA). */
        private val TOUCH_NAMES = mapOf(
            AapMessages.TOUCH_DOWN to "DOWN", AapMessages.TOUCH_UP to "UP", AapMessages.TOUCH_MOVE to "MOVE",
            AapMessages.TOUCH_POINTER_DOWN to "POINTER_DOWN", AapMessages.TOUCH_POINTER_UP to "POINTER_UP",
        )

        // New audio behavior flags (enabled by default): can be disabled one by one in the car.
        /** MODULE_STATUS NAVI=1 before first TTS_INIT, NAVI=0 when audio stops. */
        @Volatile @JvmStatic var NAVI_STATUS_ENABLED = true

        /** Debounce TTS_STOP (1500 ms) and queue MEDIA control packets until TTS_STOP+300 ms. */
        @Volatile @JvmStatic var TTS_DEBOUNCE_ENABLED = true

        /** Assistant voice session: pause MEDIA, do not forward MEDIA_DATA, exit after 500 ms. */
        @Volatile @JvmStatic var VOICE_SESSION_ENABLED = true

        /** MODULE_STATUS MUSIC(3) with MEDIA INIT/PAUSE/STOP and response to MODULE_CONTROL (CarLifeSession). */
        @Volatile @JvmStatic var MODULE_MUSIC_ENABLED = true

        /** onAudioStop(MEDIA) sends MEDIA_PAUSE (like MD) instead of MEDIA_STOP; disabled = previous behavior. */
        @Volatile @JvmStatic var MEDIA_PAUSE_ENABLED = true

        /**
         * MODULE_STATUS NAVI=1 throughout route (MetaRelay): without it Honda Vezel cluster displays "Turn by turn waiting
         * for your smartphone". Desay G6S (Mazda CX-5) with NAVI=1 mutes factory radio when entering CarLife (Ivan log
         * 2026-10-12); there NAVI=1 only around TTS (huDesayG6S). Disabled = NAVI=1 only around TTS on all HUs.
         */
        @Volatile @JvmStatic var ROUTE_NAVI_STATUS_ENABLED = true

        /** HU switched to its own source (MODULE_CONTROL MUSIC=0): pause AA; do not send play on START. */
        @Volatile @JvmStatic var HU_MUSIC_FOLLOW_ENABLED = true

        /** Desay G6S: MUSIC=1 after our pause on MUSIC=0 -> AA play (KEYCODE 126) and reply MUSIC=1. */
        @Volatile @JvmStatic var HU_MUSIC_RESUME_ENABLED = true

        /** How long to reply MUSIC=1 to a burst of MUSIC=1 after our play while MEDIA INIT has not arrived. */
        const val HU_RESUME_ANSWER_MS = 3_000L

        /**
         * Mazda CX-5: AA starts music automatically 5-9 s after BT_HFP_CONNECTION. While HU is on its own source, such play
         * (within post-HFP window, with no HU input) does not release pause and receives KEYCODE 127 again.
         */
        @Volatile @JvmStatic var BT_AUTOPLAY_GUARD_ENABLED = true

        /** Wireless, VW BT 1420: START after PAUSE immediately uses encoder IDR (decoder alive), without waiting for AA IDR. */
        @Volatile @JvmStatic var AIR_WARM_RESUME_ENABLED = true

        const val BT_AUTOPLAY_WINDOW_MS = 20_000L
        const val USER_INPUT_WINDOW_MS = 3_000L
        private const val REPAUSE_MIN_MS = 1_000L

        const val TTS_STOP_DELAY_MS = 1500L
        const val MEDIA_AFTER_TTS_MS = 300L
        const val VOICE_EXIT_DELAY_MS = 500L
        private const val TTS_DIAG_PACKETS = 3
        /**
         * Default TTS silence pre-roll (Auto) on VW 20082120/20082122/20082134 (h222); 16 kHz mono 16-bit, chunks as in Baidu.
         * 400 ms chosen without measurements (hiss at start of prompt on CNS3); duration adjustable through [TtsPreroll].
         */
        const val TTS_PREROLL_MS = 400
        /** h425 (log 24.10 18:34:09): NAVI=1 and TTS_INIT within same millisecond mute first prompt of session. 300 ms chosen without measurements. */
        const val TTS_INIT_AFTER_NAVI_MS = 300L
        private const val TTS_BYTES_PER_SEC = 16000 * 2
        private const val TTS_PREROLL_CHUNK = 4096
        /** Automatic speech packet size on VW CNS2 Delphi (h425): assistant response stutter stopped at MAX_CHUNK/10; AA supplies speech in 2048 B packets. */
        private const val VOICE_CHUNK_DELPHI = 1024

        /** Android KEYCODE_SEARCH: starts voice assistant in AA. */
        const val KEYCODE_SEARCH = 84
        const val VOICE_KEY_DEBOUNCE_MS = 500L
        const val KEYCODE_MEDIA_PLAY = 126
        const val KEYCODE_MEDIA_PAUSE = 127
        const val KEYCODE_MEDIA_PLAY_PAUSE = 85
        const val KEYCODE_CALL = 5
        const val KEYCODE_ENDCALL = 6
        const val HARD_KEY_SEEK_SUB = 0x0F
        const val HARD_KEY_SEEK_ADD = 0x10
        /** VW CNS2 Delphi 20082114: holding next/previous arrives as keycode 0 (Dmitry, 24.10). */
        const val HARD_KEY_SEEK_HOLD = 0
        /** MEDIA_STOP from HU; Delphi sends it automatically when switching to its own call. */
        const val HARD_KEY_MEDIA_STOP = 0x20

        /**
         * CarLife hard key (HUJ/CommonParams) -> Android KeyEvent; all values are in AapMessages.KEYCODES_SUPPORTED.
         * Volume, HOME, MEDIA/RADIO/NAVI and digits are not mapped: HU handles them itself or no equivalent exists.
         */
        val HARD_KEY_TO_ANDROID: Map<Int, Int> = mapOf(
            0x10 to 87,     // SEEK_ADD -> MEDIA_NEXT
            0x0F to 88,     // SEEK_SUB -> MEDIA_PREVIOUS
            0x1F to 126,    // MEDIA_START -> MEDIA_PLAY
            0x20 to 127,    // MEDIA_STOP -> MEDIA_PAUSE
            0x02 to 5,      // PHONE_CALL -> CALL
            0x03 to 6,      // PHONE_END -> ENDCALL
            0x0E to 4,      // BACK
            0x14 to 23,     // OK -> DPAD_CENTER
            0x15 to 21,     // MOVE_LEFT -> DPAD_LEFT
            0x16 to 22,     // MOVE_RIGHT -> DPAD_RIGHT
            0x17 to 19,     // MOVE_UP -> DPAD_UP
            0x18 to 20,     // MOVE_DOWN -> DPAD_DOWN
            0x21 to KEYCODE_SEARCH, // VR_START -> voice assistant
            0x1E to 3,      // MAIN -> HOME (app launcher)
            0x09 to 209,    // MEDIA -> MUSIC (media player)
            0x0B to 65538,  // NAVI -> AA NAVIGATION (code from AA KEY_BINDING_REQUEST)
        )

        /** Rotary knob (Mazda Commander, etc.) -> AA rotary: focus through lists, select with OK (DPAD_CENTER). */
        val HARD_KEY_TO_ROTARY: Map<Int, Int> = mapOf(
            0x06 to 1,      // SELECTOR_NEXT -> clockwise
            0x07 to -1,     // SELECTOR_PREVIOUS -> counterclockwise
        )

        const val TEXT_CONNECTING = "Connecting Android Auto..."
        const val TEXT_START_SERVER = "Start the head unit server in Android Auto"
        const val TEXT_WAIT_FRAME = "Android Auto: waiting for frame..."
        const val TEXT_AA_LOST = "Android Auto disconnected, reconnecting..."
        const val DESAY_MANUFACTURER = "Desay SV Automotive"
        const val DESAY_G6S_MODEL = "G6S"
        const val DESAY_G6S_CHANNEL = "20622116"          // STATISTIC_INFO.channel on Mazda CX-5; Vezel = 20832125, another Mazda = 21520001
        /** Honda STATISTIC_INFO.channel prefixes (CarLife 1.1.0, empty HU_INFO, BT "Honda HFT"): 2077xxxx (Civic 11, UR-V), 2083xxxx (Vezel and others). */
        val HONDA_CHANNEL_PREFIXES = listOf("2077", "2083")
        /** Honda: NAVI=1 younger than this with no subsequent arrows means 0->1 transition is fresh; do not rearm before first SHOW. */
        const val NAVI_REARM_FRESH_MS = 5000L    // first TURN_EVENT from AA arrives ~2 s after route starts

        fun isHondaChannel(channel: String?) =
            channel != null && channel.length == 8 && HONDA_CHANNEL_PREFIXES.any { channel.startsWith(it) }
        const val HONDA_20772121_CHANNEL = "20772121"     // Honda Civic 11 2023 (China, h295): HU does not request IDR after camera/menu
        const val HONDA_20832125_CHANNEL = "20832125"     // Honda Vezel (Yegor HU): same after reversing in passthrough, log 26.10
        /** Mazda Connect 2 (China, CarLife 1.0, placeholder HU_INFO, h238/h359): VIDEO_DATA 16163 B passed, 16518 and 19104 B caused HU to stop reading USB. */
        const val MAZDA_20622111_CHANNEL = "20622111"
        const val MAZDA_20622111_MAX_VIDEO_PACKET = 15_000
        const val MAZDA_20622111_ART_BYTES = 12_000          // cover art in MEDIA_INFO: entire packet must remain < 15000 B
        const val MAZDA_20622111_CEILING_BPS = 1_500_000  // smaller IDR in case HU does not reassemble chunks
        const val VW_20082120_CHANNEL = "20082120"        // VW, protocol 1.0, versionName="RADIO" (h93)
        const val VW_CNS3_20082122_CHANNEL = "20082122"   // VW CNS3 (Tharu and others): USB disconnects after ~5.6 s PAUSE without heartbeat (h222)
        const val VW_CNS3_20082134_CHANNEL = "20082134"   // VW CNS3 Tiguan L Pro: CarLife Wi-Fi disconnects after ~5.1-5.7 s PAUSE (h224)
        const val VW_CNS2_20082114_CHANNEL = "20082114"   // VW CNS2 Delphi (Tharu 2020): USB disconnects after 6-8 s PAUSE (h425)
        const val SKODA_CNS3_21290002_CHANNEL = "21290002" // Skoda Octavia Pro CNS3: USB disconnects after 5-6 s of PAUSE or static AA (h625)
        const val VW_20082138_CHANNEL = "20082138"        // VW ID: HU_INFO manufacturer=model="VW BT 1538" (h196), "VW BT 4370" (ID. UNYX)
        const val VW_BT_1420_MANUFACTURER = "VW BT 1420"  // VW (Pavel): HU_INFO manufacturer=model, channel 20082138
        const val VW_20082128_CHANNEL = "20082128"        // VW ID.6 Crozz (24.10.2026): HU_INFO manufacturer=model="VW BT 9491", same IDR limit
        const val VW_20082128_MANUFACTURER = "VW BT 9491"
        /** VW ID HU with IDR size limit: BT name (HU_INFO manufacturer) -> firmware channel (STATISTIC_INFO); both required. */
        val VW_ID_IDR_LIMIT_HUS = mapOf(VW_20082128_MANUFACTURER to VW_20082128_CHANNEL)
        const val HYUNDAI_CN7_PRODUCT = "wp_cn7cpe_cn"    // HU_INFO.product Hyundai Elantra CN7 (h218): manufacturer QTI, model "sm6150_au for arm64"
        /** Hyundai Tucson NX4 (Mobis CCNC, h242): HU_INFO board or model = "CCNC", fallback STATISTIC_INFO channel 20022188; do not enable from Mobis manufacturer alone (other Mobis HUs). */
        const val MOBIS_BOARD = "CCNC"
        const val MOBIS_NX4C_CHANNEL = "20022188"
        const val MOBIS_FPS = 20                          // Baidu MediaFormatUtils: encoder frame-rate 20 for any INIT_DONE
        const val MOBIS_BITRATE = 3_840_000               // Baidu Recorder.getBitRate: width > 1280
        const val PIONEER_MANUFACTURER = "Pioneer"        // HU_INFO Pioneer RM56E8B (Dongfeng DF6, h277): manufacturer="Pioneer" model="RM56E8B"
        const val PIONEER_RM56_MODEL = "RM56E8B"
        const val PIONEER_RM56_CEILING_BPS = 800_000      // 4-5 Mbps disconnect USB in 25-30 s, 2 Mbps in 195 s, 800 kbps in 1301 s; test1: 1 Mbps + 32 kHz music (~1 Mbps PCM) disconnects in 23-140 s
        const val PIONEER_RM56_MAX_FPS = 10
        const val MEDIA_RATE = 48000
        const val MEDIA_RATE_CN7 = 32000
        const val MEDIA_RATE_PIONEER_RM56 = 22050         // h277: 32 kHz music added ~1 Mbps to USB; 22.05 kHz adds half
        const val KEYFRAME_WAIT_MS = 1500L
        const val SPS_CROP_KICK_MS = 2000L
        const val KEYFRAME_RETRY_MS = 4000L

        /** Local IDR must not exceed this (C++ CarLife HU receive buffer 600 KiB, docs/carlife-protocol.md §6). */
        const val SPLICE_MAX_BYTES = 560_000
        const val SPLICE_WAIT_MS = 300L          // maximum wait for decoder picture
        const val SPLICE_QUIET_MS = 200L         // AA frame gap after which IDR builds in background without holding frames
        const val SPLICE_HOLD_MAX_MS = 250L      // do not hold AA frames longer: release them, discard IDR when ready
        const val SPLICE_SLICES = 4              // compressed IDR slices: built in parallel
        const val SPLICE_STATS_MS = 30_000L
        const val SPLICE_MAX_MISSES = 3          // consecutive picture timeouts before [SPLICE_BACKOFF_MS] pause and retry
        const val SPLICE_BACKOFF_MS = 5000L      // local IDR pause after [SPLICE_MAX_MISSES] misses (spliceWorks false during pause)
        const val SPLICE_STALL_MS = 3000L        // restart reference-picture decoder if it stalls this long while AA frames arrive
        const val SPLICE_STALL_IDLE_MS = 1000L   // AA silent longer means no frames; do not consider decoder stalled
        const val SPLICE_KICK_GRACE_MS = 1500L   // defer h529 repeat AA IDR this long if local IDR is about to be sent
        const val SPLICE_RETRY_MS = 1000L        // pause between attempts (no IDR at HU, after failure, miss or timeout)

        /** h295: touch on HU 20772121 with IDR older than this threshold in passthrough likely means HU reset decoder (camera/menu). */
        const val H295_IDR_STALE_MS = 2500L
        const val H295_TRIGGER_MIN_MS = 3000L
        const val H295_TOUCH_IDLE_MS = 4000L      // idle gap in HU touches before trigger (camera/menu)
        const val H295_WAIT_GIVEUP_MS = 10_000L   // maximum wait for IDR after cycle for logging and SPS/PPS prepending
        private const val NEVER = Long.MIN_VALUE / 4
    }
}

/**
 * Maintains bridge AA session: connects to head unit server, retries on connection refused every
 * 3 s, notifies core when session ends and reconnects. User enables and restarts head unit server.
 */
class AaConnector(
    private val core: AaBridgeCore,
    private val creds: AapCredentials,
    private val log: (String, Boolean) -> Unit,
    private val options: () -> AapOptions = { AapOptions() },
    private val retryMs: Long = 3000,
    private val failures: ServerFailures = AaState.serverFailures,
    private val sessionFactory: (AaVideoSink, AapOptions, (String, Boolean) -> Unit, (String, Boolean) -> Unit) -> AapSession =
        { sink, o, lg, end -> AapSession(creds, sink, o, lg, onEnd = end) },
) : AaLifecycle {
    @Volatile private var stopping = false
    @Volatile private var current: AapSession? = null
    private var thread: Thread? = null
    @Volatile var attempts = 0
        private set

    override fun start() {
        val t = Thread({ loop() }, "aa-connector")
        t.isDaemon = true
        thread = t
        t.start()
    }

    /** Close AA gracefully (ByeBye, EOF, close) and end thread; onDone called from separate thread. */
    fun stop() = stop {}

    override fun stop(onDone: () -> Unit) {
        stopping = true
        current?.requestStop("bridge stopped")
        val t = thread
        Thread({
            try {
                t?.join(10_000)
            } catch (_: InterruptedException) {
            }
            onDone()
        }, "aa-connector-stop").start()
    }

    /** Consecutive connections closed by AA before session establishment (connect+EOF). */
    @Volatile var bareEofs = 0
        private set

    private fun bareEofBackoffMs(n: Int): Long =
        if (n <= 0) retryMs else minOf(retryMs shl minOf(n - 1, 4), BARE_EOF_BACKOFF_MAX_MS).coerceAtLeast(retryMs)

    private fun loop() {
        failures.reset()      // do not carry failures from previous trip into this one
        try {
            connectLoop()
        } finally {
            failures.reset()
        }
    }

    private fun connectLoop() {
        var unavailableLogged = false
        // audio decision depends on HU FEATURE_CONFIG (BT mode): wait up to 2.5 s before first connection
        if (core.usbAudioEnabled && core.expectFeatureConfig) {
            var waited = 0
            while (!core.featureConfigSeen && waited < 2500 && !stopping) {
                Thread.sleep(50)
                waited += 50
            }
            log("BRIDGE FEATURE_CONFIG ${if (core.featureConfigSeen) "received" else "not received within $waited ms"}, USB audio: ${core.audioViaUsb}", true)
        }
        while (!stopping) {
            // manual server probe (AaServerCheck, button in "Developer options") must not hold server 5277 while we connect
            AaServerCheck.beforeBridgeConnect()
            if (stopping) break      // Stop may arrive during wait: must not connect, session cannot be gracefully interrupted during handshake
            val ended = CountDownLatch(1)
            var endReason = ""
            core.onAaConnecting()
            attempts++
            val s = sessionFactory(core, options(), log) { reason, _ ->
                endReason = reason
                ended.countDown()
            }
            current = s
            core.peer = s
            s.start()
            var establishedNoted = false
            while (!ended.await(500, TimeUnit.MILLISECONDS)) {
                if (stopping) s.requestStop("bridge stopped")
                core.tick()
                // passive diagnostics for main screen: session established means server alive, previous failures no longer count
                if (s.established) {
                    if (!establishedNoted) failures.onEstablished()
                    establishedNoted = true
                } else if (s.connected) {
                    failures.onTcpAccepted()
                }
            }
            core.peer = null
            current = null
            when {
                s.established -> {
                    if (!establishedNoted) failures.onEstablished()
                    // session ended: port refusal for next few seconds is normal; AA brings it back up
                    failures.onSessionEnded()
                }
                !s.connected && endReason.startsWith(REFUSED_REASON) -> failures.onRefused()
                s.connected && endReason.startsWith(AapSession.NO_VERSION_RESPONSE_REASON) -> failures.onNoVersionResponse()
                else -> failures.reset()
            }
            // show "Start the head unit server" on HU only if truly unresponsive; brief refusal after ByeBye means "Connecting"
            if (failures.needsStart()) core.showStatus(AaBridgeCore.TEXT_START_SERVER)
            if (!s.connected) {
                if (!unavailableLogged) {
                    log("BRIDGE Android Auto head unit server unavailable (connection refused), retrying every ${retryMs / 1000.0} s", true)
                    unavailableLogged = true
                }
                AaState.status = "bridge: waiting for AA head unit server"
            } else {
                unavailableLogged = false
                log("BRIDGE AA session ended (established=${s.established}, video=${s.videoStarted})", true)
                AaState.status = "bridge: AA disconnected"
                core.onAaEnded(s.established)
                if (s.established) {
                    bareEofs = 0
                } else {
                    // server accepted TCP and immediately closed (h224): alive, frequent retries only bring AA to foreground. Wait longer.
                    bareEofs++
                }
            }
            var left = if (s.connected && !s.established) bareEofBackoffMs(bareEofs) else retryMs
            while (left > 0 && !stopping) {
                Thread.sleep(minOf(left, 100))
                left -= 100
            }
        }
    }

    companion object {
        /** Maximum delay between connections after bare EOFs: 3, 6, 12, 24, 30 s. */
        const val BARE_EOF_BACKOFF_MAX_MS = 30_000L

        /** Session end reason for ECONNREFUSED (other connect failures, timeout or EPERM, are not considered server refusal). */
        private const val REFUSED_REASON = AapSession.UNAVAILABLE_REASON + "ConnectException"
    }
}
