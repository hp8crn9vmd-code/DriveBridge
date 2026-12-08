package com.headswap.desk.qa

import android.app.Activity
import android.app.Instrumentation
import android.app.UiAutomation
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.media.ImageReader
import android.os.Binder
import android.os.Build
import android.os.Bundle
import android.os.Process
import com.headswap.desk.dex.*

/** Real WM policy on newly registered DriveDeck windows with no authenticated shell connection. */
internal object OfflineImeProbe {
    @JvmStatic @JvmOverloads fun run(test: Instrumentation, online: Boolean = false) {
        val result = Bundle()
        var helper: AutoCloseable? = null
        try {
            check(Build.HARDWARE in listOf("ranchu", "goldfish"))
            val ui = test.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
            ui.adoptShellPermissionIdentity(DelegatedDesktopAccess.ADD_TRUSTED_DISPLAY,
                DelegatedDesktopAccess.INJECT_EVENTS, DelegatedDesktopAccess.REAL_GET_TASKS,
                DelegatedDesktopAccess.MEDIA_CONTENT_CONTROL, ShellDisplayIme.PERMISSION)
            try {
                val context = test.targetContext
                check(!ShellPanelClient.isConnected)
                val offlineAvailable = ShellDisplayIme.availableInActivation(context)
                result.putBoolean("offlineImeAvailable", offlineAvailable)
                if (online) {
                    check(Build.VERSION.SDK_INT < 37)
                    helper = VdmProbeHost.start(test, ui)
                    check(ShellPanelClient.isConnected)
                } else check(offlineAvailable) { "Offline keyboard API unavailable" }
                val manager = context.getSystemService(DisplayManager::class.java)
                val lease = DelegatedDesktopAccess.begin {}
                try {
                    val gateway = DelegatedInputGateway(context)
                    val parentToken = Binder()
                    gateway.beginGeneration(1, parentToken, true)
                    try {
                        withDisplay(manager, "HeadSwap DriveDeck", 1280, 720, online) { parent ->
                            gateway.registerParent(parent, parentToken, 1280, 720)
                            check(if (online) DelegatedInputGateway.imeRoutesReady() else policy(parent) == 0) { "Parent did not receive LOCAL" }
                            repeat(2) {
                                withDisplay(manager, "HeadSwap navigator widget A", 640, 480, online) { child ->
                                    val token = Binder()
                                    gateway.registerChild(parent, child, token, 640, 480)
                                    check(if (online) DelegatedInputGateway.imeRoutesReady() else policy(child) == 0) { "New child did not receive LOCAL" }
                                    check(gateway.childImeVisibility(child, token) == 0) { "Expected hidden IME" }
                                    gateway.unregisterDisplay(child, token)
                                    result.putInt("child${it + 1}", child)
                                }
                            }
                            gateway.unregisterDisplay(parent, parentToken)
                        }
                    } finally { gateway.deactivate() }
                } finally { DelegatedDesktopAccess.end(lease) }
            } finally { try { helper?.close() } finally { ui.dropShellPermissionIdentity() } }
        } catch (error: Throwable) { result.putString("error", android.util.Log.getStackTraceString(error)) }
        test.finish(if (result.containsKey("error")) Activity.RESULT_CANCELED else Activity.RESULT_OK, result)
    }

    /** Separate negative capability test; never substitutes for the offline IME functional gate. */
    @JvmStatic fun unavailable(test: Instrumentation) {
        val result = Bundle()
        val ui = test.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
        try {
            check(Build.HARDWARE in listOf("ranchu", "goldfish") && Build.VERSION.SDK_INT in 33..36)
            ui.adoptShellPermissionIdentity(DelegatedDesktopAccess.ADD_TRUSTED_DISPLAY,
                DelegatedDesktopAccess.INJECT_EVENTS, DelegatedDesktopAccess.REAL_GET_TASKS,
                DelegatedDesktopAccess.MEDIA_CONTENT_CONTROL, ShellDisplayIme.PERMISSION)
            val context = test.targetContext
            check(!ShellPanelClient.isConnected)
            check(!ShellDisplayIme.availableInActivation(context)) { "Direct API available; negative fixture not applicable" }
            val manager = context.getSystemService(DisplayManager::class.java)
            val lease = DelegatedDesktopAccess.begin {}
            try {
                val gateway = DelegatedInputGateway(context)
                val token = Binder()
                gateway.beginGeneration(1, token, true)
                try {
                    check(runCatching { gateway.registerParent(0, token, 1280, 720) }.isFailure)
                    ImageReader.newInstance(1280, 720, PixelFormat.RGBA_8888, 2).use { images ->
                        val display = checkNotNull(manager.createVirtualDisplay("HeadSwap DriveDeck",
                            1280, 720, 160, images.surface,
                            DesktopModePolicy.displayFlags(DesktopModePolicy.DRIVEDECK, Build.VERSION.SDK_INT)))
                        try {
                            val id = display.display.displayId
                            check(id > 0 && display.display.isValid)
                            val owner = DesktopDisplayIsolation.readOwner(display.display)
                            check(owner.uid == null) { "Local owner proof exists; negative fixture not applicable" }
                            val failure = runCatching { gateway.registerParent(id, token, 1280, 720) }.exceptionOrNull()
                            check(failure is IllegalStateException && failure.message.orEmpty().contains("Cannot verify display owner"))
                            check(DelegatedInputGateway.ownedDisplayIds().isEmpty())
                            check(runCatching { gateway.childImeVisibility(id, token) }.isFailure)
                            result.putBoolean("unverifiedDisplayRejected", true)
                            result.putBoolean("registryRemainsEmpty", true)
                            result.putBoolean("primaryRejected", true)
                            result.putBoolean("offlineImeAvailable", false)
                        } finally { display.release() }
                    }
                } finally { gateway.deactivate() }
            } finally { DelegatedDesktopAccess.end(lease) }
        } catch (error: Throwable) {
            result.putString("error", android.util.Log.getStackTraceString(error))
        } finally { ui.dropShellPermissionIdentity() }
        test.finish(if (result.containsKey("error")) Activity.RESULT_CANCELED else Activity.RESULT_OK, result)
    }

    private val wmApi = Class.forName("android.view.IWindowManager")
    private val wm by lazy { Class.forName("android.view.WindowManagerGlobal").getMethod("getWindowManagerService").invoke(null) }
    private fun policy(id: Int) = wmApi.getMethod("getDisplayImePolicy", Integer.TYPE).invoke(wm, id) as Int

    private fun withDisplay(manager: DisplayManager, name: String, w: Int, h: Int, online: Boolean, run: (Int) -> Unit) {
        ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2).use { images ->
            val display = checkNotNull(manager.createVirtualDisplay(name, w, h, 160, images.surface,
                DesktopModePolicy.displayFlags(DesktopModePolicy.DRIVEDECK, Build.VERSION.SDK_INT)))
            try {
                val id = display.display.displayId
                if (online) {
                    check(ShellPanelClient.verifiesDisplayOwner(id))
                } else {
                    ShellDisplayIme.requireOwned(id, Process.myUid())
                    // Recreate FALLBACK only on the original offline fixture.
                    wmApi.getMethod("setDisplayImePolicy", Integer.TYPE, Integer.TYPE).invoke(wm, id, 1)
                    check(policy(id) == 1) { "Could not set up FALLBACK on the test window" }
                }
                run(id)
            } finally { display.release() }
        }
    }
}
