package com.headswap.desk.diag.telemetry

import android.content.Context
import android.os.SystemClock
import android.os.Debug
import android.system.Os
import android.system.OsConstants
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/**
 * App-wide entry point for local performance measurements (DB-P02 contract step 3).
 *
 * Off by default; the user turns it on in Settings. When on, completed windows are appended by a
 * single background thread to [TelemetryFileSink] files under noBackupFilesDir. Nothing is sent
 * anywhere. Turning it off discards the open session and deletes the files.
 *
 * While on and a session is open, the same thread samples process PSS and RSS every
 * [TelemetrySchema.DEFAULT_WINDOW_NS]; while off, no sampling task is scheduled.
 */
object TelemetryRuntime {
    private const val PREFS = "telemetry"
    private const val KEY_ENABLED = "local_export"

    @Volatile private var dir: java.io.File? = null
    private val writer: ScheduledExecutorService by lazy {
        Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "telemetry-writer").apply { isDaemon = true } }
    }
    private var sampling: ScheduledFuture<*>? = null

    val collector = TelemetryCollector(emit = ::enqueue)

    /** Reads the stored choice once; safe to call from any component's onCreate. */
    fun init(ctx: Context) {
        if (dir != null) return
        val app = ctx.applicationContext
        synchronized(this) {
            if (dir != null) return
            dir = TelemetryFileSink.directory(app)
            val on = prefs(app).getBoolean(KEY_ENABLED, false)
            collector.setEnabled(on, SystemClock.elapsedRealtimeNanos())
            updateSampling(on)
        }
    }

    fun isEnabled(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_ENABLED, false)

    fun setEnabled(ctx: Context, on: Boolean) {
        init(ctx)
        prefs(ctx).edit().putBoolean(KEY_ENABLED, on).apply()
        collector.setEnabled(on, SystemClock.elapsedRealtimeNanos())
        updateSampling(on)
        if (!on) {
            val target = dir ?: return
            writer.execute { TelemetryFileSink(target, enabled = true).clear() }
        }
    }

    private fun enqueue(summaries: List<MetricSummary>) {
        val target = dir ?: return
        writer.execute {
            // The choice may have been turned off after this batch was queued.
            if (!collector.enabled) return@execute
            try {
                TelemetryFileSink(target, enabled = true).append(summaries)
            } catch (_: java.io.IOException) {
                // Storage full or unavailable: drop this batch; measurements never affect projection.
            }
        }
    }

    @Synchronized private fun updateSampling(on: Boolean) {
        if (!on) { sampling?.cancel(false); sampling = null; return }
        if (sampling != null) return
        val periodMs = TelemetrySchema.DEFAULT_WINDOW_NS / 1_000_000
        sampling = writer.scheduleWithFixedDelay(::sampleMemory, periodMs, periodMs, TimeUnit.MILLISECONDS)
    }

    private fun sampleMemory() {
        if (!collector.active) return
        val pss = try { Debug.getPss().takeIf { it > 0 } } catch (_: RuntimeException) { null }
        collector.processMemory(SystemClock.elapsedRealtimeNanos(), pss, rssKiB())
    }

    /** Resident set from the second field of /proc/self/statm, in KiB. */
    private fun rssKiB(): Long? = try {
        val pages = File("/proc/self/statm").readText().trim().split(' ')[1].toLong()
        pages * Os.sysconf(OsConstants._SC_PAGESIZE) / 1024
    } catch (_: Exception) { null }

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
