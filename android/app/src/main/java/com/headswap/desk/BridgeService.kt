package com.headswap.desk

import com.headswap.desk.diag.SessionContinuityObservation
import com.headswap.desk.diag.SessionContinuityObservation.Transport as ObservedTransport

import android.app.Notification
import android.app.KeyguardManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.hardware.usb.UsbManager
import android.net.Network
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import com.headswap.desk.aa.AaBridgeCore
import com.headswap.desk.aa.AaPrefs
import com.headswap.desk.aa.AaState
import com.headswap.desk.aa.BridgeHost
import com.headswap.desk.aa.CarPreset
import com.headswap.desk.aa.CallStateSource
import com.headswap.desk.aa.MetaRelay
import com.headswap.desk.aa.MicMode
import com.headswap.desk.aa.RefDecoder
import com.headswap.desk.aa.VideoGeometry
import com.headswap.desk.aa.VideoMode
import com.headswap.desk.aa.DesktopVideoSelection
import com.headswap.desk.aa.DesktopVideoGeometry
import com.headswap.desk.cluster.ClusterMediaSource
import com.headswap.desk.cluster.CarLifeForegroundGuidance
import com.headswap.desk.cluster.ClusterNavigationSource
import com.headswap.desk.dex.DexConnector
import com.headswap.desk.dex.ShizukuDexConnector
import com.headswap.desk.dex.DelegatedDexConnector
import com.headswap.desk.dex.DesktopAccess
import com.headswap.desk.dex.DexPrefs
import com.headswap.desk.dex.PhoneIdleMode
import com.headswap.desk.dex.DexState
import com.headswap.desk.dex.DesktopRecoveryPolicy
import com.headswap.desk.dex.DesktopAudioCapture
import com.headswap.desk.link.CarTransport
import com.headswap.desk.link.LinkSetupException
import com.headswap.desk.link.StreamTransport
import com.headswap.desk.link.Tcp6Listener
import com.headswap.desk.link.TransportCaps
import com.headswap.desk.link.bt.CarBtState
import com.headswap.desk.link.bt.CarlifeBtProbe
import com.headswap.desk.link.car.AutoOffDebounce
import com.headswap.desk.link.car.BT_HINT_MS
import com.headswap.desk.link.car.BtReconnectHint
import com.headswap.desk.link.car.CAR_NET_DELAY_MS
import com.headswap.desk.link.car.CAR_NET_TIMEOUT_MS
import com.headswap.desk.link.car.CarConnMode
import com.headswap.desk.link.car.CarMac
import com.headswap.desk.link.car.CarNetEvent
import com.headswap.desk.link.car.CarNetPolicy
import com.headswap.desk.link.car.CarNetState
import com.headswap.desk.link.car.CarNetwork
import com.headswap.desk.link.car.CarProfile
import com.headswap.desk.link.car.CarWifi
import com.headswap.desk.link.car.WirelessPrefs
import com.headswap.desk.link.car.CarLifeConnectionMode
import com.headswap.desk.link.car.WirelessCarLife
import com.headswap.desk.link.car.WirelessConnectionPolicy
import com.headswap.desk.link.diag.NetProbe
import com.headswap.desk.link.diag.WLog
import com.headswap.desk.link.wifi.HotspotBeacon
import com.headswap.desk.link.wifi.LanIface
import com.headswap.desk.ui.HeadswapNotification
import com.headswap.desk.ui.Actions
import com.headswap.desk.ui.UsbDetachPolicy
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService

/**
 * Foreground service (connectedDevice): maintains transport (USB accessory or debug TCP) and head unit session.
 * The AA side of the bridge (BridgeHost) lives for the service rather than one USB session: USB loss closes
 * the CarLife session, while AA stays alive for BridgeHost.GRACE_MS and is adopted by the next USB session.
 * All service state (session, host, stopRequested) is accessed only by the main thread.
 */
class BridgeService : Service() {
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(AppLocale.wrap(base))
    }

    private val main = Handler(Looper.getMainLooper())
    private var session: CarLifeSession? = null
    private var clusterMedia: ClusterMediaSource? = null
    private var notificationShade: com.headswap.desk.notify.HuNotificationShade? = null
    private var clusterNavigation: ClusterNavigationSource? = null
    private var foregroundGuidance: CarLifeForegroundGuidance? = null
    private var unobserveNavigationHints: (() -> Unit)? = null
    private var unobserveNavigationStreetNames: (() -> Unit)? = null
    private var unobserveWirelessEnabled: (() -> Unit)? = null
    private var host: BridgeHost? = null
    private var powerDiagnostics: com.headswap.desk.dex.DesktopPowerDiagnostics? = null
    private var resourceMonitor: com.headswap.desk.diag.ResourceSessionMonitor? = null
    private var phoneIdleTimer: com.headswap.desk.dex.CarLifePhoneIdleTimer? = null
    private val desktopAudio by lazy { DesktopAudioCapture(applicationContext) }
    private var stopRequested = false
    private val sessionContinuity = SessionContinuityObservation<CarLifeSession>()
    private var lastSessionWasUsb = false
    private var physicalUsbDetached = false
    private val desktopRecovery = DesktopRecoveryPolicy()
    private data class Recovery(val attempt: DesktopRecoveryPolicy.Attempt, val session: CarLifeSession,
        val owner: BridgeHost, val isolatedSession: Boolean)
    private var pendingDesktopRecovery: Recovery? = null
    /** Debug tcp6: listener waits for 6/6 (debug-tcp6 thread); Stop cancels it. */
    @Volatile private var pendingTcp6: Tcp6Listener? = null
    private val linkLock = Any()
    @Volatile private var linkEpoch = 0L
    /** TCP6/wireless startup is in progress (start until 6/6 or failure); keep service alive. Main thread only. */
    private var linkWaiting = false
    /** Wireless (beta, branch B) enabled by user: wait for vehicle again after disconnect. Written by main thread, also read by connector. */
    @Volatile private var wifiBMode = false
    /**
     * Auto mode: selected vehicle is nearby via Bluetooth (ACL_CONNECTED); keep waiting on Wi-Fi while nearby.
     * Written by main thread, read by status callbacks. Mirrored in CarLifeState.carAuto for reporting.
     */
    @Volatile private var autoMode = false
        set(v) {
            field = v
            CarLifeState.carAuto = v
        }
    /** Waiting started/adopted by auto mode: do not resume after vehicle leaves. Main thread only. */
    private var autoStarted = false
    /** USB session ended while vehicle nearby: start waiting wirelessly after [USB_TO_AIR_MS]. Main thread only. */
    private var usbToAirPending = false
    private var usbHandoffFrom: CarLifeSession? = null
    private val serviceStarts = ServiceStartOwnership()
    private val usbToAirTick = Runnable { usbToAir() }
    private val autoOff = AutoOffDebounce(AUTO_OFF_DEBOUNCE_MS) { SystemClock.elapsedRealtime() }
    private val autoOffTick = Runnable { if (autoOff.fire()) applyAutoOff() }
    /** Connect phone to vehicle Wi-Fi hint already displayed (once per auto-mode entry). */
    private var hintShown = false
    private val hintTick = Runnable { showWifiHint() }
    /** Join vehicle Wi-Fi (WifiNetworkSpecifier); created at first request, absent without vehicle network and on USB. */
    private var carNetImpl: CarNetwork? = null
    private val carNet: CarNetwork
        get() = carNetImpl ?: CarNetwork(this) { CarLifeState.carNet = it.label }.also { carNetImpl = it }
    private val carNetBusy: Boolean
        get() = carNetImpl?.state.let { it == CarNetState.REQUESTING || it == CarNetState.AVAILABLE }
    /** Start of Wi-Fi waiting (automatic or manual), from which [CAR_NET_DELAY_MS] is measured. Main thread only. */
    private var waitSince = 0L
    /** Last vehicle connectivity (USB/wireless session, vehicle network); 0 = never. Main thread only. */
    private var carSeenAt = 0L
    /** Selected vehicle became Bluetooth-connected during this waiting period. Main thread only. */
    private var carBtNear = false
    /** Received 6/6, session about to start: vehicle network request no longer needed. Main thread only. */
    private var sixReady = false
    /** Waiting deliberately interrupted for new beacon in vehicle network: failure branch in startTcp6 is not giving up. Main thread only. */
    private var restartingForCarNet = false
    private val carNetTick = Runnable { requestCarNet() }
    /** Head unit sent TARGET_INFO via Bluetooth during this waiting period: Wi-Fi Direct, no vehicle network needed. Main thread only. */
    private var p2pThisWait = false
    /** Wi-Fi Direct vehicle (TARGET_INFO in this waiting period or profile): do not request vehicle network or show Wi-Fi hint. */
    private val wifiDirectCar: Boolean
        get() = p2pThisWait || CarProfile(this).connMode == CarConnMode.BT_CARLIFE
    /** `car-skip` already logged during this waiting period. Main thread only. */
    private var carSkipLogged = false
    /** Head unit RFCOMM `carlife` connections during this wait and whether Bluetooth reconnect hint was shown. Main thread only. */
    private var btAcceptsThisWait = 0
    private var btHintShown = false
    /** Turn on Wi-Fi notification active (Wi-Fi Direct blocked by disabled Wi-Fi). Main thread only. */
    private var wifiOffShown = false
    private val btHintTick = Runnable { checkBtHint() }
    private var wakeLock: PowerManager.WakeLock? = null
    private val audioDiag = AudioDiag()
    /** Branch A diagnostics: listen for RFCOMM `carlife` while waiting for vehicle over Wi-Fi. Dispatch BT-thread callbacks to main. */
    private val btProbe by lazy {
        CarlifeBtProbe(
            this,
            onAccept = { main.post { onBtAccept() } },
            onTargetInfo = { mac -> main.post { onBtTargetInfo(mac) } },
            onP2pBusy = { main.post { onP2pBusy() } },
            onWifi = { on -> main.post { onP2pWifi(on) } },
        )
    }
    private val scheduler: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "bridge-grace").also { it.isDaemon = true } }

    private val detachReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == MainActivity.ACTION_PERMISSION) {
                val result = Actions.handleUsbPermissionResult(this@BridgeService, intent)
                if (result?.state == Actions.UsbScanState.FAILED && session == null && host == null && !linkWaiting) finish()
                return
            }
            if (intent.action == UsbManager.ACTION_USB_ACCESSORY_ATTACHED &&
                WirelessPrefs(this@BridgeService).mode == CarLifeConnectionMode.AUTO && !stopRequested) {
                // The live foreground service can request the standard USB permission without a second transport owner.
                Actions.scan(this@BridgeService, "AUTO: USB attached")
            }
            if (intent.action == UsbManager.ACTION_USB_ACCESSORY_DETACHED) {
                AppLog.i("USB_ACCESSORY_DETACHED")
                // A queued old broadcast must not stop a new accessory or a wireless session.
                observePhysicalUsbDetach("USB accessory detached broadcast")
            }
        }
    }

    /** USB transport stops; the existing desktop grace and separate activation remain intact. */
    private fun observePhysicalUsbDetach(reason: String): Boolean {
        val present = runCatching {
            getSystemService(UsbManager::class.java).accessoryList.orEmpty().any(Actions::isCompatibleAccessory)
        }.getOrNull()
        if (!UsbDetachPolicy.confirmedDetached(lastSessionWasUsb, present)) return false
        if (physicalUsbDetached) return true
        physicalUsbDetached = true
        com.headswap.desk.dex.DesktopMusicPlayback.physicalDetach(this)
        cancelDesktopRecovery()
        Actions.onUsbDetached()
        // Preserve a deliberate wireless opt-in when the already-selected car is still nearby.
        // An unplug from an ordinary computer never arms wireless on its own.
        autoMode = WirelessConnectionPolicy.retainAutoAfterUsbDetach(
            WirelessPrefs(this).enabled, CarProfile(this).isSet, autoMode)
        wifiBMode = false
        autoStarted = false
        usbToAirPending = false
        main.removeCallbacks(usbToAirTick)
        getSystemService(NotificationManager::class.java).cancel(USB_TO_AIR_NOTIF_ID)
        cancelAutoOff()
        cancelHint()
        stopCarNet(CarNetEvent.STOP, "usb-detach")
        cancelLinkWait()
        CarLifeState.wireless = null
        btProbe.stop("USB disconnected")
        AppLog.i("DESKTOP USB detached: keep 8s desktop grace and activation ($reason)", false)
        val current = session
        if (current?.transportKind == TransportCaps.USB_AOA.kind) current.close("USB physically disconnected")
        else if (host == null) finish() // Existing host grace/teardown owns its own deadline and ACK.
        return true
    }

    override fun onCreate() {
        super.onCreate()
        alive = true
        AppLog.init(this)
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.notif_channel_bridge), NotificationManager.IMPORTANCE_LOW))
        registerReceiver(detachReceiver, IntentFilter().apply {
            addAction(UsbManager.ACTION_USB_ACCESSORY_DETACHED)
            addAction(UsbManager.ACTION_USB_ACCESSORY_ATTACHED)
            addAction(MainActivity.ACTION_PERMISSION)
        }, Context.RECEIVER_EXPORTED)
        audioDiag.start(this)
        notificationShade = com.headswap.desk.notify.HuNotificationShade(this).also { it.start() }
        unobserveWirelessEnabled = WirelessPrefs(this).observeEnabled { enabled ->
            if (!enabled) main.post {
                if (unobserveWirelessEnabled != null && !WirelessPrefs(this).enabled) onWirelessDisabled()
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        serviceStarts.delivered(startId)
        if (intent?.action == ACTION_DESKTOP_HOME) {
            val accepted = !stopRequested && session != null && host?.showDesktop() == true
            AppLog.i("DESKTOP home request accepted=$accepted", false)
            if (session == null && host == null && !linkWaiting) stopSelfResult(startId)
            return stickiness()
        }
        // A panel command belongs only to an existing session. A late UI click must
        // never create a foreground service, acquire USB, or start a new desktop.
        if (intent?.action == ACTION_PHONE_SCREEN_OFF || intent?.action == ACTION_PHONE_SCREEN_ON) {
            val off = intent.action == ACTION_PHONE_SCREEN_OFF
            val panelSelected = !off || DexPrefs(this).let { it.desktopPanelControl && it.phoneScreenMode == PhoneIdleMode.PANEL }
            val accepted = panelSelected && !stopRequested && session != null && host?.setPhoneScreenOff(off) == true
            AppLog.i("DEX phone panel request off=$off accepted=$accepted", false)
            if (session == null && host == null && !linkWaiting) stopSelfResult(startId)
            return stickiness()
        }
        // startForegroundService requires startForeground within 5 s; do it immediately.
        val n = HeadswapNotification.build(this, CHANNEL, NOTIF_ID)
        if (intent == null) {
            // System killed process (LMK during wireless session, h610); Android restarted service via START_STICKY.
            try {
                startForegroundTyped(n)
            } catch (e: Exception) {
                AppLog.e("service: system restart, foreground denied", e)
                WLog.ev(WLog.TRIGGER, "sticky-fail", "err" to e.javaClass.simpleName)
                stopSelfResult(startId)
                return START_NOT_STICKY
            }
            onStickyRestart()
            return stickiness()
        }
        startForegroundTyped(n)
        command(intent)
        return stickiness()
    }

    /**
     * Wireless or auto mode enabled: after process death Android restarts service ([onStickyRestart]).
     * ACL_CONNECTED itself will not arrive because vehicle Bluetooth did not disconnect; without this wireless would not start until next trip (h610).
     */
    private fun stickiness() = if ((wifiBMode || autoMode) && !stopRequested) START_STICKY else START_NOT_STICKY

    /** Restart after process death: state lost; if selected vehicle nearby via Bluetooth, wait as on ACL_CONNECTED. */
    private fun onStickyRestart() {
        AppLog.i("service: restarted by system after process death")
        val mac = CarProfile(this).btMac
        if (!BuildConfig.WIRELESS_BETA || mac == null || WirelessCarLife.unavailableReason(this) != null) {
            WLog.ev(WLog.TRIGGER, "sticky-restart", "resume" to false, "why" to "no-car")
            finish()
            return
        }
        CarBtState.check(this, mac) { near ->
            WLog.ev(WLog.TRIGGER, "sticky-restart", "near" to near)
            if (session != null || wifiBMode || stopRequested) return@check      // Command arrived during check (ACL, cable, Stop)
            if (near) onCarAuto() else if (host == null && !linkWaiting) finish()
        }
    }

    private fun command(intent: Intent?) {
        if (intent?.action == ACTION_STOP) {
            AppLog.i("service: stop requested")
            stopRequested = true
            sessionContinuity.forget()
            usbHandoffFrom = null
            com.headswap.desk.dex.DesktopMusicPlayback.cancel("explicit Stop")
            cancelDesktopRecovery()
            cancelWirelessWaiting("stop")
            val s = session
            if (s != null) {
                s.close("stopped by user")        // onSessionClosed sees stopRequested: AA closes immediately
            } else {
                val h = host
                if (h != null) h.shutdown("stopped by user") else finish()
            }
            return
        }
        // Bluetooth vehicle autostart: handle before session check; active session needs only flag.
        if (session == null && com.headswap.desk.dex.PhonePairingService.blocksProjectionForCommittedActivation(this)) {
            CarLifeState.status = "Finishing desktop activation check…"
            AppLog.i("DESKTOP transport start deferred until phone activation completes", false)
            failStart()
            return
        }
        if (intent?.action == ACTION_WIFI_B_AUTO) {
            onCarAuto()
            return
        }
        if (intent?.action == ACTION_WIFI_B_AUTO_OFF) {
            onCarAutoOff()
            return
        }
        val existing = session
        if (existing != null && intent?.action == null) {
            val usb = getSystemService(UsbManager::class.java)
            val accessory = usb.accessoryList.orEmpty().firstOrNull(Actions::isCompatibleAccessory)
            if (WirelessConnectionPolicy.mayHandoffToUsb(WirelessPrefs(this).mode,
                    existing.transportKind == TransportCaps.TCP6.kind, accessory != null,
                    accessory?.let(usb::hasPermission) == true)) {
                if (usbHandoffFrom == null) {
                    usbHandoffFrom = existing
                    cancelWirelessWaiting("automatic switch to USB")
                    existing.close("automatic switch to USB")
                }
                return
            }
        }
        if (session != null) {
            AppLog.i("service: session already running, ignoring repeated start")
            return
        }

        // Debug build only: TCP to PC head-unit emulator instead of USB accessory (adb reverse); release port() always null.
        val dbgPort = DebugTransport.port(intent)
        if (dbgPort != null) {
            AppLog.i("service: debug transport, connecting to 127.0.0.1:$dbgPort")
            Thread({
                val pfd = DebugTransport.connect(dbgPort)
                main.post {
                    if (pfd == null) {
                        CarLifeState.status = "debug TCP: no connection"
                        failStart()
                    } else if (session != null) {
                        pfd.close()
                    } else {
                        startSession(StreamTransport.fromPfd(pfd, TransportCaps.TCP_DEBUG, "TCP 127.0.0.1:$dbgPort"))
                    }
                }
            }, "debug-tcp").start()
            return
        }

        // Debug build only: wireless format, six TCP sockets on 127.0.0.1 (adb forward); head unit connects itself.
        if (DebugTransport.tcp6(intent)) {
            startTcp6Debug(DebugTransport.tcp6Bind(intent))
            return
        }
        // Wireless, branch B (phone hotspot + beacon): beta settings button or debug entry.
        if (intent?.action == ACTION_WIFI_B || DebugTransport.wifiB(intent)) {
            if (WirelessPrefs(this).mode == CarLifeConnectionMode.AUTO && WirelessCarLife.hasCompatibleUsb(this)) {
                Actions.scan(this, "AUTO: USB before wireless start")
                return
            }
            val unavailable = WirelessCarLife.unavailableReason(this)
            if (unavailable != null) {
                CarLifeState.status = unavailable
                failStart()
                return
            }
            if (wifiBMode && linkWaiting && !stopRequested) {
                // Repeated tap, waiting already active: retain accept/TARGET_INFO counters (otherwise false BT hint, h126).
                autoStarted = false
                WLog.ev(WLog.TRIGGER, "manual-mark", "why" to "waiting")
                return
            }
            wifiBMode = true
            autoStarted = false      // Manual start: vehicle leaving Bluetooth range does not stop it.
            stopRequested = false
            beginWait()
            startWifiB()
            btProbe.start()      // After WLog.begin in startWifiB: t= in WL bt lines relative to attempt start.
            return
        }

        if (WirelessPrefs(this).mode == CarLifeConnectionMode.WIFI) {
            CarLifeState.status = "CarLife Wi-Fi connection selected"
            failStart()
            return
        }
        val usb = getSystemService(UsbManager::class.java)
        val acc = usb.accessoryList?.firstOrNull(Actions::isCompatibleAccessory)
        if (acc == null) {
            AppLog.i("service: no accessory, stopping")
            CarLifeState.status = "no accessory"
            failStart()
            return
        }
        if (!usb.hasPermission(acc)) {
            AppLog.i("service: no accessory permission, stopping")
            CarLifeState.status = "no accessory permission"
            failStart()
            return
        }
        val pfd = try {
            usb.openAccessory(acc)
        } catch (e: Exception) {
            AppLog.e("openAccessory", e)
            null
        }
        if (pfd == null) {
            AppLog.i("service: openAccessory returned null")
            CarLifeState.status = "openAccessory: error"
            failStart()
            return
        }
        AppLog.i("service: accessory opened: ${MainActivity.describe(acc)}")
        if (wifiBMode || pendingTcp6 != null) {
            // Cable takes precedence over wireless: cancel Wi-Fi waiting; resume after USB session only if
            // vehicle is nearby via Bluetooth and cable is absent (usbToAir).
            AppLog.i("service: cable connected, canceling Wi-Fi waiting (USB takes priority)")
            WLog.ev(WLog.LINK, "usb-wins")
            wifiBMode = false
            autoStarted = false
            cancelHint()
            stopCarNet(CarNetEvent.USB_WINS, "usb")
            CarLifeState.wireless = null
            btProbe.stop("cable")
            cancelLinkWait()
        }
        startSession(StreamTransport.fromPfd(pfd, TransportCaps.USB_AOA, MainActivity.describe(acc)))
    }

    /** Debug tcp6: listen on six loopback ports, wait for head unit (pc-headunit --transport tcp6), then normal session. */
    private fun startTcp6Debug(bind: String) = startTcp6("tcp6", bind, TCP6_WAIT_MS, beacon = null)

    /**
     * Branch B (phone hotspot): CarlifeHost beacon on 7999 and responder 8999, six ports on 0.0.0.0, accept only
     * addresses in beacon-target subnets. User enables hotspot. Initially debug entry only (`--ez debug_wifi_b true`).
     */
    private fun startWifiB() {
        CarLifeState.wireless = waitingText("…")
        // Phone already on vehicle network (WifiNetworkSpecifier): beacon and responder only there, sockets bound to network.
        val carIface = carNetImpl?.ifaceName
        val carNetwork = if (carIface != null) carNetImpl?.current else null
        val beacon = HotspotBeacon(
            ifaces = { LanIface.scan().let { all -> if (carNetwork != null) all.filter { it.name == carIface } else all } },
            bindNetwork = carNetwork,
            onIfaces = { list ->
                // Wi-Fi Direct vehicle needs no hotspot; enabled hotspot occupies Wi-Fi Direct (h214): do not request hotspot.
                if (wifiBMode && !stopRequested) {
                    CarLifeState.wireless = if (list.isEmpty()) {
                        if (wifiDirectCar) waitingText("Wi-Fi Direct") else getString(R.string.wl_state_no_hotspot)
                    } else waitingText(list.joinToString(", ") { it.name })
                }
            },
        )
        startTcp6("wifi-b", "0.0.0.0", WIFI_B_WAIT_MS, beacon)
        if (linkWaiting) WLog.ev(WLog.LINK, "car-wifi", "carWifi" to if (CarWifi(this).isSet) "set" else "unset", "bound" to (carNetwork != null))
        if (autoMode && !hintShown && linkWaiting) {
            main.removeCallbacks(hintTick)
            main.postDelayed(hintTick, AUTO_HINT_MS)
        }
        if (linkWaiting) scheduleCarNet()
    }

    /** New Wi-Fi waiting period (automatic or manual): reset counters and Bluetooth hint timer. */
    private fun beginWait() {
        waitSince = SystemClock.elapsedRealtime()
        carBtNear = false
        p2pThisWait = false
        carSkipLogged = false
        btAcceptsThisWait = 0
        btHintShown = false
        main.removeCallbacks(btHintTick)
        main.postDelayed(btHintTick, BT_HINT_MS)
    }

    private fun markCarSeen() {
        carSeenAt = SystemClock.elapsedRealtime()
    }

    private fun sinceCarMs(): Long? = if (carSeenAt == 0L) null else SystemClock.elapsedRealtime() - carSeenAt

    /**
     * Request vehicle network after [CAR_NET_DELAY_MS] from waiting start (if configured); if vehicle was recently
     * connected, request immediately ([CarNetPolicy.delayMs]). Not needed for Wi-Fi Direct vehicle.
     */
    private fun scheduleCarNet() {
        main.removeCallbacks(carNetTick)
        if (!CarWifi(this).isSet) return
        if (wifiDirectCar) {
            logCarSkip()
            return
        }
        val since = sinceCarMs()
        val proven = CarWifi(this).proven
        val delay = CarNetPolicy.delayMs(since, carBtNear, proven)
        if (delay == 0L) WLog.ev(WLog.LINK, "car-net-now", "sinceCarMs" to since, "carBt" to carBtNear, "proven" to proven)
        main.postDelayed(carNetTick, (delay - (SystemClock.elapsedRealtime() - waitSince)).coerceAtLeast(0))
        if (delay > 0L) checkCarBtNear()
    }

    /** Selected vehicle connected via Bluetooth: nearby, request vehicle network immediately. Ignore if no selected vehicle (headphones). */
    private fun checkCarBtNear() {
        val mac = CarProfile(this).btMac ?: return
        CarBtState.check(this, mac) { near ->
            if (!near || carBtNear || !wifiBMode || stopRequested || !linkWaiting || session != null) return@check
            carBtNear = true
            scheduleCarNet()
        }
    }

    private fun requestCarNet() {
        val w = CarWifi(this)
        val ssid = w.ssid ?: return
        val ok = CarNetPolicy.shouldRequest(
            carWifiSet = w.isSet,
            autoOrManualWaiting = wifiBMode && linkWaiting && !stopRequested,
            sessionActive = session != null,
            usbActive = session?.transportKind == TransportCaps.USB_AOA.kind,
            alreadyRequesting = carNetBusy,
            waitedMs = SystemClock.elapsedRealtime() - waitSince,
            sixOfSixReady = sixReady,
            wifiDirectCar = wifiDirectCar,
            delayMs = CarNetPolicy.delayMs(sinceCarMs(), carBtNear, w.proven),
        )
        if (!ok) return
        carNet.request(ssid, w.pass, CAR_NET_TIMEOUT_MS, ::onCarNetAvailable, ::onCarNetUnavailable, ::onCarNetLost)
    }

    /** Stop waiting (or service death): remove delayed request and, according to [CarNetPolicy], the network request itself. */
    private fun stopCarNet(event: CarNetEvent, why: String) {
        main.removeCallbacks(carNetTick)
        restartingForCarNet = false
        if (CarNetPolicy.shouldRelease(event)) carNetImpl?.release(why)
    }

    private fun logCarSkip() {
        if (carSkipLogged) return
        carSkipLogged = true
        WLog.ev(WLog.LINK, "car-skip", "why" to "wifi-direct")
    }

    /** Head unit sent TARGET_INFO (Wi-Fi Direct): neither vehicle network nor Wi-Fi hint needed. */
    private fun onBtTargetInfo(mac: String?) {
        if (!wifiBMode || stopRequested) return
        val profile = CarProfile(this)
        // Vehicle selected and matches: remember permanently; absent or different selection: only for this wait.
        if (CarMac.same(profile.btMac, mac)) profile.connMode = CarConnMode.BT_CARLIFE
        p2pThisWait = true
        main.removeCallbacks(carNetTick)
        if (carNetBusy) carNetImpl?.release("p2p")      // Callbacks removed without invocation: no onUnavailable/onLost.
        if (CarWifi(this).isSet) logCarSkip()
        cancelHint()
    }

    /** discoverPeers returned BUSY: on Samsung this means hotspot enabled; ask user to turn it off. */
    private fun onP2pBusy() {
        if (!wifiBMode || stopRequested || !linkWaiting) return
        CarLifeState.wireless = getString(R.string.wl_state_p2p_busy)
    }

    private fun onBtAccept() {
        if (!wifiBMode || stopRequested) return
        btAcceptsThisWait++
        cancelBtHint()
    }

    private fun onCarNetAvailable(@Suppress("UNUSED_PARAMETER") network: Network) {
        markCarSeen()
        restartForCarNet()
    }

    /** Vehicle network appeared/disappeared while waiting: restart waiting so beacon uses (or stops using) it. Leave session alone. */
    private fun restartForCarNet() {
        if (!wifiBMode || stopRequested || session != null || sixReady || !linkWaiting || wifiDirectCar) return
        val l = pendingTcp6
        if (l == null) {      // Listener still opening (or already delivered result): retry while waiting.
            main.postDelayed({ restartForCarNet() }, 300)
            return
        }
        restartingForCarNet = true
        WLog.ev(WLog.LINK, "rearm", "after" to "car-net")
        l.abort()
    }

    private fun onCarNetUnavailable(reason: String) {
        if (wifiDirectCar) return
        if (autoMode && !hintShown) showWifiHint()      // No vehicle network: ask user to connect Wi-Fi manually.
    }

    private fun onCarNetLost() {
        markCarSeen()
        if (!wifiBMode || stopRequested || session != null) return
        restartForCarNet()
        scheduleCarNet()
    }

    /** Waiting status; in auto mode note that vehicle is nearby via Bluetooth. */
    private fun waitingText(ifaces: String) = getString(if (autoMode) R.string.wl_state_auto else R.string.wl_state_waiting, ifaces)

    /** Selected vehicle ACL_CONNECTED: wait via Wi-Fi while nearby. Leave active USB or wireless session alone. */
    private fun onCarAuto() {
        if (WirelessPrefs(this).mode == CarLifeConnectionMode.AUTO && WirelessCarLife.hasCompatibleUsb(this)) {
            Actions.scan(this, "AUTO: USB before Bluetooth wireless trigger")
            return
        }
        val unavailable = WirelessCarLife.unavailableReason(this)
        if (unavailable != null) {
            CarLifeState.status = unavailable
            failStart()
            return
        }
        cancelAutoOff()
        autoMode = true
        autoStarted = true
        if (session != null) {
            WLog.ev(WLog.TRIGGER, "auto-mark", "why" to "session", "kind" to session?.transportKind)
            return
        }
        if (wifiBMode && linkWaiting) {
            // ACL burst: already waiting. Without RFCOMM and group, restart probe; head unit opens SPP on fresh listeners (h211).
            val restart = btProbe.idle()
            WLog.ev(WLog.TRIGGER, "auto-mark", "why" to "waiting", "btRestart" to restart)
            if (restart) btProbe.restart("ACL returned")
            return
        }
        hintShown = false
        wifiBMode = true
        stopRequested = false
        beginWait()
        startWifiB()
        btProbe.start()
        WLog.ev(WLog.TRIGGER, "auto-start")
    }

    /** Selected vehicle ACL_DISCONNECTED: stop after [AUTO_OFF_DEBOUNCE_MS], not immediately (head unit ACL bursts). */
    private fun onCarAutoOff() {
        if (session == null && host == null && !linkWaiting && !wifiBMode) {
            // Service started solely for disconnect (process killed, receiver reached empty service): nothing to stop.
            autoMode = false
            finish()
            return
        }
        autoOff.arm()
        main.removeCallbacks(autoOffTick)
        main.postDelayed(autoOffTick, AUTO_OFF_DEBOUNCE_MS)
        WLog.ev(WLog.TRIGGER, "auto-off-armed", "ms" to AUTO_OFF_DEBOUNCE_MS)
    }

    private fun cancelAutoOff() {
        autoOff.cancel()
        main.removeCallbacks(autoOffTick)
    }

    /** Vehicle left Bluetooth range and no new ACL_CONNECTED: disable auto mode. Never stop USB session. */
    private fun applyAutoOff() {
        autoMode = false
        cancelHint()
        if (session != null) {
            // Session active (wireless: head unit may retain Wi-Fi longer than Bluetooth; cable is unrelated); do not resume waiting afterward.
            WLog.ev(WLog.TRIGGER, "auto-off", "session" to true)
            return
        }
        if (wifiBMode && autoStarted) {
            // Order matters: disable mode before abort so failure branch in startTcp6 sees wifiBMode=false.
            wifiBMode = false
            autoStarted = false
            CarLifeState.wireless = null
            btProbe.stop("vehicle left")
            stopCarNet(CarNetEvent.AUTO_OFF, "auto-off")
            cancelLinkWait()
            WLog.ev(WLog.TRIGGER, "auto-off", "stopped" to true)
            failStart()
        } else {
            WLog.ev(WLog.TRIGGER, "auto-off", "stopped" to false)
        }
    }

    /**
     * After [USB_TO_AIR_MS] from USB session end: cable absent (G6S EIO often immediately reconnects accessory),
     * vehicle nearby via Bluetooth: show trying wireless notification and wait as on ACL_CONNECTED.
     */
    private fun usbToAir() {
        usbToAirPending = false
        val fallback = WirelessConnectionPolicy.fallbackAfterUsb(WirelessPrefs(this).mode,
            WirelessCarLife.hasConfiguredCar(this), autoMode)
        if (session != null || wifiBMode || !fallback || stopRequested) {
            if (session == null && host == null && !linkWaiting && !wifiBMode) finish()
            return
        }
        if (getSystemService(UsbManager::class.java).accessoryList?.isNotEmpty() == true) {
            WLog.ev(WLog.LINK, "usb-to-air", "skip" to "cable present")
            if (session == null && host == null) finish()
            return
        }
        WLog.ev(WLog.LINK, "usb-to-air")
        AppLog.i("service: cable disconnected, vehicle nearby via Bluetooth, waiting wirelessly")
        val open = PendingIntent.getActivity(
            this, 5, Intent(this, com.headswap.desk.dex.DexSetupActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_headswap)
            .setLargeIcon(BrandArtwork.bitmap(resources))
            .setContentTitle(getString(R.string.wl_usb_to_air_title))
            .setContentText(getString(R.string.wl_usb_to_air_text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setTimeoutAfter(USB_TO_AIR_NOTIF_MS)
            .build()
        getSystemService(NotificationManager::class.java).notify(USB_TO_AIR_NOTIF_ID, n)
        onCarAuto()
    }

    /** Remove both waiting hints (Wi-Fi and Bluetooth) and their timers. */
    private fun cancelHint() {
        main.removeCallbacks(hintTick)
        getSystemService(NotificationManager::class.java).cancel(HINT_NOTIF_ID)
        cancelBtHint()
    }

    private fun cancelBtHint() {
        main.removeCallbacks(btHintTick)
        getSystemService(NotificationManager::class.java).cancel(BT_HINT_NOTIF_ID)
        cancelWifiOff()
    }

    private fun cancelWifiOff() {
        if (!wifiOffShown) return
        wifiOffShown = false
        getSystemService(NotificationManager::class.java).cancel(WIFI_OFF_NOTIF_ID)
    }

    /**
     * Joining head unit group blocked by disabled Wi-Fi (Android keeps P2P disabled; discover returns BUSY): ask to enable
     * Wi-Fi and disable hotspot. When Wi-Fi enabled, dismiss prompt; P2pJoin joins automatically. Tap opens Wi-Fi panel.
     */
    private fun onP2pWifi(on: Boolean) {
        if (on) {
            if (CarLifeState.wireless == getString(R.string.wl_state_wifi_off)) CarLifeState.wireless = waitingText("…")
            cancelWifiOff()
            return
        }
        if (!wifiBMode || stopRequested || session != null) return
        wifiOffShown = true
        CarLifeState.wireless = getString(R.string.wl_state_wifi_off)
        val open = PendingIntent.getActivity(
            this, 4, Intent(Settings.Panel.ACTION_WIFI).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_headswap)
            .setLargeIcon(BrandArtwork.bitmap(resources))
            .setContentTitle(getString(R.string.wl_wifi_off_title))
            .setContentText(getString(R.string.wl_wifi_off_text))
            .setStyle(Notification.BigTextStyle().bigText(getString(R.string.wl_wifi_off_text)))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        getSystemService(NotificationManager::class.java).notify(WIFI_OFF_NOTIF_ID, n)
        WLog.ev(WLog.TRIGGER, "wifi-off-hint")
    }

    /** 30 s waiting in auto mode without 6/6: head unit may not be on phone network. Tap opens Wi-Fi panel. */
    private fun showWifiHint() {
        if (!autoMode || !wifiBMode || !linkWaiting || session != null || hintShown) return
        if (wifiDirectCar) return      // Wi-Fi Direct: phone joins head unit group itself, no manual Wi-Fi connection needed.
        // Vehicle network requested or obtained: user need not connect Wi-Fi; hint arrives on onUnavailable.
        if (carNetBusy) return
        hintShown = true
        val open = PendingIntent.getActivity(
            this, 2, Intent(Settings.Panel.ACTION_WIFI).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_headswap)
            .setLargeIcon(BrandArtwork.bitmap(resources))
            .setContentTitle(getString(R.string.wl_hint_title))
            .setContentText(getString(R.string.wl_hint_text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        getSystemService(NotificationManager::class.java).notify(HINT_NOTIF_ID, n)
        WLog.ev(WLog.TRIGGER, "wifi-hint")
    }

    /** 15 s waiting without head unit RFCOMM `carlife` connection: if phone connected to vehicle via Bluetooth, ask to reconnect Bluetooth. */
    private fun checkBtHint() {
        if (!wifiBMode || stopRequested || session != null || btHintShown || btAcceptsThisWait > 0 || p2pThisWait) return
        CarBtState.check(this, CarProfile(this).btMac) { carBt ->
            val mode = CarProfile(this).connMode
            val show = BtReconnectHint.shouldShow(
                waiting = wifiBMode && linkWaiting && !stopRequested,
                sessionActive = session != null,
                waitedMs = SystemClock.elapsedRealtime() - waitSince,
                acceptsThisWait = btAcceptsThisWait,
                targetInfoThisWait = p2pThisWait,
                carBtConnected = carBt,
                mode = mode,
                alreadyShown = btHintShown,
            )
            if (show) showBtHint(carBt, mode)
        }
    }

    /** Tap opens Bluetooth settings. */
    private fun showBtHint(carBt: Boolean, mode: CarConnMode) {
        btHintShown = true
        val open = PendingIntent.getActivity(
            this, 3, Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_headswap)
            .setLargeIcon(BrandArtwork.bitmap(resources))
            .setContentTitle(getString(R.string.wl_bt_hint_title))
            .setContentText(getString(R.string.wl_bt_hint_text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        getSystemService(NotificationManager::class.java).notify(BT_HINT_NOTIF_ID, n)
        CarLifeState.btProbe = "Vehicle connected via Bluetooth but has not opened carlife: reconnect Bluetooth"
        WLog.ev(WLog.TRIGGER, "bt-hint", "carBt" to carBt, "mode" to mode.name)
    }

    /** Invalidates both a waiting listener and a worker which has not opened its sockets yet. */
    private fun cancelLinkWait() {
        synchronized(linkLock) {
            linkEpoch++
            pendingTcp6?.abort()
            pendingTcp6 = null
        }
        linkWaiting = false
        restartingForCarNet = false
    }

    /** All wireless startup resources have the same owner and cancellation boundary. */
    private fun cancelWirelessWaiting(reason: String) {
        wifiBMode = false
        autoMode = false
        autoStarted = false
        usbToAirPending = false
        main.removeCallbacks(usbToAirTick)
        getSystemService(NotificationManager::class.java).cancel(USB_TO_AIR_NOTIF_ID)
        cancelAutoOff()
        cancelHint()
        stopCarNet(CarNetEvent.STOP, reason)
        CarLifeState.wireless = null
        btProbe.stop(reason)
        cancelLinkWait()
    }

    /** Opting out must cancel pending connections immediately without stopping an active USB link. */
    private fun onWirelessDisabled() {
        AppLog.i("WIRELESS disabled: cancelling wireless output and startup", false)
        if (session?.transportKind == TransportCaps.TCP6.kind) {
            command(Intent(this, BridgeService::class.java).setAction(ACTION_STOP))
        } else {
            cancelWirelessWaiting("wireless connection disabled")
            // A warm desktop, if any, retains its existing grace period and teardown ACK.
            if (session == null && host == null) finish()
        }
    }

    private fun startTcp6(kind: String, bind: String, waitMs: Long, beacon: HotspotBeacon?) {
        if (linkWaiting) {
            AppLog.i("service: $kind: already waiting for head unit, ignoring repeated start")
            return
        }
        linkWaiting = true
        val attempt = synchronized(linkLock) { ++linkEpoch }
        sixReady = false
        WLog.begin(kind, "bind" to bind, "ACCESS_LOCAL_NETWORK" to NetProbe.localNetworkGranted(this))
        AppLog.i("service: $kind, listening on 6 ports at $bind, waiting for head unit ${waitMs / 1000} s")
        CarLifeState.status = "$kind: waiting for head unit"
        val waitStart = SystemClock.elapsedRealtime()
        Thread({
            var hotspotPeer = false      // 6/6 assembled via beacon subnet, not head unit P2P group.
            val result: Any = try {
                val peerOk: (java.net.InetAddress) -> Boolean =
                    if (beacon == null) { _ -> true } else { a -> beacon.current.any { it.contains(a) } || btProbe.ownsPeer(a) }
                val l = synchronized(linkLock) {
                    if (attempt != linkEpoch) throw LinkSetupException("connection canceled")
                    Tcp6Listener(java.net.InetAddress.getByName(bind), peerOk = peerOk).open().also {
                        pendingTcp6 = it
                        beacon?.start()
                    }
                }
                l.await(waitMs, "$kind $bind").also { hotspotPeer = beacon != null && l.peerAddress?.let { !btProbe.ownsPeer(it) } == true }
            } catch (e: Exception) {
                e
            } finally {
                synchronized(linkLock) { if (attempt == linkEpoch) pendingTcp6 = null }
            }
            beacon?.stop(if (result is CarTransport) "6/6" else "no head unit")
            main.post {
                if (attempt != linkEpoch || stopRequested) {
                    if (result is CarTransport) result.close()
                    return@post
                }
                linkWaiting = false
                val restarting = restartingForCarNet
                restartingForCarNet = false
                when {
                    result is CarTransport && !WirelessConnectionPolicy.acceptAttempt(attempt, linkEpoch, stopRequested, session != null) -> result.close()
                    result is CarTransport -> {
                        sixReady = true
                        // Connection without Wi-Fi Direct: vehicle needs no P2P (if TARGET_INFO arrived this wait, leave mode unchanged).
                        if (hotspotPeer && !p2pThisWait) CarProfile(this).connMode = CarConnMode.HOTSPOT
                        // 6/6 arrived from vehicle network (beacon only used it): request it immediately next time, without CAR_NET_DELAY_MS.
                        if (hotspotPeer && carNetImpl?.current != null) CarWifi(this).let { w ->
                            if (w.isSet && !w.proven) {
                                w.markProven()
                                WLog.ev(WLog.LINK, "car-net-proven")
                            }
                        }
                        if (beacon != null) {
                            cancelHint()      // 6/6: Wi-Fi hint no longer needed.
                            CarLifeState.wireless = getString(R.string.wl_state_connected)
                        }
                        startSession(result)
                    }
                    // Abort for new beacon on vehicle network: not giving up, retain mode/status and wait again after pause.
                    restarting && beacon != null && wifiBMode && !stopRequested && session == null -> {
                        main.postDelayed({
                            if (wifiBMode && !stopRequested && session == null && !linkWaiting) startWifiB()
                        }, WIFI_B_REARM_MS)
                    }
                    else -> {
                        val msg = (result as Exception).message
                        if (result !is LinkSetupException) AppLog.e(kind, result)
                        AppLog.i("service: $msg")
                        // Auto mode: vehicle nearby via Bluetooth, timeout starts new waiting round rather than giving up. Earlier failure
                        // (port busy, etc.) does not enter here, avoiding a loop every 1.5 s.
                        val timedOut = SystemClock.elapsedRealtime() - waitStart >= waitMs
                        if (beacon != null && wifiBMode && autoMode && !stopRequested && session == null && timedOut) {
                            WLog.ev(WLog.LINK, "rearm", "after" to "timeout-auto")
                            main.postDelayed({
                                if (wifiBMode && autoMode && !stopRequested && session == null && !linkWaiting) startWifiB()
                            }, WIFI_B_REARM_MS)
                            return@post
                        }
                        if (beacon != null && wifiBMode) {
                            wifiBMode = false
                            autoStarted = false
                            cancelHint()
                            stopCarNet(CarNetEvent.AUTO_OFF, "gave-up")      // Waiting ended: vehicle network no longer needed.
                            btProbe.stop("timed out")
                            CarLifeState.wireless = getString(R.string.wl_state_gave_up, (WIFI_B_WAIT_MS / 60_000).toInt())
                        }
                        // Cable canceled waiting: status now belongs to USB session, do not overwrite.
                        if (session == null) CarLifeState.status = msg ?: "$kind: error"
                        failStart()
                    }
                }
            }
        }, "link-$kind").start()
    }

    private fun startSession(transport: CarTransport) {
        lastSessionWasUsb = transport.caps.kind == TransportCaps.USB_AOA.kind
        physicalUsbDetached = false
        main.removeCallbacks(usbToAirTick)
        usbToAirPending = false
        getSystemService(NotificationManager::class.java).cancel(USB_TO_AIR_NOTIF_ID)
        main.removeCallbacks(carNetTick)      // Active session: no new vehicle-network requests (retain existing request, CarNetEvent.SESSION_START).
        cancelBtHint()
        CarLifeState.accessory = transport.label
        CarLifeState.wirelessSession = transport.caps.kind == TransportCaps.TCP6.kind
        if (transport.caps.kind != TransportCaps.TCP6.kind) WLog.begin(transport.caps.kind)

        val aaPrefs = AaPrefs(this)
        val dexPrefs = DexPrefs(this)
        val desktopSelection = dexPrefs.desktopVideoSelection()
        val desktopVideo = desktopSelection.takeIf { dexPrefs.useDesktopService }
        val screenOn = getSystemService(PowerManager::class.java).isInteractive
        val desktopOutput = transport.caps.kind == TransportCaps.USB_AOA.kind ||
            transport.caps.kind == TransportCaps.TCP6.kind
        val clusterTransport = desktopOutput || transport.caps.kind == TransportCaps.TCP_DEBUG.kind
        val cfg = SessionConfig(
            screenOn, false, if (desktopVideo != null) com.headswap.desk.aa.FpsSetting.AUTO else aaPrefs.fpsSetting,
            metaMusic = clusterTransport && aaPrefs.metaMusic, metaNavi = clusterTransport && aaPrefs.metaNavi,
            metaNaviStreetNames = aaPrefs.metaNaviStreetNames,
            naviField6 = aaPrefs.naviField6, desktopVideo = desktopVideo,
            desktopBitrateBps = dexPrefs.desktopBitrateMbps * 1_000_000,
            receiverAudio = if (desktopVideo != null) com.headswap.desk.link.ReceiverAudioCalibration(this, transport.caps.kind) else null,
        )
        MetaRelay.PROGRESS_UNIT = if (aaPrefs.progressSeconds) 1 else 1000

        // A fresh physical/transport session may retry twice; recovering a helper never resets this budget.
        cancelDesktopRecovery()
        desktopRecovery.newConnection()
        // Keep the DeX source through a short USB reconnect, using BridgeHost's existing grace lifecycle.
        var h = host
        var hostReservationReused = false
        val wantMode: VideoGeometry = desktopVideo?.initialGeometry() ?: VideoMode.R720
        val wantDensity = desktopSelection.densityFor(wantMode)
        // Cancellation and the alive check must hold the same host lock. Otherwise the
        // grace timer can retire it between isDead and the later onUsbSessionStarted call.
        if (h == null || !h.reserveSession()) {
            h = createHost(aaPrefs, wantMode, wantDensity, previous = h)
            host = h
            if (h == null) {
                // Source construction failed; do not leave a USB transport open without a video source.
                transport.close()
                CarLifeState.status = AaState.setupError ?: "bridge failed to start"
                failStart()
                return
            }
        } else {
            hostReservationReused = true
            AppLog.i("DEX: existing host reservation attached to new connection; video readiness pending")
        }
        // Preserve CarLife pacing, repeated static frames and the established H.264 encoder.
        h.core.transcodeEnabled = true
        h.core.spliceMs = 0L
        h.core.carVwId = aaPrefs.carPreset == CarPreset.VW_ID_UNYX
        if (wakeLock == null) {
            wakeLock = getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "headswap:session")
                .apply { acquire(4 * 60 * 60 * 1000L) }
        }
        CarLifeState.running = true
        stopRequested = false

        val sref = arrayOfNulls<CarLifeSession>(1)
        val s = CarLifeSession(transport, cfg, h.core, PhoneThermal(this), CallStateSource.NONE,
            brandArtwork = BrandArtwork.bitmap(resources),
            onHuSize = { w, hh -> aaPrefs.saveHuSize(w, hh) },
            onNavigationInterestChanged = { main.post { if (!stopRequested && session === sref[0]) clusterNavigation?.subscriptionChanged() } },
            onDesktopOutputLost = { owner, hadPicture -> main.post {
                if (!stopRequested && session === owner)
                    com.headswap.desk.dex.DesktopMusicPlayback.usbOutputLost(this, owner, hadPicture && DexState.running)
            } }
        ) { reason -> main.post { onSessionClosed(sref[0]!!, reason) } }
        sref[0] = s
        session = s
        val observedTransport = when (transport.caps.kind) {
            TransportCaps.USB_AOA.kind -> ObservedTransport.USB_AOA
            TransportCaps.TCP_DEBUG.kind -> ObservedTransport.TCP_DEBUG
            TransportCaps.TCP6.kind -> ObservedTransport.TCP6
            else -> ObservedTransport.UNKNOWN
        }
        sessionContinuity.assigned(s, observedTransport, SystemClock.elapsedRealtime(), hostReservationReused)?.let { observation ->
            AppLog.i("DB SESSION v1 scope=service_session_assignment ordinal=${observation.ordinal} " +
                "transport=${observation.transport} previousTransport=${observation.previousTransport ?: "unavailable"} " +
                "previousCloseToAssignmentMs=${observation.previousCloseToAssignmentMs ?: "unavailable"} " +
                "hostReservationReused=${observation.hostReservationReused}", false)
        }
        com.headswap.desk.dex.DesktopMusicPlayback.attach(applicationContext, this, s,
            desktopOutput,
            ready = { session === s && DexState.running && s.hasFreshDesktopVideo() },
            audioReady = { !DexPrefs(this).usbPlaybackAudio || !h.core.audioViaUsb ||
                com.headswap.desk.dex.DesktopAudioState.running })
        desktopAudio.attach(h.core, desktopOutput) {
            session === s && s.canCaptureDesktopAudio()
        }
        com.headswap.desk.dex.DelegatedPanelAccess.attachOutput(s) {
            session === s && desktopOutput && s.canCaptureDesktopAudio()
        }
        powerDiagnostics?.stop()
        powerDiagnostics = if (desktopOutput) com.headswap.desk.dex.DesktopPowerDiagnostics(this).also { it.start() } else null
        val monitor = resourceMonitor ?: com.headswap.desk.diag.ResourceSessionMonitor(this).also { resourceMonitor = it }
        monitor.start()
        phoneIdleTimer?.stop()
        phoneIdleTimer = if (desktopOutput) {
            com.headswap.desk.dex.CarLifePhoneIdleTimer(this,
                sessionReady = { !stopRequested && session === s && DexState.running && s.healthyDesktopForIdleTimer() },
                requestOff = { session === s && h.setPhoneScreenOff(true) }).also { it.start() }
        } else null
        s.start()
        startClusterSources(s, cfg, clusterTransport, aaPrefs)
        if (!h.onUsbSessionStarted()) {
            s.close("desktop source ended before connection")
            h.shutdown("source ended during connection")
            return
        }
        if (transport.caps.kind == TransportCaps.USB_AOA.kind) Actions.onUsbSessionStarted()
    }

    private fun startClusterSources(owner: CarLifeSession, config: SessionConfig, clusterTransport: Boolean, prefs: AaPrefs) {
        stopClusterSources()
        if (config.metaMusic) {
            clusterMedia = ClusterMediaSource(applicationContext) { value ->
                if (!stopRequested && session === owner) owner.onClusterMedia(value)
            }.also { source ->
                runCatching { source.start() }.onFailure { AppLog.e("CLUSTER: music source unavailable", it) }
            }
        }
        if (clusterTransport) {
            unobserveNavigationStreetNames = prefs.observeNavigationStreetNames { enabled ->
                if (!stopRequested && session === owner) {
                    owner.setNavigationStreetNames(enabled)
                    clusterNavigation?.streetNamesChanged()
                }
            }
            unobserveNavigationHints = prefs.observeNavigationHints { enabled ->
                if (!stopRequested && session === owner) updateNavigationHints(owner, enabled)
            }
        }
    }

    private fun updateNavigationHints(owner: CarLifeSession, enabled: Boolean) {
        owner.setNavigationHints(enabled)
        if (!enabled) {
            clusterNavigation?.close()
            clusterNavigation = null
            foregroundGuidance?.close()
            foregroundGuidance = null
        } else if (clusterNavigation == null) {
            val foreground = if (android.os.Build.VERSION.SDK_INT >= 36)
                CarLifeForegroundGuidance(applicationContext) { owner.guidanceInterest } else null
            foregroundGuidance = foreground
            val source = ClusterNavigationSource(applicationContext, { owner.guidanceInterest }, foreground?.let { it::request }) { hint ->
                if (!stopRequested && session === owner) owner.onClusterNavigation(hint)
            }
            runCatching { source.start(); clusterNavigation = source }.onFailure {
                source.close()
                foreground?.close()
                foregroundGuidance = null
                AppLog.e("CLUSTER: navigation source unavailable", it)
            }
        }
    }

    private fun stopClusterSources() {
        unobserveNavigationHints?.invoke()
        unobserveNavigationHints = null
        unobserveNavigationStreetNames?.invoke()
        unobserveNavigationStreetNames = null
        runCatching { clusterMedia?.close() }.onFailure { AppLog.e("CLUSTER: music source cleanup", it) }
        runCatching { clusterNavigation?.close() }.onFailure { AppLog.e("CLUSTER: navigation source cleanup", it) }
        foregroundGuidance?.close()
        foregroundGuidance = null
        clusterMedia = null
        clusterNavigation = null
    }

    /** DeX uses the existing CarLife video pipeline; Android Auto certificates are not involved. */
    private fun createHost(aaPrefs: AaPrefs, mode: VideoGeometry, densityOverride: Int, previous: BridgeHost?,
        recoveredCore: AaBridgeCore? = null): BridgeHost? {
        return try {
            AaState.setupError = null
            AaState.reset()
            AaState.cert = "not required (DeX)"
            AaState.status = "DeX: connecting"
            val log = { line: String, ui: Boolean -> AppLog.i(line, ui) }
            val core = recoveredCore ?: AaBridgeCore(
                log,
                clockUs = { SystemClock.elapsedRealtimeNanos() / 1_000 },
                connectingText = "Connecting DeX…",
                waitingText = "DeX: waiting for frame…",
                disconnectedText = "DeX disconnected. Stop and reconnect.",
            )
            core.micModeProvider = { MicMode.CAR }
            core.phoneMic = null
            core.usbAudioEnabled = false
            core.mapHomeKey = true
            core.desktopInputEnabled = true
            core.touchDecimationProvider = { aaPrefs.touchDecimation }
            core.transcodeEnabled = true
            core.refDecoderFactory = { sink -> RefDecoder(sink) { AppLog.i(it, false) } }
            core.videoMode = mode
            core.densityOverride = densityOverride
            core.marginsAtBottom = false
            core.spliceMs = 0L
            core.expectFeatureConfig = false
            val ref = arrayOfNulls<BridgeHost>(1)
            val access = DexPrefs(applicationContext)
            val conn = when {
                access.useDelegated -> DelegatedDexConnector(applicationContext, core) { reason ->
                    val mapped = if (reason == DelegatedDexConnector.Failure.HELPER_UNAVAILABLE)
                        ShizukuDexConnector.Failure.HELPER_UNAVAILABLE else ShizukuDexConnector.Failure.OTHER
                    main.post { ref[0]?.let { onDesktopSourceFailed(it, mapped) } }
                }
                access.useShizuku -> ShizukuDexConnector(applicationContext, core) { reason ->
                    main.post { ref[0]?.let { onDesktopSourceFailed(it, reason) } }
                }
                else -> DexConnector(applicationContext, core)
            }
            AppLog.i("DEX: video ${mode.outW}x${mode.outH} via CarLife; USB playback audio opt-in; CarLife microphone is not forwarded")
            val h = BridgeHost(core, conn, scheduler, log, previous = previous, onTornDown = {
                main.post {
                    ref[0]?.let(::onDesktopHostTornDown)
                }
            })
            ref[0] = h
            h
        } catch (e: Exception) {
            AppLog.e("DEX: bridge failed to start", e)
            DexState.error = "${e.javaClass.simpleName}: ${e.message}"
            AaState.setupError = DexState.error
            AaState.status = "error: DeX failed to start"
            null
        }
    }

    /** All recovery state belongs to the foreground service, never the setup Activity. */
    private fun canRecoverDesktop(current: CarLifeSession, isolatedSession: Boolean): Boolean = runCatching {
        alive && !stopRequested && session === current && DexPrefs(this).useDesktopService &&
            (!isolatedSession || com.headswap.desk.dex.DesktopDisplayBackendPolicy.requiresVdm(
                android.os.Build.VERSION.SDK_INT, DexPrefs(this).desktopMode)) &&
            DesktopAccess.isReady(this) && DesktopRecoveryPolicy.phoneStateEligible(
                getSystemService(PowerManager::class.java).isInteractive,
                getSystemService(KeyguardManager::class.java).let { it.isDeviceLocked || it.isKeyguardLocked },
                isolatedSession) &&
            DesktopRecoveryPolicy.transportEligible(current.transportKind, current.outputConnected,
                usbAutoStartStopped = Actions.isUsbAutoStartStopped(),
                permittedAccessoryPresent = current.transportKind == TransportCaps.USB_AOA.kind &&
                    getSystemService(UsbManager::class.java).let { usb ->
                        usb.accessoryList.orEmpty().any { Actions.isCompatibleAccessory(it) && usb.hasPermission(it) }
                    })
    }.getOrDefault(false)

    private fun onDesktopSourceFailed(owner: BridgeHost, reason: ShizukuDexConnector.Failure) {
        if (host !== owner) {
            // A reconnect may already have replaced the terminal host before this callback.
            // Complete ONLY the old host's latch, which its successor may still be awaiting.
            owner.shutdown("previous source ended")
            return
        }
        val current = session
        val isolatedSession = desktopRecovery.observeIsolation(owner.canRecoverWhilePhoneLocked)
        val attempt = desktopRecovery.begin(reason == ShizukuDexConnector.Failure.HELPER_UNAVAILABLE &&
            current != null && canRecoverDesktop(current, isolatedSession))
        if (attempt != null && current != null) {
            pendingDesktopRecovery = Recovery(attempt, current, owner, isolatedSession)
            AppLog.i("DESKTOP recovery planned attempt=${attempt.number}/2; server ready, keep CarLife transport", false)
        }
        // TerminalSource prevents grace reuse even before this main-looper callback arrives.
        owner.shutdown("desktop source ended")
    }

    private fun onDesktopHostTornDown(owner: BridgeHost) {
        // Its latch is already acknowledged by BridgeHost; a predecessor cannot stop
        // the service or change recovery after a newer source became the owner.
        if (host !== owner) return
        host = null
        AppLog.i("DEX: source closed")
        val recovery = pendingDesktopRecovery
        if (recovery != null && recovery.owner === owner && desktopRecovery.isCurrent(recovery.attempt)) {
            // The callback acknowledges BOTH privileged producer closure and encoder/Surface disposal.
            DexState.error = null
            DexState.status = "Restoring desktop (${recovery.attempt.number}/2)…"
            main.postDelayed({ recoverDesktop(recovery) }, recovery.attempt.delayMs)
        }
        if (session == null && host == null && !linkWaiting && !wifiBMode && !usbToAirPending) finish()
    }

    private fun recoverDesktop(recovery: Recovery) {
        if (pendingDesktopRecovery !== recovery || !desktopRecovery.consume(recovery.attempt)) return
        pendingDesktopRecovery = null
        if (host != null || session !== recovery.session || !recovery.owner.isTornDown) return
        // Stop, detach and revoked access cancel even isolated recovery. Phone lock does not.
        if (!canRecoverDesktop(recovery.session, recovery.isolatedSession)) {
            DexState.error = "Recovery stopped. Check CarLife connection and desktop access" +
                if (recovery.isolatedSession) "" else "; phone must be unlocked"
            AppLog.i("DESKTOP recovery cancelled: current session/access no longer eligible", false)
            return
        }
        val core = recovery.owner.core
        if (!core.rearmDesktopSurfaceAfterStop()) {
            DexState.error = "Previous display has not been released; automatic start canceled"
            return
        }
        val replacement = createHost(AaPrefs(this), core.videoMode, core.densityOverride,
            previous = recovery.owner, recoveredCore = core) ?: return
        host = replacement
        AppLog.i("DESKTOP recovery bind attempt=${recovery.attempt.number}/2; fresh producer and encoder generation", false)
        replacement.onUsbSessionStarted()
    }

    private fun cancelDesktopRecovery() {
        pendingDesktopRecovery = null
        desktopRecovery.cancel()
    }

    private fun startForegroundTyped(n: Notification) {
        // This fork does not capture phone or car microphone audio.
        startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
    }

    /** Startup failed: keep service if AA host alive (grace), otherwise finish. */
    private fun failStart() {
        Actions.onUsbStartFailed(CarLifeState.status)
        if (linkWaiting) return      // Waiting wirelessly for vehicle: service required.
        val h = host
        if (h != null && !h.isDead) return
        if (h == null) finish()
    }

    private fun onSessionClosed(s: CarLifeSession, reason: String) {
        AppLog.i("service: session ended ($reason)")
        if (session !== s) return
        sessionContinuity.ended(s, SystemClock.elapsedRealtime(), eligible = !stopRequested)
        stopClusterSources()
        if (!stopRequested && s.transportKind == TransportCaps.USB_AOA.kind) {
            observePhysicalUsbDetach("USB session closed and accessory absent")
        }
        powerDiagnostics?.stop()
        powerDiagnostics = null
        resourceMonitor?.stop()
        phoneIdleTimer?.stop()
        phoneIdleTimer = null
        com.headswap.desk.dex.DelegatedPanelAccess.detachOutput(s)
        desktopAudio.detach()
        com.headswap.desk.dex.DesktopMusicPlayback.linkClosed(s)
        cancelDesktopRecovery()
        session = null
        CarLifeState.running = false
        if (s.transportKind == TransportCaps.USB_AOA.kind) Actions.onUsbSessionClosed()
        markCarSeen()
        CarLifeState.wirelessSession = false
        if (wifiBMode && autoStarted && !autoMode && !stopRequested) {
            // Vehicle left Bluetooth range during wireless session (head unit retained Wi-Fi): do not restart waiting.
            wifiBMode = false
            autoStarted = false
            CarLifeState.wireless = null
            btProbe.stop("vehicle left")
            stopCarNet(CarNetEvent.AUTO_OFF, "auto-off")
            WLog.ev(WLog.TRIGGER, "auto-off", "after" to "session")
        }
        if (!wifiBMode && !stopRequested && BuildConfig.WIRELESS_BETA && s.transportKind == TransportCaps.USB_AOA.kind &&
            WirelessConnectionPolicy.fallbackAfterUsb(WirelessPrefs(this).mode, WirelessCarLife.hasConfiguredCar(this), autoMode)) {
            // Cable unplugged while vehicle nearby via Bluetooth: no new ACL arrives, start waiting wirelessly ourselves (h214).
            usbToAirPending = true
            main.removeCallbacks(usbToAirTick)
            main.postDelayed(usbToAirTick, USB_TO_AIR_MS)
            WLog.ev(WLog.LINK, "usb-to-air-armed", "ms" to USB_TO_AIR_MS)
        }
        val h = host
        if (h == null) {
            if (((!wifiBMode && !usbToAirPending) || stopRequested) && usbHandoffFrom !== s) finish()
        } else {
            // The user chose to retain the existing 8-second desktop grace on physical detach.
            // Only explicit Stop tears it down immediately; reconnect can reuse the warm host.
            h.onUsbSessionClosed(immediate = stopRequested)
            if (!stopRequested && s.transportKind == TransportCaps.USB_AOA.kind) {
                // Some firmware updates accessoryList shortly after reporting the read error.
                for (delay in longArrayOf(250, 1000)) main.postDelayed({
                    if (!stopRequested && session == null && host === h) observePhysicalUsbDetach("post-close USB absence check")
                }, delay)
            }
        }
        if (usbHandoffFrom === s) {
            usbHandoffFrom = null
            if (!stopRequested && WirelessPrefs(this).mode == CarLifeConnectionMode.AUTO) {
                if (WirelessCarLife.hasCompatibleUsb(this)) command(Intent(this, BridgeService::class.java))
                else if (WirelessCarLife.unavailableReason(this) == null) command(Intent(this, BridgeService::class.java).setAction(ACTION_WIFI_B))
                else failStart()
            } else failStart()
            return
        }
        if (wifiBMode && !stopRequested) {
            // Wireless: head unit gone (Wi-Fi loss, vehicle off), resume beacon and waiting while AA remains warm (grace).
            CarLifeState.wireless = getString(R.string.wl_state_lost)
            WLog.ev(WLog.LINK, "rearm", "after" to reason)
            main.postDelayed({
                if (wifiBMode && !stopRequested && session == null && !linkWaiting) startWifiB()
            }, WIFI_B_REARM_MS)
        }
    }

    private fun finish() {
        val stopped = serviceStarts.finish(::stopSelfResult) {
            cancelDesktopRecovery()
            stopCarNet(CarNetEvent.STOP, "finish")
            CarLifeState.running = false
            try {
                wakeLock?.let { if (it.isHeld) it.release() }
            } catch (_: Exception) {
            }
            wakeLock = null
            stopForeground(STOP_FOREGROUND_REMOVE)
        }
        if (!stopped) AppLog.i("service: termination deferred, Android accepted a newer start", false)
    }

    override fun onDestroy() {
        unobserveWirelessEnabled?.invoke()
        unobserveWirelessEnabled = null
        try {
            unregisterReceiver(detachReceiver)
        } catch (_: Exception) {
        }
        stopRequested = true
        sessionContinuity.forget()
        notificationShade?.close()
        notificationShade = null
        stopClusterSources()
        cancelDesktopRecovery()
        alive = false
        autoMode = false
        cancelAutoOff()
        cancelHint()
        stopCarNet(CarNetEvent.DESTROY, "destroy")
        cancelLinkWait()
        btProbe.stop("service destroyed")
        powerDiagnostics?.stop()
        powerDiagnostics = null
        resourceMonitor?.close()
        resourceMonitor = null
        phoneIdleTimer?.stop()
        phoneIdleTimer = null
        audioDiag.stop()
        com.headswap.desk.dex.DelegatedPanelAccess.restoreAll()
        desktopAudio.close()
        com.headswap.desk.dex.DesktopMusicPlayback.serviceDestroyed(this, physicalUsbDetached)
        session?.close("service destroyed")
        host?.shutdown("service destroyed")
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_STOP = "com.headswap.desk.STOP"
        const val ACTION_PHONE_SCREEN_OFF = "com.headswap.desk.PHONE_SCREEN_OFF"
        const val ACTION_PHONE_SCREEN_ON = "com.headswap.desk.PHONE_SCREEN_ON"
        const val ACTION_DESKTOP_HOME = "com.headswap.desk.DESKTOP_HOME"
        /** Wireless (beta): wait for vehicle via Wi-Fi, branch B (phone hotspot + beacon). */
        const val ACTION_WIFI_B = "com.headswap.desk.WIFI_B"
        /** Selected vehicle connected via Bluetooth (ACL_CONNECTED): wait via Wi-Fi while nearby. */
        const val ACTION_WIFI_B_AUTO = "com.headswap.desk.WIFI_B_AUTO"
        /** Vehicle Bluetooth disconnected (ACL_DISCONNECTED): cancel waiting after debounce. */
        const val ACTION_WIFI_B_AUTO_OFF = "com.headswap.desk.WIFI_B_AUTO_OFF"
        private const val CHANNEL = "bridge"
        private const val NOTIF_ID = 1
        private const val HINT_NOTIF_ID = 2
        private const val USB_TO_AIR_NOTIF_ID = 5
        /** Pause after USB session end before wireless waiting: allow accessory reconnection to appear. */
        private const val USB_TO_AIR_MS = 3_000L
        private const val USB_TO_AIR_NOTIF_MS = 60_000L
        private const val BT_HINT_NOTIF_ID = 3
        private const val WIFI_OFF_NOTIF_ID = 4

        /** Service created and not destroyed (single process): ACL receiver need not wake empty service for disconnect. */
        @Volatile var alive = false
            private set
        /** Debug tcp6: timeout waiting for all six head unit sockets. */
        private const val TCP6_WAIT_MS = 60_000L
        /** Branch B: beacon and head unit waiting duration (user enables hotspot and opens CarLife on head unit). */
        private const val WIFI_B_WAIT_MS = 10 * 60_000L
        /** Pause before renewed waiting after wireless session loss. */
        private const val WIFI_B_REARM_MS = 1_500L
        /** Auto mode: time to wait for new ACL_CONNECTED after ACL_DISCONNECTED before canceling waiting. */
        private const val AUTO_OFF_DEBOUNCE_MS = 10_000L
        /** Auto mode: waiting time without 6/6 before showing Wi-Fi hint. */
        private const val AUTO_HINT_MS = 30_000L
    }
}
