package com.headswap.desk.link.bt

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.wifi.WifiManager
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pDevice
import android.net.wifi.p2p.WifiP2pManager
import android.net.wifi.WpsInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.headswap.desk.AppLog
import com.headswap.desk.link.diag.WLog
import com.headswap.desk.link.wifi.HotspotDetect
import com.headswap.desk.link.wifi.LanIface
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface

/**
 * Branch A, Wi-Fi Direct step: phone joins head unit P2P group as client (credentials from TARGET_INFO over Bluetooth).
 * First join directly using SSID and password (WifiP2pConfig.Builder); on failure find head unit by peer name
 * and connect via PBC with groupOwnerIntent=0 (head unit owns group). Once p2p* interface has IPv4,
 * call [onJoined]: send phone address in MD_WIFI_IP; head unit connects TCP channels.
 * Group lost (head unit removed it, e.g. returned to OEM menu and closed CarLife): reset join state and call
 * [onLost]: next TARGET_INFO from head unit (after Bluetooth reconnection) starts a new join instead of being ignored as in progress.
 * Calls from any thread; state on main thread.
 * Repeat peer discovery every [DISCOVER_RETRY_MS] until joined: after a short stop, head unit creates group
 * later than on cold start, so one discovery is insufficient (h214, Mazda G6S). ERROR/BUSY from discoverPeers also
 * triggers retry: first via stopPeerDiscovery, then on fresh channel after two consecutive failures. BUSY with active
 * hotspot means hotspot interferes with Wi-Fi Direct (Samsung): notify [onBusy] once per attempt.
 * New TARGET_INFO before joining restarts attempt with new credentials (h126). If Wi-Fi is off (P2P is then
 * also off), call [onWifi] (false), wait for WIFI_P2P_STATE_ENABLED, then join. Generation [gen] rejects callbacks and
 * delayed steps from previous attempt.
 */
class P2pJoin(
    private val ctx: Context,
    private val onBusy: () -> Unit = {},
    private val onWifi: (on: Boolean) -> Unit = {},
    private val onJoined: (local: Inet4Address) -> Unit,
    private val onLost: () -> Unit = {},
) {
    private val main = Handler(Looper.getMainLooper())
    private val mgr: WifiP2pManager? = ctx.getSystemService(WifiP2pManager::class.java)
    private var channel: WifiP2pManager.Channel? = null
    private var target: P2pTarget? = null
    /** Current attempt start: identical TARGET_INFO within first [JOIN_TIMEOUT_MS] does not restart it. */
    private var startedAt = 0L
    private var receiver: BroadcastReceiver? = null
    /** Attempt generation: callbacks and delayed steps from earlier attempts (after stop/restart) will not match and do nothing. */
    private var gen = 0
    /** Wi-Fi was off at startup: join when P2P becomes enabled. */
    private var waitingWifi = false
    /** Connected or connecting: remove group on stop. */
    private var connecting = false
    private var peerMode = false
    /** Peer connect time: cancel unanswered invitation after [CONNECT_STALE_MS] and rediscover. */
    private var connectAt = 0L
    private var discoverRuns = 0
    private var busyReported = false
    /** Consecutive discoverPeers failures: recreate channel after [REINIT_AFTER_FAILS]. */
    private var discoverFails = 0
    /** Group formed, awaiting IPv4 via DHCP: invitation no longer pending. */
    private var formed = false
    private var joinedIp: Inet4Address? = null
    @Volatile private var iface: LanIface? = null

    /** Address in joined P2P subnet (for filtering incoming TCP). */
    fun owns(a: InetAddress): Boolean = iface?.contains(a) == true

    fun hasPermission(): Boolean {
        val p = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.NEARBY_WIFI_DEVICES else Manifest.permission.ACCESS_FINE_LOCATION
        return ctx.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED
    }

    fun start(t: P2pTarget) = main.post { startMain(t) }

    fun stop(why: String) = main.post { stopMain(why) }

    @SuppressLint("MissingPermission")
    private fun startMain(t: P2pTarget) {
        if (target != null && joinedIp != null && p2pIface() == null) {
            // joined, but interface disappeared without CONNECTION_CHANGED reporting group loss
            WLog.ev(WLog.P2P, "lost", "how" to "no P2P interface on new TARGET_INFO")
            lostMain()
        }
        val cur = target
        val same = cur != null && cur.sameAs(t)
        val ageMs = System.currentTimeMillis() - startedAt
        when (P2pPolicy.onTarget(active = cur != null, joined = joinedIp != null, same = same, ageMs = ageMs, freshMs = JOIN_TIMEOUT_MS)) {
            P2pOnTarget.SKIP -> {
                if (joinedIp != null) WLog.ev(WLog.P2P, "skip", "why" to "already in group")
                else WLog.ev(WLog.P2P, "skip", "why" to "attempt in progress", "ageMs" to ageMs)
                return
            }
            P2pOnTarget.RESTART -> {
                WLog.ev(WLog.P2P, "restart", "why" to "new TARGET_INFO", "peerMode" to peerMode, "waitingWifi" to waitingWifi)
                stopMain("restart")
            }
            P2pOnTarget.START -> {}
        }
        val m = mgr ?: return fail("WifiP2pManager unavailable")
        if (!hasPermission()) return fail("no Nearby devices permission")
        gen++
        target = t
        startedAt = System.currentTimeMillis()
        val ch = m.initialize(ctx, Looper.getMainLooper()) { WLog.ev(WLog.P2P, "channel-lost") }
        channel = ch
        registerReceiver()
        WLog.ev(WLog.P2P, "start", "bySsid" to t.canJoinBySsid, "peerName" to (t.deviceName != null), "freq" to t.freqMhz)
        AppLog.i("Wi-Fi Direct: joining head unit group (${if (t.canJoinBySsid) "by SSID" else "by peer name"})")
        if (!wifiEnabled()) {
            // P2P is off without Wi-Fi: discover/connect return BUSY. Do not arm timeout or retries; wait for Wi-Fi
            waitingWifi = true
            WLog.ev(WLog.P2P, "wifi-off")
            AppLog.i("Wi-Fi Direct: phone Wi-Fi is off, waiting for it to be enabled")
            onWifi(false)
            return
        }
        onWifi(true)      // Wi-Fi enabled before new TARGET_INFO: clear pending request
        begin(m, ch, t)
    }

    private fun wifiEnabled(): Boolean = try {
        ctx.getSystemService(WifiManager::class.java)?.isWifiEnabled != false
    } catch (_: SecurityException) {
        true
    }

    private fun begin(m: WifiP2pManager, ch: WifiP2pManager.Channel, t: P2pTarget) {
        main.removeCallbacks(timeout)
        main.removeCallbacks(retry)
        if (t.canJoinBySsid) joinBySsid(m, ch, t) else discoverPeers(m, ch)
        main.postDelayed(timeout, JOIN_TIMEOUT_MS)
        main.postDelayed(retry, DISCOVER_RETRY_MS)
    }

    /** Wi-Fi enabled while waiting: P2P is up; join group. */
    private fun onP2pState(enabled: Boolean) {
        val m = mgr ?: return
        val ch = channel ?: return
        val t = target ?: return
        if (!enabled || !waitingWifi) return
        waitingWifi = false
        WLog.ev(WLog.P2P, "wifi-on")
        AppLog.i("Wi-Fi Direct: Wi-Fi enabled, joining head unit group")
        onWifi(true)
        begin(m, ch, t)
    }

    private val retry = object : Runnable {
        @SuppressLint("MissingPermission")
        override fun run() {
            val m = mgr ?: return
            val ch = channel ?: return
            if (target == null || joinedIp != null) return
            if (peerMode) {
                if (connecting && !formed && System.currentTimeMillis() - connectAt > CONNECT_STALE_MS) {
                    WLog.ev(WLog.P2P, "connect-stale", "ms" to CONNECT_STALE_MS)
                    m.cancelConnect(ch, null)
                    connecting = false
                }
                if (!connecting) when {
                    // ERROR/BUSY without hotspot (h214, Samsung): framework stuck; fresh channel helps like manual restart
                    discoverFails >= REINIT_AFTER_FAILS -> {
                        WLog.ev(WLog.P2P, "reinit", "fails" to discoverFails)
                        ch.close()
                        val fresh = m.initialize(ctx, Looper.getMainLooper()) { WLog.ev(WLog.P2P, "channel-lost") }
                        channel = fresh
                        discoverFails = 0
                        discoverPeers(m, fresh)
                    }
                    discoverFails > 0 -> m.stopPeerDiscovery(ch, object : WifiP2pManager.ActionListener {
                        override fun onSuccess() = again()
                        override fun onFailure(reason: Int) = again()
                        private val g = gen
                        private fun again() { if (g == gen && channel === ch && target != null && joinedIp == null && !connecting) discoverPeers(m, ch) }
                    })
                    else -> discoverPeers(m, ch)
                }
            }
            main.postDelayed(this, DISCOVER_RETRY_MS)
        }
    }

    private val timeout = Runnable {
        if (target != null && joinedIp == null) {
            WLog.ev(WLog.P2P, "timeout", "ms" to JOIN_TIMEOUT_MS, "peerMode" to peerMode)
            AppLog.i("Wi-Fi Direct: failed to join head unit group within ${JOIN_TIMEOUT_MS / 1000} s")
        }
    }

    @SuppressLint("MissingPermission")
    private fun joinBySsid(m: WifiP2pManager, ch: WifiP2pManager.Channel, t: P2pTarget) {
        val cfg = try {
            val b = WifiP2pConfig.Builder().setNetworkName(t.ssid!!).setPassphrase(t.passphrase!!)
            if (t.freqMhz != null) b.setGroupOperatingFrequency(t.freqMhz) else b.setGroupOperatingBand(WifiP2pConfig.GROUP_OWNER_BAND_AUTO)
            b.build()
        } catch (e: RuntimeException) {
            WLog.ev(WLog.P2P, "ssid-config-fail", "err" to e.javaClass.simpleName)
            return discoverPeers(m, ch)
        }
        val g = gen
        connecting = true
        m.connect(ch, cfg, object : WifiP2pManager.ActionListener {
            override fun onSuccess() {
                if (g == gen) WLog.ev(WLog.P2P, "connect", "mode" to "ssid", "res" to "invited")
            }
            override fun onFailure(reason: Int) {
                if (g != gen) return
                WLog.ev(WLog.P2P, "connect", "mode" to "ssid", "res" to "fail", "reason" to reasonName(reason))
                connecting = false
                if (target != null) discoverPeers(m, ch)
            }
        })
    }

    @SuppressLint("MissingPermission")
    private fun discoverPeers(m: WifiP2pManager, ch: WifiP2pManager.Channel) {
        if (target?.deviceName == null) return fail("no head unit peer name")
        peerMode = true
        val n = ++discoverRuns
        val g = gen
        m.discoverPeers(ch, object : WifiP2pManager.ActionListener {
            override fun onSuccess() {
                if (g != gen) return
                discoverFails = 0
                WLog.ev(WLog.P2P, "discover", "res" to "ok", "n" to n)
            }
            override fun onFailure(reason: Int) {
                if (g != gen) return
                discoverFails++
                val hotspot = hotspotUp()
                WLog.ev(WLog.P2P, "discover", "res" to "fail", "reason" to reasonName(reason), "n" to n, "hotspot" to hotspot)
                // BUSY can occur without hotspot (h214): just retry without displaying hint
                if (reason == WifiP2pManager.BUSY && hotspot && !busyReported && target != null) {
                    busyReported = true
                    AppLog.i("Wi-Fi Direct busy (BUSY): phone hotspot is enabled")
                    onBusy()
                }
            }
        })
        // first peers may arrive before new discovery: check known list
        if (n > 1) onPeers()
    }

    @SuppressLint("MissingPermission")
    private fun onPeers() {
        val m = mgr ?: return
        val ch = channel ?: return
        val name = target?.deviceName ?: return
        if (!peerMode || connecting || joinedIp != null) return
        val g = gen
        m.requestPeers(ch) { list ->
            if (g != gen) return@requestPeers
            val dev: WifiP2pDevice = list.deviceList.firstOrNull { it.deviceName == name } ?: return@requestPeers
            if (connecting || target == null) return@requestPeers
            connecting = true
            connectAt = System.currentTimeMillis()
            WLog.ev(WLog.P2P, "peer", "matched" to true, "status" to dev.status)
            val cfg = WifiP2pConfig().apply {
                deviceAddress = dev.deviceAddress
                wps.setup = WpsInfo.PBC
                groupOwnerIntent = 0
            }
            m.connect(ch, cfg, object : WifiP2pManager.ActionListener {
                override fun onSuccess() {
                    if (g == gen) WLog.ev(WLog.P2P, "connect", "mode" to "peer", "res" to "invited")
                }
                override fun onFailure(reason: Int) {
                    if (g != gen) return
                    WLog.ev(WLog.P2P, "connect", "mode" to "peer", "res" to "fail", "reason" to reasonName(reason))
                    connecting = false
                }
            })
        }
    }

    private fun onConnectionChanged() {
        val m = mgr ?: return
        val ch = channel ?: return
        val g = gen
        m.requestConnectionInfo(ch) { info ->
            if (g != gen || target == null) return@requestConnectionInfo
            if (info == null || !info.groupFormed) {
                formed = false
                if (joinedIp != null) {
                    WLog.ev(WLog.P2P, "lost")
                    lostMain()
                }
                return@requestConnectionInfo
            }
            formed = true
            if (info.isGroupOwner) {
                WLog.ev(WLog.P2P, "formed", "owner" to "phone", "note" to "expected head unit as owner")
            }
            awaitIp(g, 0)
        }
    }

    /** IPv4 appears on P2P interface after DHCP, sometimes one or two seconds after groupFormed. */
    private fun awaitIp(g: Int, attempt: Int) {
        if (g != gen || target == null || joinedIp != null) return
        val lan = p2pIface()
        if (lan == null) {
            if (attempt < IP_ATTEMPTS) main.postDelayed({ awaitIp(g, attempt + 1) }, IP_RETRY_MS)
            else WLog.ev(WLog.P2P, "no-ip", "waitedMs" to IP_ATTEMPTS * IP_RETRY_MS)
            return
        }
        iface = lan
        joinedIp = lan.ip
        main.removeCallbacks(timeout)
        WLog.ev(WLog.P2P, "joined", "iface" to lan.toString())
        AppLog.i("Wi-Fi Direct: joined head unit group, phone address ${lan.ip.hostAddress}")
        onJoined(lan.ip)
    }

    /** Phone hotspot is active (h420: Xiaomi uses wlan1, not detected by swlan/ap names). */
    private fun hotspotUp(): Boolean = HotspotDetect.isUp(ctx)

    private fun p2pIface(): LanIface? {
        for (ni in NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()) {
            if (!ni.name.startsWith("p2p") || !ni.isUp) continue
            for (ia in ni.interfaceAddresses) {
                val a = ia.address as? Inet4Address ?: continue
                val b = ia.broadcast as? Inet4Address ?: a
                return LanIface(ni.name, a, ia.networkPrefixLength.toInt(), b)
            }
        }
        return null
    }

    private fun registerReceiver() {
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                when (i.action) {
                    WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION -> onPeers()
                    WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION -> onConnectionChanged()
                    WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION -> onP2pState(
                        i.getIntExtra(WifiP2pManager.EXTRA_WIFI_STATE, -1) == WifiP2pManager.WIFI_P2P_STATE_ENABLED
                    )
                }
            }
        }
        val f = IntentFilter().apply {
            addAction(WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION)
            addAction(WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION)
            addAction(WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION)
        }
        ctx.registerReceiver(r, f, Context.RECEIVER_NOT_EXPORTED)
        receiver = r
    }

    private fun lostMain() {
        AppLog.i("Wi-Fi Direct: head unit group lost, waiting for new TARGET_INFO")
        stopMain("group lost")
        onLost()
    }

    private fun stopMain(why: String) {
        gen++
        main.removeCallbacks(timeout)
        main.removeCallbacks(retry)
        receiver?.let { try { ctx.unregisterReceiver(it) } catch (_: IllegalArgumentException) {} }
        receiver = null
        val m = mgr
        val ch = channel
        if (m != null && ch != null) {
            if (peerMode) m.stopPeerDiscovery(ch, null)
            if (connecting || joinedIp != null) m.removeGroup(ch, null)
            ch.close()
        }
        if (target != null) WLog.ev(WLog.P2P, "stop", "why" to why, "joined" to (joinedIp != null))
        channel = null
        target = null
        connecting = false
        peerMode = false
        waitingWifi = false
        discoverRuns = 0
        busyReported = false
        discoverFails = 0
        formed = false
        joinedIp = null
        iface = null
    }

    private fun fail(why: String) {
        WLog.ev(WLog.P2P, "off", "why" to why)
        AppLog.i("Wi-Fi Direct: $why")
    }

    private fun reasonName(r: Int) = when (r) {
        WifiP2pManager.ERROR -> "error"
        WifiP2pManager.P2P_UNSUPPORTED -> "unsupported"
        WifiP2pManager.BUSY -> "busy"
        WifiP2pManager.NO_SERVICE_REQUESTS -> "no_service_requests"
        else -> r.toString()
    }

    private companion object {
        const val JOIN_TIMEOUT_MS = 30_000L
        const val DISCOVER_RETRY_MS = 15_000L
        const val CONNECT_STALE_MS = 20_000L
        const val REINIT_AFTER_FAILS = 2
        const val IP_RETRY_MS = 500L
        const val IP_ATTEMPTS = 30
    }
}
