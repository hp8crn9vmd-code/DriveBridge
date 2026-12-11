package com.headswap.desk.ui

import android.content.Context
import android.hardware.usb.UsbManager
import android.os.SystemClock
import com.headswap.desk.CarLifeState
import com.headswap.desk.R
import com.headswap.desk.aa.AaCreds
import com.headswap.desk.aa.AaPrefs
import com.headswap.desk.aa.AaServerCheck
import com.headswap.desk.aa.AaState

/** State summary for home screen and notification. Pure logic without Android: computed from Inputs. */
enum class Phase { OFF, WAITING, CONNECTED, RECONNECTING, PARKED, ERROR }

enum class StageState { DONE, ACTIVE, PAUSE, ERR, TODO, PEND }

enum class Tone { PRI, OK, WARN, ERR }

enum class HeroIcon { POWER, PLUG, CAR, CAR_USB, CAR_WIFI, REFRESH, ALERT }

enum class PrimaryAction { START_SERVER }

enum class OutlineAction { OPEN_AA }

data class HomeState(
    val phase: Phase,
    val tone: Tone,
    val icon: HeroIcon,
    val title: UiText,
    val sub: UiText,
    val stages: List<Pair<UiText, Pair<StageState, UiText>>>,
    /** Remaining grace seconds (RECONNECTING only), otherwise -1. */
    val graceLeftS: Int,
    val graceTotalS: Int,
    val primary: PrimaryAction?,
    val outline: OutlineAction?,
    val logLink: Boolean,
    val showChain: Boolean,
    val notifTitle: UiText,
    val notifText: UiText,
)

class Inputs(
    val bridgeRunning: Boolean,
    val aaStatus: String,
    val protocolKnown: Boolean,
    /** AA head unit server running according to probe when opening screen; null means untested or inconclusive. */
    val serverRunning: Boolean? = null,
    /** Connected session ended (USB loss or Stop), AA closed cleanly: head unit server should remain running. */
    val ended: Boolean,
    val graceLeftS: Int,
    val graceTotalS: Int,
    val usbAudio: Boolean,
    /** Bridge cannot start because of configuration (missing head unit certificate): user-facing message. */
    val setupError: UiText? = null,
    /** Head unit video size (1280×720): actual session mode. */
    val videoRes: String = "1280×720",
    /** DB-P05: how the session picture fits the head unit's request; null before a desktop session locks it. */
    val displayFit: com.headswap.desk.aa.DisplayFit? = null,
    /** Wi-Fi session: CarLife and audio reach head unit wirelessly, without cable. */
    val wireless: Boolean = false,
    /** Continuous refusal duration in ms (ECONNREFUSED) for real bridge connections; 0 means no refusal. */
    val refusedForMs: Long = 0,
    /** Consecutive bridge attempts accepted over TCP without VERSION_RESPONSE (hung server). */
    val versionHangs: Int = 0,
    /** At least one real AA session established: head unit server has worked. Otherwise do not report Not responding (show Start head unit server). */
    val serverWorked: Boolean = false,
    /** Refusal outside the ~10 s window after our session closed: on fresh bridge startup the server is not running; no need to wait. */
    val refusedFresh: Boolean = false,
    /** Automatic head unit server probe in progress (short AA session, about 1 s). */
    val serverChecking: Boolean = false,
)

object HomeLogic {
    /** Head unit server refusal shorter than this is normal: AA resumes listening about 6 s after ByeBye. */
    const val REFUSED_DOWN_MS = 15_000L

    /** This many consecutive attempts with TCP but no VERSION_RESPONSE indicate a hung server. */
    const val HANGS_DOWN = 2

    val LABELS = listOf(
        UiText.res(R.string.home_stage_server), UiText.res(R.string.home_stage_headunit), UiText.res(R.string.home_stage_aa),
        UiText.res(R.string.home_stage_video), UiText.res(R.string.home_stage_audio),
    )
    private val NONE = UiText.raw("")
    private val CARLIFE = UiText.raw("CarLife 2.0")
    private val CARLIFE_WIFI = UiText.raw("CarLife 2.0 · Wi-Fi")
    private val TEXT_START_CHAIN = UiText.res(R.string.home_sub_start_chain)

    /**
     * DB-P05: the video stage never presents a size as the head unit's own when it is not: a fixed
     * user size or an Auto fallback is named next to the applied size.
     */
    internal fun videoStage(res: String, fit: com.headswap.desk.aa.DisplayFit?): UiText = when (fit?.status) {
        com.headswap.desk.aa.DisplayFit.Status.USER_SIZE -> UiText.res(R.string.home_stage_video_user, res)
        com.headswap.desk.aa.DisplayFit.Status.FALLBACK -> UiText.res(R.string.home_stage_video_fallback, res)
        else -> UiText.raw(res)
    }

    internal fun isConnectedStatus(status: String): Boolean =
        status == "bridge: AA -> CarLife" || status.startsWith("bridge: AA -> CarLife (") ||
            status.startsWith("bridge: DeX -> CarLife (")

    fun compute(i: Inputs): HomeState {
        val st = i.aaStatus
        val reconnecting = i.bridgeRunning && "USB lost" in st
        val connected = i.bridgeRunning && isConnectedStatus(st)
        val refused = i.bridgeRunning && "waiting for AA head unit server" in st
        val total = if (i.graceTotalS > 0) i.graceTotalS else 8
        // cable connected, bridge attempting connection, but previously working server fails to respond to actual attempts
        val serverDown = i.bridgeRunning && i.serverWorked && (i.refusedForMs >= REFUSED_DOWN_MS || i.versionHangs >= HANGS_DOWN)
        return when {
            i.setupError != null && !i.bridgeRunning -> state(
                Phase.ERROR, Tone.ERR, HeroIcon.ALERT, UiText.res(R.string.home_title_no_bridge), i.setupError,
                listOf(
                    StageState.ERR to UiText.res(R.string.home_stage_no_cert), StageState.PEND to NONE, StageState.PEND to NONE,
                    StageState.PEND to NONE, StageState.PEND to NONE,
                ),
                logLink = true,
                notifTitle = UiText.res(R.string.home_title_no_bridge), notifText = i.setupError,
            )
            reconnecting -> {
                val left = i.graceLeftS.coerceAtLeast(0)
                state(
                    Phase.RECONNECTING, Tone.WARN, HeroIcon.REFRESH, UiText.res(R.string.home_title_reconnecting),
                    UiText.res(R.string.home_sub_reconnecting, total),
                    listOf(
                        StageState.DONE to UiText.res(R.string.home_stage_holds), StageState.ACTIVE to UiText.res(R.string.home_stage_reconnecting),
                        StageState.PAUSE to UiText.res(R.string.home_stage_paused), StageState.PAUSE to UiText.res(R.string.home_stage_paused),
                        StageState.PAUSE to UiText.res(R.string.home_stage_paused),
                    ),
                    graceLeft = left, graceTotal = total,
                    notifText = UiText.res(R.string.notif_reconnecting, left),
                )
            }
            connected -> state(
                Phase.CONNECTED, Tone.OK, if (i.wireless) HeroIcon.CAR_WIFI else HeroIcon.CAR_USB, UiText.res(R.string.home_title_ok),
                UiText.res(if (i.wireless) R.string.home_sub_ok_wifi else R.string.home_sub_ok),
                listOf(
                    StageState.DONE to UiText.res(R.string.home_stage_working),
                    StageState.DONE to if (i.wireless) CARLIFE_WIFI else CARLIFE,
                    StageState.DONE to UiText.res(R.string.home_stage_connected),
                    StageState.DONE to videoStage(i.videoRes, i.displayFit),
                    // Audio through Headswap (formerly USB audio) uses CarLife channel; without cable it uses Wi-Fi
                    if (i.usbAudio) StageState.DONE to UiText.raw(if (i.wireless) "Wi-Fi" else "USB")
                    else StageState.PEND to UiText.res(R.string.home_stage_off),
                ),
                notifText = UiText.res(
                    when {
                        !i.usbAudio -> R.string.notif_video
                        i.wireless -> R.string.notif_video_wifi
                        else -> R.string.notif_video_usb
                    },
                ),
            )
            serverDown -> serverDownState()
            // Show Start head unit server immediately if it never worked or refusal is outside our session-closure window
            // or probe reports refusal. Short refusal after ByeBye from a working server is normal,
            // while AA resumes listening; wait as for normal connection. A running probe result also means Connecting.
            refused && i.serverRunning != true && (!i.serverWorked || i.refusedFresh || i.serverRunning == false) -> state(
                Phase.OFF, Tone.PRI, HeroIcon.POWER, UiText.res(R.string.home_title_off),
                UiText.res(R.string.home_sub_refused, TEXT_START_CHAIN),
                listOf(
                    StageState.TODO to UiText.res(R.string.home_stage_not_started), StageState.DONE to CARLIFE, StageState.PEND to NONE,
                    StageState.PEND to NONE, StageState.PEND to NONE,
                ),
                primary = PrimaryAction.START_SERVER, showChain = true,
                notifText = UiText.res(R.string.notif_server_off),
            )
            i.bridgeRunning -> state(
                Phase.WAITING, Tone.PRI, HeroIcon.PLUG, UiText.res(R.string.home_title_connecting),
                UiText.res(if ("AA disconnected" in st) R.string.home_sub_aa_dropped else R.string.home_sub_cable_ok),
                listOf(
                    StageState.ACTIVE to UiText.res(R.string.home_stage_connecting),
                    if (i.protocolKnown) StageState.DONE to CARLIFE else StageState.ACTIVE to UiText.res(R.string.home_stage_handshake),
                    StageState.PEND to NONE, StageState.PEND to NONE, StageState.PEND to NONE,
                ),
                notifText = UiText.res(R.string.notif_cable_waiting),
            )
            i.serverRunning == false -> offState()
            i.ended -> parkedState(i.serverRunning == true)
            i.serverRunning == true -> state(
                Phase.WAITING, Tone.PRI, HeroIcon.PLUG, UiText.res(R.string.home_title_ready),
                UiText.res(R.string.home_sub_ready),
                listOf(
                    StageState.DONE to UiText.res(R.string.home_stage_started),
                    StageState.ACTIVE to UiText.res(R.string.home_stage_wait_cable),
                    StageState.PEND to NONE, StageState.PEND to NONE, StageState.PEND to NONE,
                ),
                outline = OutlineAction.OPEN_AA,
                notifText = UiText.res(R.string.notif_server_started),
            )
            i.serverChecking -> state(
                Phase.WAITING, Tone.PRI, HeroIcon.POWER, UiText.res(R.string.home_title_checking), UiText.res(R.string.home_sub_checking),
                listOf(
                    StageState.ACTIVE to UiText.res(R.string.home_stage_checking), StageState.PEND to NONE, StageState.PEND to NONE,
                    StageState.PEND to NONE, StageState.PEND to NONE,
                ),
                notifText = UiText.res(R.string.home_title_checking),
            )
            // probe inconclusive or not yet performed: server status unknown
            else -> unknownState()
        }
    }

    /** Start head unit server: probe was refused or server hung. */
    private fun offState() = state(
        Phase.OFF, Tone.PRI, HeroIcon.POWER, UiText.res(R.string.home_title_off), TEXT_START_CHAIN,
        listOf(
            StageState.TODO to UiText.res(R.string.home_stage_not_started), StageState.PEND to NONE, StageState.PEND to NONE,
            StageState.PEND to NONE, StageState.PEND to NONE,
        ),
        primary = PrimaryAction.START_SERVER, showChain = true,
        notifText = UiText.res(R.string.notif_server_off),
    )

    /** Check head unit server: probe inconclusive; neither running nor stopped is asserted. */
    private fun unknownState() = state(
        Phase.OFF, Tone.PRI, HeroIcon.POWER, UiText.res(R.string.home_title_unknown), UiText.res(R.string.home_sub_unknown),
        listOf(
            StageState.PEND to UiText.res(R.string.home_stage_unknown), StageState.PEND to NONE, StageState.PEND to NONE,
            StageState.PEND to NONE, StageState.PEND to NONE,
        ),
        primary = PrimaryAction.START_SERVER,
        notifText = UiText.res(R.string.notif_server_unknown),
    )

    /**
     * Car disconnected: bridge cleanly closed established session (ByeBye). Retained until next cable connection.
     * [serverKnownUp] means post-trip probe confirmed server remained running; otherwise use neutral message.
     */
    private fun parkedState(serverKnownUp: Boolean) = state(
        Phase.PARKED, Tone.PRI, HeroIcon.CAR, UiText.res(R.string.home_title_parked),
        UiText.res(if (serverKnownUp) R.string.home_sub_parked else R.string.home_sub_parked_unknown),
        listOf(
            StageState.DONE to UiText.res(R.string.home_stage_working),
            StageState.PEND to UiText.res(R.string.home_stage_hu_parked), StageState.PEND to NONE,
            StageState.PEND to NONE, StageState.PEND to NONE,
        ),
        notifText = UiText.res(if (serverKnownUp) R.string.notif_parked else R.string.notif_parked_unknown),
    )

    /** Head unit server not responding: real bridge connections receive no response (refusal longer than REFUSED_DOWN_MS or HANGS_DOWN hangs); restart server. */
    private fun serverDownState() = state(
        Phase.ERROR, Tone.ERR, HeroIcon.ALERT, UiText.res(R.string.home_title_server_down), UiText.res(R.string.home_sub_server_down),
        listOf(
            StageState.ERR to UiText.res(R.string.home_stage_no_answer), StageState.PEND to NONE, StageState.PEND to NONE,
            StageState.PEND to NONE, StageState.PEND to NONE,
        ),
        primary = PrimaryAction.START_SERVER, logLink = true,
        notifText = UiText.res(R.string.notif_server_down),
    )

    private fun state(
        phase: Phase, tone: Tone, icon: HeroIcon, title: UiText, sub: UiText,
        stages: List<Pair<StageState, UiText>>,
        primary: PrimaryAction? = null, outline: OutlineAction? = null, logLink: Boolean = false,
        showChain: Boolean = false, graceLeft: Int = -1, graceTotal: Int = 0,
        notifTitle: UiText = title, notifText: UiText,
    ) = HomeState(
        phase, tone, icon, title, sub, LABELS.zip(stages), graceLeft, graceTotal,
        primary, outline, logLink, showChain, notifTitle, notifText,
    )
}

/**
 * Observable summary (read-only CarLifeState/AaState plus UI-owned information):
 * collects Inputs and tracks transitions (session loss, connection time, grace deadline).
 * Called on main thread by screen and notification ticker.
 */
object HeadswapStatus {
    private var prevRunning = false
    private var sawConnected = false
    private var ended = false
    private var graceDeadline = 0L
    private var graceTotalS = 0
    var connectedSince = 0L
        private set

    private val graceRe = Regex("""alive for\s+(\d+)\s*s""")

    /** User selected Open Android Auto (to start head unit server): clear Car disconnected. Probe on return determines whether server is running. */
    fun markServerRequested() {
        ended = false
        AaServerCheck.forgetAuto()
    }

    fun inputs(ctx: Context): Inputs {
        val now = SystemClock.elapsedRealtime()
        val running = CarLifeState.running
        val st = AaState.status
        val connectedNow = running && HomeLogic.isConnectedStatus(st)
        val reconnectingNow = running && "USB lost" in st

        if (running && !prevRunning) {
            ended = false
            sawConnected = false
            connectedSince = 0
            AaServerCheck.forgetAuto()      // server may have stopped during trip: pre-trip probe result is stale
        }
        if (connectedNow || reconnectingNow) sawConnected = true
        if (connectedNow) {
            if (connectedSince == 0L) connectedSince = System.currentTimeMillis()
        } else if (!reconnectingNow) {
            connectedSince = 0
        }
        if (reconnectingNow) {
            if (graceDeadline == 0L) {
                graceTotalS = graceRe.find(st)?.groupValues?.get(1)?.toIntOrNull() ?: 8
                graceDeadline = now + graceTotalS * 1000L
            }
        } else {
            graceDeadline = 0
        }
        if (!running && prevRunning) {
            if (sawConnected) ended = true
            sawConnected = false
            connectedSince = 0
        }
        prevRunning = running

        val aaPrefs = AaPrefs(ctx)
        // AaConnector knows established sessions only within process; persist flag across app restarts
        if (AaState.serverFailures.worked && !aaPrefs.serverWorked) aaPrefs.serverWorked = true
        val serverWorked = aaPrefs.serverWorked
        val left = if (graceDeadline > 0) ((graceDeadline - now + 999) / 1000).toInt() else -1
        return Inputs(
            bridgeRunning = running,
            aaStatus = st,
            protocolKnown = CarLifeState.protocol != "-",
            serverRunning = AaServerCheck.autoRunning,
            serverChecking = AaServerCheck.autoBusy,
            ended = ended,
            graceLeftS = left,
            graceTotalS = graceTotalS,
            usbAudio = aaPrefs.usbAudio,
            // replace known missing-certificate message with resource; display other errors unchanged
            setupError = AaState.setupError?.let { if (it == AaCreds.MISSING_TEXT) UiText.res(R.string.home_err_no_cert) else UiText.raw(it) },
            videoRes = (CarLifeState.videoMode ?: aaPrefs.videoGeometry.effective(aaPrefs.transcode)).outLabel,
            displayFit = CarLifeState.displayFit?.takeIf { CarLifeState.videoMode != null },
            wireless = CarLifeState.wirelessSession,
            refusedForMs = AaState.serverFailures.refusedForMs,
            versionHangs = AaState.serverFailures.versionHangs,
            serverWorked = serverWorked,
            refusedFresh = AaState.serverFailures.refusedFresh,
        )
    }

    fun current(ctx: Context): HomeState = HomeLogic.compute(inputs(ctx))

    /** Whether USB accessory is connected (for screen hints). */
    fun accessoryPresent(ctx: Context): Boolean =
        ctx.getSystemService(UsbManager::class.java).accessoryList?.isNotEmpty() == true
}
