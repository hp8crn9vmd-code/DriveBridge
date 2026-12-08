package com.headswap.desk.dex

private const val EVENTS = 200_000
private const val WARMUP_PAIRS = 6
private const val MEASURED_PAIRS = 12
@Volatile private var sink = 0L

private data class Sample(val ns: Long, val reports: Int, val checksum: Long)

private fun measure(candidate: Boolean): Sample {
    val old = if (!candidate) BaselineDiagnostics("benchmark") else null
    val next = if (candidate) DesktopInputDiagnostics("benchmark") else null
    next?.begin(1)
    old?.begin(1)
    var reports = 0
    var checksum = 0L
    val start = System.nanoTime()
    for (i in 0 until EVENTS) {
        val arrived = i * 10_000_000L
        val started = arrived + (i % 101) * 10_000L
        val finished = started + 100_000L + (i % 29) * 10_000L
        val depth = i % 8
        val ok = i % 1000 != 0
        val report = if (candidate) next!!.completed(1, arrived, started, finished, depth, ok)
            else old!!.completed(1, arrived, started, finished, depth, ok)
        if (report != null) { reports++; checksum += report.length }
    }
    val elapsed = System.nanoTime() - start
    sink = checksum
    check(reports == 399) { "unexpected report count: $reports" }
    return Sample(elapsed, reports, checksum)
}

fun main() {
    repeat(WARMUP_PAIRS) { i -> measure(i % 2 == 0); measure(i % 2 != 0) }
    println("pair,order,baseline_ns,candidate_ns,baseline_reports,candidate_reports,baseline_checksum,candidate_checksum")
    repeat(MEASURED_PAIRS) { i ->
        val candidateFirst = i % 2 == 1
        val first = measure(candidateFirst)
        val second = measure(!candidateFirst)
        val old = if (candidateFirst) second else first
        val next = if (candidateFirst) first else second
        println("${i + 1},${if (candidateFirst) "candidate-first" else "baseline-first"},${old.ns},${next.ns},${old.reports},${next.reports},${old.checksum},${next.checksum}")
    }
}
