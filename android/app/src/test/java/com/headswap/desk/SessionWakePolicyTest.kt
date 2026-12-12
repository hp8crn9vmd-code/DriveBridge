package com.headswap.desk

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionWakePolicyTest {
    private val hour = 60 * 60 * 1000L

    @Test
    fun renewalCoversTheLongSoakAndBeyond() {
        assertTrue(SessionWakePolicy.RENEW_MS < SessionWakePolicy.TIMEOUT_MS)
        for (hours in listOf(0L, 1L, 2L, 4L, 8L, 24L, 72L)) assertFalse("$hours h", SessionWakePolicy.lapses(hours * hour))
    }

    @Test
    fun theOldUnrenewedLockLapsedAfterFourHours() {
        // Renewal slower than the timeout reproduces the previous behaviour: held for 4 h only.
        assertFalse(SessionWakePolicy.lapses(4 * hour, renewMs = Long.MAX_VALUE / 4))
        assertTrue(SessionWakePolicy.lapses(4 * hour + 1, renewMs = Long.MAX_VALUE / 4))
        assertTrue(SessionWakePolicy.lapses(8 * hour, renewMs = 5 * hour))
    }
}
