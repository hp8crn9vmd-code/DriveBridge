package com.headswap.desk.link.diag

import android.os.SystemClock
import com.headswap.desk.AppLog

/**
 * Structured connection-phase log (E6 framework): `WL <phase> <event> key=value … t=<ms since attempt start>`
 * in the common log (file and logcat only, not the screen). These lines allow analysis of beta tester logs without additional questions.
 *
 * WL must never contain SSIDs or passwords (hotspot, P2P group), p2pNetInfo or scanRecord (only presence
 * and length), keys, certificates, signatures, handshake random values or hex dumps. BT MAC addresses only through [maskMac].
 */
object WLog {
    /** Connection phases. */
    const val LINK = "link"
    const val TCP = "tcp"
    const val HS = "hs"
    const val VIDEO = "video"
    const val BT = "bt"
    /** Phone joining the head unit Wi-Fi Direct group (branch A). */
    const val P2P = "p2p"
    /** Automatic startup via car Bluetooth (selection, ACL, automatic service mode). */
    const val TRIGGER = "trigger"

    @Volatile var clock: () -> Long = { SystemClock.elapsedRealtime() }
    @Volatile var sink: (String) -> Unit = { AppLog.i(it, ui = false) }
    @Volatile private var t0 = 0L

    /** Connection attempt start: the reference point for t. */
    fun begin(kind: String, vararg kv: Pair<String, Any?>) {
        t0 = clock()
        ev(LINK, "begin", "transport" to kind, *kv)
    }

    fun ev(phase: String, event: String, vararg kv: Pair<String, Any?>) {
        sink(format(phase, event, clock() - t0, kv.asList()))
    }

    fun format(phase: String, event: String, tMs: Long, kv: List<Pair<String, Any?>>): String {
        val sb = StringBuilder("WL ").append(phase).append(' ').append(event)
        for ((k, v) in kv) sb.append(' ').append(k).append('=').append(value(v))
        return sb.append(" t=").append(tMs).toString()
    }

    /** Single-word value: escape spaces and quotes; truncate long values. */
    private fun value(v: Any?): String {
        val s = (v ?: "-").toString().replace('\n', ' ')
        val cut = if (s.length > MAX_VALUE) s.take(MAX_VALUE) + "…" else s
        return if (cut.isEmpty() || cut.any { it == ' ' || it == '"' || it == '=' }) "\"" + cut.replace("\"", "'") + "\"" else cut
    }

    /** BT MAC: first three octets (manufacturer); mask the rest. */
    fun maskMac(mac: String?): String {
        if (mac == null) return "-"
        val p = mac.split(':')
        return if (p.size == 6) p.take(3).joinToString(":") + ":xx:xx:xx" else "?"
    }

    private const val MAX_VALUE = 120
}
