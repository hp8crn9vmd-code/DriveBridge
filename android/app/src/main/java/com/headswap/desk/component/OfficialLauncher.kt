package com.headswap.desk.component

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri

/** Product identity only; the existing user-approved signer pin still authorizes the session. */
internal object OfficialLauncher {
    const val PACKAGE = "com.drivebridge.launcher"
    const val ACTIVITY = "com.drivebridge.launcher.LauncherActivity"
    const val MODE = "drivebridge-launcher"
    const val TITLE = "DriveBridge Launcher"
    const val RELEASES = "https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/releases"

    fun matches(pkg: String, activity: String, mode: String?, dashboard: Boolean, chrome: Boolean): Boolean =
        pkg == PACKAGE && activity == ACTIVITY && mode == MODE && dashboard && chrome

    fun matches(entry: DesktopComponentEntry): Boolean =
        matches(entry.packageName, entry.componentName.className, entry.modeId, entry.dashboard, entry.profileChrome)

    fun openReleases(activity: Activity) {
        runCatching {
            activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(RELEASES)).addCategory(Intent.CATEGORY_BROWSABLE))
        }.onFailure {
            AlertDialog.Builder(activity).setTitle(TITLE).setMessage("Open the official release page: $RELEASES")
                .setPositiveButton("OK", null).show()
        }
    }
}
