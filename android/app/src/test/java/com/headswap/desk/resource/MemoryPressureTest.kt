package com.headswap.desk.resource

import android.content.ComponentCallbacks2
import com.headswap.desk.resource.MemoryPressure.Level
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

@Suppress("DEPRECATION")
class MemoryPressureTest {
    @Test fun trimLevelsMapToPressureAndUiHiddenIsNotPressure() {
        assertEquals(Level.MODERATE, MemoryPressure.fromTrim(ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE))
        assertEquals(Level.LOW, MemoryPressure.fromTrim(ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW))
        assertEquals(Level.CRITICAL, MemoryPressure.fromTrim(ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL))
        assertNull(MemoryPressure.fromTrim(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN))
        assertEquals(Level.LOW, MemoryPressure.fromTrim(ComponentCallbacks2.TRIM_MEMORY_BACKGROUND))
        assertEquals(Level.CRITICAL, MemoryPressure.fromTrim(ComponentCallbacks2.TRIM_MEMORY_MODERATE))
        assertEquals(Level.CRITICAL, MemoryPressure.fromTrim(ComponentCallbacks2.TRIM_MEMORY_COMPLETE))
        assertNull(MemoryPressure.fromTrim(0))
        assertNull(MemoryPressure.fromTrim(-1))
    }

    @Test fun systemLevelFollowsTheDevicesOwnThreshold() {
        val t = 200L
        assertEquals(Level.NORMAL, MemoryPressure.fromSystem(4 * t + 1, t, false))
        assertEquals(Level.MODERATE, MemoryPressure.fromSystem(4 * t, t, false))
        assertEquals(Level.MODERATE, MemoryPressure.fromSystem(2 * t + 1, t, false))
        assertEquals(Level.LOW, MemoryPressure.fromSystem(2 * t, t, false))
        assertEquals(Level.LOW, MemoryPressure.fromSystem(t + 1, t, false))
        assertEquals(Level.CRITICAL, MemoryPressure.fromSystem(t, t, false))
        assertEquals(Level.CRITICAL, MemoryPressure.fromSystem(100 * t, t, true)) // The system's own flag wins.
        for ((avail, threshold) in listOf(0L to t, -1L to t, 10 * t to 0L, 10 * t to -5L))
            assertEquals(Level.UNKNOWN, MemoryPressure.fromSystem(avail, threshold, false))
        assertEquals(Level.UNKNOWN, MemoryPressure.fromSystem(0, 0, true)) // Unreadable is never guessed.
    }

    @Test fun worstOrdersBySeverityAndUnknownIsLowest() {
        val all = Level.entries
        for (a in all) for (b in all) assertEquals(if (a.ordinal >= b.ordinal) a else b, MemoryPressure.worst(a, b))
        assertEquals(Level.NORMAL, MemoryPressure.worst(Level.UNKNOWN, Level.NORMAL))
    }

    @Test fun trimSignalsAreHeldThenExpire() {
        val tracker = MemoryPressure.Tracker(holdMs = 1000)
        assertEquals(Level.NORMAL, tracker.current(0, Level.NORMAL))
        tracker.trimmed(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN, 0)
        assertNull(tracker.heldAt(0))
        tracker.trimmed(ComponentCallbacks2.TRIM_MEMORY_BACKGROUND, 100)
        assertEquals(Level.LOW, tracker.current(500, Level.NORMAL))
        assertEquals(Level.CRITICAL, tracker.current(500, Level.CRITICAL)) // The system can be worse.
        assertEquals(Level.LOW, tracker.current(500, Level.UNKNOWN)) // A trim signal is a reading.
        // A weaker signal does not lower a held stronger one.
        tracker.trimmed(ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE, 600)
        assertEquals(Level.LOW, tracker.heldAt(1000))
        assertNull(tracker.heldAt(1100)) // Expired 1000 ms after the LOW signal.
        assertEquals(Level.UNKNOWN, tracker.current(1100, Level.UNKNOWN))
        // A stronger signal replaces at once and restarts the hold.
        tracker.trimmed(ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE, 2000)
        tracker.trimmed(ComponentCallbacks2.TRIM_MEMORY_COMPLETE, 2100)
        assertEquals(Level.CRITICAL, tracker.heldAt(3000))
        assertNull(tracker.heldAt(3100))
    }

    @Test fun ownedResourcesCountOnlyWhatIsHeld() {
        assertEquals(OwnedResources(0, 0, 0), OwnedResources.of(emptyList()))
        val r = OwnedResources.of(listOf(Triple(640, 480, false), Triple(1920, 1080, true)))
        assertEquals(OwnedResources(2, 1, 640L * 480 + 1920L * 1080), r)
        assertThrows(IllegalArgumentException::class.java) { OwnedResources.of(listOf(Triple(0, 480, false))) }
        assertThrows(IllegalArgumentException::class.java) { OwnedResources(1, 2, 0) }
        assertThrows(IllegalArgumentException::class.java) { OwnedResources(-1, 0, 0) }
        assertThrows(IllegalArgumentException::class.java) { OwnedResources(0, 0, 0, -1) }
        assertEquals(3, OwnedResources.of(emptyList(), staleLeases = 3).staleLeases)
    }
}
