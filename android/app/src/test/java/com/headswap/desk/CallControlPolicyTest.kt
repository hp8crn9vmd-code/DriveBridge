package com.headswap.desk

import android.Manifest
import com.headswap.desk.aa.CallStateSource
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CallControlPolicyTest {
    private fun offered(state: Int, enabled: Boolean = true, phoneState: Boolean = true, answer: Boolean = true) =
        CallControlPolicy.actions(state, enabled, phoneState, answer)

    @Test fun actionsFollowTheCallState() {
        assertEquals(setOf(CallAction.ACCEPT, CallAction.REJECT), offered(CallStateSource.RINGING))
        assertEquals(setOf(CallAction.END), offered(CallStateSource.OFFHOOK))
        assertEquals(emptySet<CallAction>(), offered(CallStateSource.IDLE))
        assertEquals(emptySet<CallAction>(), offered(7))
    }

    @Test fun nothingIsOfferedWithoutOptInOrEitherPermission() {
        for (state in listOf(CallStateSource.RINGING, CallStateSource.OFFHOOK)) {
            assertEquals(emptySet<CallAction>(), offered(state, enabled = false))
            assertEquals(emptySet<CallAction>(), offered(state, phoneState = false))
            assertEquals(emptySet<CallAction>(), offered(state, answer = false))
        }
    }

    /** A runtime permission missing from the manifest is denied without a prompt (the EV-210 defect). */
    @Test fun manifestDeclaresEveryRequestedCallPermission() {
        val manifest = listOf(File("src/main/AndroidManifest.xml"), File("app/src/main/AndroidManifest.xml"))
            .first { it.isFile }.readText()
        val requested = CallControlPolicy.PERMISSIONS.toList() + Manifest.permission.READ_PHONE_STATE
        for (permission in requested)
            assertTrue(permission, manifest.contains("<uses-permission android:name=\"$permission\" />"))
        assertTrue("no call log or contacts access", !manifest.contains("READ_CALL_LOG") && !manifest.contains("READ_CONTACTS") &&
            !manifest.contains("CALL_PHONE"))
    }
}
