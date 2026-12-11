package com.headswap.desk.diag.telemetry

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class TelemetryFileSinkTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun summaries(n: Int, ordinal: Int = 0): List<MetricSummary> {
        val s = TelemetrySession(Scenario.B10, ordinal)
        for (i in 0 until n) s.record(Metric.PROCESS_PSS, i % TelemetrySchema.MAX_SLOTS, i.toLong(), 1_000L + i)
        return s.close(n.toLong())
    }

    private fun dir() = File(tmp.root, "telemetry")

    @Test fun disabledByDefaultCallerChoiceCreatesNothing() {
        val sink = TelemetryFileSink(dir(), enabled = false)
        assertEquals(0, sink.append(summaries(3)))
        assertFalse(dir().exists())
        assertTrue(sink.files().isEmpty())
    }

    @Test fun enabledWritesOneValidatedJsonLinePerSummary() {
        val sink = TelemetryFileSink(dir(), enabled = true)
        val batch = summaries(3)
        assertEquals(batch.size, sink.append(batch))
        val lines = sink.files().single().readLines()
        assertEquals(batch.size, lines.size)
        for ((line, summary) in lines.zip(batch)) {
            assertTrue(line, TelemetryFileSink.LINE.matches(line))
            assertEquals(TelemetryCodec.encode(summary), line)
            assertEquals("PROCESS_PSS", JSONObject(line).getString("metric"))
        }
        assertEquals("telemetry-v1.jsonl", sink.files().single().name)
    }

    @Test fun appendsAcrossBatchesWithoutRewriting() {
        val sink = TelemetryFileSink(dir(), enabled = true)
        sink.append(summaries(1, ordinal = 0))
        sink.append(summaries(1, ordinal = 1))
        val sessions = sink.files().single().readLines().map { JSONObject(it).getInt("session") }
        assertEquals(listOf(0, 1), sessions)
    }

    @Test fun rotationKeepsTotalStorageBounded() {
        val sink = TelemetryFileSink(dir(), enabled = true, maxBytes = 1_024, maxFiles = 2)
        repeat(40) { sink.append(summaries(1, ordinal = it)) }
        val files = sink.files()
        assertEquals(2, files.size)
        assertEquals(listOf("telemetry-v1.jsonl", "telemetry-v1.1.jsonl"), files.map { it.name })
        for (f in files) assertTrue("${f.name} ${f.length()}", f.length() <= 1_024)
        assertEquals(2, dir().listFiles()!!.size)
        // Newest data is in the current file; the oldest sessions were discarded.
        val newest = files[0].readLines().map { JSONObject(it).getInt("session") }
        assertEquals(39, newest.last())
        val kept = files.flatMap { it.readLines() }.map { JSONObject(it).getInt("session") }.toSet()
        assertFalse(0 in kept)
    }

    @Test fun clearRemovesAllExportFiles() {
        val sink = TelemetryFileSink(dir(), enabled = true, maxBytes = 1_024, maxFiles = 3)
        repeat(20) { sink.append(summaries(1, ordinal = it)) }
        assertTrue(sink.files().isNotEmpty())
        sink.clear()
        assertTrue(sink.files().isEmpty())
        assertEquals(0, dir().listFiles()!!.size)
    }

    @Test fun lineFormatRejectsTextAndUnknownShapes() {
        val ok = TelemetryCodec.encode(summaries(1).single())
        assertTrue(TelemetryFileSink.LINE.matches(ok))
        for (bad in listOf(
            """{"metric":"com.example.app"}""",
            """{"metric":"PROCESS_PSS","note":"hello world"}""",
            """{"v":1,"x":{"y":1}}""",
            """{"v":1.5}""",
            """{"v":1,}""",
            """{}""",
            ok + "\n" + ok,
        )) assertFalse(bad, TelemetryFileSink.LINE.matches(bad))
    }

    @Test fun boundsAreValidated() {
        assertThrows(IllegalArgumentException::class.java) { TelemetryFileSink(dir(), true, maxBytes = 1_023) }
        assertThrows(IllegalArgumentException::class.java) { TelemetryFileSink(dir(), true, maxFiles = 0) }
        assertThrows(IllegalArgumentException::class.java) { TelemetryFileSink(dir(), true, maxFiles = 9) }
    }

    @Test fun exportCopiesOldestFirstAndSkipsForeignLines() {
        val sink = TelemetryFileSink(dir(), enabled = true, maxBytes = 1_024, maxFiles = 2)
        repeat(12) { sink.append(summaries(1, ordinal = it)) }
        sink.files()[0].appendText("{\"pkg\":\"com.example.private\"}\nnot json\n")
        val target = File(tmp.root, "share/export.jsonl")
        val stored = sink.files().flatMap { it.readLines() }.count { TelemetryFileSink.LINE.matches(it) }
        assertEquals(stored, sink.exportTo(target))
        val sessions = target.readLines().map { JSONObject(it).getInt("session") }
        assertEquals(sessions.sorted(), sessions)
        assertEquals(11, sessions.last())
        assertFalse(target.readText().contains("example"))
    }

    @Test fun exportWithNothingStoredLeavesNoFile() {
        val target = File(tmp.root, "export.jsonl")
        assertEquals(0, TelemetryFileSink(dir(), enabled = true).exportTo(target))
        assertFalse(target.exists())
    }
}
