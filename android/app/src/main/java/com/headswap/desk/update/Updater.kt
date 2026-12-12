package com.headswap.desk.update

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.headswap.desk.AppLocale
import com.headswap.desk.AppLog
import com.headswap.desk.BuildConfig
import com.headswap.desk.R
import com.headswap.desk.ui.UiText

class UpdatePrefs(ctx: Context) {
    // Never migrate the old "update" store: its versions, URLs and dismissals belong to upstream AA.
    private val sp = ctx.getSharedPreferences("drivebridge_updates", Context.MODE_PRIVATE)

    var enabled: Boolean
        get() = sp.getBoolean("enabled", true)
        set(v) = sp.edit().putBoolean("enabled", v).apply()
    var lastCheck: Long
        get() = sp.getLong("lastCheck", 0)
        set(v) = sp.edit().putLong("lastCheck", v).apply()
    var dismissed: String
        get() = sp.getString("dismissed", "") ?: ""
        set(v) = sp.edit().putString("dismissed", v).apply()

    fun save(r: UpdateLogic.Release?) = sp.edit().putString("tag", r?.tag).putString("apkName", r?.apkName).apply()
    fun release(): UpdateLogic.Release? {
        val saved = sp.all
        return UpdateLogic.Release.fromTag(saved["tag"] as? String, saved["apkName"] as? String)
    }
}

object Updater {
    enum class Step { IDLE, CHECKING }
    @Volatile var step = Step.IDLE
        private set
    @Volatile var error: UiText? = null
        private set

    private val main by lazy { Handler(Looper.getMainLooper()) }

    fun available(ctx: Context): UpdateLogic.Release? =
        UpdatePrefs(ctx).release()?.takeIf { UpdateLogic.isNewer(it.version, BuildConfig.VERSION_NAME) }

    fun banner(ctx: Context): UpdateLogic.Release? {
        val p = UpdatePrefs(ctx)
        return if (p.enabled) available(ctx)?.takeIf { it.version != p.dismissed } else null
    }

    fun dismiss(ctx: Context, version: String) { UpdatePrefs(ctx).dismissed = version }

    fun maybeCheck(ctx: Context) {
        val p = UpdatePrefs(ctx)
        if (UpdateLogic.shouldCheck(p.enabled, p.lastCheck, System.currentTimeMillis())) check(ctx, manual = false)
    }

    fun check(ctx: Context, manual: Boolean) {
        synchronized(this) {
            if (step != Step.IDLE) return
            step = Step.CHECKING
            error = null
        }
        val app = ctx.applicationContext
        val p = UpdatePrefs(app)
        if (manual) toast(app, UiText.res(R.string.upd_status_checking))
        Thread({
            try {
                val rel = latest()
                p.save(rel)
                p.lastCheck = System.currentTimeMillis()
                AppLog.i("DriveBridge updates: ${rel?.tag ?: "no compatible release"}, installed ${BuildConfig.VERSION_NAME}")
                if (manual) main.post {
                    if (rel == null) toast(app, UiText.res(R.string.upd_err_no_release))
                    else if (!UpdateLogic.isNewer(rel.version, BuildConfig.VERSION_NAME)) toast(app, UiText.res(R.string.upd_status_latest))
                    else if (ctx is Activity && !ctx.isFinishing && !ctx.isDestroyed) start(ctx)
                }
            } catch (e: Exception) {
                AppLog.e("DriveBridge updates: check failed", e)
                p.lastCheck = System.currentTimeMillis() - UpdateLogic.CHECK_INTERVAL_MS + UpdateLogic.RETRY_MS
                val text = UiText.res(R.string.upd_err_check, UiText.raw(e.message ?: e.javaClass.simpleName))
                error = text
                if (manual) toast(app, text)
            } finally {
                step = Step.IDLE
            }
        }, "desktop-update-check").start()
    }

    private fun latest(): UpdateLogic.Release? {
        // Follow the fixed repository host; UpdateLogic rejects prereleases.
        var best: UpdateLogic.Release? = null
        ReleaseFeed.pages { best = UpdateLogic.newestInPage(it, best) }
        return best
    }

    /**
     * DB-P12: download the exact release APK, check it against the release's SHA256SUMS.txt and the
     * installed app's package, version and signer, then hand it to Android's installer, which still asks
     * the user. "View release" opens the release page instead.
     */
    fun start(act: Activity) {
        val rel = available(act) ?: return
        AlertDialog.Builder(act)
            .setTitle(act.getString(R.string.upd_status_available, rel.version))
            .setMessage(act.getString(R.string.upd_verify_message, rel.apkName))
            .setPositiveButton(R.string.upd_verify_install) { _, _ -> verifyAndInstall(act, rel) }
            .setNeutralButton(R.string.upd_view_release) { _, _ ->
                try {
                    act.startActivity(Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://github.com/${UpdateLogic.REPO}/releases/tag/${rel.tag}")).addCategory(Intent.CATEGORY_BROWSABLE))
                } catch (e: android.content.ActivityNotFoundException) {
                    toast(act, UiText.res(R.string.upd_no_browser))
                }
            }
            .setNegativeButton(R.string.act_cancel, null)
            .show()
    }

    private fun verifyAndInstall(act: Activity, rel: UpdateLogic.Release) {
        val app = act.applicationContext
        toast(app, UiText.res(R.string.upd_verifying))
        Thread({
            try {
                val apk = SelfUpdate.prepare(app, rel)
                AppLog.i("DriveBridge updates: ${rel.tag} verified (checksum, package, version, signer)")
                main.post {
                    if (act.isFinishing || act.isDestroyed) return@post
                    try { act.startActivity(ComponentPackages.installerIntent(act, apk)) }
                    catch (e: Exception) { toast(app, UiText.res(R.string.upd_err_verify, UiText.raw(e.message ?: e.javaClass.simpleName))) }
                }
            } catch (e: Exception) {
                AppLog.e("DriveBridge updates: verification failed", e)
                toast(app, UiText.res(R.string.upd_err_verify, UiText.raw(e.message ?: e.javaClass.simpleName)))
            }
        }, "desktop-update-verify").start()
    }

    private fun toast(ctx: Context, text: UiText) {
        main.post { Toast.makeText(ctx, text.get(AppLocale.wrap(ctx)), Toast.LENGTH_SHORT).show() }
    }
}
