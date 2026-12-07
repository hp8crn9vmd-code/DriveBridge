package com.headswap.desk.diag

import android.app.ActivityManager
import android.content.Context
import android.os.Debug
import android.os.Process
import android.os.SystemClock

/** Invoke on a low-frequency background worker, never a video/input/UI thread. */
internal class ResourceProbe(context: Context) {
    private val activity = context.applicationContext.getSystemService(ActivityManager::class.java)
    private val observations = ResourceObservation()

    @Synchronized fun reset() = observations.reset()

    @Synchronized fun sample(): ResourceObservation.Sample {
        val pss = runCatching { Debug.getPss() }.getOrNull()
        val available = runCatching {
            activity?.let { manager ->
                ActivityManager.MemoryInfo().also { manager.getMemoryInfo(it) }.availMem
                    .takeIf { it >= 0 }?.div(1024L)
            }
        }.getOrNull()
        val elapsed = SystemClock.elapsedRealtime()
        val cpu = runCatching { Process.getElapsedCpuTime() }.getOrNull()
        return observations.observe(elapsed, cpu, pss, available)
    }
}
