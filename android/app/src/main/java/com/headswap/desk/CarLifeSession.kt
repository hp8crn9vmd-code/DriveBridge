package com.headswap.desk

import com.headswap.desk.diag.SessionMilestones
import com.headswap.desk.diag.SessionMilestones.Event as SessionEvent

import android.os.Build
import android.os.SystemClock
import android.graphics.Rect
import com.headswap.desk.aa.AaBridgeCore
import com.headswap.desk.aa.AaMediaMetadata
import com.headswap.desk.aa.AaMediaStatus
import com.headswap.desk.aa.AaMeta
import com.headswap.desk.aa.AaNavDistance
import com.headswap.desk.aa.AaNavTurn
import com.headswap.desk.aa.MetaRelay
import com.headswap.desk.cluster.ClusterNavigationHint
import com.headswap.desk.cluster.GuidanceInterest
import com.headswap.desk.cluster.ClusterNowPlaying
import com.headswap.desk.aa.CarlifeAudio
import com.headswap.desk.aa.AaTranscoder
import com.headswap.desk.aa.BitratePolicy
import com.headswap.desk.aa.BitrateProfile
import com.headswap.desk.aa.DesktopVideoQuality
import com.headswap.desk.aa.DesktopVideoSelection
import com.headswap.desk.aa.DesktopVideoGeometry
import com.headswap.desk.aa.CallStateSource
import com.headswap.desk.aa.CarlifeLink
import com.headswap.desk.aa.FpsSetting
import com.headswap.desk.aa.IdrBitrateCeiling
import com.headswap.desk.aa.IdrThrottle
import com.headswap.desk.aa.CarlifeMediaInfo
import com.headswap.desk.aa.LinkVideoStats
import com.headswap.desk.aa.NaviField6
import com.headswap.desk.aa.NaviTurnInfo
import com.headswap.desk.aa.ThermalLevel
import com.headswap.desk.aa.ThermalSource
import com.headswap.desk.aa.ThermalThrottle
import com.headswap.desk.aa.TranscodeOutput
import com.headswap.desk.aa.VideoGeometry
import com.headswap.desk.aa.VideoQueueLimit
import com.headswap.desk.aa.VideoTranscoder
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import com.headswap.desk.dex.DesktopAudioOutputLease
import com.headswap.desk.dex.DesktopConnectionState
import com.headswap.desk.dex.DesktopVideoDelivery
import java.util.concurrent.atomic.AtomicBoolean
import com.headswap.desk.link.CarTransport
import com.headswap.desk.link.TransportCaps
import com.headswap.desk.link.diag.WLog

/** Serializes post-transport startup tasks with their teardown. The session's
 * atomic closed flag is still the authoritative lifecycle state. */
internal class SessionStartupTasks(private val isClosed: () -> Boolean) {
    private val lock = Any()

    fun install(tasks: () -> Unit) = synchronized(lock) {
        if (!isClosed()) tasks()
    }

    fun retire(tasks: () -> Unit) = synchronized(lock) { tasks() }
}

/** Session settings captured at startup. */
class SessionConfig(
    val screenOn: Boolean = true,
    /** Send MODULE_STATUS VR 1/0 alongside MIC_RECORD_*, as Baidu does (prepareShowVr / prepareCloseVr). */
    val micVrStatus: Boolean = true,
    /** Frame rate: Auto (as requested by HU) or fixed. Does not apply to passthrough. */
    val fpsSetting: FpsSetting = FpsSetting.DEFAULT,
    /** Track, artwork and progress from AA (MEDIA_INFO / MEDIA_PROGRESS_BAR). */
    val metaMusic: Boolean = true,
    /** Turn guidance from AA (NAVI_NEXT_TURN_INFO upon HU subscription moduleID=0). */
    val metaNavi: Boolean = true,
    /** Experimental next-street text, independently switchable during the current route. */
    val metaNaviStreetNames: Boolean = false,
    /** Field 6 of NAVI_NEXT_TURN_INFO: icon and/or time. */
    val naviField6: NaviField6 = NaviField6.BOTH,
    val desktopVideo: DesktopVideoSelection? = null,
    val desktopBitrateBps: Int = DesktopVideoQuality.BITRATE_CEILING_BPS,
    val receiverAudio: com.headswap.desk.link.ReceiverAudioCalibration? = null,
)

/**
 * One HU session over transport (USB stream or six sockets): responds as MD, forwards video/audio/touch to bridge, logs events.
 * Threads: transport reader/writer (sink and onWritten serialized), enc-drain/render (placeholder VideoSource),
 * scheduler (statistics, silence watchdog, deferred MODULE_STATUS).
 * CarLife 2.0 protocol based on Baidu CarLife 8.6.7 MD behavior; see docs/carlife-v2-handshake.md.
 */
class CarLifeSession(
    private val transport: CarTransport,
    private val cfg: SessionConfig,
    private val bridge: AaBridgeCore,
    /** Phone thermal status: transcoding reduces fps and bitrate accordingly. */
    private val thermal: ThermalSource = ThermalSource.NONE,
    /** Phone call state: report it to HU as Baidu does (h428). */
    private val calls: CallStateSource = CallStateSource.NONE,
    /** Frame dimensions from HU VIDEO_ENCODER_INIT (for the HU-requested hint in Developer settings). */
    private val onHuSize: (Int, Int) -> Unit = { _, _ -> },
    private val onNavigationInterestChanged: () -> Unit = {},
    private val onDesktopOutputLost: (owner: CarLifeSession, hadPicture: Boolean) -> Unit = { _, _ -> },
    private val brandArtwork: android.graphics.Bitmap? = null,
    private val onClosed: (String) -> Unit,
) : VideoSource.Listener, CarlifeLink {

    /** Host video mode captured on connection: consistent across INIT_DONE, encoder and touch throughout session. */
    @Volatile private var mode: VideoGeometry = bridge.videoMode

    /** Session transport: usb-aoa, tcp-debug or tcp6. */
    val transportKind: String get() = transport.caps.kind
    /** A source restart must never revive a closed session or a failed channel. */
    val outputConnected: Boolean get() = !closed.get() && !transport.outputEndpointLost

    /** Wireless (six sockets): separate bitrate ladder, more frequent PAUSE keepalive, WL video logs. USB and tcp-debug unchanged. */
    private val air = transport.caps == TransportCaps.TCP6
    private val bitrateProfile = if (air) BitrateProfile.WIFI else BitrateProfile.USB
    private val legacyBitratePolicy = BitratePolicy(mode.bitrate, profile = bitrateProfile)
    private val surfaceBitratePolicy: BitratePolicy by lazy { DesktopVideoQuality.bitratePolicy(bitrateProfile, cfg.desktopBitrateBps) }
    @Volatile private var encodingSurface = false
    // The source starts after this session is constructed. Select its independent policy
    // only when the direct Surface encoder is requested, never from an early source flag.
    private val bitratePolicy: BitratePolicy get() = if (encodingSurface) surfaceBitratePolicy else legacyBitratePolicy
    @Volatile private var vwIdrCutMs = NEVER_MS
    private val thermalThrottle = ThermalThrottle()
    private var thermalStatus = 0                       // cl-sched thread only
    private var thermalHeadroom = Float.NaN
    private var headroomAtMs = NEVER_MS
    private var thermalPassthroughLogged = false
    private val pauseKeepaliveMs = if (air) PAUSE_KEEPALIVE_AIR_MS else PAUSE_KEEPALIVE_MS
    private var overflows = 0
    private var maxQueueFrames = 0
    private val placeholderIdr = IdrThrottle()
    @Volatile private var lastOverflowMs = NEVER_MS
    private var passthroughBitrateLogged = false
    private var spsFixLogged = false
    private var splitLogged = false
    private val closed = AtomicBoolean(false)
    private val startupTasks = SessionStartupTasks(closed::get)
    private val sched: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "cl-sched") }
    private val metaExec = Executors.newSingleThreadExecutor { r -> Thread(r, "cl-meta").also { it.isDaemon = true } }
    private var lastArtSrc: ByteArray? = null          // cl-meta thread only
    private var lastArtJpeg = ByteArray(0)
    private val turnIcons = HashMap<Int, ByteArray>()
    @Volatile private var metaMusicOffLogged = false
    private class HudSubscription(val on: Boolean)
    @Volatile private var musicHud = HudSubscription(true) // CarLife's music subscription starts enabled.
    @Volatile private var naviHud = HudSubscription(false)
    @Volatile private var navigationEnabled = cfg.metaNavi
    @Volatile internal var guidanceInterest = GuidanceInterest(GuidanceInterest.Mode.NONE)
        private set
    private var naviExplicitlyStopped = false
    private var lastNavigationRequest: ByteArray? = null // guarded by the bridge
    private var clearingNavigation = false // only while ending a route under the bridge lock
    private val navigationStreetPresentation = NavigationStreetPresentation(cfg.metaNaviStreetNames)

    private val t0 = SystemClock.elapsedRealtime()
    private val desktopAudioOutputLease = DesktopAudioOutputLease(t0)
    private val desktopVideoDelivery = DesktopVideoDelivery()
    private val videoWriteObservation = com.headswap.desk.diag.VideoWriteObservation()
    private val audioWriteObservation = com.headswap.desk.diag.AudioWriteObservation(t0)
    private val sessionMilestones = SessionMilestones(t0, SystemClock::elapsedRealtime)
    private var lastVideoObservationAt = t0

    /** No enqueue/capture counter can substitute for successful transport writes. */
    fun canCaptureDesktopAudio(): Boolean = !closed.get() &&
        desktopAudioOutputLease.canCapture(SystemClock.elapsedRealtime())
    fun healthyDesktopForIdleTimer(): Boolean = !closed.get() && desktopVideoDelivery.hasPicture() &&
        canCaptureDesktopAudio()
    fun hasFreshDesktopVideo(): Boolean = !closed.get() &&
        desktopVideoDelivery.isFlowing(SystemClock.elapsedRealtime())

    // Protocol
    @Volatile private var matchSent = false
    private val protocolHandshake = ProtocolHandshake(cfg.screenOn, ::deviceInfo)
    private val moduleStatus = SessionModuleStatus(::sendCmd)
    private var pendingW = 0
    private var pendingH = 0
    private var pendingFps = FPS

    /** Transcoder target fps: from INIT (according to setting), Auto changes on FRAME_RATE_CHANGE; new transcoder starts with it. */
    @Volatile private var targetFps = FPS
    private val desktopFrameRate = com.headswap.desk.aa.DesktopFrameRatePolicy()
    private val mediaClock = com.headswap.desk.aa.DesktopMediaClock(System.currentTimeMillis(), System.nanoTime() / 1000)
    private val desktopAv = com.headswap.desk.link.DesktopAvTimeline({ System.nanoTime() / 1000 },
        { cfg.receiverAudio?.milliseconds() ?: 0 }, transport::sendTimed)
    private var videoInited = false
    private var source: VideoSource? = null
    @Volatile private var csd: ByteArray? = null
    @Volatile private var stubCropped = false      // Placeholder in AA frame, its SPS cropped like AA (h529)
    @Volatile private var csdPending = true
    @Volatile private var paused = false

    // Mobis CCNC (h242)
    private var mobisApplied = false                    // Reader thread: flag-specific behavior already enabled
    private var mobisMicScheduled = false
    @Volatile private var huFeatureItems: List<Pair<String, Int>>? = null
    private var mobisBeatLogged = false
    private var mobisAdaptLogged = false
    // IDR size ceiling (h242): transcoder and placeholder each manage their own encoder bitrate.
    private val mobisAaCeiling = IdrBitrateCeiling(AaBridgeCore.MOBIS_BITRATE)
    private val mobisStubCeiling = IdrBitrateCeiling(AaBridgeCore.MOBIS_BITRATE)

    // Findings for final summary
    private var huVersion = "-"
    private var sawAuthRequest = false
    private var authRandom: String? = null
    /** brand + model + sdk from sent MD_INFO: key for authentication 2.0 branch. */
    private var mdInfoKey = ""
    private var huAuthResult: String? = null
    private var touchMode = "no touch events"
    private var touchCount = 0
    private val touchRepeats = com.headswap.desk.diag.TouchRepeatObservation()
    private var maxFingers = 0
    private var lastMoveFingers = 0
    private val rxByType = java.util.TreeMap<Int, Int>()
    private var huInfo: String? = null
    private var huStatistic: String? = null
    private var huFeature: String? = null
    private var encryptionNeeded: Boolean? = null
    private var requested = "-"
    private var chosen = "-"

    // Video statistics
    @Volatile private var lastVideoTx = 0L
    private var idleBeatLogged = false
    private var vFrames = 0L
    private var vBytes = 0L
    private var vKeys = 0L
    private var vBeats = 0L
    private var vDropped = 0L
    private var audioTx = 0L
    private var ttsTxSinceInit = 0       // TTS_DATA after last TTS_INIT: first TTS_TX_LOGGED with send time
    @Volatile private var micRxPackets = 0L
    @Volatile private var micRxBytes = 0L
    /** When we sent MODULE_STATUS VR=1: an immediate reply MODULE_CONTROL VR=1 is treated as an echo. */
    @Volatile private var lastOwnVrOnMs = 0L

    // Placeholder (text VideoSource) or AA video; switched by bridge core
    private val videoLock = Any()
    private val srcLock = Any()
    @Volatile private var bannerText: String? = null
    @Volatile private var acceptEncoder = true
    @Volatile private var carlifeStarted = false
    private val vrReassembler = DataReassembler()  // h425: Delphi splits VR MIC_DATA into 256-byte frames

    fun start() {
        DesktopConnectionState.attach(desktopVideoDelivery)
        bridge.attach(this)
        bridge.onNavigationStreetNames(this, cfg.metaNaviStreetNames)
        AppLog.i("session: start")
        CarLifeState.resetSession()
        CarLifeState.videoMode = mode
        CarLifeState.densityOverride = bridge.densityOverride
        AppLog.i(mode.describe(bridge.densityOverride))
        AppLog.i("session: transport=${transport.caps.kind} (${transport.label})")
        WLog.ev(WLog.LINK, "session", "transport" to transport.caps.kind)
        if (air) {
            WLog.ev(WLog.VIDEO, "policy", "profile" to bitratePolicy.profile.name, "startKbps" to bitratePolicy.startBps / 1000,
                "ceilingKbps" to bitratePolicy.ceilingBps / 1000, "mode" to mode.label, "transcode" to bridge.transcodeEnabled)
        }
        CarLifeState.status = "connected, waiting for HU_PROTOCOL_VERSION"
        sessionMilestones.record(SessionEvent.TRANSPORT_START_INVOKED)
        transport.start(::dispatch, ::logTx) { reason -> close(reason, transportLost = transport.outputEndpointLost) }
        startupTasks.install {
            // The reader may report EOF before transport.start returns.
            // Serialize task installation with teardown; never register a call
            // listener or submit to an executor after it has been retired.
            sched.scheduleWithFixedDelay({ tick() }, 1, 1, TimeUnit.SECONDS)
            sched.scheduleWithFixedDelay({ pauseHeartbeat() }, PAUSE_HEARTBEAT_MS, PAUSE_HEARTBEAT_MS, TimeUnit.MILLISECONDS)
            sched.scheduleWithFixedDelay({ adaptBitrate() }, 1000, BITRATE_POLL_MS, TimeUnit.MILLISECONDS)
            sched.scheduleWithFixedDelay({ mobisKeepalive() }, MOBIS_KEEPALIVE_POLL_MS, MOBIS_KEEPALIVE_POLL_MS, TimeUnit.MILLISECONDS)
            sched.scheduleWithFixedDelay({
                if (navigationEnabled) bridge.refreshDesktopNavigation(this)
            }, 1, 1, TimeUnit.SECONDS)
            val callsOn = calls.start { state ->
                try {
                    sched.execute { onCallState(state) }
                } catch (_: java.util.concurrent.RejectedExecutionException) {   // Session already closing
                }
            }
            AppLog.i("calls: ${if (callsOn) "monitoring (VW CNS2 Delphi: reporting MODULE_STATUS PHONE + TELE_STATE to HU)" else "not monitoring (disabled or READ_PHONE_STATE missing)"}")
        }
    }

    /** Only the active link may update the shared core (it survives a short USB reconnect). */
    fun onClusterMedia(value: ClusterNowPlaying?) {
        if (closed.get() || !cfg.metaMusic) return
        if (value == null) {
            bridge.onDesktopMedia(this, null, null)
        } else {
            val status = AaMediaStatus(if (value.playing) AaMeta.STATE_PLAYING else 3, value.source.take(128),
                value.positionSeconds, null, null, null)
            val metadata = AaMediaMetadata(value.title.take(256), value.artist.take(256), value.album.take(256),
                value.artwork?.copyBytes(), null, value.durationSeconds?.coerceAtLeast(0), null)
            bridge.onDesktopMedia(this, status, metadata)
        }
    }

    internal fun setNavigationHints(enabled: Boolean) = synchronized(bridge) {
        if (closed.get() || enabled == navigationEnabled) return@synchronized
        if (!enabled) {
            // Retire pending SHOW/UPDATE first, then let the relay end any maneuver
            // that actually reached the cluster while the subscription is still valid.
            naviHud = HudSubscription(naviHud.on)
            clearingNavigation = true
            try {
                bridge.onDesktopNavigation(this, null, null)
            } finally {
                clearingNavigation = false
            }
            if (naviHud.on) bridge.onCarlifeSubscribe(listOf(SUB_NAVI), false, this)
            navigationStreetPresentation.clear()
        }
        navigationEnabled = enabled
        lastNavigationRequest?.let(::replyToSubscribe)
        if (enabled && naviHud.on) bridge.onCarlifeSubscribe(listOf(SUB_NAVI), true, this)
        updateGuidanceInterest()
    }

    internal fun setNavigationStreetNames(enabled: Boolean) = synchronized(bridge) {
        if (closed.get()) return@synchronized
        bridge.onNavigationStreetNames(this, enabled)
        val refreshed = navigationStreetPresentation.change(enabled) ?: return@synchronized
        if (navigationEnabled && naviHud.on) sendNavigationDelivery(refreshed, naviHud)
    }

    private fun updateGuidanceInterest() {
        val mode = when {
            closed.get() || !navigationEnabled -> GuidanceInterest.Mode.NONE
            naviHud.on -> GuidanceInterest.Mode.ACTIVE
            lastNavigationRequest != null && !naviExplicitlyStopped -> GuidanceInterest.Mode.REQUESTED
            else -> GuidanceInterest.Mode.NONE
        }
        if (mode != guidanceInterest.mode) {
            guidanceInterest = GuidanceInterest(mode)
            AppLog.i("CLUSTER navigation subscription=$mode", false)
            onNavigationInterestChanged()
        }
    }

    private fun replyToSubscribe(request: ByteArray) {
        val done = Msgs.subscribeDone(request, navigation = navigationEnabled, music = cfg.metaMusic)
        if (done == null) {
            AppLog.i("== CARLIFE_DATA_SUBSCRIBE parse failed, not replying (as Baidu)")
            return
        }
        val ids = Msgs.subscribeIds(request)
        if (SUB_NAVI in ids) lastNavigationRequest = request
        bridge.onCarlifeSubscribeDone(this, if (navigationEnabled) ids else emptyList()) {
            sendCmd(Msg.CARLIFE_DATA_SUBSCRIBE_DONE, done)
        }
        updateGuidanceInterest()
    }

    internal fun onClusterNavigation(hint: ClusterNavigationHint?) {
        if (closed.get() || !navigationEnabled) return
        if (hint == null) {
            bridge.onDesktopNavigation(this, null, null)
        } else {
            val turn = AaNavTurn(hint.nextTurn, hint.road.take(256), "Android", null, null)
            val distance = hint.distanceMeters?.takeIf { it >= 0 }?.let { AaNavDistance(it, hint.timeSeconds?.coerceAtLeast(0)) }
            bridge.onDesktopNavigation(this, turn, distance)
        }
    }

    /** cl-sched thread. Last call state sent to HU. */
    private var callState = CallStateSource.IDLE

    /**
     * As in Baidu PhoneManager.onCallStateChanged: RINGING - MODULE_STATUS PHONE=1 + TELE_STATE_CHANGE_INCOMING,
     * OFFHOOK - PHONE=2 + OUTGOING, IDLE - PHONE=0 + IDLE + FOREGROUND. Do not include number in INCOMING (no READ_CALL_LOG).
     * Do not send initial IDLE on subscription: PHONE=0 was already sent in initial module list.
     */
    private fun onCallState(state: Int) {
        if (closed.get()) return
        // h425: bridge learns call state first, independently of handshake and dedup below: on VW CNS2 Delphi, queued music
        // must be cleared before HU enters its call window; initial state of new session must also reach bridge.
        bridge.onPhoneCallState(state)
        if (state == callState) return
        callState = state
        if (!matchSent) {
            AppLog.i("calls: state=$state before handshake, not reporting to HU")
            return
        }
        if (!bridge.huVwCns2Delphi) {       // h428 path verified only for h425; do not report calls to other HUs
            AppLog.i("calls: state=$state, HU is not VW CNS2 Delphi, not reporting")
            return
        }
        when (state) {
            CallStateSource.RINGING -> {
                AppLog.i("-> HU: incoming call: MODULE_STATUS PHONE=1 + TELE_STATE_CHANGE_INCOMING", true)
                sendModuleStatus(MODULE_PHONE, 1)
                sendCmd(Msg.TELE_STATE_CHANGE_INCOMING, null)
            }
            CallStateSource.OFFHOOK -> {
                AppLog.i("-> HU: active/outgoing call: MODULE_STATUS PHONE=2 + TELE_STATE_CHANGE_OUTGOING", true)
                sendModuleStatus(MODULE_PHONE, 2)
                sendCmd(Msg.TELE_STATE_CHANGE_OUTGOING, null)
            }
            else -> {
                AppLog.i("-> HU: call ended: MODULE_STATUS PHONE=0 + TELE_STATE_CHANGE_IDLE + FOREGROUND", true)
                sendModuleStatus(MODULE_PHONE, 0)
                sendCmd(Msg.TELE_STATE_CHANGE_IDLE, null)
                sendCmd(Msg.FOREGROUND, null)
            }
        }
    }

    fun close(reason: String) = close(reason, transportLost = false)

    private fun close(reason: String, transportLost: Boolean) {
        if (!closed.compareAndSet(false, true)) return
        // A USB fd or wireless channel can fail before a lifecycle event arrives. Notify before
        // stopping the encoder and releasing the audio route back to the handset speaker.
        if (transportLost) onDesktopOutputLost(this, desktopVideoDelivery.hasPicture())
        synchronized(bridge) { updateGuidanceInterest() }
        desktopAv.close()
        desktopVideoDelivery.close()
        videoWriteObservation.close()
        logAudioWrites(audioWriteObservation.close(SystemClock.elapsedRealtime()), terminal = true)
        logSessionMilestones(sessionMilestones.close(), terminal = true, endpointLost = transportLost)
        DesktopConnectionState.detach(desktopVideoDelivery)
        desktopAudioOutputLease.close()
        AppLog.i("session: closing, reason: $reason")
        bridge.onCarlifeClosed(this)
        if (air) {
            WLog.ev(WLog.VIDEO, "summary", "frames" to vFrames, "dropped" to vDropped, "overflows" to overflows, "maxQueue" to maxQueueFrames,
                "downs" to bitratePolicy.downs, "ups" to bitratePolicy.ups, "minKbps" to bitratePolicy.minBps / 1000,
                "lastKbps" to bitratePolicy.current / 1000)
        }
        WLog.ev(WLog.LINK, "session-end", "transport" to transport.caps.kind, "aliveS" to (SystemClock.elapsedRealtime() - t0) / 1000, "why" to reason)
        logSummary(reason)
        startupTasks.retire {
            calls.stop()
            CarLifeState.status = "closed: $reason"
            try {
                sched.shutdownNow()
                metaExec.shutdownNow()
            } catch (_: Exception) {
            }
        }
        try {
            source?.stop()
        } catch (e: Exception) {
            AppLog.e("stopping video", e)
        }
        source = null
        transport.close()
        AppLog.i("session: closed")
        onClosed(reason)
    }

    // ---------------- reading ----------------

    private fun dispatch(chan: Int, inner: ByteArray) {
        if (Ch.isCmdStyle(chan)) {
            val m = Wire.parseCmd(inner)
            if (m == null) {
                AppLog.i("RX ${Ch.name(chan)} inner too short (${inner.size} bytes)")
                return
            }
            rxByType.merge(m.type, 1, Int::plus)
            val decoded = if (m.body.isEmpty()) null else ProtocolLogPolicy.protobuf(m.body, Schemas.byType[m.type])
            val note = (if (m.truncated) " [TRUNCATED declared=${m.declaredLen}]" else "") +
                (if (m.resv != 0) " [resv=${m.resv}]" else "") +
                (if (Schemas.byType[m.type] == null && m.body.isNotEmpty()) " [no schema]" else "")
            val quiet = m.type == Msg.TOUCH_ACTION_MOVE || (m.type == Msg.TOUCH_ACTION && touchCount > 20 && isMove(m.body))
            AppLog.msg("RX", chan, inner.size, m.type, m.declaredLen, decoded, inner, ui = !quiet, note = note)
            if (chan == Ch.CMD) onCmd(m) else onTouch(m)
        } else {
            val whole = if (chan == Ch.VR) vrReassembler.feed(inner) ?: return else inner
            if (chan == Ch.VR && vrReassembler.assembled == 1 && whole !== inner) {
                AppLog.i("RX VR: HU splits message into ${vrReassembler.firstFragment}-byte frames, reassembling (${whole.size} bytes)")
            }
            val m = Wire.parseData(whole)
            if (m == null) {
                AppLog.i("RX ${Ch.name(chan)} inner too short (${inner.size} bytes)")
                return
            }
            rxByType.merge(m.type, 1, Int::plus)
            if (chan == Ch.VR && m.type == Msg.VR_MIC_DATA) {
                onMicData(m)
                return
            }
            val note = " time=${m.time}" + (if (m.truncated) " [TRUNCATED declared=${m.declaredLen}]" else "")
            AppLog.msg("RX", chan, inner.size, m.type, m.declaredLen, null, inner, note = note)
        }
    }

    /** HU microphone (VR 0x58001): body = PCM16 mono 16 kHz, unencrypted. Log first packet and every 200th. */
    private fun onMicData(m: DataMsg) {
        micRxPackets++
        micRxBytes += m.data.size
        if (micRxPackets == 1L || micRxPackets % 200 == 0L) {
            AppLog.i("RX VR MIC_DATA len=${m.data.size} time=${m.time}${if (m.truncated) " [TRUNCATED declared=${m.declaredLen}]" else ""} #$micRxPackets, total $micRxBytes bytes", ui = micRxPackets == 1L)
        }
        if (m.truncated || m.data.isEmpty()) return
        bridge.onCarlifeMicData(m.data)
    }

    private fun isMove(body: ByteArray): Boolean {
        val f = PbReader.parse(body) ?: return false
        return ((PbReader.int(f, 1) ?: -1) and 0xFF) == 2
    }

    // ---------------- CMD ----------------

    private fun onCmd(m: CmdMsg) {
        when (m.type) {
            Msg.HU_PROTOCOL_VERSION -> {
                val reply = protocolHandshake.accept(m)
                if (reply == null) {
                    sessionMilestones.record(SessionEvent.PROTOCOL_REJECTED)
                    AppLog.i("== HU_PROTOCOL_VERSION invalid or differs from accepted version $huVersion; ignoring")
                    return
                }
                if (reply.repeated) {
                    sessionMilestones.record(SessionEvent.PROTOCOL_REPEATED)
                    // Software reconnect can leave AOA open. Replay our greeting, preserving
                    // the active display/encoder; the following START requests a fresh IDR.
                    AppLog.i("== REPEATED HU_PROTOCOL_VERSION $huVersion: resending startup batch without restarting desktop")
                    for (c in reply.commands) sendCmd(c.type, c.body)
                    return
                }
                sessionMilestones.record(SessionEvent.PROTOCOL_ACCEPTED)
                huVersion = "${reply.major}.${reply.minor}"
                CarLifeState.protocol = "HU sends version $huVersion"
                AppLog.i("== HU PROTOCOL VERSION: major=${reply.major} minor=${reply.minor}")
                WLog.ev(WLog.HS, "HU_PROTOCOL_VERSION", "version" to huVersion)
                matchSent = true
                // Send startup batch immediately, without waiting for HU: MATCH, FOREGROUND, SCREEN_ON, MD_INFO.
                mdInfoKey = reply.mdInfoKey
                for (c in reply.commands) sendCmd(c.type, c.body)
                try {
                    sched.schedule({ moduleStatus.sendList(reply.major) }, Handshake.MODULE_STATUS_DELAY_MS, TimeUnit.MILLISECONDS)
                } catch (_: java.util.concurrent.RejectedExecutionException) {
                    // Session already closing.
                }
                CarLifeState.status = "handshake: startup batch sent"
            }
            Msg.HU_INFO -> {
                huInfo = ProtocolLogPolicy.protobuf(m.body, Schemas.deviceInfo) ?: "<omitted>"
                AppLog.i("== HU_INFO: $huInfo")
                PbReader.parse(m.body)?.let {
                    WLog.ev(WLog.HS, "HU_INFO", "manufacturer" to PbReader.str(it, 13), "model" to PbReader.str(it, 14))
                    cfg.receiverAudio?.identify(PbReader.str(it, 13), PbReader.str(it, 14))
                    bridge.onHuInfo(PbReader.str(it, 13), PbReader.str(it, 14), PbReader.str(it, 15), PbReader.str(it, 2))
                }
                applyMobis()
                logDesay()
                // No reply: Baidu only stores it (CarlifeDeviceInfoManager.setCarDeviceInfo).
            }
            Msg.STATISTIC_INFO -> {
                huStatistic = ProtocolLogPolicy.protobuf(m.body, Schemas.statisticsInfo) ?: "<omitted>"
                AppLog.i("== STATISTIC_INFO: $huStatistic")
                PbReader.parse(m.body)?.let {
                    WLog.ev(WLog.HS, "STATISTIC_INFO", "channel" to PbReader.str(it, 4))
                    bridge.onHuStatistic(PbReader.str(it, 4))
                }
                applyMobis()
                scheduleMobisMic()
                logDesay()
                for (c in Handshake.onStatisticInfo(sendFeatureConfigRequest = true)) sendCmd(c.type, c.body)
            }
            Msg.HU_AUTHEN_REQUEST -> {
                sawAuthRequest = true
                val f = PbReader.parse(m.body)
                val rnd = f?.firstOrNull { it.number == 1 && it.wire == 2 }?.data
                val rndStr = rnd?.toString(Charsets.UTF_8)
                authRandom = rnd?.let { "<${it.size} bytes>" }
                val v2 = Handshake.isAuthV2(rndStr)
                AppLog.i("== HU SENDS HU_AUTHEN_REQUEST randomValue=$authRandom")
                AppLog.i("== AUTHEN randomValue ${if (v2) "starts with \"2.0;\"" else "does not start with \"2.0;\""}")
                CarLifeState.auth = "HU_AUTHEN_REQUEST received, ${if (v2) "2.0;" else "not 2.0;"}"
                // As in Baidu 8.6.7 (PrivateKeyManager.encryptContentProcess): signature requested immediately using the Baidu private key,
                // for "2.0;" MD_INFO md5 code; MD_AUTHEN_RESULT{true} is still sent after STATISTIC_INFO.
                // Mobis CCNC (h242) sends "1": Baidu versionVerify fails on substring(-1) and sends no response; preserve this behavior.
                val baiduSilent = bridge.huMobisNx4c && rndStr != null && !HuAuth.isV2Branch(rndStr) && !rndStr.contains('_')
                val enc = if (rndStr == null || baiduSilent) null else try {
                    HuAuth.encryptValue(rndStr, mdInfoKey)
                } catch (e: Exception) {
                    AppLog.e("HU_AUTHEN_REQUEST signature", e)
                    null
                }
                if (enc == null) {
                    AppLog.i("not replying to HU_AUTHEN_REQUEST (${when {
                        rndStr == null -> "no randomValue"
                        baiduSilent -> "Mobis CCNC: randomValue without \"2.0;\" and \"_\", Baidu stays silent"
                        else -> "signature failed"
                    }})")
                } else {
                    if (rndStr != null && HuAuth.isV2Branch(rndStr)) AppLog.i("== AUTHEN 2.0: md5 of \"CARLIFE\" + \"$mdInfoKey\" + date")
                    AppLog.i("== replying MD_AUTHEN_RESPONSE encryptValue=$enc")
                    CarLifeState.auth += ", MD_AUTHEN_RESPONSE sent"
                    sendCmd(Msg.MD_AUTHEN_RESPONSE, Msgs.authenResponse(enc))
                }
            }
            Msg.HU_FEATURE_CONFIG_RESPONSE -> onFeatureConfig(m)
            Msg.BT_START_IDENTIFY_REQ -> {
                // Baidu BtDeviceManager :436-457: without HU HFP and BLUETOOTH_AUTO_CONNECT, status=0 with HU address.
                // Do not reply to other HUs, as before (they work without a reply).
                val addr = PbReader.parse(m.body)?.let { PbReader.str(it, 1) }
                if (bridge.huMobisNx4c && !addr.isNullOrEmpty()) {
                    AppLog.i("== BT_START_IDENTIFY_REQ $addr: Mobis CCNC, replying BT_IDENTIFY_RESULT_IND status=0")
                    sendCmd(Msg.BT_IDENTIFY_RESULT_IND, Msgs.btIdentifyResult(0, addr))
                }
            }
            Msg.CARLIFE_DATA_SUBSCRIBE -> synchronized(bridge) { replyToSubscribe(m.body) }
            Msg.CARLIFE_DATA_SUBSCRIBE_START, Msg.CARLIFE_DATA_SUBSCRIBE_STOP -> synchronized(bridge) {
                val on = m.type == Msg.CARLIFE_DATA_SUBSCRIBE_START
                val ids = Msgs.subscribeIds(m.body)
                // Navigation disabled in settings: do not forward HU subscription, so NAVI_NEXT_TURN_INFO will not be sent.
                if (SUB_NAVI in ids) {
                    naviHud = HudSubscription(on)
                    naviExplicitlyStopped = !on
                    if (!on) navigationStreetPresentation.clear()
                }
                if (MetaRelay.SUB_MUSIC in ids) musicHud = HudSubscription(on && cfg.metaMusic)
                val pass = ids.filter { (it != SUB_NAVI || navigationEnabled) && (it != MetaRelay.SUB_MUSIC || cfg.metaMusic) }
                AppLog.i("== SUBSCRIBE_${if (on) "START" else "STOP"} moduleID=$ids" +
                    (if (pass.size != ids.size) ", navigation disabled in settings" else ""))
                bridge.onCarlifeSubscribe(pass, on, this)
                updateGuidanceInterest()
            }
            Msg.VIDEO_ENCODER_JPEG -> {
                AppLog.i("== HU requests JPEG video mode: replying ACK, but sending only H.264")
                sendCmd(Msg.VIDEO_ENCODER_JPEG_ACK, null)
            }
            Msg.REQUEST_MD_THEME_STATE -> {
                // Our theme is the last one sent by HU (AA displays it too); light before CHANGE_MD_THEME.
                val mode = bridge.huTheme
                AppLog.i("== REQUEST_MD_THEME_STATE: replying themeModes=$mode (${AaBridgeCore.themeName(mode)})")
                sendCmd(Msg.RESPONSE_MD_THEME_STATE, Msgs.themeState(mode))
            }
            Msg.CHANGE_MD_THEME -> {
                AppLog.i("== CHANGE_MD_THEME ${ProtocolLogPolicy.protobuf(m.body, Schemas.themeState) ?: "<omitted>"}")
                bridge.onCarlifeTheme(PbReader.parse(m.body)?.let { PbReader.int(it, 1) })
            }
            Msg.HU_AUTHEN_RESULT -> {
                val f = PbReader.parse(m.body)
                val ok = f?.let { PbReader.int(it, 1) }
                sessionMilestones.record(if (ok == null || m.truncated) SessionEvent.AUTH_RESULT_UNPARSED else SessionEvent.AUTH_RESULT_PARSED)
                huAuthResult = "authenResult=$ok"
                AppLog.i("== HU_AUTHEN_RESULT: $ok")
                CarLifeState.auth += " -> HU_AUTHEN_RESULT=$ok"
            }
            Msg.VIDEO_ENCODER_INIT -> onVideoInit(m)
            Msg.VIDEO_ENCODER_START -> onVideoStart()
            Msg.VIDEO_ENCODER_PAUSE -> {
                sessionMilestones.record(SessionEvent.VIDEO_PAUSE)
                touchRepeats.resetBoundary()
                paused = true
                desktopAv.reset(false)
                desktopVideoDelivery.pause()
                videoWriteObservation.pause()
                if (pauseHeartbeatHu) { // First heartbeat immediately; Desay USB unchanged, after 2 s.
                    lastVideoTx = 0L
                    pauseHeartbeat()
                }
                bridge.onCarlifePause()
                AppLog.i("video: PAUSE, not sending frames")
            }
            Msg.VIDEO_ENCODER_RESET -> {
                AppLog.i("video: RESET, requesting keyframe")
                source?.requestKeyFrame()
                bridge.onCarlifeKeyFrameRequest()
            }
            Msg.VIDEO_ENCODER_FRAME_RATE_CHANGE -> {
                // Legacy AA accepts 3..30; the direct desktop also supports requests through 60 fps.
                val fps = PbReader.parse(m.body)?.let { PbReader.int(it, 1) } ?: -1
                val allowed = if (cfg.desktopVideo != null) DesktopVideoQuality.frameRateChangeAllowed(fps)
                    else Handshake.frameRateChangeAllowed(fps)
                if (allowed) {
                    onFrameRateChange(fps)
                    sendCmd(Msg.VIDEO_ENCODER_FRAME_RATE_CHANGE_DONE, Msgs.frameRate(fps))
                } else {
                    AppLog.i("video: FRAME_RATE_CHANGE fps=$fps outside 3..${if (cfg.desktopVideo != null) 60 else 30}, ignoring")
                }
            }
            Msg.MODULE_CONTROL -> {
                // HU asks module state (moduleID=3 MUSIC; Desay G6S sends bursts of status=1 after handshake and
                // upon returning to CarLife music): reply based on actual MEDIA playback or bridge decision.
                val f = PbReader.parse(m.body)
                val module = f?.let { PbReader.int(it, 1) }
                val status = f?.let { PbReader.int(it, 2) }
                if (module == CarlifeAudio.MODULE_MUSIC && AaBridgeCore.MODULE_MUSIC_ENABLED) {
                    val on = bridge.onCarlifeMusicControl(status)
                    AppLog.i("== MODULE_CONTROL MUSIC status=$status, replying MODULE_STATUS MUSIC=${if (on) 1 else 0}", ui = false)
                    sendModuleStatus(CarlifeAudio.MODULE_MUSIC, if (on) 1 else 0)
                    if (status == 1 && on) bridge.onMusicSourceSelected(this)
                } else if (module == MODULE_VR) {
                    // Voice button on HU/steering wheel: Baidu opens voice input on VR=1 (openVrAndDialog), closes on 0/3.
                    val sinceOwn = SystemClock.elapsedRealtime() - lastOwnVrOnMs
                    when {
                        status != 1 -> AppLog.i("== MODULE_CONTROL VR status=$status: ignoring")
                        sinceOwn < VR_ECHO_MS -> AppLog.i("== MODULE_CONTROL VR=1 $sinceOwn ms after our VR=1: echo, ignoring")
                        else -> bridge.onCarlifeVoiceKey()
                    }
                }
            }
            Msg.BT_HFP_CONNECTION -> {
                // Field 1: 2 = phone connected to HU via BT, 0 = disconnected; after connection AA starts autoplay itself.
                val state = PbReader.parse(m.body)?.let { PbReader.int(it, 1) }
                bridge.onHuBtHfpConnection(state)
            }
            Msg.MD_EXIT -> close("HU sent MD_EXIT")
            else -> Unit // Everything else is logged only.
        }
    }

    /** Native desktop honors the HU ceiling, including 3..9 FPS. Legacy AA retains its 10 FPS floor and fixed modes. */
    private fun onFrameRateChange(fps: Int) {
        if (bridge.huMobisNx4c && cfg.desktopVideo == null) {
            AppLog.i("video: FRAME_RATE_CHANGE fps=$fps, Mobis CCNC: replying DONE, encoder retains ${AaBridgeCore.MOBIS_FPS} fps as Baidu")
            return
        }
        if (!bridge.transcodeEnabled) {
            AppLog.i("video: FRAME_RATE_CHANGE fps=$fps, passthrough: rate not adjustable, leaving AA encoder unchanged")
            return
        }
        val fixed = if (cfg.desktopVideo == null) cfg.fpsSetting.fixed else null
        if (fixed != null) {
            AppLog.i("video: FRAME_RATE_CHANGE fps=$fps, setting fixed at $fixed: replying DONE, retaining rate")
            return
        }
        val wanted = if (cfg.desktopVideo != null) fps else maxOf(fps, Handshake.MIN_APPLIED_FPS)
        val applied = if (cfg.desktopVideo != null) DesktopVideoQuality.frameRateChangeTarget(fps, huMaxFps())
            else Handshake.capFps(wanted, huMaxFps())
        val old = targetFps
        targetFps = applied
        val capped = thermalThrottle.capFps(if (cfg.desktopVideo != null) minOf(applied, desktopFrameRate.current) else applied)
        val live = applyEncoderFps()
        val hu = if (applied != wanted) ", HU ceiling $applied" else ""
        val heat = if (capped != applied) ", thermal cap $capped" else ""
        AppLog.i("video: FRAME_RATE_CHANGE fps=$fps, target fps $old -> $applied$hu$heat${if (live) "" else " (transcoder not created yet, applies on startup)"}")
    }

    private fun resolveDesktopGeometry(width: Int = 0, height: Int = 0) {
        val selection = cfg.desktopVideo ?: return
        mode = selection.resolve(width, height)
        bridge.configureDesktopVideo(this, mode, selection.densityFor(mode))
        CarLifeState.videoMode = mode
        CarLifeState.densityOverride = selection.densityFor(mode)
    }

    private fun chooseVideoFps(requested: Int): Int = if (cfg.desktopVideo != null)
        DesktopVideoQuality.chooseFps(FpsSetting.AUTO, requested, huMaxFps())
        else Handshake.chooseFps(cfg.fpsSetting, requested, huMaxFps())

    @Synchronized private fun onVideoInit(m: CmdMsg) {
        val f = PbReader.parse(m.body)
        val rw = f?.let { PbReader.int(it, 1) } ?: 0
        val rh = f?.let { PbReader.int(it, 2) } ?: 0
        val rf = f?.let { PbReader.int(it, 3) } ?: 0
        requested = "${rw}x$rh fps=$rf"
        if (rw > 0 && rh > 0) onHuSize(rw, rh)
        AppLog.i("== HU REQUESTS RESOLUTION: ${rw}x$rh fps=$rf")
        WLog.ev(WLog.HS, "VIDEO_ENCODER_INIT", "size" to "${rw}x$rh", "fps" to rf)
        if (videoInited && pendingW > 0) {
            // As in VideoMsgHandler (:84-88): repeated INIT -> INIT_DONE only, with previous size.
            AppLog.i("== repeated INIT, replying INIT_DONE ${pendingW}x$pendingH fps=$pendingFps")
            sendCmd(Msg.VIDEO_ENCODER_INIT_DONE, Msgs.videoEncoderInfo(pendingW, pendingH, pendingFps))
            return
        }
        resolveDesktopGeometry(rw, rh)
        // Size is determined by video mode (default 1280x720 fps 30: Honda HU accepts and displays it fully, tested in vehicle).
        val (w, h, why) = Triple(mode.outW, mode.outH, "bridge: mode ${mode.label}")
        // Mobis CCNC (h242): INIT_DONE echoes requested fps while Baidu encoder runs at 20 fps.
        val mobis = bridge.huMobisNx4c
        val fps = if (mobis) (if (rf in 1..30) rf else Handshake.DEFAULT_FPS) else chooseVideoFps(rf)
        pendingW = w
        pendingH = h
        pendingFps = fps
        targetFps = if (mobis && cfg.desktopVideo == null) AaBridgeCore.MOBIS_FPS
            else if (cfg.desktopVideo != null) DesktopVideoQuality.chooseFps(FpsSetting.AUTO, fps, huMaxFps()) else fps
        desktopFrameRate.reset(targetFps)
        if (mobis) AppLog.i("video: Mobis CCNC, INIT_DONE fps=$fps, encoder $targetFps fps, ceiling ${AaBridgeCore.MOBIS_BITRATE / 1000} kbps VBR")
        videoInited = true
        chosen = "${w}x$h ($why)"
        AppLog.i("== REPLYING INIT_DONE ${w}x$h fps=$fps ($why; HU requests fps=$rf, setting ${cfg.fpsSetting.name}${if (bridge.transcodeEnabled) "" else ", passthrough: rate not adjustable"})")
        CarLifeState.video = "HU requests $requested, encoding ${w}x$h"
        sendCmd(Msg.VIDEO_ENCODER_INIT_DONE, Msgs.videoEncoderInfo(w, h, fps))
        sendCmd(Msg.FOREGROUND, null)
        // VW Tharu XR 2026 (CarLife 2.1) sends no START after INIT_DONE, waits for video and breaks USB after ~5.5 s.
        try {
            sched.schedule({
                if (!closed.get() && !carlifeStarted) {
                    AppLog.i("== START not received within ${Handshake.START_FALLBACK_MS} ms after INIT_DONE: starting video locally")
                    onVideoStart()
                }
            }, Handshake.START_FALLBACK_MS, TimeUnit.MILLISECONDS)
        } catch (_: java.util.concurrent.RejectedExecutionException) {
            // Session already closing.
        }
    }

    private var desayLogged = false

    private fun logDesay() {
        if (!bridge.huDesayG6S || desayLogged) return
        desayLogged = true
        AppLog.i("== HU Desay G6S: route NAVI=1 disabled")
    }

    /**
     * Mobis CCNC (h242): Baidu mode behavior requiring flag even before STATISTIC_INFO. Flag arrives via HU_INFO
     * (fallback indicator is channel in STATISTIC_INFO), so invoke after both. Once per session.
     */
    private fun applyMobis() {
        if (!bridge.huMobisNx4c || mobisApplied) return
        mobisApplied = true
        transport.setWholeWrites(true)
        AppLog.i("== Mobis CCNC: AOA writes as Baidu (8-byte header and entire inner in one write each), empty VIDEO_DATA after ${MOBIS_KEEPALIVE_MS} ms of silence")
    }

    /** [Handshake.MIC_INIT_DELAY_MS] after STATISTIC_INFO, Baidu initializes voice (CarlifeConnectHsgHandler :490-495). */
    private fun scheduleMobisMic() {
        if (!bridge.huMobisNx4c || mobisMicScheduled) return
        mobisMicScheduled = true
        try {
            sched.schedule({ sendMobisMic() }, Handshake.MIC_INIT_DELAY_MS, TimeUnit.MILLISECONDS)
        } catch (_: java.util.concurrent.RejectedExecutionException) {
            // Session already closing.
        }
    }

    private fun sendMobisMic() {
        if (closed.get()) return
        val items = huFeatureItems
        val what = Handshake.baiduMicStart(items ?: emptyList())
        val src = if (items == null) "FEATURE_CONFIG not yet received, using Baidu defaults" else "FEATURE_CONFIG: ${huFeature ?: "empty"}"
        when (what) {
            Handshake.MicStart.END -> {
                AppLog.i("MIC -> HU: Mobis CCNC, MIC_RECORD_END as Baidu ($src)")
                sendCmd(Msg.MIC_RECORD_END, null)
            }
            Handshake.MicStart.WAKEUP_START -> {
                AppLog.i("MIC -> HU: Mobis CCNC, MIC_RECORD_WAKEUP_START as Baidu ($src)")
                sendCmd(Msg.MIC_RECORD_WAKEUP_START, null)
            }
            Handshake.MicStart.NONE -> AppLog.i("MIC: Mobis CCNC, Baidu sends nothing to HU here ($src)")
        }
    }

    private fun onFeatureConfig(m: CmdMsg) {
        val fc = FeatureConfig.parse(m.body)
        if (fc == null) {
            AppLog.i("== FEATURE_CONFIG parse failed (${m.body.size} bytes)")
            return
        }
        huFeature = fc.items.joinToString(" ") { "${it.first}=${it.second}" }
        huFeatureItems = fc.items
        bridge.onHuFeatureConfig(fc.value("AUDIO_TRANSMISSION_MODE"))
        // Baidu FeatureConfigManager.excute :241-243: VOICE_MIC -> MODULE_STATUS{moduleID=6, statusID=value} immediately.
        val voiceMic = fc.value("VOICE_MIC")
        if (bridge.huMobisNx4c && voiceMic != null) {
            AppLog.i("== VOICE_MIC=$voiceMic: Mobis CCNC, sending MODULE_STATUS moduleID=$MODULE_MIC statusID=$voiceMic as Baidu")
            sendModuleStatus(MODULE_MIC, voiceMic)
        }
        AppLog.i("== HU FEATURE_CONFIG (${fc.items.size} keys), btAudio=${fc.huBtAudioSupport} btName=${fc.huBtName} btMAC=${fc.huBtMac}")
        for ((k, v) in fc.items) AppLog.i("   feature $k = $v")
        val enc = fc.value(FEATURE_CONTENT_ENCRYPTION)
        encryptionNeeded = enc?.let { it == 1 }
        AppLog.i("== CONTENT_ENCRYPTION=${enc ?: "not listed"}, CONNECT_TYPE=${fc.value("CONNECT_TYPE") ?: "none"}")
        WLog.ev(WLog.HS, "FEATURE_CONFIG", "keys" to fc.items.size, "CONNECT_TYPE" to fc.value("CONNECT_TYPE"), "CONTENT_ENCRYPTION" to enc)
        if (enc == 1) {
            AppLog.i("== !!! HU REQUIRES CHANNEL ENCRYPTION (CONTENT_ENCRYPTION=1): RSA/AES sequence (0x1006A..0x1006E) required, not implemented yet")
        }
    }

    /** START: AA gate resets; placeholder (if active) starts with SPS+PPS+IDR. */
    @Synchronized private fun onVideoStart() {
        sessionMilestones.record(SessionEvent.VIDEO_START)
        touchRepeats.resetBoundary()
        if (!carlifeStarted || paused) desktopAv.reset(true)
        paused = false
        val videoStartMs = SystemClock.elapsedRealtime()
        desktopVideoDelivery.start(videoStartMs)
        videoWriteObservation.start(videoStartMs)
        if (pendingW <= 0) {
            resolveDesktopGeometry()
            if (cfg.desktopVideo != null) {
                pendingFps = chooseVideoFps(0)
                targetFps = pendingFps
                desktopFrameRate.reset(targetFps)
                videoInited = true // A late INIT must not resize a running Surface.
            }
            pendingW = mode.outW
            pendingH = mode.outH
            chosen = "${mode.outW}x${mode.outH} (START without INIT, bridge, mode ${mode.label})"
        }
        carlifeStarted = true
        synchronized(videoLock) {
            csdPending = true
            lastVideoTx = SystemClock.elapsedRealtime()
        }
        CarLifeState.status = "video: bridge"
        bridge.onCarlifeStart()
        if (bannerText != null) startOrUpdatePlaceholder()
    }

    private fun startOrUpdatePlaceholder() {
        synchronized(srcLock) {
            val text = bannerText ?: return
            val cur = source
            if (cur != null) {
                cur.banner = text
                cur.requestKeyFrame()
                return
            }
            // Pioneer RM56E8B (h277), Mazda 20622111 (h359): USB placeholder also respects HU ceiling (no setEncoderBitrate: srcLock held here).
            val stubBps = when {
                bridge.huPioneerRm56 -> minOf(mode.bitrate, AaBridgeCore.PIONEER_RM56_CEILING_BPS)
                bridge.huMazda20622111 -> minOf(mode.bitrate, AaBridgeCore.MAZDA_20622111_CEILING_BPS)
                else -> mode.bitrate
            }
            // h529: in SPS-cropped passthrough, placeholder uses AA frame with same margins; HU sees no size change when switching to AA.
            // Wireless too: with Also over Wi-Fi enabled, passthrough applies there (stubInAaGeometry checks transcoding itself).
            val mobis = bridge.huMobisNx4c
            stubCropped = !mobis && bridge.stubInAaGeometry
            val s = if (mobis) {
                VideoSource(pendingW, pendingH, AaBridgeCore.MOBIS_FPS, mobisStubCeiling.current, this, baidu = true, brandArtwork = brandArtwork)
            } else if (stubCropped) {
                val (x, y) = bridge.spsCropOrigin
                VideoSource(mode.aaW, mode.aaH, pendingFps, stubBps, this, Rect(x, y, x + mode.outW, y + mode.outH), brandArtwork = brandArtwork)
            } else {
                VideoSource(pendingW, pendingH, pendingFps, if (air) bitratePolicy.current else stubBps, this, brandArtwork = brandArtwork)
            }
            s.banner = text
            try {
                s.start()
                source = s
                AppLog.i("BRIDGE placeholder: encoder ${s.encoderName} ${s.width}x${s.height}" +
                    (if (stubCropped) " (AA frame, SPS crop to ${mode.outW}x${mode.outH})" else "") + ", text '$text'")
            } catch (e: Exception) {
                AppLog.e("failed to start placeholder encoder", e)
                s.stop()
            }
        }
    }

    override fun sendVideo(payload: ByteArray): Boolean = sendVideoAt(payload, null)

    override fun sendVideoAt(payload: ByteArray, presentationUs: Long?): Boolean {
        if (closed.get() || paused) return false
        synchronized(videoLock) {
            val data = withFixedSps(payload)
            if (!admitDesktopFrame(data) || videoOverflow()) return false
            lastVideoTx = SystemClock.elapsedRealtime()
            return sendVideoData(data, presentationUs)
        }
    }

    override val isAir: Boolean get() = air

    override fun sendVideoTakeover(payload: ByteArray): Boolean = sendVideoTakeoverAt(payload, null)

    override fun sendVideoTakeoverAt(payload: ByteArray, presentationUs: Long?): Boolean {
        if (closed.get() || paused) return false
        synchronized(videoLock) {
            val data = withFixedSps(payload)
            if (!admitDesktopFrame(data) || videoOverflow()) return false
            // Same lock as placeholder onFrame: no placeholder frame can be sent after AA IDR.
            acceptEncoder = false
            lastVideoTx = SystemClock.elapsedRealtime()
            return sendVideoData(data, presentationUs)
        }
    }

    /** Reject an oversize access unit before any of its bytes enter the receiver's decoder. */
    private fun admitDesktopFrame(payload: ByteArray): Boolean {
        if (cfg.desktopVideo == null) return true
        val reduced = com.headswap.desk.aa.DesktopFrameBudget.reducedBitrate(payload.size, effectiveEncoderBitrate()) ?: return true
        if (bitratePolicy.lowerCeiling(reduced)) {
            applyEncoderBitrate()
            AppLog.i("DESKTOP VIDEO: access unit ${payload.size} exceeds compatibility budget; bitrate=${bitratePolicy.current}", false)
        }
        vDropped++
        return false // The bridge retires dependent P-frames and requests a fresh IDR at the lower rate.
    }

    private fun videoTime(presentationUs: Long? = null): Int = if (cfg.desktopVideo != null)
        mediaClock.wireVideoSeconds(presentationUs, System.nanoTime() / 1000) else unixSeconds()

    private fun effectiveEncoderBitrate(): Int {
        val receiverLimit = mobisAaCeiling.current.takeIf { bridge.huMobisNx4c }
        return if (cfg.desktopVideo != null) DesktopVideoQuality.encoderBitrate(bitratePolicy, receiverLimit)
            else receiverLimit ?: bitratePolicy.current
    }
    private fun applyEncoderBitrate(): Boolean = bridge.applyVideoTuning(this, bitrate = ::effectiveEncoderBitrate)
    private fun effectiveEncoderFps(): Int {
        val desired = if (cfg.desktopVideo != null) minOf(targetFps, desktopFrameRate.current) else targetFps
        return thermalThrottle.capFps(if (bridge.huMobisNx4c) minOf(desired, AaBridgeCore.MOBIS_FPS) else desired)
    }
    private fun applyEncoderFps(): Boolean = bridge.applyVideoTuning(this, fps = ::effectiveEncoderFps)

    /** The existing Mazda compatibility path keeps one timestamp across all fragments. */
    private fun sendVideoData(data: ByteArray, presentationUs: Long? = null): Boolean {
        val frame = if (cfg.desktopVideo != null && presentationUs != null)
            desktopAv.frame(presentationUs, 5 in AnnexB.nalTypes(data), effectiveEncoderFps()) ?: return false else null
        fun fragment(bytes: ByteArray, last: Boolean) {
            if (frame != null) transport.sendVideoFragment(bytes, frame, last) else send(Ch.VIDEO, bytes)
        }
        val max = AaBridgeCore.MAZDA_20622111_MAX_VIDEO_PACKET
        if (!bridge.huMazda20622111 || data.size <= max) {
            fragment(Wire.dataInner(Msg.VIDEO_DATA, videoTime(presentationUs), data), true)
            return true
        }
        if (!splitLogged) {
            splitLogged = true
            AppLog.i("video: Mazda 20622111, splitting ${data.size}-byte frame into ${(data.size + max - 1) / max} VIDEO_DATA packets of ≤ $max bytes")
        }
        val ts = videoTime(presentationUs)
        var off = 0
        while (off < data.size) {
            val end = minOf(off + max, data.size)
            fragment(Wire.dataInner(Msg.VIDEO_DATA, ts, data.copyOfRange(off, end)), end == data.size)
            off = end
        }
        return true
    }

    /** All H.264 sent to HU (bridge, capture, placeholder) passes AnnexB.fixSps: HU rejects Exynos SPS signature. */
    private fun withFixedSps(payload: ByteArray): ByteArray {
        val out = AnnexB.fixSps(payload, pendingW, pendingH)
        if (out !== payload && !spsFixLogged) {
            spsFixLogged = true
            val i = payload.indices.firstOrNull { payload[it] != out[it] } ?: return out
            val from = maxOf(0, i - 4)
            AppLog.i("video: HU SPS adjusted for ${pendingW}x$pendingH: ${Hex.compact(payload.copyOfRange(from, i + 4), 8)}" +
                " -> ${Hex.compact(out.copyOfRange(from, i + 4), 8)}")
        }
        return out
    }

    /**
     * Video queue overloaded: more than 30 queued frames or more bytes than ~500 ms of drain capacity (512 KB until measured).
     * Checked before adding a new frame: an IDR is always accepted into an empty queue. On rejection, caller drops the frame
     * and waits for IDR (bridge: outGotIdr=false; placeholder: csdPending=true); never send P frames after a lost frame.
     */
    private fun videoOverflow(): Boolean {
        val over = VideoQueueLimit.overflow(transport.queuedVideoFrames, transport.queuedVideoBytes, transport.drainBytesPerSec)
        if (over) {
            lastOverflowMs = SystemClock.elapsedRealtime()
            overflows++
        }
        return over
    }

    override fun videoStats(): LinkVideoStats {
        val bytes = transport.queuedVideoBytes
        val rate = transport.drainBytesPerSec
        return LinkVideoStats(rate, VideoQueueLimit.backlogMs(bytes, rate), transport.queuedVideoFrames, bytes)
    }

    /**
     * Encoder bitrate adaptation (every 100 ms): backlog and drain -> BitratePolicy -> MediaCodec.setParameters at runtime.
     * Transcoding only: passthrough forwards AA H.264 unchanged, so bitrate would not change.
     */
    private fun adaptBitrate() {
        try {
            if (closed.get() || !carlifeStarted) return
            if (bridge.huMobisNx4c && cfg.desktopVideo == null) {
                if (!mobisAdaptLogged) {
                    mobisAdaptLogged = true
                    AppLog.i("video: Mobis CCNC, backlog adaptation disabled: encoder ${AaBridgeCore.MOBIS_BITRATE / 1000} kbps VBR as Baidu, reduction only for IDR size > ${IdrBitrateCeiling.LIMIT_BYTES / 1024} KB")
                }
                return
            }
            if (!bridge.transcodeEnabled) {
                if (!passthroughBitrateLogged) {
                    passthroughBitrateLogged = true
                    AppLog.i("video: passthrough, bitrate adaptation unavailable (AA H.264 forwarded unchanged)")
                }
                return
            }
            // On wireless the policy also controls the placeholder (CBR at ceiling while AA starts); leave USB placeholder unchanged.
            val placeholder = if (air && !bridge.isTranscoding) source else null
            if (!bridge.isTranscoding && placeholder == null) return
            val now = SystemClock.elapsedRealtime()
            val rate = transport.drainBytesPerSec
            val qf = transport.queuedVideoFrames
            if (qf > maxQueueFrames) maxQueueFrames = qf
            val real = maxOf(transport.videoWriteAgeMs, VideoQueueLimit.backlogMs(transport.queuedVideoBytes, rate))
            val sinceOverflow = lastOverflowMs.let { if (it == NEVER_MS) -1L else now - it }
            applyHuCeilings()
            val old = bitratePolicy.current
            val backlog = VideoQueueLimit.policyBacklogMs(real, sinceOverflow)
            if (cfg.desktopVideo != null && encodingSurface) {
                desktopFrameRate.update(now, backlog, thermalThrottle.capFps(targetFps), sinceOverflow in 0..200)
                    ?.let { fps ->
                        applyEncoderFps()
                        AppLog.i("DESKTOP VIDEO: dynamic fps=$fps max=$targetFps backlog=${backlog.toInt()}ms", false)
                    }
            }
            val bps = bitratePolicy.update(now, backlog, rate) ?: return
            if (placeholder?.setBitrate(bitratePolicy.current) ?: applyEncoderBitrate()) {
                val who = if (placeholder != null) "placeholder" else "encoder"
                AppLog.i("video: $who bitrate ${old / 1000} -> ${bps / 1000} kbps (${bitratePolicy.lastReason}; ceiling ${bitratePolicy.ceilingBps / 1000})")
                if (air) WLog.ev(WLog.VIDEO, "bitrate", "fromKbps" to old / 1000, "toKbps" to bps / 1000,
                    "src" to if (placeholder != null) "placeholder" else "aa", "why" to bitratePolicy.lastReason)
            }
        } catch (e: Exception) {
            AppLog.e("bitrate adaptation", e)
        }
    }

    /**
     * VW ID (h196): HU breaks USB with EIO on IDR > ~600 KiB. Transcoding ceiling 2 Mbps under HU flag (flag may arrive
     * after encoder startup, so bitrate is reduced at runtime). At 4 Mbps session broke within 10–15 s while safeguard
     * lowered ceiling; over the drive it converged to 1.7 Mbps. Other HUs are unaffected.
     */
    private fun applyVwCeiling() {
        if (!bridge.huVw20082138) return
        val old = bitratePolicy.current
        if (!bitratePolicy.lowerCeiling(VW_20082138_CEILING_BPS)) return
        AppLog.i("VW ID: bitrate ceiling ${bitratePolicy.ceilingBps / 1000} kbps (IDR size limit)")
        if (bitratePolicy.current != old) applyEncoderBitrate()
    }

    /**
     * Pioneer RM56E8B (h277): HU breaks USB with EIO within 25–30 s at 4–5 Mbps, lasted 195 s at ~2 Mbps, stable only at 800 kbps.
     * Ceiling 1 Mbps under HU flag (HU_INFO arrives before INIT, but ceiling also applies at runtime). Thermal ceiling
     * ([BitratePolicy.thermalCapBps]) is independent and combined via min in update(), so there is no conflict.
     */
    private fun applyPioneerCeiling() {
        if (!bridge.huPioneerRm56) return
        val old = bitratePolicy.current
        if (!bitratePolicy.lowerCeiling(AaBridgeCore.PIONEER_RM56_CEILING_BPS)) return
        AppLog.i("Pioneer RM56E8B: bitrate ceiling ${bitratePolicy.ceilingBps / 1000} kbps")
        if (bitratePolicy.current != old) applyEncoderBitrate()
    }

    /** Mazda 20622111 (h238/h359): ceiling 1.5 Mbps to reduce IDRs exceeding HU packet limit. */
    private fun applyMazda20622111Ceiling() {
        if (!bridge.huMazda20622111) return
        val old = bitratePolicy.current
        if (!bitratePolicy.lowerCeiling(AaBridgeCore.MAZDA_20622111_CEILING_BPS)) return
        AppLog.i("Mazda 20622111: bitrate ceiling ${bitratePolicy.ceilingBps / 1000} kbps")
        if (bitratePolicy.current != old) applyEncoderBitrate()
    }

    private fun applyHuCeilings() {
        applyVwCeiling()
        applyPioneerCeiling()
        applyMazda20622111Ceiling()
        if (cfg.desktopVideo != null && bridge.huMobisNx4c && bitratePolicy.lowerCeiling(AaBridgeCore.MOBIS_BITRATE))
            applyEncoderBitrate()
    }

    /** Native Mobis keeps its compatibility maximum, but an explicit lower HU request still wins. */
    private fun huMaxFps(): Int? = when {
        bridge.huPioneerRm56 -> AaBridgeCore.PIONEER_RM56_MAX_FPS
        cfg.desktopVideo != null && bridge.huMobisNx4c -> AaBridgeCore.MOBIS_FPS
        else -> null
    }

    /**
     * Mobis CCNC (h242): HU enters START -> EIO loop on IDR > ~600 KB; qti VBR IDR grows every second in motion
     * (200 -> 712 KB at 3.84 Mbps). Each IDR > 300 KB reduces encoder bitrate ×0.7 (floor 1 Mbps); several consecutive
     * small IDRs restore it ×1.15 ([IdrBitrateCeiling]). [apply] applies new bitrate to source encoder.
     */
    private fun mobisKeyFrame(size: Int, ceiling: IdrBitrateCeiling, who: String, apply: (Int) -> Unit) {
        val old = ceiling.current
        val bps = ceiling.onKeyFrame(size)
        if (bps == null) {
            if (ceiling.stuckAtFloor == 1) {
                AppLog.i("Mobis: IDR ${size / 1024} KB > ${IdrBitrateCeiling.LIMIT_BYTES / 1024}, $who bitrate ${old / 1000} kbps already at floor")
            }
            return
        }
        try {
            apply(bps)
        } catch (e: Exception) {
            AppLog.e("Mobis: $who bitrate", e)
        }
        if (bps < old) {
            AppLog.i("Mobis: IDR ${size / 1024} KB > ${IdrBitrateCeiling.LIMIT_BYTES / 1024}, $who bitrate ${old / 1000} -> ${bps / 1000} kbps")
        } else {
            AppLog.i("Mobis: ${IdrBitrateCeiling.CALM_COUNT} consecutive IDRs < ${IdrBitrateCeiling.CALM_BYTES / 1024} KB, $who bitrate ${old / 1000} -> ${bps / 1000} kbps")
        }
    }

    /** VW ID safeguard: IDR > 450 KB reduces ceiling ×0.75 (not below 1.5 Mbps), at most once a second; frame already sent. */
    override fun onEncodedKeyFrame(size: Int) {
        if (bridge.huMobisNx4c) {
            mobisKeyFrame(size, mobisAaCeiling, "encoder") { applyEncoderBitrate() }
            return
        }
        if (size <= VW_20082138_IDR_LIMIT) return
        val now = SystemClock.elapsedRealtime()
        if (vwIdrCutMs != NEVER_MS && now - vwIdrCutMs < VW_20082138_CUT_INTERVAL_MS) return
        applyVwCeiling()
        val old = bitratePolicy.current
        if (!bitratePolicy.lowerCeiling(maxOf(VW_20082138_MIN_BPS, (bitratePolicy.ceilingBps * 0.75).toInt()))) return
        vwIdrCutMs = now
        AppLog.i("VW ID: IDR $size bytes > $VW_20082138_IDR_LIMIT, bitrate ceiling -> ${bitratePolicy.ceilingBps}")
        if (bitratePolicy.current != old) applyEncoderBitrate()
    }

    /** Bridge audio: MEDIA/TTS channel, 12-byte header; time = millis & 0xFFFFFFFF in DATA, 0 in INIT/STOP (as Baidu). */
    override fun sendAudio(channel: Int, type: Int, payload: ByteArray): Boolean {
        if (closed.get()) return false
        if (payload.isNotEmpty() && transport.queueSize(channel) > MAX_AUDIO_QUEUE) return false   // Audio must not crowd out queued video.
        if (cfg.desktopVideo != null && channel == Ch.MEDIA && type != CarlifeAudio.MEDIA_DATA) desktopAv.clearAudio()
        val isData = type == CarlifeAudio.MEDIA_DATA || type == CarlifeAudio.TTS_DATA || type == CarlifeAudio.VR_DATA
        val time = if (isData) (System.currentTimeMillis() and 0xFFFFFFFFL).toInt() else 0
        send(channel, Wire.dataInner(type, time, payload))
        return true
    }

    override fun sendAudioAt(channel: Int, type: Int, payload: ByteArray, capturedAtUs: Long): Boolean {
        if (cfg.desktopVideo == null) return sendAudio(channel, type, payload)
        if (closed.get()) return false
        val nowUs = System.nanoTime() / 1000
        val time = mediaClock.wireAudioMillis(capturedAtUs, nowUs)
        return desktopAv.pcm(channel, Wire.dataInner(type, time, payload), capturedAtUs)
    }

    /** h425: drop MEDIA_DATA tail not yet written to USB (HU entered call and stopped reading). Shared queue: leave other channels untouched. */
    override fun dropQueuedMedia(): Int {
        if (closed.get()) return 0
        desktopAv.clearAudio()
        return transport.dropQueued(Ch.MEDIA) { it.size >= 12 && Wire.u32(it, 8) == CarlifeAudio.MEDIA_DATA }
    }

    /** MODULE_STATUS for a single module (NAVI before TTS, MUSIC on MEDIA INIT/PAUSE), as in Baidu ModuleStatusManage. */
    override fun sendModuleStatus(module: Int, status: Int): Boolean {
        if (closed.get()) return false
        moduleStatus.sendSingle(module, status)
        return true
    }

    /** CMD GO_TO_DESKTOP (MD -> HU, empty body): HU displays its own desktop. */
    override fun goToDesktop() {
        if (closed.get()) return
        AppLog.i("-> HU: GO_TO_DESKTOP")
        sendCmd(Msg.GO_TO_DESKTOP, null)
    }

    /**
     * HU microphone recording as in Baidu MD: start = MIC_RECORD_RECOG_START (VrManager.sendStartRecogMsgToVehicle)
     * and MODULE_STATUS VR=1 (prepareShowVr); stop = MIC_RECORD_END (sendRecordEndMsgToVehicle) and VR=0 (prepareCloseVr).
     */
    override fun requestMicRecord(start: Boolean): Boolean {
        if (closed.get()) return false
        if (start) {
            micRxPackets = 0
            micRxBytes = 0
            AppLog.i("MIC -> HU: MIC_RECORD_RECOG_START${if (cfg.micVrStatus) " + MODULE_STATUS VR=1" else ""}")
            sendCmd(Msg.MIC_RECORD_RECOG_START, null)
            if (cfg.micVrStatus) {
                lastOwnVrOnMs = SystemClock.elapsedRealtime()
                sendModuleStatus(MODULE_VR, 1)
            }
        } else {
            AppLog.i("MIC -> HU: MIC_RECORD_END${if (cfg.micVrStatus) " + MODULE_STATUS VR=0" else ""}; received $micRxPackets packets, $micRxBytes bytes from HU")
            sendCmd(Msg.MIC_RECORD_END, null)
            if (cfg.micVrStatus) sendModuleStatus(MODULE_VR, 0)
        }
        return true
    }

    // ---------------- AA metadata -> CarLife ----------------
    // All three messages use one metaExec thread: MEDIA_INFO -> PROGRESS order is preserved, while artwork transcoding
    // and arrow drawing do not hold the bridge monitor (called from AA session thread under it).

    private fun metaSubmit(what: String, task: () -> Unit): Boolean {
        if (closed.get()) return false
        return try {
            metaExec.execute {
                try {
                    if (!closed.get()) task()
                } catch (e: Throwable) {
                    AppLog.e("metadata: $what", e)
                }
            }
            true
        } catch (_: java.util.concurrent.RejectedExecutionException) {
            false
        }
    }

    override fun sendMediaInfo(info: CarlifeMediaInfo): Boolean {
        if (!cfg.metaMusic) {
            if (!metaMusicOffLogged) AppLog.i("metadata: music disabled in settings, not sending MEDIA_INFO")
            metaMusicOffLogged = true
            return false
        }
        val subscription = musicHud
        if (!subscription.on) return false
        return metaSubmit("MEDIA_INFO") {
            val art = info.art
            val jpeg = when {
                art == null || art.isEmpty() -> ByteArray(0)
                art.contentEquals(lastArtSrc) -> lastArtJpeg
                else -> {
                    val t = SystemClock.elapsedRealtime()
                    // Mazda 20622111 (h359): packet > ~16 KiB stalls USB; 24 KB artwork ended session 3 s after image.
                    val limit = if (bridge.huMazda20622111) AaBridgeCore.MAZDA_20622111_ART_BYTES else MetaImages.MAX_BYTES
                    val j = MetaImages.albumJpeg(art, limit) ?: ByteArray(0)
                    AppLog.i("metadata: artwork ${PbText.blob(art)} -> ${PbText.blob(j)} in ${SystemClock.elapsedRealtime() - t} ms", ui = false)
                    lastArtSrc = art
                    lastArtJpeg = j
                    j
                }
            }
            if (musicHud === subscription) sendCmd(Msg.MEDIA_INFO, Msgs.mediaInfo(info, jpeg))
        }
    }

    override fun sendMediaProgress(progressBar: Int): Boolean {
        val subscription = musicHud
        if (!cfg.metaMusic || !subscription.on) return false
        return metaSubmit("MEDIA_PROGRESS_BAR") {
            if (musicHud === subscription) sendCmd(Msg.MEDIA_PROGRESS_BAR, Msgs.mediaProgress(progressBar))
        }
    }

    override fun sendNaviTurn(info: NaviTurnInfo): Boolean = synchronized(bridge) {
        val subscription = naviHud
        if (closed.get() || !navigationEnabled || !subscription.on) return@synchronized false
        sendNavigationDelivery(navigationStreetPresentation.accept(info), subscription)
    }

    /** Presentation changes use the same metadata queue and never rearm navigation or change its distance. */
    private fun sendNavigationDelivery(delivery: NavigationStreetPresentation.Delivery, subscription: HudSubscription): Boolean {
        val info = delivery.info
        val honda = bridge.huHonda
        val sent = NavigationStreetNames.format(info, delivery.enabled, honda)
        // Honda requires bytes field6 even if an older installation has disabled bitmap icons.
        val field6 = NavigationStreetNames.field6(cfg.naviField6, honda)
        if (clearingNavigation && info.action == 3) {
            // Queue the final HIDE before changing the advertised capability. A HU
            // can send STOP immediately on seeing DONE(false).
            sendCmd(Msg.NAVI_NEXT_TURN_INFO, Msgs.naviNextTurn(sent, field6, ByteArray(0)))
            return true
        }
        return metaSubmit("NAVI_NEXT_TURN_INFO") {
            // Route end (action 3): empty icon, as in Baidu onNaviStateChange(false).
            val icon = if (!cfg.naviField6.icon || info.action == 3) ByteArray(0) else turnIcons.getOrPut(info.nextTurn) {
                MetaImages.turnIcon(info.nextTurn).also {
                    AppLog.i("metadata: arrow nextTurn=${info.nextTurn} ${PbText.blob(it)}", ui = false)
                }
            }
            val body = Msgs.naviNextTurn(sent, field6, icon)
            synchronized(bridge) {
                if (naviHud === subscription && navigationStreetPresentation.current(delivery)) {
                    sendCmd(Msg.NAVI_NEXT_TURN_INFO, body)
                    navigationStreetPresentation.submitted(delivery)
                }
            }
        }
    }

    /** Bridge transcoder: AA decoder (mode frame) -> crop -> encoder Surface (mode output). Null if MediaCodec failed to start. */
    override fun createTranscoder(out: TranscodeOutput): VideoTranscoder? = createBridgeEncoder(out, false)

    override fun createSurfaceEncoder(out: TranscodeOutput): VideoTranscoder? = createBridgeEncoder(out, true)

    private fun createBridgeEncoder(out: TranscodeOutput, directSurface: Boolean): VideoTranscoder? = try {
        if (directSurface) {
            require(DesktopVideoGeometry.matchesNative(mode)) { "Desktop encoder requires native ${DesktopVideoGeometry.outLabel} geometry" }
            encodingSurface = true
        }
        applyHuCeilings()
        val mobis = bridge.huMobisNx4c   // Baidu: 20 fps, VBR up to 3.84 Mbps; bitrate controlled only by IDR ceiling (mobisKeyFrame).
        if (directSurface) {
            // A thermal transition may have happened while the lower-bitrate placeholder
            // was active. Apply that same level to the newly selected Surface policy.
            bitratePolicy.setThermalCap(if (thermalThrottle.level == ThermalLevel.NORMAL) Int.MAX_VALUE
                else thermalThrottle.capBitrate(bitratePolicy.ceilingBps))
            val actualBps = effectiveEncoderBitrate()
            AppLog.i("DEX video quality native=${mode.outW}x${mode.outH} singleEncode=true " +
                "targetKbps=${actualBps / 1000} ceilingKbps=${bitratePolicy.ceilingBps / 1000} " +
                "profile=${bitratePolicy.profile.name} adaptive=true", false)
        }
        AaTranscoder(
            mode.outW, mode.outH, if (directSurface) effectiveEncoderFps()
                else thermalThrottle.capFps(if (mobis) AaBridgeCore.MOBIS_FPS else targetFps),
            effectiveEncoderBitrate(), out, { AppLog.i(it, false) },
            srcWidth = if (directSurface) mode.outW else mode.aaW,
            srcHeight = if (directSurface) mode.outH else mode.aaH,
            crop = if (directSurface) com.headswap.desk.aa.VideoCrop.NONE else mode.cropFor(bridge.marginsAtBottom),
            baidu = mobis, directSurface = directSurface,
            capabilityFps = if (mobis) AaBridgeCore.MOBIS_FPS else targetFps,
        ).also { it.start() }
    } catch (e: Exception) {
        AppLog.e("BRIDGE transcoder not created", e)
        null
    }

    override fun showPlaceholder(text: String) {
        bannerText = text
        synchronized(videoLock) {
            if (!acceptEncoder) csdPending = true
            acceptEncoder = true
        }
        if (carlifeStarted && !closed.get()) {
            synchronized(videoLock) { csdPending = true }
            startOrUpdatePlaceholder()
        }
    }

    override fun placeholderSnapshot(): android.graphics.Bitmap? = try {
        synchronized(srcLock) { source }?.snapshot()
    } catch (e: Exception) {
        AppLog.e("placeholder snapshot for transition", e)
        null
    }

    override fun hidePlaceholder() {
        synchronized(videoLock) { acceptEncoder = false }
        bannerText = null
        val old = synchronized(srcLock) {
            val o = source
            source = null
            o
        }
        if (old != null) Thread({ old.stop() }, "cl-placeholder-stop").start()
    }

    // ---------------- TOUCH ----------------

    private fun onTouch(m: CmdMsg) {
        if (m.type == Msg.TOUCH_CAR_HARD_KEY_CODE) {
            touchRepeats.resetBoundary()
            val code = PbReader.parse(m.body)?.let { PbReader.int(it, 1) }
            AppLog.i("== HARD KEY keycode=$code")
            if (code != null) bridge.onCarlifeHardKey(code)
            return
        }
        val t = CarlifeTouch.parse(m.type, m.body) ?: run {
            touchRepeats.resetBoundary()
            return
        }
        touchRepeats.observe(!m.truncated && m.type == Msg.TOUCH_ACTION && t.action == 0 && t.fingers == 1,
            m.body, SystemClock.elapsedRealtime())
        setTouchMode(
            if (m.type == Msg.TOUCH_ACTION) "TOUCH_ACTION (transparent, TRANSPARENT_SEND_TOUCH_EVENT=true)"
            else "gesture (separate codes 0x68002..0x6800D)"
        )
        touchCount++
        val n = t.fingers
        if (n > 1 && maxFingers < 2) AppLog.i("== MULTITOUCH: HU sends second finger (action=${t.action} body=${m.body.size} bytes)")
        maxFingers = maxOf(maxFingers, n)
        // Pinch checklist: raw action, fingers, body length; log MOVE only on finger-count change to avoid bloating log.
        if (t.masked != 2 || n != lastMoveFingers) {
            AppLog.i("TOUCH action=${t.action} fingers=$n body=${m.body.size} bytes", false)
            lastMoveFingers = if (t.masked == 2) n else 0
        }
        // Gesture opcodes also normalize to action 3; only raw TOUCH_ACTION means CANCEL.
        val desktopCancel = bridge.desktopInputEnabled && m.type == Msg.TOUCH_ACTION && t.masked == 3
        if (t.masked in TOUCH_TO_AA || desktopCancel) bridge.onCarlifeTouch(t.action, t.x, t.y, t.px, t.py)
        CarLifeState.touch = "$touchMode; events=$touchCount; max fingers=$maxFingers; last act=${t.action} x=${t.x} y=${t.y}" +
            (if (n > 1) " px=${t.px} py=${t.py}" else "")
    }

    private fun setTouchMode(mode: String) {
        if (touchMode != mode) {
            touchMode = mode
            AppLog.i("== TOUCH MODE: $mode")
        }
    }

    // ---------------- writing ----------------

    private fun sendCmd(type: Int, body: ByteArray?) = send(Ch.CMD, Wire.cmdInner(type, body))

    private fun send(chan: Int, inner: ByteArray) {
        if (closed.get()) return
        if (bridge.huMazda20622111 && inner.size > AaBridgeCore.MAZDA_20622111_MAX_VIDEO_PACKET + 12) {
            // h359 safeguard: VIDEO_DATA already split; do not send other packets above HU limit, or HU stops reading USB.
            AppLog.i("Mazda 20622111: ch$chan packet ${inner.size} bytes exceeds HU limit, not sending")
            return
        }
        transport.send(chan, inner)
    }

    /** After writing to transport (writer thread). */
    private fun logTx(chan: Int, inner: ByteArray) {
        desktopAudioOutputLease.writeCompleted(SystemClock.elapsedRealtime())
        if (Ch.isCmdStyle(chan)) {
            val m = Wire.parseCmd(inner) ?: return
            val decoded = if (m.body.isEmpty()) null else ProtocolLogPolicy.protobuf(m.body, Schemas.byType[m.type])
            // Track progress once per second, distance update (action 2) likewise: log to file, not UI.
            val quiet = m.type == Msg.MEDIA_PROGRESS_BAR ||
                (m.type == Msg.NAVI_NEXT_TURN_INFO && PbReader.parse(m.body)?.let { PbReader.int(it, 1) } == 2)
            AppLog.msg("TX", chan, inner.size, m.type, m.declaredLen, decoded, inner, ui = !quiet)
        } else {
            val m = Wire.parseData(inner) ?: return
            val completedMs = SystemClock.elapsedRealtime()
            desktopVideoDelivery.writeCompleted(chan, m.type, m.data.size, completedMs)
            if (chan == Ch.VIDEO && m.type == Msg.VIDEO_DATA) {
                videoWriteObservation.completed(m.data.size, completedMs)
                if (m.data.isNotEmpty() && !m.truncated && m.declaredLen == inner.size - 12)
                    sessionMilestones.videoWritten()
            }
            if (chan != Ch.VIDEO) { // Bridge audio: always INIT/STOP, first DATA packets and every 200th.
                audioWriteObservation.completed(chan, m.type, m.declaredLen, inner.size - 12, completedMs)
                audioTx++
                if (m.type == CarlifeAudio.TTS_INIT) ttsTxSinceInit = 0
                val ttsHead = m.type == CarlifeAudio.TTS_DATA && ++ttsTxSinceInit <= TTS_TX_LOGGED
                if (m.data.size <= 16 || audioTx <= 3 || audioTx % 200 == 0L || ttsHead) {
                    AppLog.msg("TX", chan, inner.size, m.type, m.data.size, null, inner, ui = false)
                }
                return
            }
            if (m.data.isEmpty()) { // PAUSE keepalive: empty VIDEO_DATA (Desay) or VIDEO_HEARTBEAT (VW 20082120).
                vBeats++
                if (vBeats <= 3) AppLog.msg("TX", chan, inner.size, m.type, m.declaredLen, null, inner)
                return
            }
            vFrames++
            vBytes += m.data.size
            if (vFrames == 1L) WLog.ev(WLog.HS, "first-video", "bytes" to m.data.size)
            val key = AnnexB.nalTypes(m.data).contains(5)
            if (key) vKeys++
            val nals = AnnexB.nalTypes(m.data)
            if (vFrames <= 5 || key) {
                AppLog.msg("TX", chan, inner.size, m.type, m.declaredLen, "nal=$nals", inner, ui = vFrames <= 5)
            }
        }
    }

    private fun logSessionMilestones(snapshot: SessionMilestones.Snapshot?, terminal: Boolean, endpointLost: Boolean? = null) {
        if (snapshot == null) return
        val milestones = snapshot.milestones.joinToString(" ") {
            "${it.event.name}Count=${it.count} ${it.event.name}FirstMs=${it.firstOffsetMs ?: "unavailable"}"
        }
        AppLog.i("DB SESSION v1 scope=local_session_milestones terminal=$terminal " +
            "elapsedMs=${snapshot.elapsedMs ?: "unavailable"} endpointLost=${endpointLost ?: "unavailable"} " +
            "invalidClockSamples=${snapshot.invalidClockSamples} $milestones", false)
    }

    private fun logAudioWrites(snapshot: com.headswap.desk.diag.AudioWriteObservation.Snapshot?, terminal: Boolean) {
        if (snapshot == null) return
        for (lane in snapshot.channels) {
            AppLog.i("DB AUDIO v1 scope=completed_audio_data_writes channel=${lane.channel} " +
                "sessionElapsedMs=${snapshot.elapsedMs} terminal=$terminal packets=${lane.packets} " +
                "payloadBytes=${lane.payloadBytes} emptyDataMessages=${lane.emptyDataMessages} " +
                "invalidLengths=${lane.invalidLengths} invalidTimestamps=${lane.invalidTimestamps} " +
                "firstWriteMs=${lane.firstWriteMs ?: "unavailable"} " +
                "packetsPerSecond=${lane.packetsPerSecond ?: "unavailable"} " +
                "payloadBitsPerSecond=${lane.payloadBitsPerSecond ?: "unavailable"}", false)
        }
    }

    // ---------------- encoder video ----------------

    override fun onConfig(csd: ByteArray) {
        this.csd = csd
        val types = AnnexB.nalTypes(csd)
        var prof = ""
        if (csd.size > 8 && types.firstOrNull() == 7) {
            // [00 00 00 01][SPS header][profile_idc][constraints][level_idc]
            prof = " profile_idc=${csd[5].toInt() and 0xFF} constraints=0x%02X level_idc=${csd[7].toInt() and 0xFF}".format(csd[6].toInt() and 0xFF)
        }
        AppLog.i("encoder: codec config ${csd.size} bytes nal=$types$prof")
        AppLog.detail(Hex.dump(csd, 128))
    }

    override fun onFrame(data: ByteArray, key: Boolean) {
        if (closed.get() || paused) return
        synchronized(videoLock) {
            if (!acceptEncoder) return   // Placeholder hidden (AA video active): remaining encoder frames not needed.
            onEncoderFrame(data, key)
        }
    }

    private fun onEncoderFrame(data: ByteArray, key: Boolean) {
        if (key && bridge.huMobisNx4c) mobisKeyFrame(data.size, mobisStubCeiling, "placeholder") { source?.setBitrate(it) }
        if (!key && csdPending) {
            vDropped++
            return // Send nothing before first IDR (first packet must start with SPS).
        }
        if (videoOverflow()) {
            // Frame lost: cannot send subsequent P frames; wait for IDR again (csdPending), request IDR at most once per 1.5 s.
            vDropped++
            csdPending = true
            if (placeholderIdr.tryRequest(SystemClock.elapsedRealtime())) source?.requestKeyFrame()
            return
        }
        var payload = data
        if (key) {
            val c = csd
            if (csdPending && c != null && !AnnexB.startsWithSps(data)) payload = AnnexB.glue(c, data)
            csdPending = false
            if (stubCropped) payload = bridge.stubSpsCrop(payload)
        }
        lastVideoTx = SystemClock.elapsedRealtime()
        sendVideoData(withFixedSps(payload))
    }

    override fun onError(msg: String, t: Throwable?) {
        AppLog.e(msg, t)
        CarLifeState.status = "ERROR: $msg: ${t?.message}"
    }

    // ---------------- timer ----------------

    // First statistics window is relative to this session, not device boot.
    private var lastStatsAt = t0
    private var lastStatsFrames = 0L

    // No empty keepalives during active video: encoder supplies frames (repeat-previous-frame-after 100 ms).
    // During PAUSE (HU in own menu/source), channel otherwise stays silent:
    // - Desay G6S (Mazda CX-5) breaks USB after ~22 s of silence (EIO, Ivan's log 2026-10-12): empty VIDEO_DATA 0x20001,
    //   as in Baidu sendEmptyPacketBackground, every 2 s on USB and ~1 s on wireless (Wi-Fi HUs close video sockets sooner);
    // - VW channel 20082120 breaks channel 3.6–4 s after PAUSE even with 0x20001 every 1–2 s (h93, logs 2026-10-15 USB
    //   and 2026-10-16 Wi-Fi); reconnect with FOREGROUND pulled user out of HU menu into CarLife: VIDEO_HEARTBEAT 0x20002 immediately
    //   and every 100 ms, as in Baidu Recorder.sendEmptyPacketBackground (~50 ms). VW CNS3 channel 20082122 likewise,
    //   after ~5.6 s (h222, 2026-10-17 USB).
    // - Wireless Desay G6S (h211, reversing): empty VIDEO_DATA every 900 ms insufficient; after 24–28 s HU tears down
    //   Wi-Fi Direct; only pauses up to 25 s survived. Baidu sends VIDEO_HEARTBEAT during PAUSE (Recorder:906-926);
    //   send it every 100 ms, retain VIDEO_DATA for Desay USB.
    /**
     * HUs requiring VIDEO_HEARTBEAT every 100 ms during PAUSE: VW 20082120/20082122 (h93, h222), wireless VW BT 1420
     * (Pavel 2026-10-18: without PAUSE keepalive HU closed socket after ~1 min; with empty VIDEO_DATA it broke on START)
     * and wireless Desay G6S (h211).
     */
    private val pauseHeartbeatHu: Boolean
        get() = bridge.huVw20082120 || (air && (bridge.huVwBt1420 || bridge.huDesayG6S))

    private fun pauseHeartbeat() {
        if (closed.get() || !PAUSE_KEEPALIVE_ENABLED) return
        if (!paused) {
            idleHeartbeat()
            return
        }
        val (type, period) =
            if (pauseHeartbeatHu) Msg.VIDEO_HEARTBEAT to PAUSE_HEARTBEAT_MS else Msg.VIDEO_DATA to pauseKeepaliveMs
        val now = SystemClock.elapsedRealtime()
        if (now - lastVideoTx < period) return
        if (vBeats == 0L) AppLog.i("video: PAUSE, sending empty ${Msg.name(type)} every $period ms to prevent HU USB disconnect")
        lastVideoTx = now
        send(Ch.VIDEO, Wire.dataInner(type, videoTime(), ByteArray(0)))
    }

    /**
     * VW CNS2 Delphi 20082114 (h425, log 2026-10-24): AA sends no frames on static screen; after 6.4 s without video HU
     * broke USB (EIO), pauses up to 5.1 s survived. Outside PAUSE, after [IDLE_HEARTBEAT_MS] without frames send VIDEO_HEARTBEAT,
     * as during PAUSE, and at same interval while AA silent. Skoda CNS3 21290002 likewise (h625, 2026-10-30: EIO after
     * 5.7 s of AA idle).
     */
    private fun idleHeartbeat() {
        if (!bridge.huIdleVideoHeartbeat || !carlifeStarted || vFrames == 0L) return
        val now = SystemClock.elapsedRealtime()
        if (now - lastVideoTx < IDLE_HEARTBEAT_MS) return
        if (!idleBeatLogged) {
            idleBeatLogged = true
            AppLog.i("video: AA silent for ${now - lastVideoTx} ms, sending empty VIDEO_HEARTBEAT every $IDLE_HEARTBEAT_MS ms to prevent HU USB disconnect")
        }
        lastVideoTx = now
        send(Ch.VIDEO, Wire.dataInner(Msg.VIDEO_HEARTBEAT, videoTime(), ByteArray(0)))
    }

    /**
     * Mobis CCNC (h242): as in Baidu (Recorder.sendEmptyPacketForeground, VideoOutputThread :404-410, :545-581),
     * after START and outside PAUSE, if no VIDEO_DATA sent for >= 200 ms, send empty VIDEO_DATA (length 0, time = Unix seconds)
     * and repeat every 200 ms of silence. Includes interval between START and first IDR (onVideoStart sets lastVideoTx).
     * Not VIDEO_HEARTBEAT 0x20002. Existing [pauseHeartbeat] handles PAUSE.
     */
    private fun mobisKeepalive() {
        if (closed.get() || !bridge.huMobisNx4c || !carlifeStarted || paused) return
        synchronized(videoLock) {
            val now = SystemClock.elapsedRealtime()
            if (now - lastVideoTx < MOBIS_KEEPALIVE_MS) return
            if (!mobisBeatLogged) {
                mobisBeatLogged = true
                AppLog.i("video: Mobis CCNC, ${now - lastVideoTx} ms without VIDEO_DATA, sending empty VIDEO_DATA 0x20001 every $MOBIS_KEEPALIVE_MS ms of silence, as Baidu")
            }
            lastVideoTx = now
            send(Ch.VIDEO, Wire.dataInner(Msg.VIDEO_DATA, videoTime(), ByteArray(0)))
        }
    }

    private fun tick() {
        if (closed.get()) return
        val now = SystemClock.elapsedRealtime()
        checkThermal(now)
        if (transport.rxBytes == 0L && now - t0 > SILENCE_MS && (now - t0) % 10_000 < 1000) {
            AppLog.i("HU sent no bytes for ${(now - t0) / 1000} s (waiting for HU_PROTOCOL_VERSION)")
            CarLifeState.status = "HU silent, no bytes received"
        }
        if (now - lastVideoObservationAt >= 5000) {
            lastVideoObservationAt = now
            logSessionMilestones(sessionMilestones.snapshot(), terminal = false)
            logTouchRepeats(false)
            logAudioWrites(audioWriteObservation.snapshot(SystemClock.elapsedRealtime()), terminal = false)
            if (cfg.desktopVideo != null) {
                val pcm = desktopAv.audioSnapshot()
                AppLog.i("DB AUDIO v1 scope=desktop_pcm_timeline " +
                    "submitted=${pcm.submitted} rejectedLate=${pcm.rejectedLate} rejectedOversize=${pcm.rejectedOversize} " +
                    "admitted=${pcm.admitted} evictedBudget=${pcm.evictedBudget} expiredPending=${pcm.expiredPending} " +
                    "cleared=${pcm.cleared} handoffAttempts=${pcm.handoffAttempts} handoffInnerBytes=${pcm.handoffInnerBytes} " +
                    "pendingPackets=${pcm.pendingPackets} pendingInnerBytes=${pcm.pendingInnerBytes}", false)
            }
            val queueBytes = transport.queuedVideoBytes
            val queuePackets = transport.queuedVideoFrames
            val drainSample = transport.videoDrainSample
            val queueObservation = com.headswap.desk.aa.VideoQueueObservation.snapshot(
                SystemClock.elapsedRealtime(), queueBytes, queuePackets, drainSample)
            val drainScope = if (transport.caps.separateSockets) "video_channel_busy_time" else "shared_stream_busy_time"
            AppLog.i("DB VIDEO v1 scope=queue_drain_estimate drainScope=$drainScope " +
                "pendingInnerBytes=${queueObservation.pendingInnerBytes ?: "unavailable"} " +
                "pendingVideoPackets=${queueObservation.pendingVideoPackets ?: "unavailable"} " +
                "lastDrainBytesPerSec=${queueObservation.drainBytesPerSec ?: "unavailable"} " +
                "drainSampleAgeMs=${queueObservation.drainSampleAgeMs ?: "unavailable"} " +
                "rateStatus=${queueObservation.rateStatus} " +
                "estimatedBacklogMs=${queueObservation.estimatedBacklogMs ?: "unavailable"}", false)
            videoWriteObservation.snapshot(now)?.let { stats ->
                AppLog.i("DB VIDEO v1 scope=completed_video_data_packets " +
                    "phaseElapsedMs=${stats.elapsedMs} packets=${stats.packets} payloadBytes=${stats.payloadBytes} " +
                    "firstWriteMs=${stats.firstWriteMs ?: "unavailable"} " +
                    "packetsPerSecond=${stats.packetsPerSecond ?: "unavailable"} " +
                    "payloadBitsPerSecond=${stats.payloadBitsPerSecond ?: "unavailable"} " +
                    "invalidTimestamps=${stats.invalidTimestamps}", false)
            }
            if (cfg.desktopVideo != null) desktopAv.wireSnapshot()?.let { stats ->
                AppLog.i("DB VIDEO v1 scope=completed_timestamped_desktop_video_writes " +
                    "epochElapsedUs=${stats.elapsedUs} completed=${stats.completed} staleCompleted=${stats.staleCompleted} " +
                    "writesPerSecond=${stats.writesPerSecond ?: "unavailable"} validAges=${stats.validAges} " +
                    "meanPresentationToWriteUs=${stats.meanPresentationToWriteUs ?: "unavailable"} " +
                    "maxPresentationToWriteUs=${stats.maxPresentationToWriteUs ?: "unavailable"} " +
                    "invalidClock=${stats.invalidClock} invalidAge=${stats.invalidAge}", false)
            }
        }
        if (now - lastStatsAt >= 5000 && (vFrames > 0 || vBeats > 0)) {
            if (cfg.desktopVideo != null) AppLog.i("DESKTOP AV: videoWriteMs=${transport.videoWriteAgeMs} " +
                "videoPendingBytes=${transport.queuedVideoBytes} expiredAudio=${transport.audioExpiredPackets} " +
                "overflowAudio=${transport.audioOverflowPackets} ${desktopAv.diagnostics()}", false)
            AppLog.i("video: sent frames=$vFrames (keyframes=$vKeys) bytes=$vBytes heartbeat=$vBeats dropped=$vDropped queue=${transport.queueSize(Ch.VIDEO)} (+${vFrames - lastStatsFrames} over ${(now - lastStatsAt) / 1000}s)")
            lastStatsAt = now
            lastStatsFrames = vFrames
            CarLifeState.video = "$chosen; frames=$vFrames hb=$vBeats"
        }
    }

    /**
     * Every second: thermal status (headroom forecast every 10 s; more frequent PowerManager calls return NaN) -> ThermalThrottle.
     * On level change, update transcoding fps and bitrate ceilings at runtime. Passthrough has nothing to throttle; log only.
     */
    private fun checkThermal(now: Long) {
        try {
            val status = thermal.status()
            if (headroomAtMs == NEVER_MS || now - headroomAtMs >= HEADROOM_POLL_MS) {
                headroomAtMs = now
                thermalHeadroom = thermal.headroom()
            }
            if (status != thermalStatus) {
                AppLog.i("thermal: phone status ${thermalName(thermalStatus)} -> ${thermalName(status)} (headroom ${headroomText()})")
                thermalStatus = status
            }
            val level = thermalThrottle.update(now, status, thermalHeadroom) ?: return
            applyThermal(level)
        } catch (e: Exception) {
            AppLog.e("thermal", e)
        }
    }

    private fun applyThermal(level: ThermalLevel) {
        val why = "status ${thermalName(thermalStatus)}, headroom ${headroomText()}"
        if (!bridge.transcodeEnabled) {
            if (level != ThermalLevel.NORMAL && !thermalPassthroughLogged) {
                thermalPassthroughLogged = true
                AppLog.i("thermal: level ${level.name} ($why), but video is passthrough: fps and bitrate not adjustable")
            }
            return
        }
        val fps = thermalThrottle.capFps(if (cfg.desktopVideo != null) minOf(targetFps, desktopFrameRate.current) else targetFps)
        val live = applyEncoderFps()
        if (bridge.huMobisNx4c && cfg.desktopVideo == null) {
            // Mobis CCNC: leave encoder bitrate unchanged (Baidu uses fixed bitrate); thermal only caps fps.
            AppLog.i("thermal: level ${level.name} ($why): Mobis CCNC, fps $fps (target $targetFps), bitrate unchanged")
            return
        }
        val old = bitratePolicy.current
        val cap = if (level == ThermalLevel.NORMAL) Int.MAX_VALUE else thermalThrottle.capBitrate(bitratePolicy.ceilingBps)
        if (bitratePolicy.setThermalCap(cap)) applyEncoderBitrate()
        val capText = if (cap == Int.MAX_VALUE) "removed" else "${bitratePolicy.thermalCapBps / 1000} kbps"
        AppLog.i("thermal: level ${level.name} ($why): fps $fps (HU/setting $targetFps), bitrate ceiling $capText, " +
            "bitrate ${old / 1000} -> ${bitratePolicy.current / 1000} kbps${if (live) "" else " (transcoder absent, applies on startup)"}")
        if (air) WLog.ev(WLog.VIDEO, "thermal", "level" to level.name, "status" to thermalStatus, "fps" to fps,
            "capKbps" to if (cap == Int.MAX_VALUE) 0 else bitratePolicy.thermalCapBps / 1000)
    }

    private fun headroomText(): String = if (thermalHeadroom.isNaN()) "n/a" else "%.2f".format(thermalHeadroom)

    private fun thermalName(status: Int): String = THERMAL_NAMES.getOrElse(status) { "$status" }

    private fun logTouchRepeats(terminal: Boolean) {
        val sample = touchRepeats.snapshot()
        AppLog.i("DB TOUCH v1 scope=adjacent_raw_down terminal=$terminal rawDowns=${sample.rawDowns} " +
            "identicalPairs=${sample.adjacentIdenticalDowns} within30Ms=${sample.within30Ms} within60Ms=${sample.within60Ms} " +
            "minGapMs=${sample.minGapMs ?: "unavailable"} maxGapMs=${sample.maxGapMs ?: "unavailable"}", false)
    }

    private fun logSummary(reason: String) {
        logTouchRepeats(true)
        val sb = StringBuilder("== SESSION SUMMARY (${(SystemClock.elapsedRealtime() - t0) / 1000} s, reason: $reason)\n")
        sb.append("  received bytes: ${transport.rxBytes}\n")
        sb.append("  HU protocol version: $huVersion\n")
        sb.append("  HU_AUTHEN_REQUEST: ${if (sawAuthRequest) "RECEIVED randomValue=$authRandom" else "not received"}\n")
        sb.append("  HU_AUTHEN_RESULT: ${huAuthResult ?: "not received"}\n")
        sb.append("  requested resolution: $requested; reply: $chosen\n")
        sb.append("  touch: $touchMode, events=$touchCount\n")
        sb.append("  video: frames=$vFrames keyframes=$vKeys heartbeat=$vBeats dropped=$vDropped\n")
        sb.append("  thermal: status ${thermalName(thermalStatus)}, max level ${thermalThrottle.maxLevel.name}, throttled ${thermalThrottle.throttledMs / 1000} s\n")
        sb.append("  HU_INFO: ${huInfo ?: "not received"}\n")
        sb.append("  received types: ")
        for ((t, c) in rxByType) sb.append("${Msg.hex(t)} ${Msg.name(t)} x$c; ")
        AppLog.i(sb.toString().trimEnd(), ui = false)
        AppLog.i("summary written to log (session ${reason})")
    }

    private fun deviceInfo(): DeviceInfo {
        // SDK_INT >= 33: report "29"/29 as in 8.6.7.
        val (sdk, sdkInt) = DeviceInfo.reportedSdk(Build.VERSION.SDK_INT)
        return DeviceInfo(
            os = "Android",
            board = Build.BOARD,
            bootloader = Build.BOOTLOADER,
            brand = Build.BRAND,
            cpuAbi = Build.SUPPORTED_ABIS.getOrElse(0) { "" },
            cpuAbi2 = Build.SUPPORTED_ABIS.getOrElse(1) { "" },
            device = Build.DEVICE,
            display = Build.DISPLAY,
            fingerprint = Build.FINGERPRINT,
            hardware = Build.HARDWARE,
            host = Build.HOST,
            cid = Build.ID,
            manufacturer = Build.MANUFACTURER,
            model = Build.MODEL,
            product = Build.PRODUCT,
            serial = "unknown",
            codename = Build.VERSION.CODENAME,
            incremental = Build.VERSION.INCREMENTAL,
            release = Build.VERSION.RELEASE,
            sdk = sdk,
            sdkInt = sdkInt,
            btaddress = "unknown", // BT address unavailable; Baidu sends "unknown" if not obtained.
            carlifeVersion = Handshake.MD_VERSION,
            carlifeType = Handshake.MD_TYPE_CARLIFE_APP,
        )
    }

    companion object {
        const val FPS = Handshake.DEFAULT_FPS

        /** Touch action&255 values translated to AA by bridge: DOWN, UP, MOVE, POINTER_DOWN, POINTER_UP. */
        private val TOUCH_TO_AA = setOf(0, 1, 2, 5, 6)
        private const val TTS_TX_LOGGED = 8           // TTS_DATA after INIT with transport write time (h222)
        private const val MAX_AUDIO_QUEUE = 180       // Legacy AA queue limit; desktop PCM uses capture deadlines.
        private const val BITRATE_POLL_MS = 100L
        private const val VW_20082138_CEILING_BPS = 2_000_000
        private const val VW_20082138_MIN_BPS = 1_500_000
        private const val VW_20082138_IDR_LIMIT = 450_000
        private const val VW_20082138_CUT_INTERVAL_MS = 1000L
        private const val NEVER_MS = Long.MIN_VALUE

        /** getThermalHeadroom more than once a second returns NaN; for 10 s forecast, one call per 10 s is sufficient. */
        private const val HEADROOM_POLL_MS = 10_000L

        /** PowerManager.THERMAL_STATUS_* in order. */
        private val THERMAL_NAMES = listOf("NONE", "LIGHT", "MODERATE", "SEVERE", "CRITICAL", "EMERGENCY", "SHUTDOWN")
        private const val SILENCE_MS = 10_000L
        private const val PAUSE_KEEPALIVE_MS = 2_000L  // Desay G6S: empty VIDEO_DATA
        private const val PAUSE_HEARTBEAT_MS = 100L    // VW 20082120: empty VIDEO_HEARTBEAT
        private const val IDLE_HEARTBEAT_MS = 1_000L   // Delphi 20082114: AA without frames for over a second

        /** Wireless every ~1 s: Wi-Fi HUs close video sockets sooner (plan 5.2 item 4). */
        private const val PAUSE_KEEPALIVE_AIR_MS = 900L

        /** PAUSE keepalive: empty VIDEO_DATA, VIDEO_HEARTBEAT for VW 20082120. */
        @Volatile @JvmStatic var PAUSE_KEEPALIVE_ENABLED = true

        private const val FEATURE_CONTENT_ENCRYPTION = "CONTENT_ENCRYPTION"

        /** Navigation CARLIFE_DATA_SUBSCRIBE moduleID (CarlifeDataSubscribe: 0 navigation, 2 music). */
        private const val SUB_NAVI = 0

        /** Voice assistant moduleID in MODULE_STATUS (ModuleStatusManage: 4 = VR). */
        private const val MODULE_VR = 4

        /** Phone moduleID in MODULE_STATUS (ModuleStatusManage: 1 = PHONE; 0 idle, 1 incoming, 2 outgoing/active). */
        private const val MODULE_PHONE = 1
        private const val VR_ECHO_MS = 1500L

        /** HU microphone moduleID in MODULE_STATUS (ModuleStatusManage.setCarlifeModuleStatus(6, VOICE_MIC)). */
        private const val MODULE_MIC = 6

        /** Mobis CCNC: empty VIDEO_DATA after >= 200 ms without video (Baidu Recorder/VideoOutputThread), poll faster than interval. */
        private const val MOBIS_KEEPALIVE_MS = 200L
        private const val MOBIS_KEEPALIVE_POLL_MS = 50L

        /** Video packet time field: Unix seconds (Recorder.sendVideoData :930-962). */
        private fun unixSeconds() = (System.currentTimeMillis() / 1000).toInt()
    }
}
