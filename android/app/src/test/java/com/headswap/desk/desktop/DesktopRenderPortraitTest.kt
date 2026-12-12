package com.headswap.desk.desktop

import com.headswap.desk.dex.EmbeddedDisplayPolicy
import com.headswap.desk.shared.DesktopRenderPolicy
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** Field report EV-251: every app failed on an 800x1168 portrait desktop because height was capped at 1080. */
class DesktopRenderPortraitTest {
    @Test fun portraitDesktopWindowIsAccepted() {
        assertArrayEquals(intArrayOf(800, 1168, 200), DesktopRenderPolicy.geometry(800, 1168, 200, false))
        assertArrayEquals(intArrayOf(1080, 1920, 240), DesktopRenderPolicy.geometry(1080, 1920, 240, false))
    }

    @Test fun correctedPortraitBuffersStayWithinChildDisplayLimits() {
        for ((w, h) in listOf(800 to 1168, 1080 to 1920, 400 to 1168, 720 to 1280)) {
            for (dpi in listOf(96, 128, 160, 200, 320, 640)) {
                for (correct in listOf(false, true)) {
                    val g = DesktopRenderPolicy.geometry(w, h, dpi, correct)
                    EmbeddedDisplayPolicy.requireSize(g[0], g[1], g[2])
                }
            }
        }
    }

    @Test fun landscapeBehaviourIsUnchanged() {
        assertArrayEquals(intArrayOf(1920, 1080, 160), DesktopRenderPolicy.geometry(1920, 1080, 160, false))
        assertArrayEquals(intArrayOf(1280, 720, 320), DesktopRenderPolicy.geometry(640, 360, 160, true))
    }

    @Test fun oversizeIsStillRejectedInBothOrientations() {
        assertThrows(IllegalArgumentException::class.java) { DesktopRenderPolicy.geometry(1921, 1080, 160, false) }
        assertThrows(IllegalArgumentException::class.java) { DesktopRenderPolicy.geometry(1081, 1920, 160, false) }
        assertThrows(IllegalArgumentException::class.java) { DesktopRenderPolicy.geometry(1080, 1921, 160, false) }
        assertThrows(IllegalArgumentException::class.java) { DesktopRenderPolicy.geometry(800, 1168, 95, false) }
    }
}
