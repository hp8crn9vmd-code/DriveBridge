package com.headswap.desk.link.car

import android.content.Context

/**
 * Car Wi-Fi hotspot (provided by the head unit): phone joins the car network via WifiNetworkSpecifier without losing
 * primary network internet. Separate `car_wifi` preferences file excluded from backup (res/xml/backup_rules.xml, data_extraction_rules.xml).
 * SSID and password are stored or shown only in this file and settings screen, never WLog, AppLog or reports.
 */
class CarWifi(ctx: Context) {
    private val sp = ctx.applicationContext.getSharedPreferences("car_wifi", Context.MODE_PRIVATE)

    val ssid: String? get() = sp.getString("ssid", null)

    /** WPA2/WPA3 password; empty string or null means open network. */
    val pass: String get() = sp.getString("pass", null).orEmpty()

    val isSet: Boolean get() = !ssid.isNullOrEmpty()

    /** All six channels previously connected on this network: head unit connects via its own Wi-Fi, so request the car network immediately. Reset when SSID changes. */
    val proven: Boolean get() = sp.getBoolean("proven", false)

    fun markProven() {
        sp.edit().putBoolean("proven", true).apply()
    }

    /**
     * Security mode that previously succeeded on the car network ("open"/"wpa2"/"wpa3"), or null. Android treats WPA2 and WPA3 with the same
     * SSID as different networks with different randomized MACs: the head unit sees a new device (Pavel, 2026-10-19: four duplicates in Known devices).
     */
    val sec: String? get() = sp.getString("sec", null)

    fun rememberSec(label: String) {
        if (label != sec) sp.edit().putString("sec", label).apply()
    }

    fun save(ssid: String, pass: String) {
        val ed = sp.edit().putString("ssid", ssid).putString("pass", pass)
        if (ssid != this.ssid) ed.remove("proven")
        if (ssid != this.ssid || pass != this.pass) ed.remove("sec")
        ed.apply()
    }

    fun clear() {
        sp.edit().clear().apply()
    }
}
