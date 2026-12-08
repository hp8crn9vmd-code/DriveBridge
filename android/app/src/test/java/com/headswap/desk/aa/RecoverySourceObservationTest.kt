package com.headswap.desk.aa

import org.junit.Assert.*
import org.junit.Test

class RecoverySourceObservationTest {
    @Test fun preNegotiationCloseDoesNotClaimReadyVideo() {
        val logs = mutableListOf<String>()
        val core = AaBridgeCore({ line, _ -> logs.add(line) })
        core.desktopInputEnabled = true
        val link = FakeLink()
        core.attach(link)
        core.onCarlifeClosed(link)
        val sample = logs.single { it.startsWith("DB RECOVERY v1 ") }
        assertTrue(sample.contains("videoStarted=false"))
        assertTrue(sample.contains("surfaceReady=false"))
        assertTrue(sample.contains("sourceIdrQueued=false"))
        assertTrue(sample.contains("encoderRetirementPending=false"))
    }

    @Test fun staleCloseDoesNotReportCurrentSource() {
        val logs = mutableListOf<String>()
        val core = AaBridgeCore({ line, _ -> logs.add(line) })
        core.desktopInputEnabled = true
        val old = FakeLink()
        val current = FakeLink()
        core.attach(old)
        core.attach(current)
        core.onCarlifeClosed(old)
        assertFalse(logs.any { it.startsWith("DB RECOVERY v1 ") })
        core.onCarlifeClosed(current)
        assertEquals(1, logs.count { it.startsWith("DB RECOVERY v1 ") })
    }
}
