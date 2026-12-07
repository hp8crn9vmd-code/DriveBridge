package com.headswap.desk.qa

import android.app.Activity
import android.app.ActivityManager
import android.app.Instrumentation
import android.app.UiAutomation
import android.content.ComponentName
import android.content.Context
import android.os.*
import com.headswap.desk.CarLifeState
import com.headswap.desk.component.DesktopComponents
import com.headswap.desk.component.OfficialLauncher
import com.headswap.desk.dex.*
import com.headswap.desk.embed.EmbeddedSessionRegistry
import java.io.File
import java.util.concurrent.Executors

/** Actual independent debug Launcher, production provider discovery and task placement on an owned projection.
 * Disposable AVD only. The initial resume record is seeded; the second session must use the record saved by the Launcher. */
internal object LauncherSplitIntegrationProbe {
    @JvmStatic fun run(test: Instrumentation, panelToken: String?) {
        val result = Bundle()
        var ui: UiAutomation? = null
        try {
            check(Build.HARDWARE in listOf("ranchu", "goldfish")) { "Disposable emulator required" }
            val automation = test.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
            ui = automation
            automation.adoptShellPermissionIdentity(DelegatedDesktopAccess.ADD_TRUSTED_DISPLAY,
                DelegatedDesktopAccess.ADD_ALWAYS_UNLOCKED_DISPLAY, DelegatedDesktopAccess.INJECT_EVENTS,
                DelegatedDesktopAccess.REAL_GET_TASKS, DelegatedDesktopAccess.MEDIA_CONTENT_CONTROL,
                ShellDisplayIme.PERMISSION, "android.permission.DUMP", "android.permission.WAKE_LOCK")
            val context = test.targetContext
            val provider = checkNotNull(DesktopComponents.installed(context,
                ComponentName(OfficialLauncher.PACKAGE, OfficialLauncher.ACTIVITY))) { "Install the pinned independent Launcher debug APK" }
            check(OfficialLauncher.matches(provider))
            check(DesktopComponents.select(context, provider))
            val settings = checkNotNull(context.packageManager.getLaunchIntentForPackage("com.android.settings")?.component)
            val fixture = ComponentName("com.drivebridge.qa.fixture", "com.drivebridge.qa.fixture.LauncherSplitFixture")
            check(context.packageManager.getLaunchIntentForPackage(fixture.packageName)?.component == fixture) {
                "Install the independent QA fixture APK"
            }
            // Require a genuinely independent application UID, not a component running
            // inside the host, instrumentation package, or selected Launcher.
            val packages = listOf(context.packageName, test.context.packageName, OfficialLauncher.PACKAGE, fixture.packageName)
            check(packages.toSet().size == 4) { "QA applications must have distinct package names" }
            val uids = packages.map { pkg -> context.packageManager.getPackageUid(pkg, 0) }
            check(uids.all { it >= 10000 } && uids.toSet().size == 4) { "QA applications must have distinct application UIDs" }
            result.putBoolean("independentFixtureUidVerified", true)
            val initial = checkNotNull(readResumeRecord(automation)) { "Initial fixture record missing or malformed" }
            check(initial.matches(settings, fixture, 500)) {
                "Disposable Launcher seed readback did not match the expected applications and divider"
            }
            val seedTime = initial.observedAt
            check(System.currentTimeMillis() - seedTime in 0L..300_000L) { "Initial fixture expired" }
            result.putBoolean("seedReadbackVerified", true)
            if (panelToken != null) {
                ShellPanelClient.connect(panelToken)
                check(ShellPanelClient.isConnected) { "Authenticated display helper unavailable" }
                result.putBoolean("authenticatedDisplayHelper", true)
                check(runCatching { ShellPanelClient.verifiesDisplayOwner(0) }.exceptionOrNull() is IllegalArgumentException) {
                    "Primary display was not rejected locally"
                }
                check(!ShellPanelClient.verifiesDisplayOwner(Int.MAX_VALUE)) {
                    "Nonexistent display was accepted by the helper"
                }
                check(ShellPanelClient.isConnected) { "Negative ownership request broke the authenticated channel" }
                result.putBoolean("ownershipNegativeControlsPassed", true)
            }
            shell(automation, "am force-stop com.android.settings")
            shell(automation, "am force-stop ${fixture.packageName}")
            val firstSaved = runScene(test, automation, settings, fixture, seedTime, "initial", result)
            // No re-seeding: restart the actual projection and use the persisted observed record.
            shell(automation, "am force-stop ${OfficialLauncher.PACKAGE}")
            shell(automation, "am force-stop ${fixture.packageName}")
            shell(automation, "am force-stop com.android.settings")
            runScene(test, automation, settings, fixture, firstSaved, "reconnect", result)
            result.putBoolean("reconnectUsesObservedRecord", true)
            result.putString("scope", "Emulator only: actual Launcher APK, Settings and QA application; no physical CarLife link")
        } catch (error: Throwable) {
            result.putString("error", android.util.Log.getStackTraceString(error))
        } finally {
            DesktopComponents.clear(test.targetContext)
            DexState.displayId = -1; DexState.running = false; CarLifeState.running = false
            ShellPanelClient.close()
            ui?.dropShellPermissionIdentity()
        }
        test.finish(if (result.containsKey("error")) Activity.RESULT_CANCELED else Activity.RESULT_OK, result)
    }

    private fun runScene(test: Instrumentation, ui: UiAutomation, first: ComponentName, second: ComponentName,
        previousTimestamp: Long, label: String, result: Bundle): Long {
        val scene = VdmFunctionalProbe.Scene(test, ui)
        val owner = Any()
        val calls = Executors.newSingleThreadExecutor()
        try {
            scene.start(threeChildren = true)
            result.putBoolean("${label}_parentOwnershipVerified", true)
            result.putInt("${label}_parentDisplay", scene.parent)
            result.putString("groupIsolationScope", "Not certified by this local split probe; dedicated isolation test unchanged")
            EmbeddedSessionRegistry.activate(owner, scene.remote, scene.parent, calls, DesktopModePolicy.ANDROID_DESKTOP,
                128, false, nativeLifetime = scene.gateway.nativeProducerLifetime ?: scene.remote.asBinder())
            DexState.displayId = scene.parent; DexState.running = true; CarLifeState.running = true
            var saved = 0L
            var placement = emptyMap<String, Int>()
            var previousPlacement = emptyMap<String, Int>()
            await(75000L, "$label: two observed tasks and saved record") {
                val tasks = tasks(scene.context)
                val wanted = listOf(OfficialLauncher.PACKAGE, first.packageName, second.packageName)
                val found = wanted.associateWith { pkg ->
                    tasks.filter { it.second == pkg && it.first > 0 && it.first != scene.parent }
                        .map { it.first }.distinct().singleOrNull() ?: -1
                }
                val record = readResumeRecord(ui)
                saved = record?.observedAt ?: 0L
                if (found != previousPlacement) {
                    android.util.Log.i("DriveBridgeSplit", "probe-$label-placement; " +
                        wanted.mapIndexed { index, pkg -> "$index=" + found[pkg] }.joinToString("; "))
                    previousPlacement = found
                }
                result.putString("${label}_lastPlacement", found.toString())
                result.putLong("${label}_lastObservedTimestamp", saved)
                placement = found
                found.values.all { it > 0 } && found.values.toSet().size == 3 &&
                    saved > previousTimestamp && record?.matches(first, second, 500) == true &&
                    tasks.none { it.first == 0 && it.second == OfficialLauncher.PACKAGE }
            }
            // A task on a display is not sufficient: confirm each child remains registered,
            // owned and visible in the actual composed output before recording success.
            val ownedChildren = DelegatedInputGateway.ownedDisplayIds()
            check(placement.values.all { it in ownedChildren && ShellPanelClient.verifiesDisplayOwner(it) }) {
                "$label: child ownership verification failed"
            }
            result.putBoolean("${label}_childOwnershipVerified", true)
            val pixels = scene.frames.first()
            var coverage = 0.0
            await(12000L, "$label: fixture pixels did not reach the composed projection") {
                coverage = pixels.fixtureColorFraction()
                result.putDouble("${label}_fixtureColorFraction", coverage)
                coverage >= 0.03
            }
            result.putBoolean("${label}_fixtureRendered", true)
            // Send a finger through the production parent touch path, not through adb
            // or the child's token. A visible color change proves actual child delivery.
            fun tapFixture(touched: Boolean) {
                val point = checkNotNull(pixels.fixtureTouchPoint(touched)) { "$label: fixture touch target unavailable" }
                for (action in listOf(android.view.MotionEvent.ACTION_DOWN, android.view.MotionEvent.ACTION_UP)) {
                    scene.remote.injectTouchPoints(action, 0, intArrayOf(0), floatArrayOf(point.first), floatArrayOf(point.second))
                    if (action == android.view.MotionEvent.ACTION_DOWN) SystemClock.sleep(80)
                }
            }
            check(pixels.fixtureColorFraction(true) < 0.03) { "$label: unexpected initial touch color" }
            tapFixture(false)
            await(12000L, "$label: parent touch did not reach the second window") {
                pixels.fixtureColorFraction(true) >= 0.03 && pixels.fixtureColorFraction(false) < 0.03
            }
            result.putBoolean("${label}_parentTouchReachedFixture", true)
            // Restore the original fixture appearance before reconnect and verify the
            // first application's task remains on its original distinct display.
            tapFixture(true)
            await(12000L, "$label: second touch or first pane continuity failed") {
                pixels.fixtureColorFraction(false) >= 0.03 && pixels.fixtureColorFraction(true) < 0.03 &&
                    tasks(scene.context).any { it.first == placement[first.packageName] && it.second == first.packageName }
            }
            result.putBoolean("${label}_firstPaneRetainedAfterTouch", true)
            // A single successful observation is not a stable split. Sample the exact
            // three tasks and composed fixture for a full resume-record refresh interval.
            val stableFrom = SystemClock.elapsedRealtime()
            val stableUntil = stableFrom + 18000L
            var samples = 0
            while (SystemClock.elapsedRealtime() < stableUntil) {
                val actual = tasks(scene.context)
                val registered = DelegatedInputGateway.ownedDisplayIds()
                check(placement.all { (pkg, id) ->
                    id in registered && actual.filter { it.second == pkg }.map { it.first }.distinct() == listOf(id)
                }) { "$label: a split task left its verified display during stability sampling" }
                check(pixels.fixtureColorFraction(false) >= 0.03) { "$label: fixture disappeared during stability sampling" }
                samples++
                SystemClock.sleep(500)
            }
            val refreshed = readResumeRecord(ui)
            val refreshedTime = refreshed?.observedAt ?: 0L
            check(refreshedTime > saved && refreshed?.matches(first, second, 500) == true) {
                "$label: stable split did not refresh the observed record"
            }
            saved = refreshedTime
            result.putBoolean("${label}_continuousSplitVerified", true)
            result.putInt("${label}_stabilitySamples", samples)
            result.putString("${label}_displays", placement.toString())
            result.putLong("${label}_observedTimestamp", saved)
            scene.frames.first().save(File(scene.context.filesDir, "qa-launcher-$label.png"))
            return saved
        } catch (failure: Throwable) {
            // Save the framework's own dump while the disposable scene still exists.
            runCatching { File(scene.context.filesDir, "qa-launcher-$label-display-failure.txt")
                .writeText(shell(ui, "dumpsys display")) }
            runCatching { File(scene.context.filesDir, "qa-launcher-$label-activity-failure.txt")
                .writeText(shell(ui, "dumpsys activity activities")) }
            runCatching { scene.frames.firstOrNull()?.save(File(scene.context.filesDir, "qa-launcher-$label-failure.png")) }
            throw failure
        } finally {
            EmbeddedSessionRegistry.deactivate(owner)
            try { scene.close() } finally {
                EmbeddedSessionRegistry.producerStopped(owner)
                calls.shutdownNow()
                DexState.displayId = -1; DexState.running = false; CarLifeState.running = false
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun tasks(context: Context): List<Pair<Int, String>> =
        context.getSystemService(ActivityManager::class.java).getRunningTasks(100).mapNotNull {
            val id = FrameworkTaskIdentityReader.read(it)?.displayId ?: return@mapNotNull null
            id to (it.topActivity?.packageName ?: "")
        }

    private data class ResumeRecord(val first: String, val second: String, val ratio: Int, val observedAt: Long) {
        fun matches(a: ComponentName, b: ComponentName, expectedRatio: Int): Boolean =
            first == a.flattenToString() && second == b.flattenToString() && ratio == expectedRatio
    }

    /** Parse only the four exact SharedPreferences entries, not arbitrary matching text.
     * A partial read, duplicate key, wrong type or malformed XML cannot prove recovery. */
    private fun readResumeRecord(ui: UiAutomation): ResumeRecord? = runCatching {
        val xml = shell(ui, "run-as ${OfficialLauncher.PACKAGE} cat shared_prefs/launcher.xml")
        val parser = android.util.Xml.newPullParser()
        parser.setInput(java.io.StringReader(xml))
        val values = mutableMapOf<String, String>()
        val expected = mapOf("resume_first" to "string", "resume_second" to "string",
            "resume_ratio" to "int", "resume_observed_at" to "long")
        var rootSeen = false
        var rootClosed = false
        while (parser.eventType != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
            if (parser.eventType == org.xmlpull.v1.XmlPullParser.START_TAG) {
                if (parser.depth == 1) {
                    check(!rootSeen && parser.name == "map")
                    rootSeen = true
                } else if (parser.depth == 2) {
                    val key = parser.getAttributeValue(null, "name")
                    val type = expected[key]
                    if (type != null) {
                        check(parser.name == type && key !in values)
                        val value = if (type == "string") parser.nextText()
                            else checkNotNull(parser.getAttributeValue(null, "value"))
                        values[checkNotNull(key)] = value
                    }
                }
            } else if (parser.eventType == org.xmlpull.v1.XmlPullParser.END_TAG && parser.depth == 1) {
                rootClosed = parser.name == "map"
            }
            parser.next()
        }
        check(rootSeen && rootClosed && values.keys == expected.keys)
        ResumeRecord(values.getValue("resume_first"), values.getValue("resume_second"),
            values.getValue("resume_ratio").toInt(), values.getValue("resume_observed_at").toLong())
            .also { check(it.ratio in 250..750 && it.observedAt > 0L) }
    }.getOrNull()

    private fun shell(ui: UiAutomation, command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(ui.executeShellCommand(command)).use { it.readBytes().toString(Charsets.UTF_8) }
    private fun await(timeout: Long, description: String, condition: () -> Boolean) {
        val end = SystemClock.elapsedRealtime() + timeout
        while (!condition()) {
            check(SystemClock.elapsedRealtime() < end) { description }
            SystemClock.sleep(400)
        }
    }
}
