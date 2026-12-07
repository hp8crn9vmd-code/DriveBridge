package com.headswap.desk.link.car

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WirelessConnectionPolicyTest {
    @Test fun automaticSelectsUsbFirstAndOnlyFallsBackToAConfiguredCar() {
        assertEquals(CarLifeConnectionMode.USB, WirelessConnectionPolicy.selectedTransport(CarLifeConnectionMode.AUTO, true, true))
        assertEquals(CarLifeConnectionMode.USB, WirelessConnectionPolicy.selectedTransport(CarLifeConnectionMode.AUTO, false, false))
        assertEquals(CarLifeConnectionMode.WIFI, WirelessConnectionPolicy.selectedTransport(CarLifeConnectionMode.AUTO, false, true))
        assertEquals(CarLifeConnectionMode.WIFI, WirelessConnectionPolicy.selectedTransport(CarLifeConnectionMode.WIFI, true, true))
        assertEquals(CarLifeConnectionMode.USB, WirelessConnectionPolicy.selectedTransport(CarLifeConnectionMode.USB, false, true))
    }

    @Test fun anAttachedCableMayReplaceWirelessOnlyAfterExplicitAutomaticSelectionAndUsbGrant() {
        assertTrue(WirelessConnectionPolicy.mayHandoffToUsb(CarLifeConnectionMode.AUTO, true, true, true))
        assertFalse(WirelessConnectionPolicy.mayHandoffToUsb(CarLifeConnectionMode.WIFI, true, true, true))
        assertFalse(WirelessConnectionPolicy.mayHandoffToUsb(CarLifeConnectionMode.AUTO, true, true, false))
        assertFalse(WirelessConnectionPolicy.mayHandoffToUsb(CarLifeConnectionMode.AUTO, false, true, true))
        assertFalse(WirelessConnectionPolicy.mayHandoffToUsb(CarLifeConnectionMode.AUTO, true, false, true))
    }

    @Test fun priorWirelessPreferenceMigratesWithoutEnablingNewTransport() {
        assertEquals(CarLifeConnectionMode.USB, WirelessConnectionPolicy.savedMode(null, false))
        assertEquals(CarLifeConnectionMode.WIFI, WirelessConnectionPolicy.savedMode(null, true))
        assertEquals(CarLifeConnectionMode.AUTO, WirelessConnectionPolicy.savedMode("AUTO", false))
        assertEquals(CarLifeConnectionMode.USB, WirelessConnectionPolicy.savedMode("unknown", false))
        assertFalse(WirelessConnectionPolicy.fallbackAfterUsb(CarLifeConnectionMode.AUTO, false, false))
        assertTrue(WirelessConnectionPolicy.fallbackAfterUsb(CarLifeConnectionMode.AUTO, true, false))
        assertFalse(WirelessConnectionPolicy.fallbackAfterUsb(CarLifeConnectionMode.USB, true, true))
    }

    @Test fun lateConnectionCannotReviveStoppedSessionOrReplaceUsb() {
        assertTrue(WirelessConnectionPolicy.acceptAttempt(7, 7, false, false))
        assertFalse(WirelessConnectionPolicy.acceptAttempt(7, 8, false, false))
        assertFalse(WirelessConnectionPolicy.acceptAttempt(7, 7, true, false))
        assertFalse(WirelessConnectionPolicy.acceptAttempt(7, 7, false, true))
    }

    @Test fun usbDetachRetainsOnlyPreviouslyChosenNearbyCar() {
        assertTrue(WirelessConnectionPolicy.retainAutoAfterUsbDetach(true, true, true))
        assertFalse(WirelessConnectionPolicy.retainAutoAfterUsbDetach(false, true, true))
        assertFalse(WirelessConnectionPolicy.retainAutoAfterUsbDetach(true, false, true))
        assertFalse(WirelessConnectionPolicy.retainAutoAfterUsbDetach(true, true, false))
    }

    @Test fun allTransportCombinationsRespectExplicitSelectionAndUsbPriority() {
        for (mode in CarLifeConnectionMode.entries)
            for (usb in listOf(false, true))
                for (configured in listOf(false, true)) {
                    val expected = when (mode) {
                        CarLifeConnectionMode.USB -> CarLifeConnectionMode.USB
                        CarLifeConnectionMode.WIFI -> CarLifeConnectionMode.WIFI
                        CarLifeConnectionMode.AUTO -> if (!usb && configured) CarLifeConnectionMode.WIFI else CarLifeConnectionMode.USB
                    }
                    assertEquals("$mode usb=$usb configured=$configured", expected,
                        WirelessConnectionPolicy.selectedTransport(mode, usb, configured))
                }
    }

    @Test fun handoffAndFallbackRequireEveryPreconditionAcrossAllModes() {
        val flags = listOf(false, true)
        for (mode in CarLifeConnectionMode.entries) {
            for (active in flags) for (compatible in flags) for (grant in flags) {
                assertEquals("handoff: $mode $active $compatible $grant",
                    mode == CarLifeConnectionMode.AUTO && active && compatible && grant,
                    WirelessConnectionPolicy.mayHandoffToUsb(mode, active, compatible, grant))
            }
            for (configured in flags) for (auto in flags) {
                val expected = when (mode) {
                    CarLifeConnectionMode.USB -> false
                    CarLifeConnectionMode.WIFI -> auto
                    CarLifeConnectionMode.AUTO -> configured
                }
                assertEquals("fallback: $mode $configured $auto", expected,
                    WirelessConnectionPolicy.fallbackAfterUsb(mode, configured, auto))
            }
        }
    }

    @Test fun attemptOwnershipRejectsAllStaleOrStoppingCombinations() {
        for (attempt in listOf(6L, 7L, 8L))
            for (stopping in listOf(false, true))
                for (active in listOf(false, true))
                    assertEquals("attempt=$attempt stopping=$stopping active=$active",
                        attempt == 7L && !stopping && !active,
                        WirelessConnectionPolicy.acceptAttempt(attempt, 7L, stopping, active))
    }
}
