package com.headswap.desk.qa

import android.app.Activity
import android.app.ActivityManager
import android.app.Instrumentation
import android.app.UiAutomation
import android.app.ActivityOptions
import android.content.ComponentName
import android.content.Intent
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import com.headswap.desk.dex.DelegatedDesktopAccess
import com.headswap.desk.dex.FrameworkTaskIdentityReader
import com.headswap.desk.dex.ShellPanelClient
import com.headswap.desk.dex.ShellDisplayIme
import com.headswap.desk.desktop.AppProfiles
import com.headswap.desk.desktop.DashboardPlacement

/**
 * DB-P03 step 4 (B03 on an emulator): switch one desktop child display among five installed
 * launcher apps, twice, while a second child display keeps a steady app (navigation stand-in)
 * and a media session plays on the phone. After every switch the media session must still be
 * playing with no pause delivered, and the steady app must keep the same task on its display.
 *
 * Calls cannot be placed on the emulator; call continuity is reported as unavailable.
 * Placement times are emulator observations (task on the owned display). First-frame times count
 * the first frame on the switch display after placement was observed, as the pane does.
 *
 * Two start paths:
 * - shell: the service's explicit child launch; a return may repeat once, counted.
 * - dashboard: the start a dashboard pane makes for a task-reusing app (tracked launch, then an
 *   activity start from the host onto the child display), waited for with the production
 *   [DashboardPlacement] decisions, its single repeat and its 12 s deadline. The pane's own view
 *   plumbing is not involved.
 */
internal object SwitchingContinuityProbe {
    private const val SWITCH_APPS = 5
    private const val CYCLES = 2
    private const val PLACE_TIMEOUT_MS = 20_000L

    private data class App(val packageName: String, val className: String)

    private const val DASHBOARD_DEADLINE_MS = 12_000L
    private const val FRAME_WAIT_MS = 3_000L

    @JvmStatic @JvmOverloads fun run(test: Instrumentation, panelToken: String?, dashboard: Boolean = false) {
        val result = Bundle()
        var ui: UiAutomation? = null
        var scene: VdmFunctionalProbe.Scene? = null
        var player: MediaController? = null
        try {
            check(Build.HARDWARE in listOf("ranchu", "goldfish"))
            val automation = test.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES).also { ui = it }
            automation.adoptShellPermissionIdentity(DelegatedDesktopAccess.ADD_TRUSTED_DISPLAY,
                DelegatedDesktopAccess.ADD_ALWAYS_UNLOCKED_DISPLAY, DelegatedDesktopAccess.INJECT_EVENTS,
                DelegatedDesktopAccess.REAL_GET_TASKS, DelegatedDesktopAccess.MEDIA_CONTENT_CONTROL,
                "android.permission.DUMP", "android.permission.WAKE_LOCK", ShellDisplayIme.PERMISSION)
            // The emulator's display-owner check uses the authenticated, read-only shell helper.
            ShellPanelClient.connect(requireNotNull(panelToken) { "panel_token required" })
            check(ShellPanelClient.isConnected)
            val context = test.targetContext
            val fixture = test.context.packageName
            val sessions = context.getSystemService(MediaSessionManager::class.java)
            check(sessions.getActiveSessions(null).none { it.playbackState?.state == PlaybackState.STATE_PLAYING }) {
                "Another player is already active"
            }
            val launch = shell(automation, "am start -W -n $fixture/com.headswap.desk.qa.SilentPlayerActivity --el durationMs 600000")
            check("Status: ok" in launch) { "Media fixture did not start" }
            await(8_000, "Media fixture not playing") {
                player = sessions.getActiveSessions(null).singleOrNull {
                    it.packageName == fixture && it.playbackState?.state == PlaybackState.STATE_PLAYING
                }
                player != null
            }
            val media = checkNotNull(player)
            fun mediaContinues() = media.playbackState?.state == PlaybackState.STATE_PLAYING &&
                media.extras?.getInt("pauses") == 0

            val active = VdmFunctionalProbe.Scene(test, automation).also { scene = it }
            active.start(threeChildren = true)
            val (steadyToken, steadyDisplay) = active.child(640, 720)
            val (switchToken, switchDisplay) = active.child(640, 720)
            check(steadyDisplay != switchDisplay)
            val switchFrames = active.frames.last()
            val coldFrames = ArrayList<Long>()
            val warmFrames = ArrayList<Long>()
            var noFrameAfterPlacement = 0
            var frameTarget: ArrayList<Long>? = null

            val candidates = launcherApps(context, setOf(context.packageName, fixture))
            result.putInt("candidateApps", candidates.size)
            var foreignTop = 0
            val profiles = AppProfiles.Registry()
            var startRejected = false
            val dialer = context.getSystemService(android.telecom.TelecomManager::class.java)?.defaultDialerPackage
            fun roleOf(pkg: String) = runCatching {
                AppProfiles.role(context.packageManager.getApplicationInfo(pkg, 0).category, pkg == dialer)
            }.getOrNull()
            val profiled = LinkedHashSet<String>()
            val retryNotes = ArrayList<String>()
            val repeatNotes = ArrayList<String>()
            val activities = context.getSystemService(ActivityManager::class.java)
            result.putString("startPath", if (dashboard) "dashboard" else "shell")
            fun dashboardStart(token: android.os.IBinder, display: Int, app: App) {
                // Same order as EmbeddedSessionRegistry.launchHostChild: track, check, start on the child display.
                active.remote.trackDesktopChildLaunch(token, app.packageName)
                val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                    .setComponent(ComponentName(app.packageName, app.className)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                check(activities.isActivityStartAllowedOnDisplay(context, display, intent)) { "Start not allowed on the child display" }
                context.startActivity(intent, ActivityOptions.makeBasic().setLaunchDisplayId(display).toBundle())
            }
            fun dashboardPlace(token: android.os.IBinder, display: Int, app: App): Long? {
                val start = SystemClock.elapsedRealtime()
                runCatching { dashboardStart(token, display, app) }.onFailure { startRejected = true; return null }
                var repeatable = true
                while (true) {
                    val now = SystemClock.elapsedRealtime()
                    val state = active.remote.childTaskState(token, app.packageName)
                    when (DashboardPlacement.decide(state, now, start + DASHBOARD_DEADLINE_MS, start, repeatable)) {
                        DashboardPlacement.Decision.CONFIRMED -> return now - start
                        DashboardPlacement.Decision.EXPIRED -> {
                            repeatNotes += "expired: " + diagnose(context, app.packageName, display, -1)
                            result.putString("dashboardRepeatCauses", repeatNotes.joinToString(" | "))
                            return null
                        }
                        DashboardPlacement.Decision.REPEAT -> {
                            repeatNotes += "repeat: " + diagnose(context, app.packageName, display, -1)
                            result.putString("dashboardRepeatCauses", repeatNotes.joinToString(" | "))
                            repeatable = false
                            runCatching { dashboardStart(token, display, app) }
                        }
                        DashboardPlacement.Decision.WAIT -> SystemClock.sleep(250)
                    }
                }
            }
            fun placeOnce(token: android.os.IBinder, display: Int, app: App): Long? {
                if (dashboard) return dashboardPlace(token, display, app)
                val start = SystemClock.elapsedRealtime()
                runCatching { active.remote.launchChildApp(token, app.packageName, app.className) }.onFailure { startRejected = true; return null }
                val until = start + PLACE_TIMEOUT_MS
                while (SystemClock.elapsedRealtime() < until) {
                    if (active.remote.childTaskState(token, app.packageName) == 2) return SystemClock.elapsedRealtime() - start
                    // An app may show another package's activity inside its own task (for example a
                    // settings page served by a system service). Its task in front still counts.
                    if (frontBase(context, display) == app.packageName) {
                        foreignTop++
                        return SystemClock.elapsedRealtime() - start
                    }
                    SystemClock.sleep(100)
                }
                return null
            }
            // DB-P03 per-app profile over real apps. Here "shown" means placed on the owned display:
            // this probe does not observe frames.
            fun place(token: android.os.IBinder, display: Int, app: App): Long? {
                profiled += app.packageName
                profiles.requested(app.packageName, roleOf(app.packageName))
                startRejected = false
                val requestedAt = SystemClock.elapsedRealtime()
                val ms = placeOnce(token, display, app)
                // Production pane semantics: the first frame after placement is observed, never an earlier one.
                val target = frameTarget
                if (ms != null && token === switchToken && target != null) {
                    val placedAt = SystemClock.elapsedRealtime()
                    var frameAt = 0L
                    while (SystemClock.elapsedRealtime() < placedAt + FRAME_WAIT_MS) {
                        frameAt = switchFrames.lastFrameAt
                        if (frameAt > placedAt) break
                        SystemClock.sleep(10)
                    }
                    if (frameAt > placedAt) target += frameAt - requestedAt else noFrameAfterPlacement++
                }
                profiles.record(app.packageName, when {
                    ms != null -> AppProfiles.Outcome.SHOWN
                    startRejected -> AppProfiles.Outcome.START_REJECTED
                    else -> AppProfiles.Outcome.PLACEMENT_TIMEOUT
                })
                return ms
            }
            val pool = ArrayDeque(candidates)
            var steady: App? = null
            while (steady == null && pool.isNotEmpty()) pool.removeFirst().let { if (place(steadyToken, steadyDisplay, it) != null) steady = it }
            val steadyApp = checkNotNull(steady) { "No installed app could be placed on the steady display" }
            val steadyTask = checkNotNull(taskOn(context, steadyApp.packageName, steadyDisplay)) { "Steady task not found" }
            check(mediaContinues()) { "Media stopped before switching" }

            frameTarget = coldFrames
            val switching = ArrayList<App>()
            val cold = ArrayList<Long>()
            var skipped = 0
            while (switching.size < SWITCH_APPS && pool.isNotEmpty()) {
                val app = pool.removeFirst()
                val ms = place(switchToken, switchDisplay, app)
                if (ms == null) { skipped++; continue }
                switching += app; cold += ms
                check(mediaContinues()) { "Media did not continue after a switch" }
                check(taskOn(context, steadyApp.packageName, steadyDisplay) == steadyTask) { "Steady app lost its task" }
            }
            result.putInt("switchAppsPlaced", switching.size)
            result.putString("switchOrder", "steady=${steadyApp.packageName} switch=" + switching.joinToString(",") { it.packageName })
            result.putInt("candidatesNotPlaced", skipped)
            check(switching.size == SWITCH_APPS) { "Only ${switching.size} apps could be placed" }
            frameTarget = warmFrames
            val warm = ArrayList<Long>()
            repeat(CYCLES - 1) {
                for (app in switching) {
                    val first = SystemClock.elapsedRealtime()
                    warm += place(switchToken, switchDisplay, app) ?: run {
                        check(!dashboard) { "Dashboard return did not reach the app within the pane deadline" }
                        // Another app can bring its own task forward at the same moment (seen with a
                        // sign-in page); one repeated request is allowed, counted and timed in full.
                        retryNotes += diagnose(context, app.packageName, switchDisplay, steadyDisplay)
                        checkNotNull(place(switchToken, switchDisplay, app)) { "Return to an already opened app failed twice" }
                        SystemClock.elapsedRealtime() - first
                    }
                    check(mediaContinues()) { "Media did not continue after a return switch" }
                    check(taskOn(context, steadyApp.packageName, steadyDisplay) == steadyTask) { "Steady app lost its task" }
                }
            }
            result.putInt("switches", cold.size + warm.size)
            result.putInt("placementsWithForeignTopActivity", foreignTop)
            result.putInt("returnRetries", retryNotes.size)
            if (dashboard) {
                result.putInt("dashboardRepeats", repeatNotes.count { it.startsWith("repeat") })
            }
            if (retryNotes.isNotEmpty()) result.putString("returnRetryCauses", retryNotes.joinToString(" | "))
            result.putString("appProfiles", profiled.joinToString(" | ") { pkg ->
                val p = checkNotNull(profiles.snapshot(pkg))
                "$pkg role=${p.role} compatibility=${p.compatibility} placed=${p.shown} timeouts=${p.placementTimeouts} " +
                    "rejected=${p.startRejected} recovered=${p.recovered}"
            })
            result.putString("firstOpenFirstFrameMs", stats(coldFrames))
            result.putString("returnFirstFrameMs", stats(warmFrames))
            result.putInt("noFrameWithin${FRAME_WAIT_MS}msAfterPlacement", noFrameAfterPlacement)
            result.putString("firstFrameScope", "request to the first frame on the switch display after placement was " +
                "observed; placement polling adds up to 250 ms; emulator swiftshader")
            result.putString("appProfileScope", "placement on the owned display counts as shown; no frames observed")
            result.putBoolean("mediaContinuedEverySwitch", true)
            result.putBoolean("steadyTaskKeptEverySwitch", true)
            result.putString("firstOpenPlacementMs", stats(cold))
            result.putString("returnPlacementMs", stats(warm))
            result.putString("callContinuity", "UNAVAILABLE_ON_EMULATOR")
            result.putString("groupIsolationScope", "Not certified by this local switching probe; dedicated isolation test unchanged")
            result.putString("scope", "API ${Build.VERSION.SDK_INT} emulator; installed system apps; task placement on owned " +
                "display and the first frame after it, not CarLife projection; media is a silent local session on the phone display")
        } catch (error: Throwable) {
            result.putString("error", android.util.Log.getStackTraceString(error))
        } finally {
            runCatching { player?.transportControls?.stop() }
            runCatching { scene?.close() }.onFailure { result.putString("cleanupError", it.toString()) }
            ShellPanelClient.close()
            ui?.dropShellPermissionIdentity()
        }
        test.finish(if (result.containsKey("error") || result.containsKey("cleanupError")) Activity.RESULT_CANCELED
            else Activity.RESULT_OK, result)
    }

    /** Exported, enabled launcher entries, one per package, in a stable order. */
    private fun launcherApps(context: android.content.Context, exclude: Set<String>): List<App> =
        context.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .mapNotNull { it.activityInfo }
            .filter { it.exported && it.enabled && it.applicationInfo.enabled && it.permission == null && it.packageName !in exclude }
            .map { App(it.packageName, it.name) }
            .distinctBy { it.packageName }
            .sortedBy { it.packageName }

    @Suppress("DEPRECATION")
    private fun taskOn(context: android.content.Context, pkg: String, display: Int): Int? =
        context.getSystemService(ActivityManager::class.java).getRunningTasks(100).filter {
            it.baseActivity?.packageName == pkg || it.topActivity?.packageName == pkg
        }.firstOrNull { FrameworkTaskIdentityReader.read(it)?.displayId == display }?.taskId

    @Suppress("DEPRECATION")
    private fun frontBase(context: android.content.Context, display: Int): String? =
        context.getSystemService(ActivityManager::class.java).getRunningTasks(100)
            .firstOrNull { FrameworkTaskIdentityReader.read(it)?.displayId == display }?.baseActivity?.packageName

    /** Emulator-only diagnostic: where the app's tasks are and what is in front of the switch display. */
    @Suppress("DEPRECATION")
    private fun diagnose(context: android.content.Context, pkg: String, switchDisplay: Int, steadyDisplay: Int): String {
        val tasks = context.getSystemService(ActivityManager::class.java).getRunningTasks(100)
        fun where(display: Int) = when (display) { switchDisplay -> "switch"; steadyDisplay -> "steady"; 0 -> "phone"; else -> "other" }
        val own = tasks.filter { it.baseActivity?.packageName == pkg || it.topActivity?.packageName == pkg }
            .map { where(FrameworkTaskIdentityReader.read(it)?.displayId ?: -1) }
        val front = tasks.firstOrNull { FrameworkTaskIdentityReader.read(it)?.displayId == switchDisplay }
        return "app=$pkg tasks=$own switchFrontBase=${front?.baseActivity?.packageName} switchFrontTop=${front?.topActivity?.packageName}"
    }

    /** Nearest-rank p50 and max, as in the telemetry schema; "n=0" when nothing was observed. */
    private fun stats(values: List<Long>): String {
        if (values.isEmpty()) return "n=0"
        val sorted = values.sorted()
        val p50 = sorted[(50 * sorted.size + 99) / 100 - 1]
        return "n=${sorted.size} p50=$p50 max=${sorted.last()}"
    }

    private fun shell(ui: UiAutomation, command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(ui.executeShellCommand(command)).use { it.readBytes().toString(Charsets.UTF_8) }

    private fun await(ms: Long, label: String, condition: () -> Boolean) {
        val until = SystemClock.elapsedRealtime() + ms
        while (!condition()) { check(SystemClock.elapsedRealtime() < until) { label }; SystemClock.sleep(200) }
    }
}
