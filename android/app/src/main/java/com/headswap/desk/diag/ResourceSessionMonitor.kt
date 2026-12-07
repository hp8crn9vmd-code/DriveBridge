package com.headswap.desk.diag

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.headswap.desk.AppLog
import java.util.Locale
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.TimeUnit

/** One worker per BridgeService lifetime. The main thread owns session changes and publication. */
internal class ResourceSessionMonitor(context: Context) {
    private val appContext = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private val worker = ScheduledThreadPoolExecutor(1) { runnable ->
        Thread(runnable, "db-resource-sampler").apply { isDaemon = true }
    }.apply { removeOnCancelPolicy = true }
    private val loop = ResourceSamplingLoop<ResourceObservation.Sample>(
        schedule = { delay, action ->
            val future = worker.schedule(Runnable { action() }, delay, TimeUnit.MILLISECONDS)
            val cancel: () -> Unit = { future.cancel(false); Unit }
            cancel
        },
        dispatch = { action -> main.post { action() }; Unit }
    )

    fun start() {
        val probe = ResourceProbe(appContext)
        loop.start(probe::sample) { sample ->
            val cpu = sample?.cpuPercentOfOneCore?.let { String.format(Locale.ROOT, "%.2f", it) } ?: "unavailable"
            AppLog.i("DB RESOURCE v1 scope=host_process " +
                "pssKiB=${sample?.pssKiB ?: "unavailable"} " +
                "rssKiB=${sample?.rssKiB ?: "unavailable"} " +
                "probeDurationNs=${sample?.probeDurationNs ?: "unavailable"} " +
                "availableSystemKiB=${sample?.availableSystemKiB ?: "unavailable"} " +
                "cpuPercentOfOneCore=$cpu cpuWindowMs=${sample?.cpuWindowMs ?: "unavailable"}", false)
        }
    }

    fun stop() = loop.stop()

    fun close() {
        loop.close()
        worker.shutdown()
    }
}
