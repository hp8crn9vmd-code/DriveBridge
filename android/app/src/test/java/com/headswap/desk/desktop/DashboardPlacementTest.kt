package com.headswap.desk.desktop

import org.junit.Assert.assertEquals
import org.junit.Test

class DashboardPlacementTest {
    @Test fun onlyObservedForegroundTaskConfirmsPlacement() {
        for (state in listOf(null, -1, 0, 1, 3)) {
            assertEquals(DashboardPlacement.Decision.WAIT, DashboardPlacement.decide(state, 99, 100))
            assertEquals(DashboardPlacement.Decision.EXPIRED, DashboardPlacement.decide(state, 100, 100))
            assertEquals(DashboardPlacement.Decision.EXPIRED, DashboardPlacement.decide(state, 101, 100))
        }
        assertEquals(DashboardPlacement.Decision.CONFIRMED, DashboardPlacement.decide(2, 99, 100))
    }
}
