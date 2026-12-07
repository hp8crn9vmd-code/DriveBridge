package com.headswap.desk

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList

/** English-only application locale. Keep the public API and preference keys for existing callers. */
object AppLocale {
    const val SYSTEM = "system"
    private const val ENGLISH = "en"
    val TAGS = listOf(ENGLISH)

    private const val PREFS = "app_locale"
    private const val KEY = "tag"

    /** Existing saved language choices no longer affect the interface. */
    @Suppress("UNUSED_PARAMETER")
    fun get(ctx: Context): String = ENGLISH

    /** Only English is supported, including when a legacy caller supplies another tag. */
    @Suppress("UNUSED_PARAMETER")
    fun set(ctx: Context, tag: String) {
        if (Build.VERSION.SDK_INT >= 33) {
            ctx.getSystemService(LocaleManager::class.java).applicationLocales =
                LocaleList.forLanguageTags(ENGLISH)
        }
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, ENGLISH).apply()
    }

    val needsRecreate: Boolean get() = Build.VERSION.SDK_INT < 33

    /** Use English resources and formatting without changing the phone's system language. */
    fun wrap(base: Context): Context {
        val cfg = Configuration(base.resources.configuration)
        cfg.setLocales(LocaleList.forLanguageTags(ENGLISH))
        return base.createConfigurationContext(cfg)
    }
}
