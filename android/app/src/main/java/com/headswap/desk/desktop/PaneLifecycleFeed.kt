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
 * Outcomes also go to the in-memory per-app [AppProfiles] (never exported).
 */
internal class PaneLifecycleFeed(
    private val now: () -> Long = SystemClock::elapsedRealtimeNanos,
    private val profiles: AppProfiles.Registry = AppProfiles.session,
    private val report: (nowNs: Long, warm: Boolean, placementNs: Long?, firstFrameNs: Long?, failed: Boolean) -> Unit =
        TelemetryRuntime.collector::appLaunch,
) {
    private val lock = Any()
    private val app = AppLifecycle()
    private var packageName: String? = null
    @Volatile private var awaitingFrame = false

    val state: AppLifecycle.State get() = synchronized(lock) { app.state }

    fun requested(pkg: String, role: AppProfiles.Role? = null) = synchronized(lock) {
        profiles.requested(pkg, role)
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
        var pkg: String? = null
        val launch = synchronized(lock) {
            if (!app.awaitingFirstFrame) return
            awaitingFrame = false
            pkg = packageName
            app.firstFrame(t)
        } ?: return
        pkg?.let { profiles.record(it, AppProfiles.Outcome.SHOWN, launch.warm) }
        report(t, launch.warm, launch.requestToPlacementNs, launch.requestToFirstFrameNs, false)
    }

    fun failed(reason: AppLifecycle.Failure) {
        val t = now()
        var pkg: String? = null
        val launching = synchronized(lock) {
            val was = app.state
            app.failed(reason)
            awaitingFrame = false
            // A launch that ended, or a shown app that was lost; a repeated failure is not a new one.
            if (was == AppLifecycle.State.LAUNCHING || was == AppLifecycle.State.VISIBLE ||
                was == AppLifecycle.State.BACKGROUND) pkg = packageName
            was == AppLifecycle.State.LAUNCHING
        }
        pkg?.let { profiles.record(it, outcome(reason)) }
        if (launching) report(t, false, null, null, true)
    }

    /** The pane repeated a held-back start once. */
    fun repeated() {
        val pkg = synchronized(lock) { packageName } ?: return
        profiles.repeated(pkg)
    }

    /** What this process has observed about the pane's current app, if any. */
    fun profile(): AppProfiles.Snapshot? {
        val pkg = synchronized(lock) { packageName } ?: return null
        return profiles.snapshot(pkg)
    }

    private fun outcome(reason: AppLifecycle.Failure) = when (reason) {
        AppLifecycle.Failure.START_REJECTED -> AppProfiles.Outcome.START_REJECTED
        AppLifecycle.Failure.PLACEMENT_TIMEOUT -> AppProfiles.Outcome.PLACEMENT_TIMEOUT
        AppLifecycle.Failure.LEFT_OWNED_DISPLAY -> AppProfiles.Outcome.LEFT_OWNED_DISPLAY
    }

    /** The pane went home, closed its app or released its child display. */
    fun closed() = synchronized(lock) {
        app.removed()
        packageName = null
        awaitingFrame = false
    }
}
