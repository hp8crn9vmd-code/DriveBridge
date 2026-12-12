package com.headswap.desk.diag.telemetry

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class TelemetryCollectorTest {
    private val out = ArrayList<MetricSummary>()
    private fun collector(windowNs: Long = 1_000L) =
        TelemetryCollector(emit = { synchronized(out) { out += it } }, windowNs = windowNs)
    private fun of(metric: Metric) = out.filter { it.metric == metric }

    @Test fun offByDefaultRecordsNothing() {
        val c = collector()
        assertFalse(c.enabled)
        val owner = Any()
        c.sessionStarted(owner, 0)
        c.videoWrite(owner, 10)
        c.input(0, 1, 2, true)
        c.sessionEnded(owner, 20)
        assertTrue(out.isEmpty())
    }

    @Test fun firstWriteIsMeasuredFromSessionStartThenIntervals() {
        val c = collector(windowNs = 1_000_000)
        c.setEnabled(true, 0)
        val owner = Any()
        c.sessionStarted(owner, 100)
        c.videoWrite(owner, 350)
        c.videoWrite(owner, 400)
        c.videoWrite(owner, 470)
        c.sessionEnded(owner, 500)
        val first = of(Metric.FIRST_VIDEO_WRITE_FROM_SESSION_START).single()
        assertEquals(1L, first.count); assertEquals(250L, first.min)
        assertEquals(Scenario.FIELD, first.scenario)
        val interval = of(Metric.VIDEO_WRITE_INTERVAL).single()
        assertEquals(2L, interval.count); assertEquals(50L, interval.min); assertEquals(70L, interval.max)
        assertEquals(WindowEnd.SESSION_CLOSED, interval.windowEnd)
    }

    @Test fun sessionWithoutVideoReportsFirstWriteNotObserved() {
        val c = collector()
        c.setEnabled(true, 0)
        val owner = Any()
        c.sessionStarted(owner, 0)
        c.sessionEnded(owner, 10)
        val s = out.single()
        assertEquals(Metric.FIRST_VIDEO_WRITE_FROM_SESSION_START, s.metric)
        assertEquals(SummaryStatus.UNAVAILABLE, s.status)
        assertEquals(UnavailableReason.NOT_OBSERVED, s.unavailable)
    }

    @Test fun staleOwnerCannotFeedOrEndNewerSession() {
        val c = collector(windowNs = 1_000_000)
        c.setEnabled(true, 0)
        val old = Any(); val new = Any()
        c.sessionStarted(old, 0)
        c.sessionStarted(new, 10) // Replaces the old session (reported, no video seen).
        out.clear()
        c.videoWrite(old, 20)
        c.sessionEnded(old, 30)
        assertTrue(out.isEmpty())
        c.videoWrite(new, 40)
        c.sessionEnded(new, 50)
        val first = of(Metric.FIRST_VIDEO_WRITE_FROM_SESSION_START).single()
        assertEquals(30L, first.min); assertEquals(1, first.sessionOrdinal)
    }

    @Test fun enablingMidSessionWaitsForNextSessionStart() {
        val c = collector()
        val owner = Any()
        c.sessionStarted(owner, 0)
        c.setEnabled(true, 5)
        c.videoWrite(owner, 10)
        c.input(6, 7, 9, true)
        c.sessionEnded(owner, 20)
        assertTrue(out.isEmpty())
    }

    @Test fun disablingDiscardsOpenSession() {
        val c = collector(windowNs = 1_000_000)
        c.setEnabled(true, 0)
        val owner = Any()
        c.sessionStarted(owner, 0)
        c.videoWrite(owner, 10)
        c.setEnabled(false, 20)
        c.sessionEnded(owner, 30)
        assertTrue(out.isEmpty())
    }

    @Test fun inputUsesSameTimestampsAsInputLog() {
        val c = collector(windowNs = 1_000_000)
        c.setEnabled(true, 0)
        val owner = Any()
        c.sessionStarted(owner, 0)
        c.input(arrivedNs = 100, startedNs = 130, finishedNs = 200, succeeded = true)
        c.input(arrivedNs = 210, startedNs = 215, finishedNs = 300, succeeded = false)
        c.sessionEnded(owner, 400)
        val wait = of(Metric.INPUT_QUEUE_WAIT).single()
        assertEquals(30L, wait.max); assertEquals(5L, wait.min)
        val inject = of(Metric.INPUT_INJECTION).single()
        assertEquals(70L, inject.min); assertEquals(85L, inject.max)
        val errors = of(Metric.INPUT_ERRORS).single()
        assertEquals(2L, errors.count); assertEquals(1L, errors.sum)
    }

    @Test fun ingressIsRecordedOnlyWhenTheReceiptTimeIsKnown() {
        val c = collector(windowNs = 1_000_000)
        c.setEnabled(true, 0)
        val owner = Any()
        c.sessionStarted(owner, 0)
        c.input(arrivedNs = 100, startedNs = 130, finishedNs = 200, succeeded = true, receivedNs = 60)
        c.input(arrivedNs = 210, startedNs = 215, finishedNs = 300, succeeded = true) // Paced or unknown: no ingress.
        c.input(arrivedNs = 310, startedNs = 315, finishedNs = 330, succeeded = true, receivedNs = 302)
        c.sessionEnded(owner, 400)
        val ingress = of(Metric.INPUT_INGRESS).single()
        assertEquals(2L, ingress.count); assertEquals(8L, ingress.min); assertEquals(40L, ingress.max)
        assertEquals(3L, of(Metric.INPUT_QUEUE_WAIT).single().count)
        assertEquals(Stage.INPUT, Metric.INPUT_INGRESS.stage)
    }

    @Test fun inputWithoutSessionIsIgnored() {
        val c = collector()
        c.setEnabled(true, 0)
        c.input(0, 1, 2, true)
        assertTrue(out.isEmpty())
    }

    @Test fun completedWindowsAreEmittedBeforeSessionEnds() {
        val c = collector(windowNs = 100)
        c.setEnabled(true, 0)
        val owner = Any()
        c.sessionStarted(owner, 0)
        for (t in 10L..250L step 10) c.videoWrite(owner, t)
        val elapsed = of(Metric.VIDEO_WRITE_INTERVAL).filter { it.windowEnd == WindowEnd.ELAPSED }
        assertEquals(2, elapsed.size)
        assertNull(of(Metric.VIDEO_WRITE_INTERVAL).firstOrNull { it.windowEnd == WindowEnd.SESSION_CLOSED })
    }

    @Test fun concurrentHooksStayConsistent() {
        val c = collector(windowNs = Long.MAX_VALUE / 4)
        c.setEnabled(true, 0)
        val owner = Any()
        c.sessionStarted(owner, 0)
        val pool = Executors.newFixedThreadPool(4)
        val done = CountDownLatch(4)
        repeat(4) {
            pool.execute {
                repeat(500) { c.input(1, 1, 1, true) }
                done.countDown()
            }
        }
        assertTrue(done.await(10, TimeUnit.SECONDS))
        pool.shutdown()
        c.sessionEnded(owner, 2)
        assertEquals(2_000L, of(Metric.INPUT_ERRORS).single().count)
    }

    @Test fun eachPendingTouchIsPairedWithTheNextWrite() {
        val c = collector(windowNs = 1_000_000)
        c.setEnabled(true, 0)
        val owner = Any()
        c.sessionStarted(owner, 0)
        c.touch(owner, 100)
        c.touch(owner, 130)
        c.videoWrite(owner, 200) // Pairs both touches: 100 and 70.
        c.videoWrite(owner, 230) // No touch pending: nothing paired.
        c.touch(owner, 240)
        c.videoWrite(owner, 300) // 60.
        c.sessionEnded(owner, 400)
        val s = of(Metric.TOUCH_TO_NEXT_WRITE).single()
        assertEquals(3L, s.count); assertEquals(60L, s.min); assertEquals(100L, s.max); assertEquals(230L, s.sum)
    }

    @Test fun pendingTouchesAreBoundedAndNotCarriedAcrossSessions() {
        val c = collector(windowNs = 1_000_000)
        c.setEnabled(true, 0)
        val owner = Any()
        c.sessionStarted(owner, 0)
        for (t in 1L..100L) c.touch(owner, t)
        c.videoWrite(owner, 200)
        c.touch(owner, 300) // Never followed by a write in this session.
        c.sessionEnded(owner, 400)
        assertEquals(64L, of(Metric.TOUCH_TO_NEXT_WRITE).single().count)
        out.clear()
        val next = Any()
        c.sessionStarted(next, 500)
        c.videoWrite(next, 600)
        c.sessionEnded(next, 700)
        assertTrue(of(Metric.TOUCH_TO_NEXT_WRITE).isEmpty())
    }

    @Test fun frameOutcomesCountDropsWithExposure() {
        val c = collector(windowNs = 1_000_000)
        c.setEnabled(true, 0)
        val owner = Any()
        c.sessionStarted(owner, 0)
        c.videoFrame(owner, 10, dropped = false)
        c.videoFrame(owner, 20, dropped = true)
        c.videoFrame(owner, 30, dropped = false)
        c.videoFrame(Any(), 40, dropped = true) // Stale owner: ignored.
        c.sessionEnded(owner, 50)
        val s = of(Metric.VIDEO_FRAMES_DROPPED).single()
        assertEquals(3L, s.count); assertEquals(1L, s.sum)
    }

    @Test fun memorySamplesNeedAnOpenSessionAndReportUnsupportedValues() {
        val c = collector(windowNs = 1_000_000)
        c.setEnabled(true, 0)
        c.processMemory(5, 1000, 2000) // No session: ignored.
        assertFalse(c.active)
        val owner = Any()
        c.sessionStarted(owner, 10)
        assertTrue(c.active)
        c.processMemory(20, 1000, null)
        c.processMemory(30, 1200, null)
        c.sessionEnded(owner, 40)
        assertFalse(c.active)
        val pss = of(Metric.PROCESS_PSS).single()
        assertEquals(2L, pss.count); assertEquals(1200L, pss.max)
        val rss = of(Metric.PROCESS_RSS).single()
        assertEquals(SummaryStatus.UNAVAILABLE, rss.status)
        assertEquals(UnavailableReason.NOT_SUPPORTED, rss.unavailable)
    }

    @Test fun appLaunchSeparatesColdWarmAndFailures() {
        val c = collector(windowNs = 1_000_000)
        c.setEnabled(true, 0)
        c.appLaunch(1, warm = false, placementNs = 5, firstFrameNs = 9, failed = false) // No session: ignored.
        val owner = Any()
        c.sessionStarted(owner, 10)
        c.appLaunch(20, warm = false, placementNs = 300, firstFrameNs = 600, failed = false)
        c.appLaunch(30, warm = true, placementNs = null, firstFrameNs = 20, failed = false)
        c.appLaunch(40, warm = false, placementNs = null, firstFrameNs = null, failed = true)
        c.sessionEnded(owner, 50)
        assertEquals(600L, of(Metric.APP_FIRST_FRAME).single().max)
        assertEquals(20L, of(Metric.APP_FIRST_FRAME_WARM).single().max)
        assertEquals(1L, of(Metric.APP_TASK_PLACEMENT).single().count)
        val failed = of(Metric.APP_LAUNCH_FAILED).single()
        assertEquals(3L, failed.count); assertEquals(1L, failed.sum)
    }

    @Test fun desktopFramesRecordStagesAndAgeForFreshFramesAndAStaleShareForAll() {
        val c = collector(windowNs = 1_000_000)
        c.setEnabled(true, 0)
        val owner = Any()
        c.desktopFrameWritten(owner, 5, 1, 1, 1) // No session: ignored.
        c.sessionStarted(owner, 10)
        c.desktopFrameWritten(owner, 20, 12_000_000, 4_000_000, 2_000_000)
        c.desktopFrameWritten(owner, 30, 20_000_000, 7_000_000, 3_000_000)
        c.desktopFrameStale(owner, 40)
        c.desktopFrameWritten(Any(), 45, 1, 1, 1) // Another owner: ignored.
        c.desktopFrameStale(Any(), 46)
        c.sessionEnded(owner, 50)
        val age = of(Metric.FRAME_AGE_AT_WRITE).single()
        assertEquals(2L, age.count); assertEquals(18_000_000L, age.min); assertEquals(30_000_000L, age.max)
        assertEquals(32_000_000L, of(Metric.CAPTURE_TO_ENCODED).single().sum)
        assertEquals(11_000_000L, of(Metric.VIDEO_QUEUE_WAIT).single().sum)
        assertEquals(5_000_000L, of(Metric.VIDEO_WRITE_TIME).single().sum)
        // The stages sum to the age.
        assertEquals(age.sum, listOf(Metric.CAPTURE_TO_ENCODED, Metric.VIDEO_QUEUE_WAIT, Metric.VIDEO_WRITE_TIME)
            .sumOf { of(it).single().sum!! })
        val stale = of(Metric.VIDEO_FRAMES_STALE).single()
        assertEquals(3L, stale.count); assertEquals(1L, stale.sum)
        assertEquals(Stage.ENCODER, Metric.CAPTURE_TO_ENCODED.stage)
        assertEquals(Stage.TRANSPORT, Metric.VIDEO_QUEUE_WAIT.stage)
        assertEquals(Stage.TRANSPORT, Metric.VIDEO_WRITE_TIME.stage)
        assertEquals(MetricUnit.COUNT, Metric.VIDEO_FRAMES_STALE.unit)
        assertThrows(IllegalArgumentException::class.java) { c.desktopFrameWritten(owner, 60, -1, 0, 0) }
    }

    @Test fun videoSettingsRecordAppliedCeilingsAndThermalLevelOrPassthroughAsUnsupported() {
        val c = collector(windowNs = 1_000_000)
        c.setEnabled(true, 0)
        val owner = Any()
        c.videoSettings(owner, 5, 30, 8_000_000, 0) // No session: ignored.
        c.sessionStarted(owner, 10)
        c.videoSettings(owner, 20, 30, 8_000_000, 0)
        c.videoSettings(owner, 30, 20, 6_000_000, 1)
        c.videoSettings(Any(), 35, 60, 1, 2) // Another owner: ignored.
        c.sessionEnded(owner, 40)
        val fps = of(Metric.APPLIED_FPS_CEILING).single()
        assertEquals(2L, fps.count); assertEquals(20L, fps.min); assertEquals(30L, fps.max)
        assertEquals(6_000_000L, of(Metric.APPLIED_BITRATE_CEILING).single().min)
        assertEquals(1L, of(Metric.THERMAL_LEVEL).single().max)
        assertEquals(MetricUnit.FRAMES_PER_SECOND, Metric.APPLIED_FPS_CEILING.unit)
        assertEquals(MetricUnit.BITS_PER_SECOND, Metric.APPLIED_BITRATE_CEILING.unit)
        assertEquals(Stage.ENCODER, Metric.APPLIED_BITRATE_CEILING.stage)
        assertEquals(Stage.RESOURCE, Metric.THERMAL_LEVEL.stage)
        // Passthrough: no encoder of the app's own, so the ceilings are not supported; heat is still read.
        out.clear()
        val other = Any()
        c.sessionStarted(other, 50)
        c.videoSettings(other, 60, null, null, 2)
        c.sessionEnded(other, 70)
        assertEquals(SummaryStatus.UNAVAILABLE, of(Metric.APPLIED_FPS_CEILING).single().status)
        assertEquals(UnavailableReason.NOT_SUPPORTED, of(Metric.APPLIED_BITRATE_CEILING).single().unavailable)
        assertEquals(2L, of(Metric.THERMAL_LEVEL).single().max)
        assertThrows(IllegalArgumentException::class.java) { c.videoSettings(other, 80, 0, 1, 0) }
        assertThrows(IllegalArgumentException::class.java) { c.videoSettings(other, 80, 30, 1, 3) }
    }

    @Test fun audioRecordsAgeStaleShareAndNonSilentShare() {
        val c = collector(windowNs = 1_000_000)
        c.setEnabled(true, 0)
        val owner = Any()
        c.audioSent(owner, 5, 1)          // No session: ignored.
        c.audioCaptured(6, true)
        c.sessionStarted(owner, 10)
        c.audioSent(owner, 20, 30_000_000)
        c.audioSent(owner, 30, 45_000_000)
        c.audioSent(owner, 40, null)
        c.audioSent(Any(), 45, 1)        // Another owner: ignored.
        c.audioCaptured(50, true)
        c.audioCaptured(60, false)
        c.audioCaptured(70, true)
        c.sessionEnded(owner, 80)
        val age = of(Metric.AUDIO_AGE_AT_SEND).single()
        assertEquals(2L, age.count); assertEquals(45_000_000L, age.max)
        val stale = of(Metric.AUDIO_PCM_STALE).single()
        assertEquals(3L, stale.count); assertEquals(1L, stale.sum)
        val signal = of(Metric.AUDIO_NON_SILENT).single()
        assertEquals(3L, signal.count); assertEquals(2L, signal.sum)
        assertEquals(Stage.AUDIO, Metric.AUDIO_NON_SILENT.stage)
        assertEquals(Stage.TRANSPORT, Metric.AUDIO_AGE_AT_SEND.stage)
        assertThrows(IllegalArgumentException::class.java) { c.audioSent(owner, 90, -1) }
    }

    @Test fun audioRecordsOutagesAndRecoveryTimes() {
        val c = collector(windowNs = 1_000_000)
        c.setEnabled(true, 0)
        c.audioInterrupted(5)                // No session: ignored.
        c.audioRecovered(6, 1)
        val owner = Any()
        c.sessionStarted(owner, 10)
        c.audioInterrupted(20)
        c.audioRecovered(30, 250_000_000)
        c.audioInterrupted(40)               // Not recovered in this session.
        c.sessionEnded(owner, 50)
        val outages = of(Metric.AUDIO_INTERRUPTIONS).single()
        assertEquals(2L, outages.count); assertEquals(2L, outages.sum)
        val recovery = of(Metric.AUDIO_RECOVERY).single()
        assertEquals(1L, recovery.count); assertEquals(250_000_000L, recovery.max)
        assertEquals(Stage.AUDIO, Metric.AUDIO_RECOVERY.stage)
        assertThrows(IllegalArgumentException::class.java) { c.audioRecovered(60, -1) }
    }

    @Test fun guidanceDuckingIsRecordedInCentibelsOnlyInASession() {
        val c = collector(windowNs = 1_000_000)
        c.setEnabled(true, 0)
        c.audioGuidanceDucking(5, 100)          // No session: ignored.
        val owner = Any()
        c.sessionStarted(owner, 10)
        c.audioGuidanceDucking(20, 200)
        c.audioGuidanceDucking(30, 0)
        c.sessionEnded(owner, 40)
        val duck = of(Metric.AUDIO_GUIDANCE_DUCKING).single()
        assertEquals(2L, duck.count); assertEquals(200L, duck.max)
        assertEquals(MetricUnit.CENTIBELS, Metric.AUDIO_GUIDANCE_DUCKING.unit)
        assertThrows(IllegalArgumentException::class.java) { c.audioGuidanceDucking(50, -1) }
    }

    @Test fun resourceSamplesRecordReadableValuesAndMarkTheRestUnavailable() {
        val c = collector(windowNs = 1_000_000)
        c.setEnabled(true, 0)
        c.resources(5, 1000, 0, 1, 100) // No session: ignored.
        val owner = Any()
        c.sessionStarted(owner, 10)
        c.resources(20, 900_000, 1, 2, 640L * 480)
        c.resources(30, null, null, 0, 0)
        c.sessionEnded(owner, 40)
        val avail = of(Metric.SYSTEM_AVAILABLE_MEMORY).single()
        assertEquals(1L, avail.count); assertEquals(900_000L, avail.max)
        val pressure = of(Metric.MEMORY_PRESSURE).single()
        assertEquals(1L, pressure.count); assertEquals(1L, pressure.max)
        assertEquals(2L, of(Metric.OWNED_CHILD_DISPLAYS).single().count)
        assertEquals(640L * 480, of(Metric.OWNED_DISPLAY_PIXELS).single().max)
        assertEquals(0L, of(Metric.OWNED_STALE_LEASES).single().max)
        assertThrows(IllegalArgumentException::class.java) { c.resources(50, 1, 4, 0, 0) }
        assertThrows(IllegalArgumentException::class.java) { c.resources(50, 1, 0, -1, 0) }
        assertThrows(IllegalArgumentException::class.java) { c.resources(50, 1, 0, 0, 0, -1) }
        for (m in listOf(Metric.SYSTEM_AVAILABLE_MEMORY, Metric.MEMORY_PRESSURE, Metric.OWNED_CHILD_DISPLAYS, Metric.OWNED_DISPLAY_PIXELS))
            assertEquals(Stage.RESOURCE, m.stage)
    }
}
