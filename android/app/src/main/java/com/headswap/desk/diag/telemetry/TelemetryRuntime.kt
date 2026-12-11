package com.headswap.desk.diag.telemetry

import android.content.Context
import android.os.SystemClock
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * App-wide entry point for local performance measurements (DB-P02 contract step 3).
 *
 * Off by default; the user turns it on in Settings. When on, completed windows are appended by a
 * single background thread to [TelemetryFileSink] files under noBackupFilesDir. Nothing is sent
 * anywhere. Turning it off discards the open session and deletes the files.
 */
object TelemetryRuntime {
    private const val PREFS = "telemetry"
    private const val KEY_ENABLED = "local_export"

    @Volatile private var dir: java.io.File? = null
    private val writer: ExecutorService by lazy {
        Executors.newSingleThreadExecutor { r -> Thread(r, "telemetry-writer").apply { isDaemon = true } }
    }

    val collector = TelemetryCollector(emit = ::enqueue)

    /** Reads the stored choice once; safe to call from any component's onCreate. */
    fun init(ctx: Context) {
        if (dir != null) return
        val app = ctx.applicationContext
        synchronized(this) {
            if (dir != null) return
            dir = TelemetryFileSink.directory(app)
            collector.setEnabled(prefs(app).getBoolean(KEY_ENABLED, false), SystemClock.elapsedRealtimeNanos())
        }
    }

    fun isEnabled(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_ENABLED, false)

    fun setEnabled(ctx: Context, on: Boolean) {
        init(ctx)
        prefs(ctx).edit().putBoolean(KEY_ENABLED, on).apply()
        collector.setEnabled(on, SystemClock.elapsedRealtimeNanos())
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

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
