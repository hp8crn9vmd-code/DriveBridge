package com.headswap.desk.desktop

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.SurfaceTexture
import android.os.Binder
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.telecom.TelecomManager
import com.headswap.desk.component.DesktopComponentEntry
import android.util.Log
import android.view.MotionEvent
import android.view.Surface
import android.view.TextureView
import com.headswap.desk.embed.EmbeddedSessionRegistry
import com.headswap.desk.embed.FullscreenSlotBusyException
import com.headswap.desk.embed.GuidancePaneVisibility
import com.headswap.desk.shared.DesktopRenderPolicy
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** The rail stays in the parent Activity. Android owns app tasks in this second, viewport-sized display. */
internal class DesktopAppPane(
    private val activity: Activity,
    private val onOpened: () -> Unit,
    private val onHome: () -> Unit,
    private val onError: (String) -> Unit,
    private val fullscreenDriveDeck: Boolean = false,
    private val ownDesktopProfile: Boolean = !fullscreenDriveDeck,
    private val guidanceVisibility: GuidancePaneVisibility? = null,
    private val onInputFocus: () -> Unit = {},
) : TextureView.SurfaceTextureListener {
    val view = TextureView(activity).apply {
        surfaceTextureListener = this@DesktopAppPane
        contentDescription = "Application window"
        setOnTouchListener { _, event -> forwardTouch(event) }
    }
    private val motionQueue = com.headswap.desk.shared.MotionDispatchBuffer(work)
    private val inputTiming = com.headswap.desk.dex.DesktopInputDiagnostics("child-pane")
    private val lifecycle = PaneLifecycleFeed()
    private val uid = Process.myUid()
    @Volatile private var current: Output? = null
    @Volatile private var wanted: DesktopAppCatalog.Entry? = null
    private var fromPanel = false
    private var notification: com.headswap.desk.notify.HuNotificationLaunch.Ticket? = null
    data class DashboardLaunch(val provider: DesktopComponentEntry, val allowTaskMove: Boolean,
        val current: () -> Boolean, val needsConsent: () -> Unit)
    private var dashboardLaunch: DashboardLaunch? = null
    @Volatile private var component: DesktopComponentEntry? = null
    private var attachSession: ((Intent) -> Unit)? = null
    @Volatile private var request = 0L

    private class Output(val texture: SurfaceTexture) {
        val token = Binder()
        val surface = Surface(texture)
        @Volatile var retired = false
        @Volatile var handle = 0 // Written only on the serial worker.
        @Volatile var buffer: Buffer? = null
        var appPackage: String? = null
        @Volatile var dashboardTarget: ComponentName? = null
        var needsFreshChild = false
    }

    private data class Buffer(val width: Int, val height: Int, val density: Int)

    fun requestedPackage(): String? = wanted?.packageName

    /** Binder worker observation: only the requested task on this pane's current lease can count. */
    fun observedDashboardTarget(): String? {
        val serial = request
        val entry = wanted ?: return null
        val output = current ?: return null
        val handle = output.handle
        val target = ComponentName(entry.packageName, entry.className)
        if (output.retired || handle <= 0 || output.dashboardTarget != target) return null
        val state = runCatching { EmbeddedSessionRegistry.taskState(uid, handle, target.packageName) }.getOrNull()
        return target.flattenToString().takeIf { state == 2 && request == serial && wanted === entry &&
            current === output && !output.retired && output.handle == handle && output.dashboardTarget == target }
    }

    fun open(entry: DesktopAppCatalog.Entry, requestedByPanel: Boolean = false, dashboard: DashboardLaunch? = null) {
        // A different dashboard package must not inherit a previous application's task or lease.
        if (dashboard != null && (wanted?.packageName?.let { it != entry.packageName } == true)) resetChild()
        notification = null
        dashboardLaunch = dashboard
        fromPanel = requestedByPanel
        if (component != null) resetChild()
        component = null
        attachSession = null
        wanted = entry
        request++
        current?.let { launch(it, entry) }
    }

    fun openNotification(ticket: com.headswap.desk.notify.HuNotificationLaunch.Ticket) {
        resetChild()
        notification = ticket
        component = null
        attachSession = null
        dashboardLaunch = null
        fromPanel = false
        val entry = DesktopAppCatalog.Entry(ticket.action.packageName, "", ticket.action.packageName)
        wanted = entry
        request++
        current?.let { launch(it, entry) }
    }

    fun openComponent(entry: DesktopComponentEntry, attach: (Intent) -> Unit) {
        resetChild()
        notification = null
        dashboardLaunch = null
        fromPanel = false
        component = entry
        attachSession = attach
        val target = DesktopAppCatalog.Entry(entry.packageName, entry.componentName.className, entry.label)
        wanted = target
        request++
        current?.let { launch(it, target) }
    }

    fun ifComponentForeground(entry: DesktopComponentEntry, action: () -> Unit) {
        val output = current ?: return
        val serial = request
        if (component != entry) return
        work.execute {
            if (output.retired || request != serial || output.handle == 0) return@execute
            if (runCatching { EmbeddedSessionRegistry.taskState(uid, output.handle, entry.packageName) }.getOrNull() == 2)
                main.post { if (!output.retired && request == serial && component == entry) action() }
        }
    }

    // Called from the media Binder worker; it never waits on the UI thread or returns task data.
    fun isComponentForeground(entry: DesktopComponentEntry): Boolean {
        val serial = request
        val output = current ?: return false
        val handle = output.handle
        if (output.retired || handle <= 0 || component != entry) return false
        return runCatching { EmbeddedSessionRegistry.taskState(uid, handle, entry.packageName) }.getOrNull() == 2 &&
            !output.retired && output === current && output.handle == handle && component == entry && request == serial
    }

    /** Author reports pixels of its full child, which may use an app-specific render buffer. */
    fun viewportPixels(childPixels: Int, horizontalAxis: Boolean = false): Int {
        val buffer = current?.buffer ?: return childPixels
        val childAxis = if (horizontalAxis) buffer.width else buffer.height
        val parentAxis = if (horizontalAxis) view.width else view.height
        return ((childPixels.toLong() * parentAxis) / childAxis.coerceAtLeast(1)).toInt()
    }

    fun closeApp() {
        if (component == null) resetChild()
        home()
    }

    fun home() {
        lifecycle.closed()
        notification = null
        dashboardLaunch = null
        if (component != null) resetChild()
        component = null
        attachSession = null
        wanted = null
        request++
        onHome()
    }

    // Do not retain a provider's old tasks under the stock catalog or another app.
    private fun resetChild() {
        val output = current ?: return
        work.execute {
            if (output.retired) return@execute
            output.needsFreshChild = true
            runCatching { releaseChild(output) }.onFailure { Log.w(TAG, "Child release pending", it) }
        }
    }

    private fun releaseChild(output: Output) {
        lifecycle.closed()
        EmbeddedSessionRegistry.releaseOwnSurface(uid, output.token)
        output.handle = 0
        output.buffer = null
        output.appPackage = null
        output.dashboardTarget = null
        output.needsFreshChild = false
    }

    override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
        texture.setDefaultBufferSize(width, height)
        val output = Output(texture)
        current = output
        wanted?.let { launch(output, it) }
    }

    override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) {
        if (current?.texture === texture) refreshBuffer(width, height)
    }

    fun refreshBuffer(width: Int = view.width, height: Int = view.height) {
        val output = current ?: return
        val parent = activity.display?.displayId ?: return
        if (width <= 0 || height <= 0) return
        work.execute {
            val pkg = output.appPackage
            if (!output.retired && pkg != null) runCatching {
                configure(output, parent, pkg, width, height)
            }.onFailure { Log.w(TAG, "Viewport resize failed", it) }
        }
    }

    // Runs on the serial worker. Both the texture size and Android's child display have
    // to switch before input is mapped to the new coordinate space.
    private fun configure(output: Output, parent: Int, pkg: String, width: Int, height: Int) {
        if (output.needsFreshChild) releaseChild(output)
        val policy = EmbeddedSessionRegistry.renderConfig(parent, ownDesktop = ownDesktopProfile, packageName = pkg)
        val g = DesktopRenderPolicy.geometry(width, height, policy[0], policy[1] == 1)
        val next = Buffer(g[0], g[1], g[2])
        val previous = output.buffer
        output.texture.setDefaultBufferSize(next.width, next.height)
        try {
            if (output.handle == 0) {
                EmbeddedSessionRegistry.releaseOwnSurface(uid, output.token)
                output.handle = EmbeddedSessionRegistry.create(uid, output.surface, output.token,
                    parent, next.width, next.height, next.density, ownDesktop = ownDesktopProfile,
                    fullscreen = fullscreenDriveDeck, guidanceVisibility = guidanceVisibility)
            } else if (previous != next) {
                EmbeddedSessionRegistry.resize(uid, output.handle, next.width, next.height, next.density)
            }
            output.buffer = next
        } catch (error: Exception) {
            if (previous != null) output.texture.setDefaultBufferSize(previous.width, previous.height)
            throw error
        }
    }

    override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = lifecycle.frame()

    override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
        val output = current ?: return true
        current = null
        output.retired = true
        if (component != null) home()
        work.execute { retire(output) }
        return false // The consumer stays alive until the remote producer has released the Surface.
    }

    private fun retire(output: Output) {
        try {
            EmbeddedSessionRegistry.releaseOwnSurface(uid, output.token)
            output.surface.release()
            output.texture.release()
        } catch (error: Exception) {
            Log.w(TAG, "Waiting for desktop viewport release", error)
            work.schedule({ retire(output) }, 1, TimeUnit.SECONDS)
        }
    }

    private fun launch(output: Output, entry: DesktopAppCatalog.Entry, retry: Int = 0) {
        val serial = request
        val provider = component
        val publicLaunch = fromPanel
        val dashboard = dashboardLaunch
        val attach = attachSession
        val notificationTicket = notification
        val parent = activity.display?.displayId ?: -1
        val width = view.width
        val height = view.height
        work.execute {
            if (output.retired || request != serial) return@execute
            lifecycle.requested(entry.packageName, roleOf(entry.packageName)) // A retry of the same launch is ignored by the model.
            // Which start route was taken, for the field log when a start fails.
            val route = when {
                notificationTicket != null -> "notification"
                provider != null -> "component"
                dashboard != null -> "dashboard"
                publicLaunch -> "panel"
                else -> "shell"
            }
            try {
                if (notificationTicket != null) {
                    check(notificationTicket.current(activity))
                    configure(output, parent, entry.packageName, width, height)
                    check(request == serial && !output.retired && notificationTicket.current(activity))
                    EmbeddedSessionRegistry.launchNotification(activity, output.handle, notificationTicket)
                    output.appPackage = entry.packageName
                    awaitNotificationPlacement(output, entry, serial, SystemClock.elapsedRealtime() + 7_000)
                    return@execute
                }
                if (provider != null) {
                    configure(output, parent, entry.packageName, width, height)
                    EmbeddedSessionRegistry.launchDesktopComponent(activity, output.handle, provider) { intent, _ ->
                        check(request == serial && !output.retired)
                        checkNotNull(attach)(intent)
                    }
                    output.appPackage = entry.packageName
                    watchComponent(output, entry, serial, false, SystemClock.elapsedRealtime() + 7_000)
                    return@execute
                }
                if (dashboard != null) {
                    if (!dashboard.current()) {
                        Log.i("DriveBridgeSplit", "pane-launch-scope-ended")
                        return@execute
                    }
                    Log.i("DriveBridgeSplit", "pane-configure-start; width=$width; height=$height")
                    configure(output, parent, entry.packageName, width, height)
                    Log.i("DriveBridgeSplit", "pane-configure-complete")
                    if (request != serial || output.retired) return@execute
                    val target = ComponentName(entry.packageName, entry.className)
                    if (output.dashboardTarget == target &&
                        EmbeddedSessionRegistry.taskState(uid, output.handle, entry.packageName) == 2) {
                        lifecycle.placed()
                        main.post { if (!output.retired && request == serial) onOpened() }
                        return@execute
                    }
                    val start = { EmbeddedSessionRegistry.launchDashboardApp(activity, output.handle, dashboard.provider, target,
                            dashboard.allowTaskMove) { !output.retired && request == serial && dashboard.current() } }
                    val started = start()
                    if (started == EmbeddedSessionRegistry.DashboardStart.CONSENT_REQUIRED) {
                        Log.i("DriveBridgeSplit", "pane-task-move-consent-required")
                        main.post { if (!output.retired && request == serial && dashboard.current()) dashboard.needsConsent() }
                        return@execute
                    }
                    output.appPackage = entry.packageName
                    output.dashboardTarget = target
                    Log.i("DriveBridgeSplit", "pane-start-submitted")
                    val submitted = SystemClock.elapsedRealtime()
                    // Only a start that reuses the app's task may be repeated; a repeat never creates another task.
                    val repeat = if (started == EmbeddedSessionRegistry.DashboardStart.REUSES_TASK) start else null
                    awaitDashboardPlacement(output, entry, serial, submitted + 12000L, submitted, repeat)
                    return@execute
                }
                if (publicLaunch) {
                    configure(output, parent, entry.packageName, width, height)
                    if (request != serial || output.retired) return@execute
                    EmbeddedSessionRegistry.launchPanelApp(activity, output.handle, ComponentName(entry.packageName, entry.className))
                    output.appPackage = entry.packageName
                    main.post { if (!output.retired && request == serial) onOpened() }
                    return@execute
                }
                // The Shizuku producer runs as shell; it must not use a protected entry unavailable to this app.
                val pm = activity.packageManager
                val target = ComponentName(entry.packageName, entry.className)
                val info = pm.getActivityInfo(target, 0)
                val permission = info.permission
                check(info.enabled && info.exported && info.applicationInfo.enabled &&
                    (permission == null || pm.checkPermission(permission, activity.packageName) == PackageManager.PERMISSION_GRANTED))
                val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(entry.packageName)
                check(pm.queryIntentActivities(intent, 0).any { it.activityInfo?.name == entry.className })
                configure(output, parent, entry.packageName, width, height)
                if (request != serial || output.retired) return@execute
                EmbeddedSessionRegistry.launch(uid, output.handle, entry.packageName, entry.className)
                output.appPackage = entry.packageName
                main.post { if (!output.retired && request == serial) onOpened() }
            } catch (error: Exception) {
                if (dashboard != null) Log.i("DriveBridgeSplit", "pane-launch-failed; type=${error.javaClass.simpleName}")
                if (fullscreenDriveDeck && error is FullscreenSlotBusyException && retry < 10) {
                    main.postDelayed({
                        if (!output.retired && request == serial && current === output) launch(output, entry, retry + 1)
                    }, 150)
                    return@execute
                }
                if (!output.retired && request == serial) lifecycle.failed(AppLifecycle.Failure.START_REJECTED)
                com.headswap.desk.AppLog.e("DESKTOP APP start failed: route=$route package=${entry.packageName} retry=$retry", error)
                val message = failureText("Could not open “${entry.label}” on the desktop.")
                if (notificationTicket != null) Log.w(TAG, "Notification launch failed: ${error.javaClass.simpleName}")
                else Log.w(TAG, "Cannot open ${entry.key} on the owned desktop", error)
                main.post {
                    if (!output.retired && request == serial) {
                        if (fullscreenDriveDeck) { wanted = null; request++; resetChild() }
                        else if (dashboard != null) closeApp() else home()
                        onError(message)
                    }
                }
            }
        }
    }

    /** Priority role from the app's declared category and the default dialer; unknown when unreadable. */
    private fun roleOf(pkg: String): AppProfiles.Role? = runCatching {
        val dialer = activity.getSystemService(TelecomManager::class.java)?.defaultDialerPackage == pkg
        AppProfiles.role(activity.packageManager.getApplicationInfo(pkg, 0).category, dialer)
    }.getOrNull()

    /** Read before the pane closes the app, which ends the pane's link to its profile. */
    private fun failureText(base: String): String = PaneFailureText.of(base, lifecycle.profile())

    private fun awaitDashboardPlacement(output: Output, entry: DesktopAppCatalog.Entry, serial: Long, deadline: Long,
        submittedAt: Long, repeat: (() -> EmbeddedSessionRegistry.DashboardStart)?) {
        if (output.retired || current !== output || request != serial || output.handle <= 0) return
        val state = runCatching { EmbeddedSessionRegistry.placementState(uid, output.handle, entry.packageName) }.getOrNull()
        when (DashboardPlacement.decide(state, SystemClock.elapsedRealtime(), deadline, submittedAt, repeat != null)) {
            DashboardPlacement.Decision.REPEAT -> {
                // Another app kept or took the front while the start was pending. One more request,
                // within the same deadline; a rejected repeat leaves the original wait to decide.
                lifecycle.repeated()
                val again = runCatching { checkNotNull(repeat)() }.getOrNull()
                Log.i("DriveBridgeSplit", "pane-start-repeated; accepted=${again != null}")
                work.schedule({ awaitDashboardPlacement(output, entry, serial, deadline, submittedAt, null) },
                    250, TimeUnit.MILLISECONDS)
            }
            DashboardPlacement.Decision.CONFIRMED -> {
                lifecycle.placed()
                main.post {
                    Log.i("DriveBridgeSplit", "pane-placement-confirmed")
                    if (!output.retired && current === output && request == serial) onOpened()
                }
            }
            DashboardPlacement.Decision.WAIT -> work.schedule({
                awaitDashboardPlacement(output, entry, serial, deadline, submittedAt, repeat)
            }, 250, TimeUnit.MILLISECONDS)
            DashboardPlacement.Decision.EXPIRED -> main.post {
                if (!output.retired && current === output && request == serial) lifecycle.failed(AppLifecycle.Failure.PLACEMENT_TIMEOUT)
                Log.i("DriveBridgeSplit", "pane-placement-timeout; state=$state")
                if (!output.retired && current === output && request == serial) {
                    com.headswap.desk.AppLog.i("DESKTOP APP start failed: not-placed package=${entry.packageName}", false)
                    val message = failureText("Application did not appear in its desktop window.")
                    closeApp()
                    onError(message)
                }
            }
        }
    }

    private fun awaitNotificationPlacement(output: Output, entry: DesktopAppCatalog.Entry, serial: Long, deadline: Long) {
        if (output.retired || request != serial || output.handle <= 0) return
        val state = runCatching { EmbeddedSessionRegistry.taskState(uid, output.handle, entry.packageName) }.getOrNull()
        if (state == 2) {
            lifecycle.placed()
            main.post { if (!output.retired && request == serial) onOpened() }
        } else if (SystemClock.elapsedRealtime() >= deadline) {
            lifecycle.failed(AppLifecycle.Failure.PLACEMENT_TIMEOUT)
            main.post { if (!output.retired && request == serial) {
                wanted = null; request++
                onError("The notification application did not appear on the head unit screen.")
            } }
        } else work.schedule({ awaitNotificationPlacement(output, entry, serial, deadline) }, 200, TimeUnit.MILLISECONDS)
    }

    // Launch success alone does not prove placement. ActivityManager observations are
    // bounded by the existing task query; a crash/missing task returns to stock without relaunch.
    private fun watchComponent(output: Output, entry: DesktopAppCatalog.Entry, serial: Long,
        confirmed: Boolean, initialDeadline: Long, previousDelay: Long = 300) {
        if (output.retired || request != serial || output.handle <= 0) return
        val state = runCatching { EmbeddedSessionRegistry.taskState(uid, output.handle, entry.packageName) }.getOrNull()
        val leaseAlive = EmbeddedSessionRegistry.isComponentLeaseAlive(uid, output.handle)
        if (PanelPlacement.lost(confirmed, state, leaseAlive, SystemClock.elapsedRealtime() >= initialDeadline)) {
            lifecycle.failed(if (confirmed) AppLifecycle.Failure.LEFT_OWNED_DISPLAY else AppLifecycle.Failure.PLACEMENT_TIMEOUT)
            Log.w(TAG, "Panel placement lost: package=${entry.packageName} state=$state confirmed=$confirmed")
            main.post {
                if (!output.retired && request == serial) {
                    com.headswap.desk.AppLog.i("DESKTOP APP start failed: component-not-placed package=${entry.packageName}", false)
                    val message = failureText("Component “${entry.label}” exited or did not appear in its window.")
                    home()
                    onError(message)
                }
            }
            return
        }
        if (!confirmed && state == 2) {
            lifecycle.placed()
            main.post { if (!output.retired && request == serial) onOpened() }
        }
        val placed = confirmed || state == 2
        val delay = PanelPlacement.pollDelay(placed, state, previousDelay)
        work.schedule({ watchComponent(output, entry, serial, placed, initialDeadline, delay) },
            delay, TimeUnit.MILLISECONDS)
    }

    /** Snapshot only our output/request identity; never query another application's UI. */
    fun captureBackOwner(): () -> Boolean {
        val serial = request
        val output = current
        val entry = wanted
        return { request == serial && current === output && wanted === entry && output?.retired != true }
    }

    fun back() {
        motionQueue.barrier()
        val entry = wanted ?: return home()
        val output = current ?: return home()
        val serial = request
        work.execute {
            if (output.retired || output.handle <= 0) return@execute
            runCatching {
                EmbeddedSessionRegistry.back(uid, output.handle)
                // Back at an app's root can remove its last task, leaving the child display empty.
                work.schedule({
                    if (!output.retired) {
                        val state = runCatching { EmbeddedSessionRegistry.taskState(uid, output.handle, entry.packageName) }.getOrNull()
                        if (state == 0 || (fullscreenDriveDeck && state == 1)) {
                            main.post { if (!output.retired && request == serial) home() }
                        }
                    }
                }, 500, TimeUnit.MILLISECONDS)
            }.onFailure { Log.w(TAG, "Desktop Back failed", it) }
        }
    }

    private fun forwardTouch(event: MotionEvent): Boolean {
        val output = current ?: return false
        if (wanted == null || event.pointerCount !in 1..2 || event.actionMasked !in TOUCH_ACTIONS) return false
        val action = event.actionMasked
        val index = event.actionIndex
        val ids = IntArray(event.pointerCount) { event.getPointerId(it) }
        val xs = FloatArray(ids.size) { event.getX(it) }
        val ys = FloatArray(ids.size) { event.getY(it) }
        val width = view.width
        val height = view.height
        if (width <= 0 || height <= 0) return false
        val serial = request
        val coordinates = output.buffer ?: return true
        if (action == MotionEvent.ACTION_DOWN && output.handle > 0) onInputFocus()
        val arrivedNs = SystemClock.elapsedRealtimeNanos()
        val key = if (action == MotionEvent.ACTION_MOVE) listOf(output.token, serial, coordinates, width, height, ids.toList()) else null
        motionQueue.submit(key) {
            if (!output.retired && output === current && request == serial && output.buffer == coordinates && output.handle > 0) runCatching {
                val startedNs = SystemClock.elapsedRealtimeNanos()
                val buffer = coordinates
                for (i in xs.indices) {
                    xs[i] = (xs[i] * buffer.width / width).coerceIn(0f, (buffer.width - 1).toFloat())
                    ys[i] = (ys[i] * buffer.height / height).coerceIn(0f, (buffer.height - 1).toFloat())
                }
                var succeeded = false
                try {
                    EmbeddedSessionRegistry.touchPoints(uid, output.handle, action, index, ids, xs, ys)
                    succeeded = true
                } finally {
                    inputTiming.completed(serial, arrivedNs, startedNs, SystemClock.elapsedRealtimeNanos(), 0, succeeded)
                        ?.let { com.headswap.desk.AppLog.i(it + " coalescedMoves=${motionQueue.coalescedCount()}", false) }
                }
            }.onFailure { Log.w(TAG, "Desktop touch rejected", it) }
        }
        return true
    }

    private companion object {
        const val TAG = "HeadSwapDesktopPane"
        val main = Handler(Looper.getMainLooper())
        val work = Executors.newSingleThreadScheduledExecutor { r ->
            Thread(r, "headswap-desktop-pane").apply { isDaemon = true }
        }
        val TOUCH_ACTIONS = setOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP, MotionEvent.ACTION_MOVE,
            MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_POINTER_UP)
    }
}
