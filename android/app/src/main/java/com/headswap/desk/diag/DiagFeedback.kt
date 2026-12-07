package com.headswap.desk.diag

import android.content.Context
import com.headswap.desk.AppLog

/**
 * Helped / Did not help feedback below diagnostic advice. Stored on the phone (cause ID -> helped|not_helped|time in ms)
 * and written to the application log so the developer can see which advice works in a submitted log.
 */
object DiagFeedback {
    private const val PREFS = "diag_feedback"

    fun record(ctx: Context, id: String, helped: Boolean) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(id, "${if (helped) "helped" else "not_helped"}|${System.currentTimeMillis()}")
            .apply()
        val ver = try {
            ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName
        } catch (_: Exception) {
            "?"
        }
        AppLog.i("DIAG feedback: $id = ${if (helped) "helped" else "not helped"} (version $ver)")
    }
}
