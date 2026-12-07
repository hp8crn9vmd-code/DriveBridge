package com.headswap.desk.link.wifi

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import java.net.Inet4Address
import java.net.NetworkInterface

/**
 * Whether the phone hotspot is enabled. Interface name alone is insufficient: Samsung uses swlan0, most devices use ap0,
 * and Xiaomi/Qualcomm uses wlan1 (h420), which can also be a second STA (car network, WifiNetworkSpecifier).
 * Order: hidden WifiManager API, then interface names on failure; accept wlan[1-9] only when confirmed not to be STA.
 */
object HotspotDetect {
    private const val WIFI_AP_STATE_ENABLED = 13

    /** Unambiguous hotspot interface names. */
    fun apName(name: String): Boolean = name.startsWith("swlan") || name.startsWith("ap")

    /**
     * Interface resembles a hotspot. [sta] contains interface names where the phone is a Wi-Fi client (known from
     * ConnectivityManager); null means detection failed, so do not use wlan[1-9], which may be a second STA.
     */
    fun apIface(name: String, sta: Set<String>?): Boolean {
        if (apName(name)) return true
        return sta != null && name !in sta && SECOND_WLAN.matches(name)
    }

    private val SECOND_WLAN = Regex("wlan[1-9]\\d*")

    fun isUp(ctx: Context): Boolean = apEnabledByApi(ctx) ?: ifacesSayUp(staIfaces(ctx))

    /** Hidden isWifiApEnabled()/getWifiApState(): null if unavailable (hidden API, SecurityException). */
    private fun apEnabledByApi(ctx: Context): Boolean? {
        val wm = ctx.applicationContext.getSystemService(WifiManager::class.java) ?: return null
        try {
            return wm.javaClass.getMethod("isWifiApEnabled").invoke(wm) as? Boolean
        } catch (_: Throwable) {
        }
        try {
            val st = wm.javaClass.getMethod("getWifiApState").invoke(wm) as? Int ?: return null
            return st == WIFI_AP_STATE_ENABLED
        } catch (_: Throwable) {
            return null
        }
    }

    /** Wi-Fi network interfaces known to ConnectivityManager (the phone hotspot is not among them). Null means detection failed. */
    @Suppress("DEPRECATION")
    private fun staIfaces(ctx: Context): Set<String>? = try {
        val cm = ctx.applicationContext.getSystemService(ConnectivityManager::class.java)
        cm.allNetworks
            .filter { cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true }
            .mapNotNull { cm.getLinkProperties(it)?.interfaceName }
            .toSet()
    } catch (_: Throwable) {
        null
    }

    private fun ifacesSayUp(sta: Set<String>?): Boolean = try {
        NetworkInterface.getNetworkInterfaces()?.toList().orEmpty().any { ni ->
            apIface(ni.name, sta) && ni.isUp && ni.inetAddresses.toList().any { it is Inet4Address }
        }
    } catch (_: Throwable) {
        false
    }
}
