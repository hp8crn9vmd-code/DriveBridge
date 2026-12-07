package com.headswap.desk.desktop

import org.junit.Assert.*
import org.junit.Test

class SplitViewportTest {
    @Test fun wideProjectionReservesDockAndDividesAvailableWidth() {
        val layout = requireNotNull(SplitViewport.measure(1280, 720, 48, 96, 600))
        assertTrue(layout.horizontal)
        assertEquals(SplitViewport.Bounds(0, 0, 768, 672), layout.first)
        assertEquals(SplitViewport.Bounds(768, 0, 512, 672), layout.second)
        assertEquals(SplitViewport.Bounds(0, 672, 1280, 48), layout.dock)
    }

    @Test fun portraitProjectionStacksAppsWithoutOverlappingDock() {
        val layout = requireNotNull(SplitViewport.measure(720, 1280, 80, 96, 500))
        assertFalse(layout.horizontal)
        assertEquals(SplitViewport.Bounds(0, 0, 720, 600), layout.first)
        assertEquals(SplitViewport.Bounds(0, 600, 720, 600), layout.second)
        assertEquals(SplitViewport.Bounds(0, 1200, 720, 80), layout.dock)
    }

    @Test fun allSupportedRatiosAndRepresentativeDisplaysPartitionTheWorkspace() {
        for ((w, h) in listOf(1280 to 720, 720 to 1280, 1024 to 768, 768 to 1024,
            800 to 800, 1920 to 1080, 1080 to 1920, 3840 to 2160, 256 to 128, 128 to 320))
            for (ratio in listOf(250, 333, 500, 667, 750))
                for (dock in listOf(0, 24, 96)) {
                    val layout = SplitViewport.measure(w, h, dock, 96, ratio) ?: continue
                    val a = layout.first
                    val b = layout.second
                    val d = layout.dock
                    assertTrue(a.width >= 128 && a.height >= 128 && b.width >= 128 && b.height >= 128)
                    assertEquals(w.toLong() * h, a.width.toLong() * a.height + b.width.toLong() * b.height + d.width.toLong() * d.height)
                    assertEquals(0, a.left)
                    assertEquals(0, a.top)
                    if (layout.horizontal) {
                        assertEquals(a.width, b.left)
                        assertEquals(w, b.left + b.width)
                        assertEquals(d.top, a.height)
                        assertEquals(a.height, b.height)
                    } else {
                        assertEquals(a.height, b.top)
                        assertEquals(d.top, b.top + b.height)
                        assertEquals(w, a.width)
                        assertEquals(w, b.width)
                    }
                    assertEquals(h, d.top + d.height)
                }
    }

    @Test fun invalidOrInsufficientGeometryFailsClosed() {
        assertNull(SplitViewport.measure(200, 200, 0, 96, 500))
        assertNull(SplitViewport.measure(1280, 720, 0, 96, 249))
        assertNull(SplitViewport.measure(1280, 720, 0, 96, 751))
        assertNull(SplitViewport.measure(0, 720, 0, 96, 500))
        assertNull(SplitViewport.measure(3841, 720, 0, 96, 500))
        assertNull(SplitViewport.measure(720, 1280, -1, 96, 500))
    }
}
