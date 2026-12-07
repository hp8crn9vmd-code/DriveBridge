package com.headswap.desk.diag

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.Debug
import android.os.Process
import android.os.SystemClock

/** Invoke on a low-frequency background worker, never a video/input/UI thread. */
internal class ResourceProbe(context: Context) {
    private val activity = context.applicationContext.getSystemService(ActivityManager::class.java)
    private val observations = ResourceObservation()

    @Synchronized fun reset() = observations.reset()

    @Synchronized fun sample(): ResourceObservation.Sample {
        val beganNs = SystemClock.elapsedRealtimeNanos()
        val pss = runCatching { Debug.getPss() }.getOrNull()
        val rss = if (Build.VERSION.SDK_INT >= 35) runCatching { Debug.getRss() }.getOrNull() else null
        val available = runCatching {
            activity?.let { manager ->
                ActivityManager.MemoryInfo().also { manager.getMemoryInfo(it) }.availMem
                    .takeIf { it >= 0 }?.div(1024L)
            }
        }.getOrNull()
        val elapsed = SystemClock.elapsedRealtime()
        val cpu = runCatching { Process.getElapsedCpuTime() }.getOrNull()
        val duration = SystemClock.elapsedRealtimeNanos() - beganNs
        return observations.observe(elapsed, cpu, pss, available, rss, duration)
    }
}
