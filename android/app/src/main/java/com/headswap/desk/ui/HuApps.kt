package com.headswap.desk.ui

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import com.headswap.desk.AppLog
import com.headswap.desk.R

/**
 * Third-party applications displayed by Android Auto on the developer head unit (Headswap identifies as Desktop Head Unit,
 * with Unknown sources enabled in AA). Detect installed apps automatically (HuApps.detect); the catalog contains recommendations only
 * with release links. Nothing is downloaded or installed automatically.
 * Catalog package must also be in manifest `<queries>` or it is invisible on API 30+ (other apps are found through `<intent>` there).
 */
class HuApp(
    val name: String,
    val pkg: String,
    val url: String,
    val descRes: Int,
    /** Requirement string (Android 15+ required) or null. */
    val reqRes: Int? = null,
    /** Minimum phone SDK_INT; 0 means no restriction. */
    val minSdk: Int = 0,
)

/** Application status: whether installed and compatible with this phone. */
data class HuAppStatus(val installed: Boolean, val unsupported: Boolean)

/** Candidate from PackageManager queries: package, system status and installer (null for adb, browser or package installer). */
data class AppCandidate(val pkg: String, val isSystem: Boolean, val installer: String?)

/** Selection result: packages for Installed on phone (discovery order) and catalog entries for Recommended. */
class AppsSelection(val installed: List<String>, val recommended: List<HuApp>)

object HuApps {
    /** Android Auto already displays Play apps, so exclude them. */
    const val PLAY_INSTALLER = "com.android.vending"

    private const val CATEGORY_PROJECTION = "com.google.android.gms.car.category.CATEGORY_PROJECTION"
    private const val CATEGORY_CAR_LAUNCHER = "android.intent.category.CAR_LAUNCHER"

    val CATALOG: List<HuApp> = listOf(
        HuApp(
            "Fermata Auto", "me.aap.fermata.auto.dear.google.why",
            "https://github.com/AndreyPavlenko/Fermata/releases", R.string.apps_fermata_desc,
        ),
        HuApp(
            "ParkedTube", "dev.codex.aaparkedyoutube",
            "https://github.com/gadmin2151/ParkedTube/releases", R.string.apps_parkedtube_desc,
            R.string.apps_aabrowser_req, minSdk = 35,
        ),
        HuApp(
            "AABrowser", "com.kododake.aabrowser",
            "https://github.com/kododake/AABrowser/releases", R.string.apps_aabrowser_desc,
            R.string.apps_aabrowser_req, minSdk = 35,
        ),
    )

    /** Pure status logic: installation checks and SDK_INT are supplied externally (fakes in tests). */
    fun status(app: HuApp, isInstalled: (String) -> Boolean, sdkInt: Int): HuAppStatus =
        HuAppStatus(isInstalled(app.pkg), sdkInt < app.minSdk)

    /**
     * Pure selection logic without Android. Installed includes candidates other than this app, system apps and Play apps;
     * also include installed catalog apps even if queries missed them. Recommended includes missing catalog apps.
     */
    fun select(
        candidates: List<AppCandidate>,
        selfPkg: String,
        catalog: List<HuApp>,
        isInstalled: (String) -> Boolean,
    ): AppsSelection {
        val installed = LinkedHashSet<String>()
        for (c in candidates) {
            if (c.pkg == selfPkg || c.isSystem || c.installer == PLAY_INSTALLER) continue
            installed.add(c.pkg)
        }
        for (app in catalog) if (isInstalled(app.pkg)) installed.add(app.pkg)
        return AppsSelection(installed.toList(), catalog.filter { it.pkg !in installed })
    }

    /** Find AA apps on phone: player services (CATEGORY_PROJECTION) and full-screen activities (CAR_LAUNCHER). */
    fun detect(ctx: Context): AppsSelection =
        select(scan(ctx.packageManager), ctx.packageName, CATALOG) { isInstalled(ctx, it) }

    private fun scan(pm: PackageManager): List<AppCandidate> {
        val projection = Intent(Intent.ACTION_MAIN).addCategory(CATEGORY_PROJECTION)
        val carLauncher = Intent(Intent.ACTION_MAIN).addCategory(CATEGORY_CAR_LAUNCHER)
        val infos = ArrayList<ApplicationInfo>()
        try {
            val services = if (Build.VERSION.SDK_INT >= 33) {
                pm.queryIntentServices(projection, PackageManager.ResolveInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION") pm.queryIntentServices(projection, 0)
            }
            services.mapNotNullTo(infos) { it.serviceInfo?.applicationInfo }
            val activities = if (Build.VERSION.SDK_INT >= 33) {
                pm.queryIntentActivities(carLauncher, PackageManager.ResolveInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION") pm.queryIntentActivities(carLauncher, 0)
            }
            activities.mapNotNullTo(infos) { it.activityInfo?.applicationInfo }
        } catch (e: Exception) {
            AppLog.e("AA application search failed: ${e.message}")
        }
        return infos.distinctBy { it.packageName }.map {
            val system = it.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
            AppCandidate(it.packageName, system, installerOf(pm, it.packageName))
        }
    }

    private fun installerOf(pm: PackageManager, pkg: String): String? = try {
        if (Build.VERSION.SDK_INT >= 30) {
            pm.getInstallSourceInfo(pkg).installingPackageName
        } else {
            @Suppress("DEPRECATION") pm.getInstallerPackageName(pkg)
        }
    } catch (_: Exception) {
        null
    }

    fun isInstalled(ctx: Context, pkg: String): Boolean = try {
        ctx.packageManager.getPackageInfo(pkg, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    fun status(ctx: Context, app: HuApp): HuAppStatus = status(app, { isInstalled(ctx, it) }, Build.VERSION.SDK_INT)

    /** Launch Intent or null: app may have no launcher icon (then hide Open button). */
    fun launchIntent(ctx: Context, pkg: String): Intent? =
        ctx.packageManager.getLaunchIntentForPackage(pkg)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun download(ctx: Context, app: HuApp) {
        try {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(app.url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            AppLog.e("${app.name}: browser did not open: ${e.message}")
        }
    }

    fun open(ctx: Context, pkg: String) {
        try {
            launchIntent(ctx, pkg)?.let { ctx.startActivity(it) }
        } catch (e: Exception) {
            AppLog.e("$pkg: failed to launch: ${e.message}")
        }
    }
}
