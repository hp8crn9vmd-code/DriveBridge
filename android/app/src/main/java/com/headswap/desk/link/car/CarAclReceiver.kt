package com.headswap.desk.link.car

import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import com.headswap.desk.AppLog
import com.headswap.desk.BridgeService
import com.headswap.desk.BuildConfig
import com.headswap.desk.link.diag.WLog

/**
 * Automatic startup trigger: ACL_CONNECTED/DISCONNECTED for the selected car ([CarProfile]) start and stop Wi-Fi waiting.
 * Disabled in the manifest (enabled=false), enabled by [CarProfile.enableTrigger] when a car is selected. Ignore unrelated devices.
 * Android 12+ does not deliver these broadcasts without BLUETOOTH_CONNECT.
 */
class CarAclReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action != BluetoothDevice.ACTION_ACL_CONNECTED && action != BluetoothDevice.ACTION_ACL_DISCONNECTED) return
        if (!BuildConfig.WIRELESS_BETA || !WirelessPrefs(context).enabled) return
        val mac = CarProfile(context).btMac ?: return
        AppLog.init(context)      // broadcast may start the process before activity or service
        val addr = try { device(intent)?.address } catch (_: SecurityException) { return }
        if (!CarMac.same(addr, mac)) {
            if (ignoreLog.tryAcquire()) WLog.ev(WLog.TRIGGER, "ignore", "action" to action.substringAfterLast('.'))
            return
        }
        if (action == BluetoothDevice.ACTION_ACL_CONNECTED) {
            if (WirelessCarLife.unavailableReason(context) != null) return
            WLog.ev(WLog.TRIGGER, "acl-connected", "dev" to WLog.maskMac(addr))
            try {
                context.startForegroundService(Intent(context, BridgeService::class.java).setAction(BridgeService.ACTION_WIFI_B_AUTO))
            } catch (e: Exception) {      // ForegroundServiceStartNotAllowedException etc.: background startup is prohibited without an exemption
                AppLog.e("ACL: service start", e)
                WLog.ev(WLog.TRIGGER, "fgs-fail", "err" to e.javaClass.simpleName)
            }
        } else {
            WLog.ev(WLog.TRIGGER, "acl-disconnected", "dev" to WLog.maskMac(addr))
            // no service to stop; no need to call startService from the background
            if (!BridgeService.alive) return
            try {
                context.startService(Intent(context, BridgeService::class.java).setAction(BridgeService.ACTION_WIFI_B_AUTO_OFF))
            } catch (e: Exception) {
                AppLog.e("ACL: service stop", e)
                WLog.ev(WLog.TRIGGER, "fgs-fail", "err" to e.javaClass.simpleName, "action" to "off")
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun device(intent: Intent): BluetoothDevice? =
        if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        else intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)

    private companion object {
        /** Many unrelated devices may be connected (headphones, watches): log at most once per minute. */
        val ignoreLog = MinInterval(60_000L) { SystemClock.elapsedRealtime() }
    }
}
