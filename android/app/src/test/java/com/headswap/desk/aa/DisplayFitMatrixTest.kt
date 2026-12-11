package com.headswap.desk.aa

import com.headswap.desk.aa.DisplayFit.Reason
import com.headswap.desk.aa.DisplayFit.Status
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * DB-P05 geometry and input mapping matrix for the native desktop path. Each row is a receiver
 * request; the expected outcome is what Auto applies, with an explicit fit and reason.
 */
class DisplayFitMatrixTest {
    private data class Row(val shape: String, val w: Int, val h: Int, val reason: Reason?)

    private val matrix = listOf(
        Row("landscape 5:3", 800, 480, null),
        Row("landscape 16:9", 1280, 720, null),
        Row("landscape 16:9 full HD", 1920, 1080, null),
        Row("landscape 4:3", 1024, 768, null),
        Row("ultrawide 8:3", 1920, 720, null),
        Row("ultrawide 4:1", 1920, 480, null),
        Row("square", 720, 720, null),
        Row("square maximum", 1080, 1080, null),
        Row("portrait 9:16", 720, 1280, null),
        Row("portrait tablet", 1080, 1920, null),
        Row("portrait small", 480, 800, null),
        Row("portrait 3:4", 768, 1024, null),
        Row("portrait tall strip", 480, 1920, null),
        Row("portrait beyond limit", 720, 2560, Reason.TOO_LARGE),
        Row("portrait wider than limit", 1200, 1920, Reason.TOO_LARGE),
        Row("portrait below minimum", 320, 480, Reason.TOO_SMALL),
        Row("portrait odd width", 719, 1280, Reason.ODD_DIMENSION),
        Row("ultrawide beyond limit", 2560, 720, Reason.TOO_LARGE),
        Row("taller than limit", 1920, 1200, Reason.TOO_LARGE),
        Row("below minimum", 480, 320, Reason.TOO_SMALL),
        Row("odd width", 1279, 720, Reason.ODD_DIMENSION),
        Row("odd height", 1280, 721, Reason.ODD_DIMENSION),
        Row("not reported", 0, 0, Reason.NOT_REPORTED),
    )

    @Test fun autoUsesEveryAcceptedRequestNativelyAndNamesTheReasonForEveryOther() {
        for (row in matrix) {
            val selection = DesktopVideoSelection(DesktopResolution.AUTO, 0)
            val applied = selection.resolve(row.w, row.h)
            val fit = checkNotNull(selection.fit) { row.shape }
            if (row.reason == null) {
                assertEquals(row.shape, row.w to row.h, applied.outW to applied.outH)
                assertEquals(row.shape, Status.NATIVE, fit.status)
                assertNull(row.shape, fit.reason)
                assertTrue(row.shape, fit.matchesRequest)
            } else {
                // The safe default is used, and the fit says so: never reported as matching the receiver.
                val default = DesktopResolution.DEFAULT
                assertEquals(row.shape, default.width to default.height, applied.outW to applied.outH)
                assertEquals(row.shape, Status.FALLBACK, fit.status)
                assertEquals(row.shape, row.reason, fit.reason)
                assertFalse(row.shape, fit.matchesRequest)
            }
            assertEquals(row.shape, row.reason, DisplayFit.rejection(row.w, row.h))
        }
    }

    @Test fun touchMapsOneToOneAcrossTheWholePictureForEveryNativeShape() {
        for (row in matrix.filter { it.reason == null }) {
            val g = NativeDesktopGeometry(row.w, row.h)
            assertTrue(row.shape, g.crop.isNone)
            for ((x, y) in listOf(0 to 0, row.w - 1 to 0, 0 to row.h - 1, row.w - 1 to row.h - 1, row.w / 2 to row.h / 2))
                assertEquals(row.shape, x to y, g.mapTouch(x, y))
        }
    }

    @Test fun densityFollowsTheShortSideWithinTheSupportedRange() {
        for (row in matrix.filter { it.reason == null }) {
            val dpi = NativeDesktopGeometry(row.w, row.h).density
            assertTrue(row.shape, dpi in 120..DesktopGeometryPolicy.MAX_DENSITY)
        }
        assertEquals(160, NativeDesktopGeometry(1600, 900).density)
        assertEquals(120, NativeDesktopGeometry(800, 480).density) // 85 by the formula, raised to the 120 floor.
        // A portrait desktop gets its landscape twin's scale, not one inflated by its long side.
        for (row in matrix.filter { it.reason == null })
            assertEquals(row.shape, NativeDesktopGeometry(row.h, row.w).density, NativeDesktopGeometry(row.w, row.h).density)
        assertEquals(128, NativeDesktopGeometry(720, 1280).density)
    }

    @Test fun userSizeIsNeverReportedAsMatchingADifferentRequest() {
        val fixed = DesktopVideoSelection(DesktopResolution.R1600_900, 0)
        val fit = fixed.resolve(1280, 720).let { checkNotNull(fixed.fit) }
        assertEquals(Status.USER_SIZE, fit.status)
        assertNull(fit.reason) // The request itself was acceptable; the user's choice applies.
        assertFalse(fit.matchesRequest)
        val portrait = DesktopVideoSelection(DesktopResolution.R1280_720, 0)
        portrait.resolve(720, 1280)
        assertEquals(Status.USER_SIZE, portrait.fit?.status)
        assertNull(portrait.fit?.reason) // A portrait request is acceptable; the landscape choice is the user's.
        val portraitPreset = DesktopVideoSelection(DesktopResolution.R720_1280, 0)
        portraitPreset.resolve(720, 1280)
        assertEquals(Status.NATIVE, portraitPreset.fit?.status)
        val same = DesktopVideoSelection(DesktopResolution.R1280_720, 0)
        same.resolve(1280, 720)
        assertEquals(Status.NATIVE, same.fit?.status) // A fixed size equal to the request is native.
        val custom = DesktopVideoSelection(DesktopResolution.CUSTOM, 0, 1920, 720)
        custom.resolve(1920, 720)
        assertEquals(Status.NATIVE, custom.fit?.status)
    }

    @Test fun theFirstRequestLocksTheFitForTheSession() {
        val selection = DesktopVideoSelection(DesktopResolution.AUTO, 0)
        selection.resolve(720, 2560)
        selection.resolve(1280, 720) // A later request does not change the locked geometry.
        assertEquals(Status.FALLBACK, selection.fit?.status)
        assertEquals(Reason.TOO_LARGE, selection.fit?.reason)
        assertEquals("requested 720x2560, applied 1280x720, fit FALLBACK (TOO_LARGE)", selection.fit?.describe())
        val portrait = DesktopVideoSelection(DesktopResolution.AUTO, 0)
        portrait.resolve(1080, 1920)
        portrait.resolve(1280, 720)
        assertEquals("requested 1080x1920, applied 1080x1920, fit NATIVE", portrait.fit?.describe())
        val none = DesktopVideoSelection(DesktopResolution.AUTO, 0)
        none.resolve()
        assertEquals("requested none, applied 1280x720, fit FALLBACK (NOT_REPORTED)", none.fit?.describe())
    }
}
