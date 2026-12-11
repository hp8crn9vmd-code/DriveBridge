package com.headswap.desk.resource

import com.headswap.desk.desktop.AppProfiles.Role
import com.headswap.desk.resource.MemoryPressure.Level
import com.headswap.desk.resource.PressureResponder.Holder
import com.headswap.desk.resource.PressureResponder.Tier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PressureResponderTest {
    private class Fake(override val tier: Tier, override val role: Role? = null, var hidden: Boolean = true,
        val fails: Boolean = false) : Holder {
        var released = 0
        override fun idle() = if (tier == Tier.CACHE) true else hidden
        override fun release() { if (fails) throw IllegalStateException("x"); released++ }
    }

    @Test fun nothingIsReleasedWithoutLowOrCriticalPressure() {
        val all = listOf(Fake(Tier.CACHE), Fake(Tier.IDLE))
        for (level in listOf(Level.UNKNOWN, Level.NORMAL, Level.MODERATE))
            assertTrue(PressureResponder.plan(level, all).isEmpty())
    }

    @Test fun lowReleasesOnlyCaches() {
        val cache = Fake(Tier.CACHE)
        val idle = Fake(Tier.IDLE)
        assertEquals(listOf(cache), PressureResponder.plan(Level.LOW, listOf(idle, cache)))
    }

    @Test fun criticalReleasesCachesFirstThenIdleHoldersThatServeNoProtectedRole() {
        val cache = Fake(Tier.CACHE)
        val other = Fake(Tier.IDLE, Role.OTHER)
        val plain = Fake(Tier.IDLE, null)
        val visible = Fake(Tier.IDLE, Role.OTHER, hidden = false)
        val protected = listOf(Role.CALLS, Role.NAVIGATION, Role.MEDIA).map { Fake(Tier.IDLE, it) }
        val plan = PressureResponder.plan(Level.CRITICAL, listOf(other) + protected + listOf(visible, plain, cache))
        assertEquals(listOf<Holder>(cache, other, plain), plan)
    }

    @Test fun anIdleCheckThatFailsKeepsTheHolder() {
        val broken = object : Holder {
            override val tier = Tier.IDLE
            override fun idle(): Boolean = throw IllegalStateException("gone")
            override fun release() = error("must not run")
        }
        assertTrue(PressureResponder.plan(Level.CRITICAL, listOf(broken)).isEmpty())
    }

    @Test fun registryRespondsUnregistersAndSurvivesAFailingHolder() {
        val registry = PressureResponder.Registry()
        val failing = Fake(Tier.CACHE, fails = true)
        val cache = Fake(Tier.CACHE)
        val idle = Fake(Tier.IDLE, Role.OTHER)
        registry.register(failing)
        val handle = registry.register(cache)
        registry.register(idle)
        assertEquals(1, registry.respond(Level.LOW))
        assertEquals(2, registry.respond(Level.CRITICAL))
        assertEquals(2, cache.released); assertEquals(1, idle.released)
        handle.close()
        assertEquals(2, registry.size())
        registry.respond(Level.CRITICAL)
        assertEquals(2, cache.released)
        assertEquals(0, registry.respond(Level.NORMAL))
    }

    @Test fun cacheHelperIsAlwaysReleasable() {
        var n = 0
        val h = PressureResponder.cache { n++ }
        assertEquals(Tier.CACHE, h.tier)
        assertEquals(null, h.role)
        assertTrue(h.idle())
        assertEquals(listOf(h), PressureResponder.plan(Level.LOW, listOf(h)))
        h.release(); assertEquals(1, n)
    }
}
