package com.headswap.desk.link.wifi

import android.net.Network
import android.os.SystemClock
import com.headswap.desk.link.diag.WLog
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.SocketException
import java.net.SocketTimeoutException
import java.util.concurrent.atomic.AtomicBoolean

/** LAN IPv4 interface for beacon transmission: phone hotspot (branch B) or head unit network joined by phone (C′). */
class LanIface(val name: String, val ip: Inet4Address, val prefix: Int, val broadcast: Inet4Address) {
    /** Address on interface subnet (also used to accept head unit sockets). */
    fun contains(a: InetAddress): Boolean {
        if (a !is Inet4Address) return false
        val mask = if (prefix == 0) 0 else -1 shl (32 - prefix)
        return (toInt(a) and mask) == (toInt(ip) and mask)
    }

    /** Subnet hosts excluding own address, network and broadcast; only /24 or narrower (otherwise too many). */
    fun hosts(): List<Inet4Address> {
        if (prefix < 24 || prefix > 30) return emptyList()
        val mask = -1 shl (32 - prefix)
        val net = toInt(ip) and mask
        val n = 1 shl (32 - prefix)
        val me = toInt(ip)
        return (1 until n - 1).map { net + it }.filter { it != me }.map { fromInt(it) }
    }

    override fun toString() = "$name ${ip.hostAddress}/$prefix"

    companion object {
        fun toInt(a: Inet4Address): Int = a.address.fold(0) { acc, b -> (acc shl 8) or (b.toInt() and 0xFF) }

        fun fromInt(v: Int): Inet4Address = InetAddress.getByAddress(
            byteArrayOf((v ushr 24).toByte(), (v ushr 16).toByte(), (v ushr 8).toByte(), v.toByte()),
        ) as Inet4Address

        /**
         * Whether interface is suitable for beacon. Exclude mobile data (rmnet, ccmni), loopback, tunnels and dummy;
         * exclude p2p (branch A, like Baidu mix mode). Accept other IPv4 interfaces with broadcast addresses.
         */
        fun eligibleName(name: String): Boolean =
            EXCLUDED_PREFIXES.none { name.startsWith(it) }

        /** Hotspot, not STA: unicast beacon sweep only on hotspot interfaces, not home network through wlan0. */
        fun sweepName(name: String): Boolean = name != "wlan0"

        private val EXCLUDED_PREFIXES = listOf("rmnet", "ccmni", "lo", "dummy", "tun", "ppp", "p2p", "ip6tnl", "sit", "v4-", "clat")

        /** Current eligible interfaces. */
        fun scan(): List<LanIface> {
            val out = ArrayList<LanIface>()
            for (ni in NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()) {
                try {
                    if (!ni.isUp || ni.isLoopback || !eligibleName(ni.name)) continue
                } catch (_: SocketException) {
                    continue
                }
                for (ia in ni.interfaceAddresses) {
                    val a = ia.address as? Inet4Address ?: continue
                    val b = ia.broadcast as? Inet4Address ?: continue
                    out += LanIface(ni.name, a, ia.networkPrefixLength.toInt(), b)
                }
            }
            return out
        }
    }
}

/** Branch B bytes: phone beacon and head unit probe response. */
object BeaconCodec {
    const val BEACON_PORT = 7999
    const val PROBE_PORT = 8999

    /** What Baidu MD 8.6.7 sends (ConnectManager.sendHotspotUdp): head unit uses only sender address. */
    val BEACON: ByteArray = "CarlifeHost".toByteArray(Charsets.US_ASCII)

    /** FT/CL2AA response to port 8999 probe (extension for specific head units; official MD has no listener). */
    val READY: ByteArray = """{"carlifehost":"carlife","status":"ready"}""".toByteArray(Charsets.US_ASCII)

    /** Head unit probe: datagram containing carlifehost (case-sensitive, as in FT). */
    fun isProbe(data: ByteArray, len: Int): Boolean = String(data, 0, len, Charsets.ISO_8859_1).contains("carlifehost")
}

/**
 * Branch B: phone provides hotspot, head unit is client. Every two seconds send CarlifeHost beacon on UDP 7999 to broadcast of each
 * eligible interface; every 12 seconds unicast to each hotspot subnet address (some head units do not receive broadcast: FT, CL2AA);
 * responder on UDP 8999. Runs until head unit connects six sockets (stop()). Log to WL without head unit packet contents.
 */
class HotspotBeacon(
    private val ifaces: () -> List<LanIface> = { LanIface.scan() },
    private val intervalMs: Long = 2_000,
    private val sweepMs: Long = 12_000,
    private val beaconPort: Int = BeaconCodec.BEACON_PORT,
    private val probePort: Int = BeaconCodec.PROBE_PORT,
    private val clock: () -> Long = { SystemClock.elapsedRealtime() },
    /** Network set changed (hotspot enabled/disabled): for screen status. */
    private val onIfaces: (List<LanIface>) -> Unit = {},
    /**
     * Car network joined by phone (WifiNetworkSpecifier): bind beacon and responder sockets to it so
     * packets do not go to primary network. Unicast sweep is disabled here: car network may use wlan1 rather than a hotspot
     * interface. Caller restricts [ifaces] to that network interface. Null preserves previous behavior.
     */
    private val bindNetwork: Network? = null,
) {
    private val running = AtomicBoolean(false)
    private var sender: Thread? = null
    private var responder: Thread? = null
    @Volatile private var probeSocket: DatagramSocket? = null
    @Volatile private var known: Set<String>? = null   // null: not yet checked; first poll always reports

    @Volatile var sent = 0L
        private set
    @Volatile var failed = 0L
        private set
    @Volatile var probes = 0L
        private set

    /** Actual responder port (0 = any in tests). -1 until opened. */
    val probePortBound: Int get() = probeSocket?.localPort ?: -1

    /** Subnets currently receiving beacons: Tcp6Listener uses them to admit head units. */
    @Volatile var current: List<LanIface> = emptyList()
        private set

    fun start() {
        if (!running.compareAndSet(false, true)) return
        sender = Thread({ sendLoop() }, "wl-beacon").apply { isDaemon = true; start() }
        responder = Thread({ probeLoop() }, "wl-probe-8999").apply { isDaemon = true; start() }
    }

    fun stop(why: String) {
        if (!running.compareAndSet(true, false)) return
        probeSocket?.close()
        sender?.interrupt()
        WLog.ev("udp", "beacon-stop", "why" to why, "sent" to sent, "failed" to failed, "probes" to probes)
    }

    private fun refresh(): List<LanIface> {
        val list = try {
            ifaces()
        } catch (e: Exception) {
            WLog.ev("net", "iface-fail", "err" to e.javaClass.simpleName)
            current
        }
        val keys = list.map { it.toString() }.toSet()
        if (keys != known) {
            val was = known.orEmpty()
            for (k in keys - was) WLog.ev("net", "iface-up", "iface" to k)
            for (k in was - keys) WLog.ev("net", "iface-down", "iface" to k)
            if (keys.isEmpty()) WLog.ev("net", "no-lan", "hint" to "hotspot disabled or no eligible interface")
            known = keys
            try {
                onIfaces(list)
            } catch (_: Exception) {
            }
        }
        current = list
        return list
    }

    private fun sendLoop() {
        val firstOk = HashSet<String>()
        val firstErr = HashSet<String>()
        val firstSweep = HashSet<String>()
        var lastSweep = Long.MIN_VALUE / 2
        var lastSummary = clock()
        try {
            openSender().use { s ->
                s.broadcast = true
                while (running.get()) {
                    val now = clock()
                    val list = refresh()
                    val sweep = bindNetwork == null && now - lastSweep >= sweepMs
                    if (sweep) lastSweep = now
                    for (i in list) {
                        val targets = ArrayList<InetAddress>()
                        targets += i.broadcast
                        if (sweep && LanIface.sweepName(i.name)) targets += i.hosts()
                        for (t in targets) {
                            if (!running.get()) return   // head unit already connected: stop sweep
                            try {
                                s.send(DatagramPacket(BeaconCodec.BEACON, BeaconCodec.BEACON.size, t, beaconPort))
                                sent++
                                if (firstOk.add(i.name)) WLog.ev("udp", "beacon-first", "iface" to i.toString(), "to" to t.hostAddress)
                            } catch (e: Exception) {
                                failed++
                                if (firstErr.add(i.name)) WLog.ev("udp", "beacon-fail", "iface" to i.toString(), "err" to "${e.javaClass.simpleName}: ${e.message}")
                            }
                        }
                        if (sweep && LanIface.sweepName(i.name) && i.hosts().isNotEmpty() && firstSweep.add(i.name)) {
                            WLog.ev("udp", "sweep", "iface" to i.name, "hosts" to i.hosts().size)
                        }
                    }
                    if (now - lastSummary >= SUMMARY_MS) {
                        lastSummary = now
                        WLog.ev("udp", "beacon", "sent" to sent, "failed" to failed, "probes" to probes, "ifaces" to list.joinToString(",") { it.name })
                    }
                    Thread.sleep(intervalMs)
                }
            }
        } catch (_: InterruptedException) {
        } catch (e: Exception) {
            WLog.ev("udp", "beacon-dead", "err" to "${e.javaClass.simpleName}: ${e.message}")
        }
    }

    /** Beacon socket; with [bindNetwork], bound to car network before first send. */
    private fun openSender(): DatagramSocket {
        val net = bindNetwork ?: return DatagramSocket()
        val s = DatagramSocket(null)
        bindToNetwork(s, net, "beacon")
        s.bind(InetSocketAddress(0))
        return s
    }

    /** Bind socket to car network; failure is nonfatal (packets use system route) but logged. */
    private fun bindToNetwork(s: DatagramSocket, net: Network, what: String) {
        try {
            net.bindSocket(s)
        } catch (e: Exception) {
            WLog.ev("udp", "bind-net-fail", "sock" to what, "err" to e.javaClass.simpleName)
        }
    }

    private fun probeLoop() {
        try {
            val s = DatagramSocket(null)
            probeSocket = s
            if (bindNetwork != null) bindToNetwork(s, bindNetwork, "probe")
            s.reuseAddress = true
            s.bind(InetSocketAddress(probePort))
            WLog.ev("udp", "probe-listen", "port" to s.localPort)
            val buf = ByteArray(1500)
            s.use {
                while (running.get()) {
                    val p = DatagramPacket(buf, buf.size)
                    try {
                        s.receive(p)
                    } catch (_: SocketTimeoutException) {
                        continue
                    }
                    val hit = BeaconCodec.isProbe(p.data, p.length)
                    probes++
                    var res = "skip"
                    if (hit) {
                        res = try {
                            s.send(DatagramPacket(BeaconCodec.READY, BeaconCodec.READY.size, p.socketAddress))
                            "replied"
                        } catch (e: Exception) {
                            e.javaClass.simpleName
                        }
                    }
                    if (probes <= 5 || probes % 50 == 0L) {
                        WLog.ev("udp", "probe", "from" to p.address.hostAddress, "len" to p.length, "carlifehost" to hit, "res" to res, "n" to probes)
                    }
                }
            }
        } catch (e: Exception) {
            if (running.get()) WLog.ev("udp", "probe-fail", "port" to probePort, "err" to "${e.javaClass.simpleName}: ${e.message}")
        }
    }

    companion object {
        private const val SUMMARY_MS = 30_000L
    }
}
