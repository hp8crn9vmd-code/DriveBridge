package com.headswap.desk.desktop

import com.headswap.desk.desktop.AppLifecycle.Failure
import com.headswap.desk.desktop.AppLifecycle.State
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLifecycleTest {
    @Test fun coldLaunchMeasuresPlacementAndFirstFrameSeparately() {
        val app = AppLifecycle()
        assertEquals(State.NOT_RUNNING, app.state)
        assertTrue(app.requested(1_000))
        assertEquals(State.LAUNCHING, app.state)
        app.placed(42, 1_300)
        val launch = app.firstFrame(1_900)!!
        assertEquals(State.VISIBLE, app.state)
        assertEquals(AppLifecycle.Launch(warm = false, recovered = false, 300, 900), launch)
        assertEquals(42, app.taskId)
    }

    @Test fun firstFrameWithoutObservedPlacementLeavesThatStageUnmeasured() {
        val app = AppLifecycle()
        app.requested(0)
        val launch = app.firstFrame(500)!!
        assertNull(launch.requestToPlacementNs)
        assertEquals(500L, launch.requestToFirstFrameNs)
    }

    @Test fun relaunchOfPresentTaskIsWarmWithoutPlacementStage() {
        val app = AppLifecycle()
        app.requested(0); app.placed(7, 10); app.firstFrame(20)
        app.covered()
        assertEquals(State.BACKGROUND, app.state)
        app.requested(100)
        val launch = app.firstFrame(130)!!
        assertTrue(launch.warm)
        assertNull(launch.requestToPlacementNs)
        assertEquals(30L, launch.requestToFirstFrameNs)
    }

    @Test fun duplicateRequestWhileLaunchingIsIgnored() {
        val app = AppLifecycle()
        assertTrue(app.requested(0))
        assertFalse(app.requested(50))
        assertEquals(100L, app.firstFrame(100)!!.requestToFirstFrameNs)
    }

    @Test fun launchAfterFailureIsReportedAsRecovered() {
        val app = AppLifecycle()
        app.requested(0)
        app.failed(Failure.PLACEMENT_TIMEOUT)
        assertEquals(State.FAILED, app.state)
        assertEquals(Failure.PLACEMENT_TIMEOUT, app.lastFailure)
        app.requested(1_000)
        assertNull(app.lastFailure)
        val launch = app.firstFrame(1_200)!!
        assertTrue(launch.recovered)
        assertFalse(launch.warm)
        app.covered(); app.requested(2_000)
        assertFalse(app.firstFrame(2_010)!!.recovered)
    }

    @Test fun leavingTheOwnedDisplayForgetsTheTask() {
        val app = AppLifecycle()
        app.requested(0); app.placed(9, 1); app.firstFrame(2)
        app.failed(Failure.LEFT_OWNED_DISPLAY)
        assertEquals(State.FAILED, app.state)
        assertNull(app.taskId)
    }

    @Test fun removalReturnsToNotRunningFromAnyState() {
        for (setup in listOf<(AppLifecycle) -> Unit>(
            { it.requested(0) },
            { it.requested(0); it.firstFrame(1) },
            { it.requested(0); it.firstFrame(1); it.covered() },
            { it.requested(0); it.failed(Failure.START_REJECTED) },
        )) {
            val app = AppLifecycle().also(setup)
            app.removed()
            assertEquals(State.NOT_RUNNING, app.state)
            assertNull(app.taskId)
            assertTrue(app.requested(10))
            assertFalse(app.firstFrame(20)!!.warm)
        }
    }

    @Test fun eventsOutsideALaunchDoNotInventStates() {
        val app = AppLifecycle()
        assertNull(app.firstFrame(5))
        app.covered()
        app.failed(Failure.START_REJECTED)
        assertEquals(State.NOT_RUNNING, app.state)
        app.requested(0); app.firstFrame(1); app.covered()
        assertNull(app.firstFrame(2)) // Frame of an already present task: visible again, no launch.
        assertEquals(State.VISIBLE, app.state)
    }

    @Test fun suspensionIsReportedUnsupported() {
        assertFalse(AppLifecycle.SUSPENSION_SUPPORTED)
        val app = AppLifecycle()
        app.requested(0); app.firstFrame(1); app.covered()
        assertTrue(app.state != State.SUSPENDED)
    }
}
