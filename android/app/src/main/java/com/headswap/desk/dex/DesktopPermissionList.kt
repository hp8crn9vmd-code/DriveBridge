package com.headswap.desk.dex

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.PermissionInfo
import android.net.Uri
import android.provider.Settings
import android.widget.LinearLayout
import com.headswap.desk.cluster.ClusterNavigationListener
import com.headswap.desk.update.*

/** The wizard and Settings show the same grantable capabilities. Never request another package's grants. */
internal class DesktopPermissionList(private val activity: Activity, private val ui: DesktopSetupViews) {
    private val pm get() = activity.packageManager
    private fun pkgUri(pkg: String) = Uri.fromParts("package", pkg, null)
    private fun details(pkg: String) = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri(pkg))
    private fun settings(vararg intents: Intent) {
        for (intent in intents) {
            try { activity.startActivity(intent); return } catch (_: android.content.ActivityNotFoundException) { }
            catch (_: SecurityException) { }
        }
        AlertDialog.Builder(activity).setMessage("On this phone, open the relevant item manually in Android settings.")
            .setPositiveButton("OK", null).show()
    }
    private fun row(parent: LinearLayout, name: String, granted: Boolean?, reason: String, action: () -> Unit) {
        ui.permission(parent, name, action).update(granted, reason)
    }
    private fun runtime(parent: LinearLayout, pkg: String) {
        @Suppress("DEPRECATION")
        val info = pm.getPackageInfo(pkg, PackageManager.GET_PERMISSIONS)
        val mine = pkg == activity.packageName
        info.requestedPermissions.orEmpty().distinct().forEach { permission ->
            @Suppress("DEPRECATION")
            val declared = try { pm.getPermissionInfo(permission, 0) } catch (_: PackageManager.NameNotFoundException) { return@forEach }
            if (declared.protection != PermissionInfo.PROTECTION_DANGEROUS ||
                (mine && permission == Manifest.permission.POST_NOTIFICATIONS)) return@forEach
            val granted = pm.checkPermission(permission, pkg) == PackageManager.PERMISSION_GRANTED
            val label = labels[permission] ?: declared.loadLabel(pm).toString()
            row(parent, label, granted, when {
                mine && permission == "android.permission.ACCESS_LOCAL_NETWORK" -> "Discover the phone and connect to devices on the local network."
                mine -> "For wireless connection to a compatible head unit."
                else -> if (granted) "Granted to DriveDeck." else "Not granted. Configure it in DriveDeck permissions."
            }) {
                if (!mine) DriveDeckPermissions.openAppSettings(activity)
                else if (granted) settings(details(pkg))
                else activity.requestPermissions(arrayOf(permission), REQUEST)
            }
        }
    }
    fun headswap(parent: LinearLayout) {
        val pkg = activity.packageName
        val debug = Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
        val usb = DesktopUsbDebugging.state(activity)
        row(parent, "USB debugging", when (usb) {
            DesktopUsbDebuggingPolicy.State.ENABLED -> true
            DesktopUsbDebuggingPolicy.State.DISABLED -> false
            else -> null
        }, "For computer activation and recovery of the independent display over USB on Android 17.") { settings(debug, Intent(Settings.ACTION_SETTINGS)) }
        val wifi = runCatching { Settings.Global.getString(activity.contentResolver, "adb_wifi_enabled") }.getOrNull()
        row(parent, "Wireless debugging (Wi-Fi)", when (wifi) { "1" -> true; "0" -> false; else -> null },
            "For activation from the phone using a pairing code. Wi-Fi is not required for USB desktop projection.") { settings(debug, Intent(Settings.ACTION_SETTINGS)) }
        val blocked = PhonePairingService.notificationBlock(activity, needsCode = true)
        row(parent, "DriveBridge notifications", blocked == null, when (blocked) {
            PairingNotificationBlock.CODE_CHANNEL -> "Enable the pairing code entry channel."
            PairingNotificationBlock.PROGRESS_CHANNEL -> "Enable the DriveBridge activation channel."
            else -> "Activation status and code entry directly in the notification."
        }) {
            if (activity.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
                activity.requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST)
            else settings(PhonePairingService.notificationSettings(activity, blocked ?: PairingNotificationBlock.APP), details(pkg))
        }
        val component = ComponentName(activity, ClusterNavigationListener::class.java)
        row(parent, "DriveBridge notification access",
            activity.getSystemService(NotificationManager::class.java).isNotificationListenerAccessGranted(component),
            "For navigation guidance on the instrument cluster and HUD.") {
            settings(Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, component.flattenToString()), Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        row(parent, "Display over other apps", Settings.canDrawOverlays(activity),
            "For the head unit notification shade. The shade is disabled; this permission is optional.") {
            settings(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, pkgUri(pkg)), details(pkg))
        }
        val battery = DesktopOnboardingActivity.batteryExempt(activity)
        row(parent, "Unrestricted battery usage", battery, "Helps maintain the head unit connection in the background.") {
            if (battery) settings(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS), details(pkg))
            else DesktopOnboardingActivity.requestBatteryExemption(activity)
        }
        row(parent, "Component installation", pm.canRequestPackageInstalls(), "Required only to install APKs from the component catalog.") {
            settings(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, pkgUri(pkg)), details(pkg))
        }
        runtime(parent, pkg)
    }
    fun drivedeck(parent: LinearLayout) {
        val state = DriveDeckPermissions.snapshot(activity)
        if (state.availability != DriveDeckPermissions.Availability.READY) {
            ui.text(parent, state.description)
            ui.button(parent, "Install components") { activity.startActivity(Intent(activity, ComponentUpdatesActivity::class.java)) }
            return
        }
        row(parent, "DriveDeck music data access", state.musicAccess,
            "For track title and artwork. Android grants DriveDeck notification access.") { DriveDeckPermissions.openMusicAccess(activity) }
        try { runtime(parent, DriveDeckPermissionPolicy.PACKAGE) }
        catch (_: PackageManager.NameNotFoundException) { ui.text(parent, "Component removed.") }
    }
    companion object {
        const val REQUEST = 1307
        private val labels = mapOf(
            Manifest.permission.ACCESS_COARSE_LOCATION to "Approximate location",
            Manifest.permission.ACCESS_FINE_LOCATION to "Precise location",
            Manifest.permission.READ_CONTACTS to "Contacts",
            Manifest.permission.READ_PHONE_STATE to "Phone state",
            Manifest.permission.BLUETOOTH_CONNECT to "Connect Bluetooth devices",
            Manifest.permission.BLUETOOTH_SCAN to "Discover Bluetooth devices",
            Manifest.permission.NEARBY_WIFI_DEVICES to "Nearby Wi-Fi devices",
            Manifest.permission.POST_NOTIFICATIONS to "Show DriveDeck notifications",
            "android.permission.ACCESS_LOCAL_NETWORK" to "Local network access",
        )
    }
}
