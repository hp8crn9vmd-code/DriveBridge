package com.headswap.desk.link.car

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.headswap.desk.BuildConfig

/**
 * User-selected car: head unit Bluetooth device and CompanionDeviceManager association. Stored in a separate
 * preferences file. Enable the trigger (ACL receiver, [CarAclReceiver]) only when a car is selected and wireless beta is enabled in the build.
 */
class CarProfile(ctx: Context) {
    private val sp = ctx.applicationContext.getSharedPreferences("car_profile", Context.MODE_PRIVATE)

    /** MAC as received from the system (case may vary; compare with [CarMac.same]). */
    val btMac: String? get() = sp.getString("btMac", null)

    val btName: String? get() = sp.getString("btName", null)

    /** CDM association ID (API 33+); -1 means absent (API 29–32 provides no ID; association uses MAC). */
    val cdmAssociationId: Int get() = sp.getInt("cdmAssociationId", -1)

    val isSet: Boolean get() = btMac != null

    /**
     * Wireless connection mode for this car. Bound to [btMac]; another car or reset returns to UNKNOWN.
     * Not saved without a selected car.
     */
    var connMode: CarConnMode
        get() = if (!isSet) CarConnMode.UNKNOWN else CarConnMode.entries.firstOrNull { it.name == sp.getString("connMode", null) } ?: CarConnMode.UNKNOWN
        set(v) {
            if (isSet) sp.edit().putString("connMode", v.name).apply()
        }

    fun save(mac: String, name: String?, associationId: Int) {
        val ed = sp.edit()
        if (!CarMac.same(btMac, mac)) ed.remove("connMode")
        ed.putString("btMac", mac).putString("btName", name).putInt("cdmAssociationId", associationId).apply()
    }

    fun clear() {
        sp.edit().clear().apply()
    }

    companion object {
        /** Enable or disable the ACL receiver. Enabled only if a car is selected and the build has wireless beta enabled. */
        fun enableTrigger(ctx: Context, on: Boolean) {
            if (!BuildConfig.WIRELESS_BETA) return
            val enable = on && WirelessPrefs(ctx).enabled && CarProfile(ctx).isSet
            ctx.packageManager.setComponentEnabledSetting(
                component(ctx),
                if (enable) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP,
            )
        }

        /** Receiver state for reporting. DEFAULT follows the manifest (enabled=false), meaning disabled. */
        fun triggerEnabled(ctx: Context): Boolean =
            BuildConfig.WIRELESS_BETA &&
                ctx.packageManager.getComponentEnabledSetting(component(ctx)) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED

        private fun component(ctx: Context) = ComponentName(ctx, CarAclReceiver::class.java)
    }
}
