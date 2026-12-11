package com.headswap.desk.cluster

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.headswap.desk.notify.HuNotifications
import com.headswap.desk.aa.AaPrefs
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.TimeUnit

/** The system binds the listener only after a user's explicit notification-access grant. */
class ClusterNavigationListener : NotificationListenerService() {
    override fun onListenerConnected() {
        super.onListenerConnected()
        connected = this
        HuNotifications.listenerConnected()
    }
    override fun onListenerDisconnected() {
        if (connected === this) { connected = null; HuNotifications.listenerDisconnected() }
        super.onListenerDisconnected()
    }
    override fun onDestroy() {
        if (connected === this) { connected = null; HuNotifications.listenerDisconnected() }
        super.onDestroy()
    }
    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (connected === this) HuNotifications.posted(sbn)
    }
    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        if (connected === this) HuNotifications.removed(sbn)
    }
    companion object {
        @Volatile internal var connected: ClusterNavigationListener? = null
    }
}

/**
 * A single CarLife session owns these hints. No route text is stored on disk.
 * Guidance comes only from a navigation app that implements the generic adapter
 * ([NavigationAdapterClient]); no vendor-specific notification or screen parsing.
 */
internal class ClusterNavigationSource(
    context: Context,
    private val interest: () -> GuidanceInterest,
    private val emit: (ClusterNavigationHint?) -> Unit,
) {
    private val hudPrefs = AaPrefs(context.applicationContext)
    private val adapter = NavigationAdapterClient(context)
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadScheduledExecutor { Thread(it, "headswap-route-guidance").apply { isDaemon = true } }
    @Volatile private var closed = false
    @Volatile private var roadRevision = 0L
    private var adapterReading: NavigationAdapterClient.Reading? = null
    @Volatile private var deliveryRevision = 0L

    fun start() {
        check(!closed)
        worker.scheduleWithFixedDelay({ if (!closed) pollAdapter() }, 0, 500, TimeUnit.MILLISECONDS)
    }
    fun subscriptionChanged() = onWorker { pollAdapter() }
    fun streetNamesChanged() {
        roadRevision++
        onWorker {
            adapterReading = adapterReading?.let { it.copy(hint = it.hint?.copy(road = "")) }
            pollAdapter()
        }
    }

    private fun pollAdapter() {
        val token = interest()
        if (token.mode == GuidanceInterest.Mode.NONE) {
            adapterReading = null
            adapter.idle()
        } else {
            val revision = roadRevision
            val result = adapter.read(hudPrefs.metaNaviStreetNames)
            if (closed || interest() !== token || revision != roadRevision) return
            // While this adapter still owns the visible pane, failure clears guidance.
            adapterReading = result ?: adapterReading?.takeIf(adapter::isCurrent)?.copy(hint = null)
        }
        deliver()
    }

    private fun deliver() {
        val token = interest()
        val revision = roadRevision
        val delivery = ++deliveryRevision
        val reading = adapterReading
        val hint = if (token.mode == GuidanceInterest.Mode.NONE) null else reading?.hint
        main.post {
            if (closed || interest() !== token || deliveryRevision != delivery) return@post
            val valid = reading == null || adapter.isCurrent(reading)
            emit(if (!valid) null else if (hudPrefs.metaNaviStreetNames && revision == roadRevision) hint else hint?.copy(road = ""))
        }
    }
    private fun onWorker(action: () -> Unit) {
        if (closed) return
        try { worker.execute { if (!closed) action() } }
        catch (_: RejectedExecutionException) { /* session already stopped */ }
    }
    fun close() {
        closed = true
        adapter.close()
        worker.shutdownNow()
    }
}
