package com.headswap.desk.qa

import android.app.Activity
import android.app.Instrumentation
import android.app.UiAutomation
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.os.Build
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.os.Process
import com.headswap.desk.dex.DelegatedDesktopAccess
import com.headswap.desk.dex.DesktopDisplayIsolation
import com.headswap.desk.dex.DesktopModePolicy
import java.io.File

/** Disposable emulator only. Compares the production owner reader with a framework dump.
 * A diagnostic pass means evidence was collected; it does not certify split support. */
internal object DisplayOwnerDiagnosticProbe {
    @JvmStatic fun run(test: Instrumentation) {
        val result = Bundle()
        var ui: UiAutomation? = null
        var display: VirtualDisplay? = null
        var reader: ImageReader? = null
        try {
            check(Build.HARDWARE in listOf("ranchu", "goldfish")) { "Disposable emulator required" }
            val automation = test.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
            ui = automation
            automation.adoptShellPermissionIdentity(DelegatedDesktopAccess.ADD_TRUSTED_DISPLAY,
                DelegatedDesktopAccess.ADD_ALWAYS_UNLOCKED_DISPLAY, "android.permission.DUMP")
            val context = test.targetContext
            reader = ImageReader.newInstance(320, 240, PixelFormat.RGBA_8888, 2)
            val manager = context.getSystemService(DisplayManager::class.java)
            display = checkNotNull(manager.createVirtualDisplay("DriveBridge QA ownership", 320, 240, 160,
                reader.surface, DesktopModePolicy.displayFlags(DesktopModePolicy.ANDROID_DESKTOP, Build.VERSION.SDK_INT, false)))
            val actual = display.display
            check(actual.displayId > 0 && actual.isValid)
            val owner = DesktopDisplayIsolation.readOwner(actual)
            result.putInt("api", Build.VERSION.SDK_INT)
            result.putInt("displayId", actual.displayId)
            result.putInt("expectedUid", Process.myUid())
            result.putInt("observedUid", owner.uid ?: -1)
            result.putString("ownerReadSource", owner.source)
            result.putBoolean("ownerMatches", owner.uid == Process.myUid())
            result.putString("ownershipVerdict", when (owner.uid) {
                null -> "UNAVAILABLE"
                Process.myUid() -> "MATCH"
                else -> "MISMATCH"
            })
            val dump = ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand("dumpsys display"))
                .use { it.readBytes().toString(Charsets.UTF_8) }
            check(dump.isNotBlank()) { "Framework display dump unavailable" }
            File(context.filesDir, "qa-display-owner-diagnostic.txt").writeText(dump)
            result.putString("scope", "Diagnostic only; no ownership check overridden and no projection success asserted")
        } catch (error: Throwable) {
            result.putString("error", android.util.Log.getStackTraceString(error))
        } finally {
            runCatching { display?.release() }
            runCatching { reader?.close() }
            ui?.dropShellPermissionIdentity()
        }
        test.finish(if (result.containsKey("error")) Activity.RESULT_CANCELED else Activity.RESULT_OK, result)
    }
}
