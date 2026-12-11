package com.headswap.desk.desktop

import android.content.pm.ApplicationInfo
import com.headswap.desk.desktop.AppProfiles.Compatibility
import com.headswap.desk.desktop.AppProfiles.Outcome
import com.headswap.desk.desktop.AppProfiles.Role
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AppProfilesTest {
    private val profiles = AppProfiles.Registry()
    private fun compat(pkg: String = "a.app") = checkNotNull(profiles.snapshot(pkg)).compatibility

    @Test fun rolesComeOnlyFromDeclaredCategoryAndDefaultDialer() {
        assertEquals(Role.CALLS, AppProfiles.role(ApplicationInfo.CATEGORY_UNDEFINED, true))
        assertEquals(Role.CALLS, AppProfiles.role(ApplicationInfo.CATEGORY_MAPS, true))
        assertEquals(Role.NAVIGATION, AppProfiles.role(ApplicationInfo.CATEGORY_MAPS, false))
        assertEquals(Role.MEDIA, AppProfiles.role(ApplicationInfo.CATEGORY_AUDIO, false))
        assertEquals(Role.MEDIA, AppProfiles.role(ApplicationInfo.CATEGORY_VIDEO, false))
        for (other in listOf(ApplicationInfo.CATEGORY_UNDEFINED, ApplicationInfo.CATEGORY_GAME,
                ApplicationInfo.CATEGORY_SOCIAL, ApplicationInfo.CATEGORY_PRODUCTIVITY))
            assertEquals(Role.OTHER, AppProfiles.role(other, false))
    }

    @Test fun priorityOrderIsCallsNavigationMediaOther() {
        val order = listOf(Role.CALLS, Role.NAVIGATION, Role.MEDIA, Role.OTHER)
        for ((i, a) in order.withIndex()) for ((j, b) in order.withIndex())
            assertEquals(i < j, AppProfiles.outranks(a, b))
    }

    @Test fun compatibilityIsObservedNotPredicted() {
        assertNull(profiles.snapshot("a.app"))
        profiles.requested("a.app", null)
        assertEquals(Compatibility.UNVERIFIED, compat())
        assertEquals(Role.OTHER, checkNotNull(profiles.snapshot("a.app")).role)
        profiles.record("a.app", Outcome.PLACEMENT_TIMEOUT)
        profiles.record("a.app", Outcome.START_REJECTED)
        assertEquals(Compatibility.UNVERIFIED, compat()) // Two failures are not yet a verdict.
        profiles.record("a.app", Outcome.PLACEMENT_TIMEOUT)
        assertEquals(Compatibility.NOT_PLACED, compat())
        profiles.record("a.app", Outcome.SHOWN, warm = false)
        val s = checkNotNull(profiles.snapshot("a.app"))
        assertEquals(Compatibility.UNSTABLE, s.compatibility)
        assertEquals(listOf(1, 0, 1, 2, 0, 1, 0), listOf(s.shown, s.warmShown, s.startRejected, s.placementTimeouts,
            s.leftOwnedDisplay, s.recovered, s.consecutiveFailures))
        // Once the failures leave the recent window the app reads as placing again.
        repeat(AppProfiles.WINDOW) { profiles.record("a.app", Outcome.SHOWN, warm = true) }
        assertEquals(Compatibility.PLACES, compat())
        assertEquals(AppProfiles.WINDOW, checkNotNull(profiles.snapshot("a.app")).warmShown)
        assertEquals(1, checkNotNull(profiles.snapshot("a.app")).recovered)
    }

    @Test fun lossAfterShowingCountsAsAFailure() {
        profiles.record("a.app", Outcome.SHOWN)
        profiles.record("a.app", Outcome.LEFT_OWNED_DISPLAY)
        assertEquals(Compatibility.UNSTABLE, compat())
        assertEquals(1, checkNotNull(profiles.snapshot("a.app")).leftOwnedDisplay)
    }

    @Test fun roleIsRefreshedOnlyWhenKnownAndRepeatsAreCounted() {
        profiles.requested("a.app", Role.MEDIA)
        profiles.requested("a.app", null)
        profiles.repeated("a.app"); profiles.repeated("a.app")
        val s = checkNotNull(profiles.snapshot("a.app"))
        assertEquals(Role.MEDIA, s.role)
        assertEquals(2, s.repeats)
        profiles.requested("a.app", Role.CALLS)
        assertEquals(Role.CALLS, checkNotNull(profiles.snapshot("a.app")).role)
    }

    @Test fun registryIsBoundedAndDropsTheLeastRecentlyUsedApp() {
        val small = AppProfiles.Registry(capacity = 2)
        small.requested("a", null); small.requested("b", null)
        small.snapshot("a") // a is now the most recently used.
        small.requested("c", null)
        assertEquals(2, small.size())
        assertTrue(small.snapshot("a") != null && small.snapshot("c") != null)
        assertNull(small.snapshot("b"))
        repeat(AppProfiles.CAPACITY + 10) { profiles.requested("p$it", null) }
        assertEquals(AppProfiles.CAPACITY, profiles.size())
        profiles.clear()
        assertEquals(0, profiles.size())
        assertThrows(IllegalArgumentException::class.java) { profiles.requested("", null) }
        assertThrows(IllegalArgumentException::class.java) { AppProfiles.Registry(0) }
    }

    @Test fun failureTextIsExtendedOnlyForAnAppThatKeepsFailing() {
        val base = "Application did not appear in its desktop window."
        assertEquals(base, PaneFailureText.of(base, null))
        profiles.record("a.app", Outcome.PLACEMENT_TIMEOUT)
        profiles.record("a.app", Outcome.PLACEMENT_TIMEOUT)
        assertEquals(base, PaneFailureText.of(base, profiles.snapshot("a.app")))
        profiles.record("a.app", Outcome.PLACEMENT_TIMEOUT)
        val text = PaneFailureText.of(base, profiles.snapshot("a.app"))
        assertTrue(text.startsWith(base) && text.length > base.length)
        assertFalse(text.contains("a.app")) // No package name in user-facing text added here.
    }
}
