package com.headswap.desk.ui

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import android.view.View
import android.view.ViewGroup
import android.widget.ScrollView
import com.headswap.desk.MainActivity

/** Screen inside MainActivity: its View, refresh every 500 ms while visible, and Back handling. */
abstract class Screen(val host: MainActivity) {
    val ctx: Context get() = host
    abstract val view: View

    /** Screen became visible, including after returning from system settings. */
    open fun onShow() {}

    open fun onHide() {}

    /** Every 500 ms while the screen is visible. */
    open fun tick() {}

    /** True means Back was handled by the screen. */
    open fun onBack(): Boolean = false

    open fun onPermissionResult() {}

    /** Result returned from external activity/dialog (car selection through CDM). */
    open fun onActivityResultDone() {}

    /** Debugging (adb --ei scroll_y N): scroll the screen to capture the lower portion. */
    fun scrollTo(y: Int) {
        fun find(v: View): ScrollView? {
            if (v is ScrollView) return v
            if (v is ViewGroup) for (i in 0 until v.childCount) find(v.getChildAt(i))?.let { return it }
            return null
        }
        find(view)?.let { sv -> sv.post { sv.scrollTo(0, y) } }
    }
}

val Context.isNight: Boolean
    get() = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

/** UI preferences: onboarding completion and manual confirmation of steps that cannot be detected. */
class UiPrefs(ctx: Context) {
    private val sp: SharedPreferences = ctx.getSharedPreferences("ui", Context.MODE_PRIVATE)

    var onboardingDone: Boolean
        get() = sp.getBoolean("onboardingDone", false)
        set(v) = sp.edit().putBoolean("onboardingDone", v).apply()

    /** Accessibility removed dialog (2.6.0) already shown or unnecessary (new user completed onboarding). */
    var a11yNoticeShown: Boolean
        get() = sp.getBoolean("a11yNoticeShown", false)
        set(v) = sp.edit().putBoolean("a11yNoticeShown", v).apply()

    /** Interface theme: system / light / medium / dark (see AppTheme). */
    var theme: String
        get() = sp.getString("theme", "system") ?: "system"
        set(v) = sp.edit().putString("theme", v).apply()

    fun isManualDone(id: String): Boolean = sp.getBoolean("manual_$id", false)

    fun setManualDone(id: String, v: Boolean) = sp.edit().putBoolean("manual_$id", v).apply()
}
