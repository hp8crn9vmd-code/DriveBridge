package com.headswap.desk.link.bt

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.headswap.desk.AppLog
import com.headswap.desk.CarLifeState
import com.headswap.desk.link.diag.WLog
import java.io.IOException
import java.util.UUID

/**
 * Branch A (Bluetooth + Wi-Fi Direct): `carlife` RFCOMM servers, as in Baidu MD (BluetoothClient:28-29,76,119).
 * If head unit supports wireless CarLife via Wi-Fi Direct, it connects here. Exchange: WIRELESS_INFO_REQUEST,
 * TARGET_INFO_REQUEST; phone joins head unit P2P group ([P2pJoin]) with credentials from TARGET_INFO; on IP_REQUEST
 * reply MD_WIFI_IP with group address. Head unit then connects TCP channels to Tcp6Listener (admitted by [ownsPeer]).
 * Keep Bluetooth connection while waiting for car and during session. Never log secrets (see BtSummary).
 */
class CarlifeBtProbe(
    private val ctx: Context,
    /** Head unit connected to RFCOMM (bt-accept-* thread). */
    private val onAccept: () -> Unit = {},
    /** Head unit sent Wi-Fi Direct credentials; mac is its Bluetooth address (bt-accept-* thread). */
    private val onTargetInfo: (mac: String?) -> Unit = {},
    /** Wi-Fi Direct busy (usually phone hotspot enabled), main thread. */
    private val onP2pBusy: () -> Unit = {},
    /** Phone Wi-Fi off (false, Wi-Fi Direct cannot join) or on (true) when joining head unit group (main thread). */
    private val onWifi: (on: Boolean) -> Unit = {},
) {
    @Volatile private var running = false
    private val servers = ArrayList<BluetoothServerSocket>()
    private val lock = Any()
    @Volatile private var accepts = 0
    @Volatile private var active: BluetoothSocket? = null
    private val p2p = P2pJoin(ctx, onBusy = { onP2pBusy() }, onWifi = { on -> onWifi(on) }, onJoined = { ip -> onP2pJoined(ip) }, onLost = { onP2pLost() })
    /** Phone address in head unit group (after join) and head unit IP request: send MD_WIFI_IP when both exist. */
    @Volatile private var p2pIp: String? = null
    @Volatile private var ipRequested = false
    private val txLock = Any()
    private val main = Handler(Looper.getMainLooper())
    /** Latest head unit credentials, even if skipped as already in group: reuse after group loss (h211). */
    @Volatile private var lastTarget: P2pTarget? = null
    /** Group loss recovery generation: new BT session, group join or stop cancels it. */
    @Volatile private var rejoinGen = 0
    @Volatile private var rejoining = false
    private var adapterReceiver: BroadcastReceiver? = null

    /** Incoming TCP from head unit P2P group: admit to Tcp6Listener just like beacon subnets. */
    fun ownsPeer(a: java.net.InetAddress): Boolean = p2p.owns(a)

    fun hasPermission(): Boolean =
        Build.VERSION.SDK_INT < 31 || ctx.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    fun start() {
        synchronized(lock) {
            if (running) return
            running = true
        }
        p2pIp = null
        ipRequested = false
        lastTarget = null
        rejoinGen++
        rejoining = false
        accepts = 0     // for this run: `stop` line accepts= counts head unit connections since last start
        val adapter = ctx.getSystemService(BluetoothManager::class.java)?.adapter
        when {
            adapter == null -> return fail("no adapter")
            !hasPermission() -> return fail("no BLUETOOTH_CONNECT permission")
            !adapter.isEnabled -> return fail("Bluetooth disabled")
        }
        for ((tag, uuid) in UUIDS) {
            val ss = try {
                adapter!!.listenUsingRfcommWithServiceRecord(SERVICE_NAME, uuid)
            } catch (e: Exception) {
                WLog.ev(WLog.BT, "listen-fail", "uuid" to tag, "err" to e.message)
                continue
            }
            synchronized(lock) { servers += ss }
            WLog.ev(WLog.BT, "listen", "uuid" to tag, "name" to SERVICE_NAME)
            Thread({ acceptLoop(tag, ss) }, "bt-accept-$tag").apply { isDaemon = true }.start()
        }
        CarLifeState.btProbe = if (synchronized(lock) { servers.isEmpty() }) "not listening" else "listening for carlife, head unit has not connected"
        watchAdapter()
    }

    /**
     * Idle waiting: no head unit RFCOMM or group join, or listeners have died. h211: head unit closed RFCOMM immediately
     * after invitation and restored ACL in ~5 s; old listeners and P2P for dead target persisted for minutes, and head unit
     * opened SPP only after clean restart.
     */
    fun idle(): Boolean = active == null && p2pIp == null || synchronized(lock) { running && servers.isEmpty() }

    /** stop + start: new SDP records, remove P2P for old target. */
    fun restart(why: String) {
        stop(why)
        start()
    }

    /** Log phone Bluetooth state: otherwise logs cannot identify whose BT was disabled (h211). */
    private fun watchAdapter() {
        if (adapterReceiver != null) return
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                val st = when (i.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1)) {
                    BluetoothAdapter.STATE_OFF -> "off"
                    BluetoothAdapter.STATE_TURNING_OFF -> "turning-off"
                    BluetoothAdapter.STATE_ON -> "on"
                    BluetoothAdapter.STATE_TURNING_ON -> "turning-on"
                    else -> "?"
                }
                WLog.ev(WLog.BT, "adapter", "state" to st)
            }
        }
        adapterReceiver = r
        ctx.registerReceiver(r, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED), Context.RECEIVER_NOT_EXPORTED)
    }

    fun stop(why: String) {
        val list = synchronized(lock) {
            if (!running) return
            running = false
            servers.toList().also { servers.clear() }
        }
        for (s in list) try { s.close() } catch (_: IOException) {}
        adapterReceiver?.let { try { ctx.unregisterReceiver(it) } catch (_: IllegalArgumentException) {} }
        adapterReceiver = null
        rejoinGen++
        rejoining = false
        active?.let { try { it.close() } catch (_: IOException) {} }
        p2p.stop(why)
        WLog.ev(WLog.BT, "stop", "why" to why, "accepts" to accepts)
    }

    private fun fail(why: String) {
        running = false
        CarLifeState.btProbe = "not listening: $why"
        WLog.ev(WLog.BT, "off", "why" to why)
    }

    private fun acceptLoop(tag: String, ss: BluetoothServerSocket) {
        while (running) {
            val s = try {
                ss.accept()
            } catch (e: IOException) {
                // not stop(): listener died on its own (phone BT disabled); restart on next ACL recreates it
                if (running) {
                    synchronized(lock) { servers.remove(ss) }
                    WLog.ev(WLog.BT, "listen-dead", "uuid" to tag, "err" to e.message)
                }
                return
            }
            accepts++
            onAccept()
            talk(tag, s)
        }
    }

    @SuppressLint("MissingPermission")
    private fun talk(tag: String, s: BluetoothSocket) {
        val dev = s.remoteDevice
        val name = try { dev?.name } catch (_: SecurityException) { null }
        WLog.ev(WLog.BT, "accept", "uuid" to tag, "dev" to WLog.maskMac(dev?.address), "devName" to name)
        AppLog.i("BT carlife: head unit connected over Bluetooth ($tag, ${name ?: "?"})")
        CarLifeState.btProbe = "head unit connected ($tag, ${name ?: "?"})"
        val t0 = SystemClock.elapsedRealtime()
        val parser = BtFrameParser()
        var why = "?"
        var targetAsked = false
        active?.let { old -> try { old.close() } catch (_: IOException) {} }      // head unit reconnected: close old channel
        active = s
        ipRequested = false
        rejoinGen++      // head unit reconnected BT: TARGET_INFO arrives through regular exchange, cancel own requests
        rejoining = false
        try {
            val inp = s.inputStream
            Thread.sleep(300)
            send(s, BtMsg.MD_WIRELESS_INFO_REQUEST)
            val buf = ByteArray(1024)
            while (running) {
                val n = inp.read(buf)
                if (n < 0) { why = "EOF"; break }
                for (f in parser.feed(buf, n)) {
                    val kv: List<Pair<String, Any?>> = when (f.type) {
                        BtMsg.HU_WIRELESS_INFO -> BtSummary.wirelessInfo(f.body)
                        BtMsg.HU_TARGET_INFO -> BtSummary.targetInfo(f.body)
                        BtMsg.HU_STATUS -> BtSummary.status(f.body)
                        else -> listOf("shape" to BtSummary.shape(f.body))
                    }
                    WLog.ev(WLog.BT, "rx", "type" to BtMsg.name(f.type), "len" to f.body.size, *kv.toTypedArray())
                    when (f.type) {
                        BtMsg.HU_WIRELESS_INFO -> {
                            CarLifeState.btProbe = "head unit replied: ${kv.joinToString(" ") { "${it.first}=${it.second}" }}"
                            if (!targetAsked) {
                                targetAsked = true
                                send(s, BtMsg.MD_TARGET_INFO_REQUEST)
                            }
                        }
                        BtMsg.HU_TARGET_INFO -> {
                            CarLifeState.btProbe = "head unit sent Wi-Fi Direct credentials, joining group"
                            val t = P2pTarget.parse(f.body)
                            if (t == null) WLog.ev(WLog.P2P, "off", "why" to "TARGET_INFO could not be parsed")
                            else {
                                lastTarget = t
                                onTargetInfo(dev?.address)
                                p2p.start(t)
                            }
                        }
                        BtMsg.HU_IP_REQUEST -> {
                            ipRequested = true
                            CarLifeState.btProbe = "head unit requests phone IP" + if (p2pIp == null) ", waiting to join group" else ""
                            sendIpIfReady()
                        }
                    }
                }
            }
            if (why == "?") why = "stopped"
        } catch (e: Exception) {
            why = "error: ${e.message}"
        } finally {
            if (active === s) active = null
            try { s.close() } catch (_: IOException) {}
            WLog.ev(WLog.BT, "close", "why" to why, "aliveMs" to SystemClock.elapsedRealtime() - t0, "skipped" to parser.skipped)
        }
    }

    private fun send(s: BluetoothSocket, type: Int, body: ByteArray? = null) {
        synchronized(txLock) {
            s.outputStream.write(BtMsg.frame(type, body))
            s.outputStream.flush()
        }
        WLog.ev(WLog.BT, "tx", "type" to BtMsg.name(type), "len" to (body?.size ?: 0))
    }

    private fun onP2pJoined(ip: java.net.Inet4Address) {
        p2pIp = ip.hostAddress
        CarLifeState.btProbe = "phone in head unit group (${ip.hostAddress})" + if (ipRequested) "" else ", head unit has not requested IP yet"
        if (rejoining) WLog.ev(WLog.P2P, "rejoin-joined", "ipRequested" to ipRequested)
        rejoining = false
        rejoinGen++
        // MD_WIFI_IP only in response to IP_REQUEST, like Baidu (BluetoothWirlessHelper:65-69, 289-291): do not send without request
        sendIpIfReady()
    }

    /**
     * Head unit group lost (main thread). If Bluetooth also dropped, head unit reconnects and sends TARGET_INFO itself.
     * If still alive (h211: Mazda G6S removes Wi-Fi Direct in reverse but retains RFCOMM), no new TARGET_INFO until car
     * sleeps: rejoin using latest credentials and request TARGET_INFO ourselves until joined.
     */
    private fun onP2pLost() {
        p2pIp = null
        val s = active
        if (!running || s == null) return
        rejoining = true
        val g = ++rejoinGen
        WLog.ev(WLog.P2P, "rejoin-arm", "cached" to (lastTarget != null))
        AppLog.i("Wi-Fi Direct: head unit group lost, Bluetooth alive: requesting credentials from head unit")
        scheduleRejoin(g, s, 0)
    }

    private fun scheduleRejoin(g: Int, s: BluetoothSocket, attempt: Int) {
        val d = P2pPolicy.rejoinDelayMs(attempt)
        if (d == null) {
            WLog.ev(WLog.P2P, "rejoin-give-up", "attempts" to attempt)
            AppLog.i("Wi-Fi Direct: head unit did not form group after $attempt requests, waiting for Bluetooth reconnection")
            return
        }
        main.postDelayed({ rejoinStep(g, s, attempt) }, d)
    }

    private fun rejoinStep(g: Int, s: BluetoothSocket, attempt: Int) {
        if (g != rejoinGen || !running || active !== s || p2pIp != null) return
        if (P2pPolicy.rejoinDropBt(attempt)) return dropBt(s, attempt)
        if (attempt == 0) lastTarget?.let {
            WLog.ev(WLog.P2P, "rejoin-cached")
            p2p.start(it)
        }
        Thread({
            try {
                WLog.ev(WLog.P2P, "rejoin-ask", "n" to attempt + 1)
                send(s, BtMsg.MD_TARGET_INFO_REQUEST)
            } catch (e: IOException) {
                WLog.ev(WLog.BT, "tx-fail", "type" to "TARGET_INFO_REQUEST", "err" to e.message)
            }
        }, "bt-rejoin").apply { isDaemon = true }.start()
        scheduleRejoin(g, s, attempt + 1)
    }

    /**
     * Head unit replies TARGET_INFO but does not form group (h211, h185): close active socket only, retain listeners.
     * Accept loop receives head unit reconnection and TARGET_INFO arrives through regular exchange. Cancel join attempt: otherwise
     * identical TARGET_INFO after reconnection would be skipped as attempt in progress. Do not call [stop] here: it would close listeners.
     */
    private fun dropBt(s: BluetoothSocket, attempts: Int) {
        rejoining = false
        rejoinGen++
        WLog.ev(WLog.P2P, "rejoin-drop-bt", "attempts" to attempts)
        AppLog.i("Wi-Fi Direct: head unit did not form group after $attempts requests, disconnecting Bluetooth and waiting for reconnection")
        CarLifeState.btProbe = "Bluetooth reset, waiting for head unit reconnection"
        p2p.stop("BT reset")
        try { s.close() } catch (_: IOException) {}
    }

    /** MD_WIFI_IP after IP_REQUEST and group join; reply again to repeated requests for same address. */
    private fun sendIpIfReady() {
        val ip = p2pIp ?: return
        val s = active ?: return
        if (!ipRequested) return
        try {
            send(s, BtMsg.MD_WIFI_IP, BtMsg.wifiIp(ip))
            ipRequested = false
            CarLifeState.btProbe = "sent IP $ip to head unit, waiting for TCP"
            AppLog.i("BT carlife: sent phone address to head unit $ip")
        } catch (e: IOException) {
            WLog.ev(WLog.BT, "tx-fail", "type" to "WIFI_IP", "err" to e.message)
        }
    }

    companion object {
        const val SERVICE_NAME = "carlife"
        val UUIDS = listOf(
            "spp" to UUID.fromString("00001101-0000-1000-8000-00805F9B34FB"),
            "carlife" to UUID.fromString("a45bc7e5-bb50-4949-9de1-f78299cf6d78"),
        )
    }
}
