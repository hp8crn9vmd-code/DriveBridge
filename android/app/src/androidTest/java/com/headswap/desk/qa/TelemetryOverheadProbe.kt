package com.headswap.desk.qa

import android.app.Activity
import android.app.Instrumentation
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import com.headswap.desk.diag.telemetry.MetricSummary
import com.headswap.desk.diag.telemetry.TelemetryCollector
import com.headswap.desk.diag.telemetry.TelemetryFileSink
import java.io.File
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * DB-P02 overhead: cost of the telemetry hooks per simulated event (one receiver touch, one
 * encoded-frame outcome, one video write and one input event), compared with the same loop
 * without telemetry calls (the baseline, identical to the hook sites before EV-172).
 *
 * Variants run interleaved round by round so drift affects them alike:
 * - BASELINE: timestamps only, no telemetry call.
 * - OFF: the shipped default; hooks on a collector that is switched off.
 * - ON_MEMORY: switched on, windows discarded (aggregation cost only).
 * - ON_FILE: switched on, windows appended to files by one background writer, as in the app.
 *
 * Uses its own collector instances, so the app's stored choice and files are never touched.
 * There is no pass/fail budget in the plan; the probe reports numbers and fails only on errors.
 */
internal object TelemetryOverheadProbe {
    private const val ROUNDS = 31
    private const val ITERATIONS = 20_000
    private const val WARMUP_ROUNDS = 5

    @Volatile private var blackhole = 0L

    private enum class Variant { BASELINE, OFF, ON_MEMORY, ON_FILE }

    @JvmStatic fun run(test: Instrumentation) {
        val result = Bundle()
        var code = Activity.RESULT_CANCELED
        // The probe runs in the target process, so only the target package's storage is writable.
        val dir = File(test.targetContext.cacheDir, "telemetry-overhead")
        val writer = Executors.newSingleThreadExecutor { r -> Thread(r, "overhead-writer").apply { isDaemon = true } }
        var linesWritten = 0
        var writeFailure: String? = null
        var stage = "setup"
        try {
            dir.deleteRecursively()
            val sink = TelemetryFileSink(dir, enabled = true)
            val collectors = mapOf(
                Variant.OFF to TelemetryCollector(emit = {}),
                Variant.ON_MEMORY to TelemetryCollector(emit = {}).also { it.setEnabled(true, now()) },
                Variant.ON_FILE to TelemetryCollector(emit = { batch: List<MetricSummary> ->
                    writer.execute {
                        try { linesWritten += sink.append(batch) } catch (e: Exception) { writeFailure = e.javaClass.simpleName }
                    }
                }).also { it.setEnabled(true, now()) },
            )
            val owner = Any()
            for (c in collectors.values) c.sessionStarted(owner, now())
            stage = "measure"
            val perEvent = Variant.entries.associateWith { ArrayList<Double>(ROUNDS) }
            repeat(WARMUP_ROUNDS + ROUNDS) { round ->
                for (variant in Variant.entries) {
                    val ns = loop(collectors[variant], owner)
                    if (round >= WARMUP_ROUNDS) perEvent.getValue(variant) += ns.toDouble() / ITERATIONS
                }
            }
            stage = "flush"
            for (c in collectors.values) c.sessionEnded(owner, now())
            writer.shutdown()
            check(writer.awaitTermination(30, TimeUnit.SECONDS)) { "writer did not finish" }
            check(writeFailure == null) { "write" }
            check(linesWritten > 0) { "lines" }
            stage = "report"

            val base = median(perEvent.getValue(Variant.BASELINE))
            result.putString("device", "${Build.MANUFACTURER} ${Build.MODEL} API ${Build.VERSION.SDK_INT} ${Build.HARDWARE}")
            result.putString("method", "rounds=$ROUNDS warmup=$WARMUP_ROUNDS iterations=$ITERATIONS; " +
                "one event = touch + frame outcome + video write + input hooks; ns per event, median and p90 of round means")
            for ((variant, values) in perEvent) {
                val m = median(values)
                result.putString(variant.name, String.format(Locale.ROOT,
                    "median=%.1fns p90=%.1fns deltaVsBaseline=%.1fns", m, percentile(values, 90), m - base))
            }
            result.putString("onFileLines", linesWritten.toString())
            code = Activity.RESULT_OK
        } catch (e: Exception) {
            // Fixed codes only; no free-form message in evidence.
            result.putString("error", "${e.javaClass.simpleName} stage=$stage write=${writeFailure ?: "none"} lines=$linesWritten")
        } finally {
            writer.shutdownNow()
            dir.deleteRecursively()
        }
        test.finish(code, result)
    }

    private fun loop(collector: TelemetryCollector?, owner: Any): Long {
        var acc = 0L
        val start = SystemClock.elapsedRealtimeNanos()
        for (i in 0 until ITERATIONS) {
            val t = SystemClock.elapsedRealtimeNanos()
            acc += t
            if (collector != null) {
                collector.touch(owner, t)
                collector.videoFrame(owner, t, dropped = false)
                collector.videoWrite(owner, t)
                collector.input(t, t, t, true)
            }
        }
        val elapsed = SystemClock.elapsedRealtimeNanos() - start
        blackhole += acc
        return elapsed
    }

    private fun now() = SystemClock.elapsedRealtimeNanos()

    private fun median(values: List<Double>) = percentile(values, 50)

    /** Nearest rank, as in the telemetry schema. */
    private fun percentile(values: List<Double>, q: Int): Double {
        val sorted = values.sorted()
        val rank = (q * sorted.size + 99) / 100
        return sorted[maxOf(rank, 1) - 1]
    }
}
