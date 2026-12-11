package com.headswap.desk.aa

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * DB-P05 geometry and input mapping matrix for the Android Auto path: every preset and a set of
 * custom sizes, with and without transcoding. Invariants rather than per-mode constants:
 * - the interface region keeps the picture's aspect ratio (no stretching);
 * - touch covers the whole region, stays inside it and never runs backwards;
 * - crops are inside the frame and centred;
 * - passthrough only keeps a cropped mode when the stream itself can carry the crop.
 */
class AaGeometryMatrixTest {
    private val customSizes = listOf(
        640 to 640, 800 to 640, 1280 to 640, 1280 to 720, 1600 to 900, 1920 to 720, 1920 to 1080,
        2240 to 976, 2240 to 1080, 2000 to 700,
        // DB-P05 portrait
        640 to 800, 720 to 1280, 640 to 1280, 1080 to 1920, 720 to 1920, 976 to 2240, 1080 to 2240,
    )

    private fun geometries(): List<Pair<String, VideoGeometry>> =
        VideoMode.entries.map { it.name to it } +
            customSizes.map { (w, h) -> "custom ${w}x$h" to checkNotNull(CustomVideoMode.from(w, h)) { "${w}x$h" } }

    @Test fun everyGeometryKeepsAspectRatioAndCentredCropsInsideTheFrame() {
        for ((name, g) in geometries()) {
            val cw = g.aaW - g.marginW
            val ch = g.aaH - g.marginH
            assertTrue(name, cw > 0 && ch > 0 && g.marginW >= 0 && g.marginH >= 0)
            val region = cw.toDouble() / ch
            val picture = g.outW.toDouble() / g.outH
            assertTrue("$name stretches: region $region vs picture $picture", abs(region - picture) / picture < 0.01)
            val c = g.crop
            assertTrue(name, c.u0 in 0f..1f && c.u1 in 0f..1f && c.v0 in 0f..1f && c.v1 in 0f..1f && c.u0 < c.u1 && c.v0 < c.v1)
            assertEquals(name, 1f, c.u0 + c.u1, 1e-6f)
            assertEquals(name, 1f, c.v0 + c.v1, 1e-6f)
            assertEquals(name, g.marginW == 0 && g.marginH == 0, c.isNone)
        }
    }

    @Test fun touchCoversTheWholeInterfaceRegionMonotonically() {
        for ((name, g) in geometries()) {
            val cw = g.aaW - g.marginW
            val ch = g.aaH - g.marginH
            assertEquals(name, 0 to 0, g.mapTouch(0, 0))
            val (ex, ey) = g.mapTouch(g.outW - 1, g.outH - 1)
            // The far corner lands within one scaled pixel of the region's far corner.
            val sx = maxOf(1.0, cw.toDouble() / g.outW)
            val sy = maxOf(1.0, ch.toDouble() / g.outH)
            assertTrue("$name far x $ex of $cw", ex in (cw - 1 - kotlin.math.ceil(sx).toInt())..(cw - 1))
            assertTrue("$name far y $ey of $ch", ey in (ch - 1 - kotlin.math.ceil(sy).toInt())..(ch - 1))
            var lastX = -1
            for (x in 0 until g.outW step maxOf(1, g.outW / 97)) {
                val (mx, my) = g.mapTouch(x, g.outH / 2)
                assertTrue(name, mx in 0 until cw && my in 0 until ch && mx >= lastX)
                lastX = mx
            }
            var lastY = -1
            for (y in 0 until g.outH step maxOf(1, g.outH / 53)) {
                val (_, my) = g.mapTouch(g.outW / 2, y)
                assertTrue(name, my in 0 until ch && my >= lastY)
                lastY = my
            }
            // Out-of-frame input from a receiver is clamped into the region, never passed through.
            val (ox, oy) = g.mapTouch(g.outW + 50, g.outH + 50)
            if (g.marginW != 0 || g.marginH != 0) assertTrue(name, ox in 0 until cw && oy in 0 until ch)
        }
    }

    @Test fun passthroughKeepsACroppedModeOnlyWhenTheStreamCanCarryTheCrop() {
        for ((name, g) in geometries()) {
            val passthrough = g.effective(false)
            assertEquals(name, g, g.effective(true))
            if (passthrough.needsTranscode) assertTrue("$name -> ${passthrough.label}", passthrough.spsCropable)
            // A substitute is always a known preset, which settings show as the applied mode.
            if (passthrough != g) assertTrue("$name -> ${passthrough.label}", passthrough is VideoMode)
        }
        assertEquals(VideoMode.WIDE_836, VideoMode.WIDE_976.effective(false))
        assertEquals(VideoMode.R720, CustomVideoMode(2240, 976).effective(false)) // Scaled: no stream crop possible.
        // A custom size whose region is 1:1 with cropable margins stays, like the WIDE_HD preset of the same geometry.
        val wide = CustomVideoMode(1920, 720)
        assertEquals(wide, wide.effective(false))
        assertEquals(listOf(VideoMode.WIDE_HD.aaW, VideoMode.WIDE_HD.aaH, VideoMode.WIDE_HD.marginW, VideoMode.WIDE_HD.marginH),
            listOf(wide.aaW, wide.aaH, wide.marginW, wide.marginH))
        // DB-P05: a passthrough substitute keeps the orientation.
        for ((name, g) in geometries()) {
            val passthrough = g.effective(false)
            assertEquals(name, g.outW < g.outH, passthrough.outW < passthrough.outH)
        }
        assertEquals(VideoMode.P720, CustomVideoMode(976, 2240).effective(false))
        assertEquals(VideoMode.P720, CustomVideoMode(720, 1280).effective(false))
        val narrow = CustomVideoMode(640, 1280) // 1:1 in the 720x1280 portrait frame with cropable side margins
        assertEquals(narrow, narrow.effective(false))
    }

    @Test fun portraitGeometriesUsePortraitAaFramesWithTheirLandscapeTwinsScale() {
        for ((name, g) in geometries().filter { it.second.outW < it.second.outH })
            assertTrue("$name frame ${g.aaResolution}", g.aaW < g.aaH)
        for ((name, g) in geometries().filter { it.second.outW >= it.second.outH })
            assertTrue("$name frame ${g.aaResolution}", g.aaW > g.aaH)
        assertEquals(VideoMode.R720.density, VideoMode.P720.density)
        assertEquals(VideoMode.R1080.density, VideoMode.P1080.density)
        assertEquals(VideoMode.R720.bitrate, VideoMode.P720.bitrate)
        assertEquals(VideoMode.R1080.bitrate, VideoMode.P1080.bitrate)
        // 976x2240 mirrors WIDE_976: fitted into 1080x1920 and scaled.
        val tall = CustomVideoMode(976, 2240)
        assertEquals(listOf(1080, 1920, 836, 1920), listOf(tall.aaW, tall.aaH, tall.areaW, tall.areaH))
    }

    @Test fun everyGeometryHasAnAaResolutionCodeInServiceDiscovery() {
        // Throws for an AA frame without a protocol resolution code.
        for ((name, g) in geometries())
            assertNotNull(name, AapMessages.serviceDiscoveryResponse(g.sdOptions(fullAudio = false)))
    }

    @Test fun densityAndBitrateStayInTheirSupportedRanges() {
        for ((name, g) in geometries()) {
            assertTrue("$name density ${g.density}", g.density in AaDensity.MIN..AaDensity.MAX)
            assertTrue("$name bitrate ${g.bitrate}", g.bitrate in 2_000_000..8_000_000)
            assertNotNull(name, g.describe(AaDensity.AUTO))
        }
    }
}
