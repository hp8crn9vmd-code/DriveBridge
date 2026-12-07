package com.headswap.desk.aa

import android.content.Context
import android.hardware.usb.UsbManager
import com.headswap.desk.AppLog
import com.headswap.desk.CarLifeState
import java.io.IOException
import java.net.ConnectException
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/** Result of one head unit server probe (127.0.0.1:5277). */
enum class ProbeResult {
    /** Full handshake completed; session closed cleanly. */
    ALIVE,

    /** ECONNREFUSED: nothing is listening on the port. */
    REFUSED,

    /** TCP accepted but VERSION_RESPONSE or TLS did not arrive (or the port is not accepting connections). */
    HUNG,

    /** Other: missing certificates, immediate server closure, TLS rejection or socket failure. */
    ERROR,
}

/** One probe attempt. Real implementation is AaSessionProbe; replaced in tests. */
fun interface ServerProbe {
    fun probeOnce(): ProbeResult
}

/**
 * Head unit server liveness probe: real AA session (AapSession, as in bridge and AaProbe), not a bare connect.
 * Bare connect/close without handshake stalls server 5277, so after TCP the attempt proceeds to completion:
 * VERSION, TLS, AuthComplete, SDR, channel opening (NATIVE video focus, no video), then after [HOLD_MS] clean
 * closure (ByeBye, EOF, close). Closing exactly at SDR stalls server: 85+ s without VERSION_RESPONSE and manual restart
 * (aa_gap bench Oct 30; Oct 24 drive on noa11y5). Server survives one second after AuthComplete: next session in 1–5 s.
 * Returns only once session closes fully (onEnd); otherwise bridge would connect over it.
 */
class AaSessionProbe(
    private val loadCreds: () -> AapCredentials,
    private val sd: () -> AapSdOptions,
    private val log: (String, Boolean) -> Unit,
    private val host: String = "127.0.0.1",
    private val port: Int = 5277,
    private val connectTimeoutMs: Int = CONNECT_TIMEOUT_MS,
    private val holdMs: Long = HOLD_MS,
) : ServerProbe {
    private object NoSink : AaVideoSink {
        override fun onCodecConfig(annexB: ByteArray) {}
        override fun onFrame(annexB: ByteArray, ptsUs: Long) {}
    }

    /** Last attempt outcome (connection error or session end reason): for toast on ERROR. */
    @Volatile var lastDetail: String = ""
        private set

    override fun probeOnce(): ProbeResult {
        lastDetail = ""
        val creds = try {
            loadCreds()
        } catch (e: Throwable) {
            lastDetail = "${e.javaClass.simpleName}: ${e.message}"
            log("SRVCHECK certificates failed to load: $lastDetail", true)
            return ProbeResult.ERROR
        }
        val ended = CountDownLatch(1)
        val endReason = AtomicReference("-")
        val connectError = AtomicReference<IOException?>(null)
        val session = AapSession(
            creds, NoSink, AapOptions(host = host, port = port, sdProvider = sd, videoFocus = false),
            log = { line, _ ->
                // "AA " -> "aa ": LogDiag/logdiag.py look for bridge event markers as substrings anywhere in the line
                log("SRVCHECK | " + (if (line.startsWith("AA ")) "aa " + line.substring(3) else line), false)
            },
            socketFactory = {
                Socket().also { s ->
                    try {
                        s.connect(InetSocketAddress(host, port), connectTimeoutMs)
                    } catch (e: IOException) {
                        connectError.set(e)
                        try {
                            s.close()
                        } catch (_: IOException) {
                        }
                        throw e
                    }
                }
            },
            onEnd = { reason, _ ->
                endReason.set(reason)
                ended.countDown()
            },
        )
        session.start()
        // Once TCP is accepted, do not interrupt: stop before TLS would close socket without ByeBye. Session is itself bounded
        // by timeouts (version 10 s, TLS 15 s, bye and EOF another few seconds), so wait for its end.
        var establishedAtMs = 0L
        var stopAsked = false
        var interrupted = false
        var polls = 0
        while (true) {
            try {
                if (ended.await(50, TimeUnit.MILLISECONDS)) break
            } catch (_: InterruptedException) {
                interrupted = true      // do not abandon thread: session still holds socket
            }
            if (session.established && !stopAsked) {
                val nowMs = System.nanoTime() / 1_000_000
                if (establishedAtMs == 0L) establishedAtMs = nowMs
                if (nowMs - establishedAtMs >= holdMs) {
                    stopAsked = true
                    session.requestStop("probe: session completed")
                }
            }
            if (++polls > MAX_POLLS) {
                log("SRVCHECK session did not close within ${MAX_POLLS * 50 / 1000} s, exiting without waiting", true)
                break
            }
        }
        if (interrupted) Thread.currentThread().interrupt()
        val result = classify(connectError.get(), session.connected, session.established, endReason.get())
        lastDetail = connectError.get()?.let { "${it.javaClass.simpleName}: ${it.message}" } ?: endReason.get()
        log(
            "SRVCHECK session: connected=${session.connected} established=${session.established} clean close=${session.exitOk} " +
                "rx=${session.stats.rxFrames} tx=${session.stats.txFrames}, reason: ${endReason.get()}",
            true,
        )
        return result
    }

    companion object {
        const val CONNECT_TIMEOUT_MS = 3000
        /** Session hold duration after AuthComplete: phone has time to request SDR and open channels. */
        const val HOLD_MS = 1000L
        private const val MAX_POLLS = 120 * 20      // 120 s with polling every 50 ms

        /** Result based on session progress. Handshake timeouts = HUNG, other unusual outcomes = ERROR. */
        fun classify(connectError: Throwable?, connected: Boolean, established: Boolean, endReason: String): ProbeResult = when {
            !connected -> when {
                connectError is ConnectException && connectError.message?.contains("refused", ignoreCase = true) == true -> ProbeResult.REFUSED
                connectError is SocketTimeoutException -> ProbeResult.HUNG       // backlog full: port not accepting
                else -> ProbeResult.ERROR
            }
            established -> ProbeResult.ALIVE
            endReason.startsWith(AapSession.NO_VERSION_RESPONSE_REASON) || endReason.startsWith("TLS handshake: таймаут") -> ProbeResult.HUNG
            else -> ProbeResult.ERROR
        }
    }
}

/**
 * On-demand probe (button or screen opening): one attempt on background thread, no series or retries.
 * Do not start with live bridge or connected USB (single-use server 5277 is needed by them), or alongside another probe.
 * An attempt that reached TCP cannot be interrupted, so bridge waits for completion before connecting (awaitIdle).
 */
class ManualServerCheck(
    private val probe: ServerProbe,
    private val busy: () -> Refusal?,
    private val log: (String) -> Unit,
) {
    /** Reason probe did not start. */
    enum class Refusal { BRIDGE, USB, RUNNING }

    private val lock = ReentrantLock()
    private val idle = lock.newCondition()
    private var running = false

    /** null means probe started; onDone called from worker thread (detail is failure text if probe threw); otherwise rejection reason. */
    fun start(onDone: (ProbeResult, String?) -> Unit): Refusal? {
        lock.withLock {
            if (running) return Refusal.RUNNING
            busy()?.let { return it }
            running = true
        }
        val t = Thread({
            var result = ProbeResult.ERROR
            var detail: String? = null
            try {
                log("SRVCHECK manual probe: start")
                result = probe.probeOnce()
            } catch (e: Throwable) {
                detail = "${e.javaClass.simpleName}: ${e.message}"
                log("SRVCHECK failure: $detail")
            } finally {
                lock.withLock {
                    running = false
                    idle.signalAll()
                }
            }
            log("SRVCHECK RESULT: $result")
            onDone(result, detail)
        }, "aa-srvcheck")
        t.isDaemon = true
        t.start()
        return null
    }

    /** Wait for current probe to end; false means not finished within timeoutMs. */
    fun awaitIdle(timeoutMs: Long): Boolean = lock.withLock {
        var left = TimeUnit.MILLISECONDS.toNanos(timeoutMs)
        var interrupted = false
        while (running && left > 0) {
            try {
                left = idle.awaitNanos(left)
            } catch (_: InterruptedException) {
                interrupted = true
            }
        }
        if (interrupted) Thread.currentThread().interrupt()
        !running
    }
}

/**
 * Passive head unit server diagnostics from actual bridge connections (AaConnector), without independent server connections:
 * continuous refusal duration (ECONNREFUSED) and consecutive TCP accepts without VERSION_RESPONSE.
 * Short refusals (~6 s after ByeBye while AA resumes listening) are normal: home screen (HomeLogic) decides by thresholds.
 * Series belongs to one connector cycle: reset() at start and end; old refusals do not carry into a new trip.
 */
class ServerFailures(private val now: () -> Long = { System.nanoTime() / 1_000_000 }) {
    @Volatile private var refusedSince = NONE

    /** End time of last established session (our ByeBye or disconnect); NONE means none in this cycle. */
    @Volatile private var lastEndAt = NONE

    /** Consecutive TCP connections accepted without VERSION_RESPONSE. */
    @Volatile var versionHangs = 0
        private set

    /** At least one real AA session established during process lifetime: server has worked. Not reset. */
    @Volatile var worked = false
        private set

    /** Continuous server refusal duration in milliseconds (0 means no refusal). */
    val refusedForMs: Long get() = refusedSince.let { if (it == NONE) 0L else now() - it }

    fun onRefused() {
        if (refusedSince == NONE) refusedSince = now()
        versionHangs = 0
    }

    /** TCP accepted: port no longer refuses (VERSION_RESPONSE determines next outcome). */
    fun onTcpAccepted() {
        refusedSince = NONE
    }

    fun onNoVersionResponse() {
        refusedSince = NONE
        versionHangs++
    }

    /** Session established: server works; reset series. */
    fun onEstablished() {
        reset()
        worked = true
    }

    /** Established session ended (our ByeBye or disconnect): refusals during next [RELISTEN_MS] are normal while AA reopens port. */
    fun onSessionEnded() {
        lastEndAt = now()
    }

    /** Our established session ended less than [RELISTEN_MS] ago: AA may not yet be listening. */
    fun inRelistenWindow(): Boolean = lastEndAt.let { it != NONE && now() - it < RELISTEN_MS }

    /**
     * Server refuses outside [RELISTEN_MS] window after our own session closed: on fresh bridge startup refusal
     * means server is not running. Allow port restart time only immediately after our own ByeBye.
     */
    val refusedFresh: Boolean
        get() = refusedSince != NONE && (lastEndAt == NONE || refusedSince - lastEndAt >= RELISTEN_MS)

    /**
     * Prompt user to start server (placeholder text on head unit): consecutive hangs, refusal from server that
     * has never worked in this process, refusal outside own-session closure window ([refusedFresh]) or refusal longer than
     * [START_HINT_REFUSED_MS] for previously working server (like HomeLogic.REFUSED_DOWN_MS).
     */
    fun needsStart(): Boolean =
        versionHangs >= START_HINT_HANGS ||
            (refusedSince != NONE && (!worked || refusedFresh || refusedForMs >= START_HINT_REFUSED_MS))

    /** Any other outcome (bare EOF, TLS, etc.), connector cycle start and end. */
    fun reset() {
        refusedSince = NONE
        versionHangs = 0
    }

    private companion object {
        const val NONE = Long.MIN_VALUE
        const val START_HINT_REFUSED_MS = 15_000L
        const val RELISTEN_MS = 10_000L
        const val START_HINT_HANGS = 2
    }
}

/**
 * Head unit server probe: developer button (Actions.checkServer) and automatic probe when opening home screen.
 * Bridge waits for active probe to finish before connecting.
 */
object AaServerCheck {
    @Volatile private var manual: ManualServerCheck? = null
    @Volatile private var probe: AaSessionProbe? = null

    /** Time bridge waits for manual probe completion before connecting. Attempt itself takes up to about 35 s. */
    private const val AWAIT_MS = 45_000L

    /** Reopening screen more often than this does not contact server: every probe is a short AA session. */
    private const val AUTO_EVERY_MS = 15_000L

    /** Auto-probe result: true means session established, false refusal or hang, null untested, failed or forgotten. */
    @Volatile var autoRunning: Boolean? = null
        private set

    /** Auto-probe in progress (screen shows Checking head unit server). */
    @Volatile var autoBusy = false
        private set

    @Volatile private var autoWanted = false
    @Volatile private var autoAtMs = 0L

    /** Home screen opened: probe server as soon as possible (autoTick). */
    fun wantAuto() {
        autoWanted = true
    }

    /** Result stale (user went to start server, bridge started): recheck next time screen opens. */
    fun forgetAuto() {
        autoRunning = null
        autoAtMs = 0L
    }

    /**
     * Home screen tick (main). Probe only if bridge is not running, USB disconnected
     * and own bridge session did not just end (otherwise refusal merely means AA is not yet listening).
     */
    fun autoTick(ctx: Context) {
        if (!autoWanted || autoBusy) return
        if (AaState.serverFailures.inRelistenWindow()) return
        val now = System.nanoTime() / 1_000_000
        if (autoAtMs != 0L && now - autoAtMs < AUTO_EVERY_MS) {
            autoWanted = false
            return
        }
        autoBusy = true
        val refusal = checker(ctx).start { result, _ ->
            autoRunning = when (result) {
                ProbeResult.ALIVE -> true
                ProbeResult.REFUSED, ProbeResult.HUNG -> false
                ProbeResult.ERROR -> null       // server immediately closed, etc.: do not assert either outcome
            }
            autoAtMs = System.nanoTime() / 1_000_000
            autoBusy = false
        }
        if (refusal != null) {
            autoBusy = false        // bridge, USB or manual probe: retry on next tick when available
            return
        }
        autoWanted = false
    }

    private fun checker(ctx: Context): ManualServerCheck {
        manual?.let { return it }
        synchronized(this) {
            manual?.let { return it }
            val app = ctx.applicationContext
            val usb = app.getSystemService(UsbManager::class.java)
            val p = AaSessionProbe(
                loadCreds = { AaCreds.load(app, AaPrefs(app).certSet).creds },
                sd = { VideoMode.DEFAULT.sdOptions(fullAudio = false, carMake = AaPrefs(app).carMake) },
                log = { line, ui -> AppLog.i(line, ui) },
            )
            probe = p
            val c = ManualServerCheck(
                probe = p,
                busy = {
                    when {
                        CarLifeState.running -> ManualServerCheck.Refusal.BRIDGE
                        usb.accessoryList?.isNotEmpty() == true -> ManualServerCheck.Refusal.USB
                        else -> null
                    }
                },
                log = { AppLog.i(it) },
            )
            manual = c
            return c
        }
    }

    /** Developer button. null means probe started; onDone called from worker thread (detail is reason on ERROR). */
    fun start(ctx: Context, onDone: (ProbeResult, String?) -> Unit): ManualServerCheck.Refusal? =
        checker(ctx).start { result, err -> onDone(result, err ?: if (result == ProbeResult.ERROR) probe?.lastDetail else null) }

    /** AaConnector before each head unit server connection (connector thread, not main): manual probe must not hold server. */
    fun beforeBridgeConnect() {
        val c = manual ?: return
        if (!c.awaitIdle(AWAIT_MS)) AppLog.i("SRVCHECK probe did not finish within $AWAIT_MS ms, connecting anyway")
    }
}
