package com.headswap.desk.dex

import org.junit.Assert.*
import org.junit.Test

class DesktopDisplayIsolationTest {
    @Test fun independentLockRequestsBothFlagsOnlyWhenPermissionWasConfirmed() {
        val extra = DesktopModePolicy.VIRTUAL_DISPLAY_OWN_DISPLAY_GROUP or DesktopModePolicy.VIRTUAL_DISPLAY_ALWAYS_UNLOCKED
        for (sdk in 33..37) for (mode in listOf(DesktopModePolicy.ANDROID_DESKTOP, DesktopModePolicy.DRIVEDECK)) {
            assertEquals(0, DesktopModePolicy.displayFlags(mode, sdk) and extra)
            assertEquals(extra, DesktopModePolicy.displayFlags(mode, sdk, true) and extra)
            assertEquals(DesktopModePolicy.displayFlags(mode, sdk), DesktopModePolicy.displayFlags(mode, sdk, true) and extra.inv())
        }
        assertEquals(DesktopModePolicy.displayFlags(DesktopModePolicy.SAMSUNG_DEX, 37),
            DesktopModePolicy.displayFlags(DesktopModePolicy.SAMSUNG_DEX, 37, true))
    }

    @Test fun returnedDefaultGroupOverridesMisleadingRequestedFlags() {
        val flags = DesktopDisplayIsolation.OWN_GROUP or DesktopDisplayIsolation.ALWAYS_UNLOCKED
        assertTrue(DesktopDisplayIsolation.independent(flags, 2))
        assertFalse(DesktopDisplayIsolation.independent(flags, 0))
        assertFalse(DesktopDisplayIsolation.independent(flags, -1))
        assertFalse(DesktopDisplayIsolation.independent(DesktopDisplayIsolation.OWN_GROUP, 2))
    }

    @Test fun observedGroupIsNeverOverriddenByFallback() {
        for (group in listOf(-1, 0, 1, 7)) {
            val primary = DesktopDisplayIsolation.GroupRead(group, "primary")
            assertEquals(primary, DesktopDisplayIsolation.selectGroup(primary) {
                error("Fallback must not run when a group was observed")
            })
        }
    }

    @Test fun unavailableGroupMayUseActualAlternateReading() {
        val primary = DesktopDisplayIsolation.GroupRead(null, "NoSuchMethodException")
        val result = DesktopDisplayIsolation.selectGroup(primary) {
            DesktopDisplayIsolation.GroupRead(7, "framework")
        }
        assertEquals(7, result.id)
        assertTrue(result.source.contains("NoSuchMethodException"))
        assertTrue(result.source.contains("framework"))
    }

    @Test fun unavailableOrDefaultAlternateGroupDoesNotProveIndependence() {
        val primary = DesktopDisplayIsolation.GroupRead(null, "unavailable")
        for (group in listOf(null, -1, 0)) {
            val read = DesktopDisplayIsolation.selectGroup(primary) {
                DesktopDisplayIsolation.GroupRead(group, "alternate")
            }
            assertEquals(group, read.id)
            assertTrue(read.id == null || read.id!! <= 0)
        }
    }
}
