package com.headswap.desk.qa

import android.app.Instrumentation
import android.app.UiAutomation
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.Process
import com.headswap.desk.dex.VdmHostBootstrapPolicy
import com.headswap.desk.dex.VdmHostLink
import com.headswap.desk.dex.ShellPanelClient
import com.headswap.desk.dex.ShellPanelHelper
import java.util.UUID

/** Same authenticated production bootstrap for each API37 runtime regression; no UI permission bypass. */
internal object VdmProbeHost {
    /** The legacy production route uses the existing authenticated display-owner helper, not VDM. */
    private fun startLegacyHelper(test: Instrumentation, ui: UiAutomation): AutoCloseable {
        check(Build.HARDWARE in listOf("ranchu", "goldfish"))
        check(!ShellPanelClient.isConnected)
        val apk = test.targetContext.applicationInfo.sourceDir
        check(VdmHostBootstrapPolicy.validApk(apk) && apk.none(Char::isWhitespace))
        val token = UUID.randomUUID().toString().replace("-", "")
        val helper = "/system/bin/env CLASSPATH=$apk /system/bin/app_process / " +
            "${ShellPanelHelper::class.java.name} ${Process.myUid()} $token ime"
        val pipe = ui.executeShellCommand(helper)
        try {
            ShellPanelClient.connect(token)
            check(ShellPanelClient.isConnected)
            return AutoCloseable {
                try { ShellPanelClient.close() } finally { pipe.close() }
            }
        } catch (error: Throwable) {
            runCatching { ShellPanelClient.close() }
            pipe.close()
            throw error
        }
    }

    fun start(test: Instrumentation, ui: UiAutomation): AutoCloseable {
        if (Build.VERSION.SDK_INT < 37) return startLegacyHelper(test, ui)
        check(Build.HARDWARE in listOf("ranchu", "goldfish"))
        val apk = test.targetContext.applicationInfo.sourceDir
        check(VdmHostBootstrapPolicy.validApk(apk) && apk.none(Char::isWhitespace))
        val token = UUID.randomUUID().toString().replace("-", "")
        VdmHostLink.beginActivation(token)
        var helperPipe: ParcelFileDescriptor? = null
        try {
            val request = checkNotNull(VdmHostLink.requestLaunch())
            // UiAutomation uses argv rather than a shell; env supplies CLASSPATH explicitly.
            val command = "/system/bin/env CLASSPATH=$apk /system/bin/app_process / " +
                "${VdmHostBootstrapPolicy.ENTRY} ${Process.myUid()} ${Process.myPid()} $token ${request.nonce}"
            val output = ParcelFileDescriptor.AutoCloseInputStream(ui.executeShellCommand(command))
                .use { it.readBytes().toString(Charsets.UTF_8) }
            check(output.lineSequence().any { it.trim() == "HEADSWAP_VDM_READY" } && VdmHostLink.isReady) {
                "Production VDM bootstrap did not acknowledge readiness"
            }
            // Launch the same independently authenticated read-only/IME helper used by
            // production activation. Keep its pipe open until the activation is retired.
            check(!ShellPanelClient.isConnected)
            val helper = "/system/bin/env CLASSPATH=$apk /system/bin/app_process / " +
                "${ShellPanelHelper::class.java.name} ${Process.myUid()} $token ime"
            helperPipe = ui.executeShellCommand(helper)
            ShellPanelClient.connect(token)
            check(ShellPanelClient.isConnected)
            return AutoCloseable {
                try { ShellPanelClient.close() }
                finally {
                    try { helperPipe?.close() }
                    finally { VdmHostLink.endActivation() }
                }
            }
        } catch (error: Throwable) {
            runCatching { ShellPanelClient.close() }
            runCatching { helperPipe?.close() }
            VdmHostLink.endActivation()
            throw error
        }
    }
}
