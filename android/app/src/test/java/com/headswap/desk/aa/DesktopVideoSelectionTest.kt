package com.headswap.desk.aa

import org.junit.Assert.*
import org.junit.Test

class DesktopVideoSelectionTest {
    @Test fun autoLocksHuNativeGeometryUntilANewTransportSession() {
        val first = DesktopVideoSelection(DesktopResolution.AUTO, 0)
        val mode = first.resolve(1024, 768)
        assertEquals(1024 to 768, mode.outW to mode.outH)
        assertSame(mode, first.resolve(1600, 900)) // repeated INIT / software reconnect
        assertEquals(137, first.densityFor(mode))
        val next = DesktopVideoSelection(DesktopResolution.AUTO, 0).resolve(1280, 720)
        assertEquals(1280 to 720, next.outW to next.outH)
    }
    @Test fun invalidOrMissingInitLocksSafe720FallbackEvenIfValidInitArrivesLater() {
        for ((w, h) in listOf(0 to 0, -2 to 720, 2560 to 1440, 1281 to 720, 720 to 2560, 1440 to 2560, Int.MAX_VALUE to Int.MAX_VALUE)) {
            val selection = DesktopVideoSelection(DesktopResolution.AUTO, 0)
            val fallback = selection.resolve(w, h)
            assertEquals(1280 to 720, fallback.outW to fallback.outH)
            assertSame(fallback, selection.resolve(1024, 768))
        }
    }
    @Test fun fixedPresetsIgnoreHuRequestsAndRemainNativeWithoutCroppingOrTouchScaling() {
        for (preset in DesktopResolution.entries.filter { it != DesktopResolution.AUTO && it != DesktopResolution.CUSTOM }) {
            val selection = DesktopVideoSelection(preset, 200)
            val mode = selection.resolve(800, 480)
            assertEquals(preset.width to preset.height, mode.outW to mode.outH)
            assertEquals(mode.outW to mode.outH, mode.aaW to mode.aaH)
            assertEquals(mode.outW - 1 to mode.outH - 1, mode.mapTouch(mode.outW - 1, mode.outH - 1))
            assertTrue(mode.crop.isNone)
            assertTrue(DesktopVideoGeometry.matchesNative(mode))
            assertEquals(200, selection.densityFor(mode))
        }
    }
    @Test fun customFullHdSnapshotPreservesEveryPixelAndRequestedDensity() {
        val selection = DesktopVideoSelection(DesktopResolution.CUSTOM, 640, 1920, 1080)
        val mode = selection.resolve(1280, 720)
        assertEquals(1920 to 1080, mode.outW to mode.outH)
        assertEquals(mode.outW to mode.outH, mode.aaW to mode.aaH)
        assertEquals(1919 to 1079, mode.mapTouch(1919, 1079))
        assertEquals(640, selection.densityFor(mode))
        assertSame(mode, selection.resolve(800, 480))
    }
    @Test fun portraitCustomAndAutoKeepEveryPixelWithOneToOneTouch() {
        val custom = DesktopVideoSelection(DesktopResolution.CUSTOM, 0, 1080, 1920)
        val mode = custom.resolve(1280, 720)
        assertEquals(1080 to 1920, mode.outW to mode.outH)
        assertEquals(1079 to 1919, mode.mapTouch(1079, 1919))
        assertEquals(DesktopGeometryPolicy.density(1920, 1080), custom.densityFor(mode))
        assertTrue(DesktopVideoGeometry.matchesNative(mode))
        val auto = DesktopVideoSelection(DesktopResolution.AUTO, 0).resolve(600, 1024)
        assertEquals(600 to 1024, auto.outW to auto.outH)
    }
    @Test fun invalidCustomInputsAreRejectedRatherThanRoundedOrClamped() {
        for ((w, h) in listOf(1921 to 1080, 1920 to 1081, 639 to 480, 640 to 479, 1080 to 1921, 1081 to 1920, 480 to 639, 479 to 640, 1200 to 1200)) {
            assertThrows(IllegalArgumentException::class.java) { DesktopVideoSelection(DesktopResolution.CUSTOM, 160, w, h) }
        }
        for (dpi in listOf(-1, 95, 641, Int.MAX_VALUE)) {
            assertThrows(IllegalArgumentException::class.java) { DesktopVideoSelection(DesktopResolution.CUSTOM, dpi, 1920, 1080) }
        }
    }
    @Test fun proportionalDpiAndBoundedParentPolicyDoNotAdoptLargeChildBuffers() {
        assertEquals(128, DesktopGeometryPolicy.density(720))
        assertEquals(137, DesktopGeometryPolicy.density(768))
        assertEquals(160, DesktopGeometryPolicy.density(900))
        assertTrue(DesktopGeometryPolicy.accepts(640, 480))
        assertTrue(DesktopGeometryPolicy.accepts(1600, 900))
        assertTrue(DesktopGeometryPolicy.accepts(1920, 1080))
        assertFalse(DesktopGeometryPolicy.accepts(3200, 1800))
        assertFalse(DesktopGeometryPolicy.accepts(1023, 768))
        assertFalse(DesktopGeometryPolicy.accepts(800, 901))
        // DB-P05: orientation-agnostic bounds on the long and short side.
        assertTrue(DesktopGeometryPolicy.accepts(480, 640))
        assertTrue(DesktopGeometryPolicy.accepts(800, 902))
        assertTrue(DesktopGeometryPolicy.accepts(1080, 1920))
        assertTrue(DesktopGeometryPolicy.accepts(1080, 1080))
        assertFalse(DesktopGeometryPolicy.accepts(1800, 3200))
        assertFalse(DesktopGeometryPolicy.accepts(480, 480))
        assertEquals(128, DesktopGeometryPolicy.density(720, 1280))
        assertEquals(DesktopGeometryPolicy.density(1600, 900), DesktopGeometryPolicy.density(900, 1600))
        assertEquals(DesktopResolution.R1280_720, DesktopResolution.restore(null))
        assertEquals(DesktopResolution.R1280_720, DesktopResolution.restore("corrupt"))
    }
}
