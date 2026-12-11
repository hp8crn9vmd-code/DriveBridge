package com.headswap.desk.diag.telemetry

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class TelemetrySessionTest {
    private val ms = 1_000_000L
    private val window = 5_000 * ms

    private fun session(capacity: Int = TelemetrySchema.DEFAULT_WINDOW_CAPACITY) =
        TelemetrySession(Scenario.B07, ordinal = 3, windowNs = window, capacity = capacity)

    // Missing vs zero

    @Test fun zeroIsAMeasuredValueNotMissing() {
        val s = session()
        assertTrue(s.record(Metric.INPUT_ERRORS, null, 0, 0))
        val out = s.close(1 * ms).single()
        assertEquals(SummaryStatus.MEASURED, out.status)
        assertNull(out.unavailable)
        assertEquals(1L, out.count)
        assertEquals(0L, out.sum)
        assertEquals(0L, out.p50)
    }

    @Test fun unmeasuredMetricIsUnavailableWithTypedReasonAndNoValues() {
        val s = session()
        s.markUnavailable(Metric.PROCESS_PSS, null, UnavailableReason.NOT_SUPPORTED)
        val out = s.close(1 * ms).single()
        assertEquals(SummaryStatus.UNAVAILABLE, out.status)
        assertEquals(UnavailableReason.NOT_SUPPORTED, out.unavailable)
        assertEquals(0L, out.count)
        assertNull(out.sum); assertNull(out.min); assertNull(out.max); assertNull(out.p50); assertNull(out.p95)
    }

    @Test fun anObservationReplacesAnEarlierUnavailableDeclarationButNotTheReverse() {
        val s = session()
        s.markUnavailable(Metric.PROCESS_RSS, 0, UnavailableReason.PERMISSION_DENIED)
        s.record(Metric.PROCESS_RSS, 0, 10, 2048)
        s.markUnavailable(Metric.PROCESS_RSS, 0, UnavailableReason.NOT_OBSERVED)
        val out = s.close(20).single()
        assertEquals(SummaryStatus.MEASURED, out.status)
        assertEquals(2048L, out.max)
    }

    @Test fun statisticLevelReasonsCannotBeDeclaredForAWholeMetric() {
        val s = session()
        assertThrows(IllegalArgumentException::class.java) {
            s.markUnavailable(Metric.PROCESS_PSS, null, UnavailableReason.INSUFFICIENT_SAMPLES)
        }
        assertThrows(IllegalArgumentException::class.java) {
            s.markUnavailable(Metric.PROCESS_PSS, null, UnavailableReason.OVER_CAPACITY)
        }
    }

    // Percentile definition

    @Test fun nearestRankPercentileDefinition() {
        val values = LongArray(20) { (it + 1).toLong() } // 1..20
        assertEquals(10L, TelemetrySession.nearestRank(values, 50)) // rank ceil(10.0) = 10
        assertEquals(19L, TelemetrySession.nearestRank(values, 95)) // rank ceil(19.0) = 19
        assertEquals(20L, TelemetrySession.nearestRank(values, 100))
        assertEquals(1L, TelemetrySession.nearestRank(longArrayOf(1, 2, 3), 1)) // rank ceil(0.03) = 1
        assertEquals(2L, TelemetrySession.nearestRank(longArrayOf(1, 2, 3), 50)) // rank ceil(1.5) = 2
    }

    @Test fun p95RequiresTwentySamplesAndUsesUnsortedInputCorrectly() {
        val s = session()
        for (i in 0 until 19) s.record(Metric.TOUCH_TO_NEXT_WRITE, null, i * ms, (19 - i) * ms)
        val short = s.close(100 * ms).single()
        assertNull(short.p95)
        assertEquals(UnavailableReason.INSUFFICIENT_SAMPLES, short.p95Unavailable)
        assertEquals(10 * ms, short.p50)

        val t = session()
        for (i in 0 until 20) t.record(Metric.TOUCH_TO_NEXT_WRITE, null, i * ms, (20 - i) * ms)
        val full = t.close(100 * ms).single()
        assertEquals(19 * ms, full.p95)
        assertNull(full.p95Unavailable)
        assertEquals(1 * ms, full.min)
        assertEquals(20 * ms, full.max)
        assertEquals(210 * ms, full.sum)
    }

    // Partial-window flush

    @Test fun elapsedWindowsAreEmittedAndThePartialWindowIsFlushedOnClose() {
        val s = session()
        s.record(Metric.VIDEO_WRITE_INTERVAL, null, 0, 33 * ms)
        s.record(Metric.VIDEO_WRITE_INTERVAL, null, 4_999 * ms, 34 * ms)
        assertTrue(s.drain().isEmpty())
        s.record(Metric.VIDEO_WRITE_INTERVAL, null, 5_000 * ms, 40 * ms) // closes the first window
        val first = s.drain().single()
        assertEquals(WindowEnd.ELAPSED, first.windowEnd)
        assertEquals(2L, first.count)
        assertEquals(0L, first.windowStartNs)
        assertEquals(5_000 * ms, first.windowEndNs)

        val partial = s.close(6_000 * ms).single()
        assertEquals(WindowEnd.SESSION_CLOSED, partial.windowEnd)
        assertEquals(1L, partial.count)
        assertEquals(5_000 * ms, partial.windowStartNs)
        assertEquals(6_000 * ms, partial.windowEndNs)
        assertTrue(s.close(7_000 * ms).isEmpty())
        assertThrows(IllegalStateException::class.java) { s.record(Metric.INPUT_ERRORS, null, 8_000 * ms, 1) }
    }

    // Session replacement

    @Test fun replacingASessionReportsTheOldPartialWindowAndTheNewSessionInheritsNothing() {
        val r = TelemetryRecorder(windowNs = window)
        assertTrue(r.start(Scenario.B12, 0).isEmpty())
        val old = r.current!!
        old.record(Metric.INPUT_QUEUE_WAIT, null, 1 * ms, 128 * ms)
        val replaced = r.start(Scenario.B12, 2 * ms).single()
        assertEquals(WindowEnd.SESSION_REPLACED, replaced.windowEnd)
        assertEquals(0, replaced.sessionOrdinal)
        assertEquals(128 * ms, replaced.max)

        val fresh = r.current!!
        assertEquals(1, fresh.ordinal)
        fresh.record(Metric.INPUT_QUEUE_WAIT, null, 3 * ms, 1 * ms)
        val next = r.stop(4 * ms).single()
        assertEquals(1, next.sessionOrdinal)
        assertEquals(1L, next.count)
        assertEquals(1 * ms, next.max) // the old 128 ms spike is not inherited
        assertNull(r.current)
    }

    // Invalid time order and invalid values

    @Test fun samplesOlderThanTheLastAcceptedSampleAreRejectedAndCounted() {
        val s = session()
        assertTrue(s.record(Metric.FRAME_AGE_AT_WRITE, null, 100 * ms, 20 * ms))
        assertFalse(s.record(Metric.FRAME_AGE_AT_WRITE, null, 99 * ms, 999 * ms))
        assertTrue(s.record(Metric.FRAME_AGE_AT_WRITE, null, 100 * ms, 30 * ms)) // equal time is allowed
        assertTrue(s.record(Metric.FRAME_AGE_AT_WRITE, 1, 50 * ms, 10 * ms)) // other slot, own clock
        val out = s.close(200 * ms).associateBy { it.slot }
        assertEquals(2L, out[null]!!.count)
        assertEquals(1L, out[null]!!.rejectedOutOfOrder)
        assertEquals(30 * ms, out[null]!!.max)
        assertEquals(0L, out[1]!!.rejectedOutOfOrder)
    }

    @Test fun negativeValuesAreRejectedAndCountedAndAnAllRejectedWindowIsNotMeasured() {
        val s = session()
        assertFalse(s.record(Metric.PROCESS_CPU_TIME, null, 0, -1))
        val out = s.close(1).single()
        assertEquals(SummaryStatus.UNAVAILABLE, out.status)
        assertEquals(UnavailableReason.NOT_OBSERVED, out.unavailable)
        assertEquals(1L, out.rejectedNegative)
        assertEquals(0L, out.count)
    }

    // Bounded memory

    @Test fun beyondCapacityExactAggregatesRemainAndPercentilesBecomeUnavailable() {
        val s = session(capacity = 8)
        for (i in 0 until 30) s.record(Metric.INPUT_INJECTION, null, i.toLong(), i.toLong())
        val out = s.close(100).single()
        assertEquals(30L, out.count)
        assertEquals(8, out.retainedSamples)
        assertEquals(0L, out.min)
        assertEquals(29L, out.max)
        assertEquals(435L, out.sum)
        assertNull(out.p50); assertNull(out.p95)
        assertEquals(UnavailableReason.OVER_CAPACITY, out.p50Unavailable)
        assertEquals(UnavailableReason.OVER_CAPACITY, out.p95Unavailable)
    }

    @Test fun slotsAndCapacityAreBounded() {
        val s = session()
        assertThrows(IllegalArgumentException::class.java) { s.record(Metric.APP_FIRST_FRAME, -1, 0, 1) }
        assertThrows(IllegalArgumentException::class.java) {
            s.record(Metric.APP_FIRST_FRAME, TelemetrySchema.MAX_SLOTS, 0, 1)
        }
        assertTrue(s.record(Metric.APP_FIRST_FRAME, TelemetrySchema.MAX_SLOTS - 1, 0, 1))
        assertThrows(IllegalArgumentException::class.java) { session(capacity = 0) }
        assertThrows(IllegalArgumentException::class.java) { session(capacity = 65_537) }
    }

    @Test fun sumOverflowIsReportedAsUnknownNotWrapped() {
        val s = session()
        s.record(Metric.PROCESS_CPU_TIME, null, 0, Long.MAX_VALUE)
        s.record(Metric.PROCESS_CPU_TIME, null, 1, 1)
        val out = s.close(2).single()
        assertNull(out.sum)
        assertEquals(Long.MAX_VALUE, out.max)
    }

    // Privacy rejection

    @Test fun summaryTypeCannotCarryText() {
        val textTypes = setOf(String::class.java, CharSequence::class.java, Any::class.java)
        for (field in MetricSummary::class.java.declaredFields) {
            assertFalse("${field.name} can hold text", field.type in textTypes)
            assertFalse("${field.name} is a collection", Collection::class.java.isAssignableFrom(field.type))
        }
    }

    @Test fun encodedSummaryHasOnlyFixedKeysEnumNamesAndNumbers() {
        val s = session()
        for (i in 0 until 25) s.record(Metric.TOUCH_TO_NEXT_WRITE, 2, i * ms, i * ms)
        s.markUnavailable(Metric.PROCESS_PSS, null, UnavailableReason.PERMISSION_DENIED)
        for (summary in s.close(30 * ms)) {
            val line = TelemetryCodec.encode(summary)
            assertTrue(line, line.matches(Regex("""\{("[A-Za-z0-9]+":("[A-Z0-9_]+"|-?\d+|null),?)+\}""")))
            val json = JSONObject(line)
            assertEquals(TelemetryCodec.KEYS.toSet(), json.keys().asSequence().toSet())
            assertEquals(TelemetryCodec.KEYS.size, json.length())
            assertEquals(TelemetrySchema.VERSION, json.getInt("v"))
            assertEquals("B07", json.getString("scenario"))
            assertEquals(summary.metric.unit.name, json.getString("unit"))
        }
    }

    @Test fun everyMetricHasExactlyOneUnitAndStage() {
        assertEquals(Metric.entries.size, Metric.entries.map { it.name }.toSet().size)
        assertEquals(MetricUnit.NANOSECONDS, Metric.TOUCH_TO_NEXT_WRITE.unit)
        assertEquals(Stage.TRANSPORT, Metric.TOUCH_TO_NEXT_WRITE.stage)
        assertEquals(MetricUnit.KIBIBYTES, Metric.PROCESS_PSS.unit)
    }
}
