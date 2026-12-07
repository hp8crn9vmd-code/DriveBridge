package com.headswap.desk.dex

import com.headswap.desk.embed.EmbeddedGatewayPolicy
import org.junit.Assert.*
import org.junit.Test

class LauncherChildCapacityTest {
    private val desktop = DesktopModePolicy.ANDROID_DESKTOP
    private val legacy = DesktopModePolicy.DRIVEDECK

    @Test fun hostAndProducerUseTheSameBoundedCapacity() {
        for (mode in listOf(desktop, legacy, DesktopModePolicy.SAMSUNG_DEX)) {
            val capacity = when (mode) { desktop -> 3; legacy -> 2; else -> 0 }
            assertEquals(capacity, EmbeddedDisplayPolicy.childCapacity(mode))
            for (count in -1..4) {
                val expected = count in 0 until capacity
                assertEquals(expected, runCatching { EmbeddedDisplayPolicy.requireCapacity(count, false, mode) }.isSuccess)
                assertEquals(expected, runCatching { EmbeddedGatewayPolicy.requireCanAllocate(count, mode) }.isSuccess)
            }
        }
    }

    @Test fun threeDistinctStableNamesAndLegacyLimit() {
        val a = DesktopImePolicy.childName(false, emptyList(), desktop)
        val b = DesktopImePolicy.childName(false, listOf(a), desktop)
        val c = DesktopImePolicy.childName(false, listOf(a, b), desktop)
        assertEquals(3, setOf(a,b,c).size)
        assertTrue(DesktopImePolicy.isSupportedName(c))
        assertEquals(b, DesktopImePolicy.childName(false, listOf(a,c), desktop))
        assertTrue(runCatching { DesktopImePolicy.childName(false, listOf(a,b), legacy) }.isFailure)
        assertTrue(runCatching { DesktopImePolicy.childName(false, listOf(a,b,c), desktop) }.isFailure)
    }

    @Test fun inputGenerationAllowsThreeButRejectsFourthAndResetsOnDisconnect() {
        val registry = DelegatedInputRegistry()
        val parent = Any()
        val tokens = List(3) { Any() }
        registry.begin(1, parent, allowFullscreen = true, mode = desktop)
        registry.registerParent(11, parent, 1280, 720)
        for (i in tokens.indices) registry.registerChild(11, 12+i, tokens[i], 640, 360)
        assertEquals(setOf(11,12,13,14), registry.registeredDisplayIds())
        assertTrue(runCatching { registry.registerChild(11,15,Any(),640,360) }.isFailure)
        assertTrue(runCatching { registry.resize(14,tokens[0],640,360) }.isFailure)
        registry.unregister(13,tokens[1])
        registry.registerChild(11,15,Any(),640,360)
        registry.deactivate()
        assertTrue(registry.registeredDisplayIds().isEmpty())
        assertTrue(runCatching { registry.requireDisplay(14,tokens[2]) }.isFailure)
        val next = Any()
        registry.begin(2,next,mode = legacy)
        registry.registerParent(11,next,1280,720)
        registry.registerChild(11,12,Any(),640,360)
        registry.registerChild(11,13,Any(),640,360)
        assertTrue(runCatching { registry.registerChild(11,14,Any(),640,360) }.isFailure)
    }

    @Test fun thirdSlotCannotIncreaseTheExistingPixelBudget() {
        val registry = DelegatedInputRegistry()
        val parent = Any()
        registry.begin(1,parent,mode = desktop)
        registry.registerParent(11,parent,1920,1080)
        registry.registerChild(11,12,Any(),3840,2160)
        val second = Any()
        registry.registerChild(11,13,second,1920,1080)
        assertTrue(runCatching { registry.registerChild(11,14,Any(),128,128) }.isFailure)
        registry.resize(13,second,1280,720)
        registry.registerChild(11,14,Any(),640,480)
        assertEquals(setOf(11,12,13,14),registry.registeredDisplayIds())
    }
}
