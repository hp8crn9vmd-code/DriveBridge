package com.headswap.desk.desktop

import android.os.SystemClock
import com.headswap.desk.diag.telemetry.TelemetryRuntime

/**
 * Thread-safe bridge from one [DesktopAppPane] to its [AppLifecycle] (DB-P03 step 3).
 *
 * The pane calls it from its worker (request, placement, failure, close) and from the main thread
 * (frames). The package name stays in memory only to tell a new app from a relaunch of the same
 * one; it is never recorded. Ended launches go to [report], by default the off-by-default
 * telemetry. The per-frame path is one volatile read unless a launch is waiting for its frame.
 */
internal class PaneLifecycleFeed(
    private val now: () -> Long = SystemClock::elapsedRealtimeNanos,
    private val report: (nowNs: Long, warm: Boolean, placementNs: Long?, firstFrameNs: Long?, failed: Boolean) -> Unit =
        TelemetryRuntime.collector::appLaunch,
) {
    private val lock = Any()
    private val app = AppLifecycle()
    private var packageName: String? = null
    @Volatile private var awaitingFrame = false

    val state: AppLifecycle.State get() = synchronized(lock) { app.state }

    fun requested(pkg: String) = synchronized(lock) {
        if (packageName != pkg) {
            app.removed() // Another app in this pane: nothing of the previous one carries over.
            packageName = pkg
        }
        app.requested(now())
        awaitingFrame = app.awaitingFirstFrame
    }

    /** The requested app's task was observed on the pane's owned display. */
    fun placed() = synchronized(lock) {
        app.placed(null, now())
        awaitingFrame = app.awaitingFirstFrame
    }

    /** A frame reached the pane's surface. */
    fun frame() {
        if (!awaitingFrame) return
        val t = now()
        val launch = synchronized(lock) {
            if (!app.awaitingFirstFrame) return
            awaitingFrame = false
            app.firstFrame(t)
        } ?: return
        report(t, launch.warm, launch.requestToPlacementNs, launch.requestToFirstFrameNs, false)
    }

    fun failed(reason: AppLifecycle.Failure) {
        val t = now()
        val launching = synchronized(lock) {
            val was = app.state == AppLifecycle.State.LAUNCHING
            app.failed(reason)
            awaitingFrame = false
            was
        }
        if (launching) report(t, false, null, null, true)
    }

    /** The pane went home, closed its app or released its child display. */
    fun closed() = synchronized(lock) {
        app.removed()
        packageName = null
        awaitingFrame = false
    }
}
