package com.headswap.desk.dex

import android.app.Activity
import android.app.AlertDialog
import android.widget.CheckBox
import com.headswap.desk.component.DesktopComponentEntry
import com.headswap.desk.component.DesktopComponents
import com.headswap.desk.component.OfficialLauncher

/** Profile names belong to the phone UI. Independent profiles run on the Android Desktop engine. */
internal object DesktopProfilePicker {
    fun name(entry: DesktopComponentEntry) = when {
        OfficialLauncher.matches(entry) -> OfficialLauncher.TITLE
        entry.modeId != "carbridge" -> entry.label
        entry.packageName == "com.example.headswap.panel.carbridgepreview" ->
            if (entry.dashboard) "CarBridge · HeadSwap panel" else "CarBridge · SDK test"
        else -> "CarBridge"
    }

    fun show(activity: Activity, currentMode: Int, unlocked: () -> Boolean, apply: (Int, DesktopComponentEntry?, Boolean) -> Unit) {
        val installed = DesktopComponents.list(activity)
        val selected = DesktopComponents.selected(activity).takeIf { currentMode == DesktopModePolicy.ANDROID_DESKTOP }
        val carBridge = installed.filter { it.modeId == "carbridge" }
        val labels = mutableListOf<String>()
        val actions = mutableListOf<() -> Unit>()
        var checked = -1

        fun row(label: String, active: Boolean, action: () -> Unit) {
            if (active) checked = labels.size
            labels += label
            actions += action
        }
        fun builtin(label: String, mode: Int) =
            row(label, selected == null && currentMode == mode) { if (unlocked()) apply(mode, null, false) }
        fun choose(entry: DesktopComponentEntry) {
            if (!unlocked()) return
            if (entry == selected && !entry.dashboard) return
            val media = if (entry.dashboard) CheckBox(activity).apply {
                text = "Allow access to the current track and artwork, and playback control"
                isChecked = DesktopComponents.mediaAllowed(activity, entry)
            } else null
            val dialog = AlertDialog.Builder(activity).setTitle("Use profile ${name(entry)}?")
                .setMessage("Application: ${entry.appLabel}\nPackage: ${entry.packageName}\nActivity: ${entry.componentName.className}\nVersion: ${entry.versionName} (${entry.versionCode})\nCertificate SHA-256:\n${entry.signerSha256.sorted().joinToString("\n")}\n\nThe profile can display its interface and request opening regular applications in the head unit window.")
                .setPositiveButton("Use") { _, _ -> if (unlocked()) apply(DesktopModePolicy.ANDROID_DESKTOP, entry, media?.isChecked == true) }
                .setNegativeButton("Cancel", null)
            if (media != null) dialog.setView(media)
            dialog.show()
        }
        val launcher = installed.singleOrNull { OfficialLauncher.matches(it) }
        row(if (launcher == null) "DriveBridge Launcher · not installed" else "DriveBridge Launcher · recommended",
            launcher != null && selected?.componentName == launcher.componentName) {
            if (launcher != null) choose(launcher)
            else AlertDialog.Builder(activity).setTitle(OfficialLauncher.TITLE)
                .setMessage("The independent DriveBridge car desktop. Install a signed release from its official repository, then return to this profile list. No DriveDeck installation is required.")
                .setPositiveButton("Official releases") { _, _ -> OfficialLauncher.openReleases(activity) }
                .setNegativeButton("Cancel", null).show()
        }
        builtin("Android Desktop", DesktopModePolicy.ANDROID_DESKTOP)
        val carBridgeTitle = when (carBridge.size) {
            0 -> "CarBridge · not installed"
            1 -> name(carBridge.single())
            else -> "CarBridge"
        }
        row(carBridgeTitle, selected?.modeId == "carbridge") {
            when (carBridge.size) {
                0 -> AlertDialog.Builder(activity).setTitle("CarBridge profile")
                    .setMessage("This profile requires a compatible panel APK from the CarBridge author. The standalone CarBridge Offline v0.43 application does not declare the HeadSwap panel interface.")
                    .setPositiveButton("OK", null).show()
                1 -> choose(carBridge.single())
                else -> AlertDialog.Builder(activity).setTitle("CarBridge profile · select component")
                    .setItems(carBridge.map { "${it.appLabel}\n${it.componentName.flattenToShortString()}" }.toTypedArray()) { _, index -> choose(carBridge[index]) }
                    .setNegativeButton("Cancel", null).show()
            }
        }
        builtin("DriveDeck · legacy", DesktopModePolicy.DRIVEDECK)
        if (SamsungDexCapability.isAvailable(activity)) builtin("Samsung DeX · Shizuku", DesktopModePolicy.SAMSUNG_DEX)
        for (entry in installed.filterNot { it.modeId == "carbridge" || OfficialLauncher.matches(it) }) {
            row("${name(entry)} · ${entry.packageName}", selected?.componentName == entry.componentName) { choose(entry) }
        }
        AlertDialog.Builder(activity).setTitle("Desktop profile")
            .setSingleChoiceItems(labels.toTypedArray(), checked) { dialog, index ->
                dialog.dismiss()
                if (unlocked()) actions[index]()
            }.setNegativeButton("Cancel", null).show()
    }
}
