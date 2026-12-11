package com.headswap.desk.diag.telemetry

/**
 * Encodes a [MetricSummary] as one JSON object with a fixed key order. Every value is a number,
 * null, or the name of a schema enum, so the output cannot contain free-form text.
 * There is no export or upload here; a user-controlled local export is a separate, reviewed step.
 */
object TelemetryCodec {
    val KEYS = listOf(
        "v", "scenario", "session", "slot", "metric", "unit", "stage", "status", "unavailable",
        "startNs", "endNs", "end", "count", "rejectedOutOfOrder", "rejectedNegative", "retained",
        "sum", "min", "max", "p50", "p50Unavailable", "p95", "p95Unavailable",
    )

    fun encode(s: MetricSummary): String {
        val values = listOf<Any?>(
            s.schemaVersion, s.scenario, s.sessionOrdinal, s.slot, s.metric, s.metric.unit, s.metric.stage,
            s.status, s.unavailable, s.windowStartNs, s.windowEndNs, s.windowEnd, s.count,
            s.rejectedOutOfOrder, s.rejectedNegative, s.retainedSamples, s.sum, s.min, s.max,
            s.p50, s.p50Unavailable, s.p95, s.p95Unavailable,
        )
        check(values.size == KEYS.size)
        return KEYS.indices.joinToString(",", "{", "}") { i -> "\"${KEYS[i]}\":${value(values[i])}" }
    }

    private fun value(v: Any?): String = when (v) {
        null -> "null"
        is Int, is Long -> v.toString()
        is Enum<*> -> "\"${v.name}\""
        else -> throw IllegalArgumentException("Unsupported telemetry value type")
    }
}
