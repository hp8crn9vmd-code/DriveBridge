package com.headswap.desk.qa

import android.app.Activity
import android.app.Instrumentation
import android.app.KeyguardManager
import android.app.UiAutomation
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.Display
import com.headswap.desk.dex.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Raw input -> app rendering -> ImageReader. Intentionally excludes CarLife/H.264 transport. */
internal object VdmLatencyProbe {
    @JvmStatic fun run(test: Instrumentation) {
        val result = Bundle()
        var ui: UiAutomation? = null
        var scene: VdmFunctionalProbe.Scene? = null
        val windows = JSONArray()
        try {
            check(Build.HARDWARE in listOf("ranchu", "goldfish") && Build.VERSION.SDK_INT >= 37)
            val keyguard = test.targetContext.getSystemService(KeyguardManager::class.java)
            check(!keyguard.isDeviceSecure) { "Refusing to alter an existing credential" }
            val automation = test.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
            ui = automation
            automation.adoptShellPermissionIdentity(DelegatedDesktopAccess.ADD_TRUSTED_DISPLAY,
                DelegatedDesktopAccess.ADD_ALWAYS_UNLOCKED_DISPLAY, DelegatedDesktopAccess.INJECT_EVENTS,
                DelegatedDesktopAccess.REAL_GET_TASKS, DelegatedDesktopAccess.MEDIA_CONTENT_CONTROL,
                ShellDisplayIme.PERMISSION, "android.permission.DUMP", "android.permission.WAKE_LOCK")
            val active = VdmFunctionalProbe.Scene(test, automation).also { scene = it }
            active.start()
            val (token, child) = active.child(640, 360)
            active.remote.launchChildApp(token, active.fixturePackage, VdmLatencyFixture::class.java.name)
            val frames = active.frames.last()
            await(12_000) {
                frames.color(16, 16) == 0xff000000.toInt() &&
                    shell(automation, "dumpsys input").lineSequence().any {
                        it.contains(VdmLatencyFixture::class.java.name) && it.contains("displayId=$child") && !it.contains("NOT_VISIBLE")
                    }
            }
            var sequence = 0
            fun assertState(off: Boolean) {
                check(active.displays.getDisplay(0).state == if (off) Display.STATE_OFF else Display.STATE_ON)
                check(active.displays.getDisplay(child).state == Display.STATE_ON)
            }
            fun measure(label: String, off: Boolean) {
                val samples = JSONArray()
                repeat(25) {
                    assertState(off)
                    sequence++
                    val begin = SystemClock.elapsedRealtimeNanos()
                    active.remote.injectChildTouch(token, 0, 200f, 200f)
                    active.remote.injectChildTouch(token, 1, 200f, 200f)
                    val rpc = SystemClock.elapsedRealtimeNanos()
                    await(2500) {
                        frames.color(16, 16)?.and(0xffffff) == sequence &&
                            frames.color(144, 16)?.and(0xffffff) == sequence &&
                            frames.color(208, 16)?.and(0xffffff) == 0
                    }
                    val rendered = SystemClock.elapsedRealtimeNanos()
                    assertState(off)
                    samples.put(JSONObject().put("sequence", sequence)
                        .put("downCount", frames.color(16, 16)?.and(0xffffff))
                        .put("upCount", frames.color(144, 16)?.and(0xffffff))
                        .put("cancelCount", frames.color(208, 16)?.and(0xffffff))
                        .put("rpcMs", (rpc-begin)/1_000_000.0)
                        .put("rawFrameMs", (rendered-begin)/1_000_000.0)
                        .put("frameworkDispatchMs", frames.color(80, 16)?.and(0xffffff)))
                    SystemClock.sleep(25)
                }
                val power = active.context.getSystemService(PowerManager::class.java)
                check(active.gateway.verifiedVdmGroup(child) > 0)
                windows.put(JSONObject().put("phase", label).put("samples", samples)
                    .put("displayId", child).put("deviceSecure", keyguard.isDeviceSecure)
                    .put("deviceIdle", power.isDeviceIdleMode).put("powerSave", power.isPowerSaveMode)
                    .put("phoneState", active.displays.getDisplay(0).state)
                    .put("childState", active.displays.getDisplay(child).state))
                result.putString("latestPhase", label)
                test.sendStatus(0, Bundle().apply { putString("latencyPhase", label) })
                File(active.context.filesDir, "qa-vdm-latency.json").writeText(windows.toString(2))
            }
            // No credential changes. This is nonsecure panel continuity, not secure unlock acceptance.
            for (cycle in 1..10) {
                shell(automation, "input keyevent KEYCODE_SLEEP")
                await(8000) { active.displays.getDisplay(0).state == Display.STATE_OFF }
                measure("cycle${cycle}_off", true)
                shell(automation, "input keyevent KEYCODE_WAKEUP")
                await(8000) { active.displays.getDisplay(0).state == Display.STATE_ON }
                shell(automation, "wm dismiss-keyguard")
                await(8000) { !keyguard.isKeyguardLocked }
                measure("cycle${cycle}_on", false)
            }
            check(sequence == 500)
            result.putInt("verifiedTouchEvents", sequence * 2)
            result.putInt("completedPanelCycles", 10)
            result.putBoolean("signedLocalInputStressCompleted", true)
            result.putString("scope", "500 local tap pairs, 1000 DOWN/UP events, ten nonsecure panel cycles; excludes CarLife transport and secure unlock")
        } catch (error: Throwable) {
            result.putString("error", android.util.Log.getStackTraceString(error))
            result.putString("measurements", windows.toString())
        } finally {
            runCatching { scene?.close() }.onFailure { result.putString("cleanupError", it.toString()) }
            ui?.let { automation ->
                runCatching { shell(automation, "input keyevent KEYCODE_WAKEUP") }
                runCatching { shell(automation, "wm dismiss-keyguard") }
                automation.dropShellPermissionIdentity()
            }
        }
        test.finish(if (result.containsKey("error") || result.containsKey("cleanupError")) Activity.RESULT_CANCELED else Activity.RESULT_OK, result)
    }
    private fun shell(ui: UiAutomation, command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(ui.executeShellCommand(command)).use { it.readBytes().toString(Charsets.UTF_8) }
    private fun await(timeout: Long, condition: () -> Boolean) {
        val end = SystemClock.elapsedRealtime() + timeout
        while (!condition()) { check(SystemClock.elapsedRealtime() < end) { "Raw input/frame condition timed out" }; SystemClock.sleep(5) }
    }
}
