package com.headswap.desk.desktop

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PaneLifecycleFeedTest {
    private data class Report(val warm: Boolean, val placement: Long?, val firstFrame: Long?, val failed: Boolean)
    private var clock = 0L
    private val reports = ArrayList<Report>()
    private val feed = PaneLifecycleFeed(now = { clock }) { _, warm, placement, frame, failed ->
        reports += Report(warm, placement, frame, failed)
    }

    @Test fun framesBeforePlacementAreNotTheAppsFirstFrame() {
        clock = 100; feed.requested("a.app")
        clock = 150; feed.frame() // Previous content or an empty surface.
        clock = 400; feed.placed()
        clock = 700; feed.frame()
        clock = 750; feed.frame()
        assertEquals(listOf(Report(false, 300, 600, false)), reports)
        assertEquals(AppLifecycle.State.VISIBLE, feed.state)
    }

    @Test fun relaunchOfSameAppIsWarmAndAnotherAppIsCold() {
        clock = 0; feed.requested("a.app"); feed.placed(); clock = 10; feed.frame()
        clock = 100; feed.requested("a.app"); clock = 120; feed.frame()
        clock = 200; feed.requested("b.app"); clock = 260; feed.placed(); clock = 300; feed.frame()
        assertEquals(listOf(Report(false, 0, 10, false), Report(true, null, 20, false), Report(false, 60, 100, false)), reports)
    }

    @Test fun failuresAreReportedOncePerLaunchAndNotAfterVisible() {
        feed.requested("a.app")
        feed.failed(AppLifecycle.Failure.PLACEMENT_TIMEOUT)
        feed.failed(AppLifecycle.Failure.START_REJECTED) // Already failed: not a second launch.
        assertEquals(listOf(Report(false, null, null, true)), reports)
        reports.clear()
        feed.requested("a.app"); feed.placed(); feed.frame()
        feed.failed(AppLifecycle.Failure.LEFT_OWNED_DISPLAY) // Lost after it was shown: not a launch failure.
        assertEquals(1, reports.size)
        assertTrue(!reports.single().failed)
    }

    @Test fun closingMidLaunchReportsNothing() {
        feed.requested("a.app"); feed.placed()
        feed.closed()
        feed.frame()
        assertTrue(reports.isEmpty())
        assertEquals(AppLifecycle.State.NOT_RUNNING, feed.state)
    }

    @Test fun launchWithoutPlacementWatchStaysUnmeasured() {
        feed.requested("a.app")
        repeat(5) { clock += 16; feed.frame() }
        assertTrue(reports.isEmpty())
        assertEquals(AppLifecycle.State.LAUNCHING, feed.state)
    }
}
