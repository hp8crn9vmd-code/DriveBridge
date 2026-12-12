package com.headswap.desk.dex

import com.headswap.desk.CallAction
import com.headswap.desk.aa.CallStateSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CallOverlayPolicyTest {
    private val ringing = setOf(CallAction.REJECT, CallAction.ACCEPT)

    private fun content(state: Int = CallStateSource.RINGING, offered: Set<CallAction> = ringing, overlay: Boolean = true,
        live: Boolean = true, display: Int = 7, owns: Boolean = true) =
        CallOverlayPolicy.content(state, offered, overlay, live, display, owns)

    @Test fun ringingShowsAcceptBeforeDeclineAndActiveShowsEnd() {
        assertEquals(CallOverlayContent("Incoming call", listOf(CallAction.ACCEPT, CallAction.REJECT)), content())
        assertEquals(CallOverlayContent("Call in progress", listOf(CallAction.END)),
            content(CallStateSource.OFFHOOK, setOf(CallAction.END)))
        assertEquals("Decline", CallOverlayPolicy.label(CallAction.REJECT))
    }

    @Test fun hiddenWithoutAControllableCallOrALiveOwnedDisplayOrConsent() {
        assertNull(content(CallStateSource.IDLE, emptySet()))
        assertNull(content(offered = emptySet()))                  // Opt-in off or a permission missing.
        assertNull(content(overlay = false))
        assertNull(content(live = false))
        assertNull(content(display = 0))
        assertNull(content(display = -1))
        assertNull(content(owns = false))
        assertNull(content(state = 9))
    }

    @Test fun contentCarriesNoCallerDetail() {
        val c = content()!!
        assertEquals(setOf("title", "actions"), CallOverlayContent::class.java.declaredFields
            .map { it.name }.filter { !it.startsWith("$") }.toSet())
        assertEquals("Incoming call", c.title)
    }
}
