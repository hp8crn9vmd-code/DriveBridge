package com.headswap.desk.desktop

import com.headswap.desk.desktop.DashboardPlacement.Decision
import com.headswap.desk.desktop.DashboardPlacement.REPEAT_AFTER_MS
import org.junit.Assert.assertEquals
import org.junit.Test

class DashboardPlacementTest {
    @Test fun onlyObservedForegroundTaskConfirmsPlacement() {
        for (state in listOf(null, -1, 0, 1, 4)) {
            assertEquals(Decision.WAIT, DashboardPlacement.decide(state, 99, 100))
            assertEquals(Decision.EXPIRED, DashboardPlacement.decide(state, 100, 100))
            assertEquals(Decision.EXPIRED, DashboardPlacement.decide(state, 101, 100))
        }
        assertEquals(Decision.CONFIRMED, DashboardPlacement.decide(2, 99, 100))
        // The app's own task in front with another package's page on top is placed.
        assertEquals(Decision.CONFIRMED, DashboardPlacement.decide(
            com.headswap.desk.dex.DelegatedDesktopPolicy.OWN_TASK_FOREIGN_TOP, 99, 100, 0, true))
    }

    @Test fun repeatsOnlyWhenTheAppsTaskIsPresentButNotInFront() {
        val deadline = 12_000L
        assertEquals(Decision.WAIT, DashboardPlacement.decide(1, REPEAT_AFTER_MS - 1, deadline, 0, true))
        assertEquals(Decision.REPEAT, DashboardPlacement.decide(1, REPEAT_AFTER_MS, deadline, 0, true))
        // No task of the app on the display yet, unknown state, or unavailable: keep waiting, never start twice.
        for (state in listOf(null, -1, 0, 4)) assertEquals(Decision.WAIT, DashboardPlacement.decide(state, 5_000, deadline, 0, true))
        // Not repeatable: a start that creates a new task each time, or the single repeat already spent.
        assertEquals(Decision.WAIT, DashboardPlacement.decide(1, 5_000, deadline, 0, false))
        assertEquals(Decision.CONFIRMED, DashboardPlacement.decide(2, 5_000, deadline, 0, true))
        assertEquals(Decision.EXPIRED, DashboardPlacement.decide(1, deadline, deadline, 0, true))
    }
}
