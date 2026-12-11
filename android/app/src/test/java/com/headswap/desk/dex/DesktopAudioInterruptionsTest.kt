package com.headswap.desk.dex

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopAudioInterruptionsTest {
    @Test fun outageIsCountedOnceAndClosedByTheNextRunningCapture() {
        val t = DesktopAudioInterruptions()
        assertNull(t.running(5))                     // First start of a session is not a recovery.
        assertTrue(t.interrupted(100))
        assertFalse(t.interrupted(150))              // Same outage: the start time is kept.
        assertEquals(400L, t.running(500))
        assertFalse(t.pending)
        assertNull(t.running(600))
    }

    @Test fun userAccessOrSessionChangeEndsTheOutageWithoutARecovery() {
        val t = DesktopAudioInterruptions()
        assertTrue(t.interrupted(100))
        t.abandon()
        assertNull(t.running(900))
        assertTrue(t.interrupted(1000))              // A later outage is counted again.
    }

    @Test fun clockStepBackDoesNotProduceANegativeRecovery() {
        val t = DesktopAudioInterruptions()
        t.interrupted(1000)
        assertEquals(0L, t.running(900))
    }

    @Test fun onlyReceiverSideReasonsWithEveryOptInAreOutages() {
        fun side(enabled: Boolean = true, delegated: Boolean = true, ready: Boolean = true, permission: Boolean = true,
            usb: Boolean = true, started: Boolean = true, fresh: Boolean = true, route: Boolean = true) =
            DesktopAudioInterruptions.receiverSide(enabled, delegated, ready, permission, usb, started, fresh, route)
        assertTrue(side(fresh = false))              // Receiver stopped taking writes.
        assertTrue(side(route = false))              // Receiver asked for Bluetooth audio.
        assertFalse(side())                          // Nothing wrong: not an outage.
        assertFalse(side(enabled = false, fresh = false))
        assertFalse(side(delegated = false, fresh = false))
        assertFalse(side(ready = false, fresh = false))
        assertFalse(side(permission = false, route = false))
        assertFalse(side(usb = false, fresh = false))
        assertFalse(side(started = false, fresh = false))
    }
}
