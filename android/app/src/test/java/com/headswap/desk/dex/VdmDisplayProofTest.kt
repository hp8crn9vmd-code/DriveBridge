package com.headswap.desk.dex

import org.junit.Assert.*
import org.junit.Test

class VdmDisplayProofTest {
    private val flags = (1 shl 7) or (1 shl 9)

    @Test fun verifiedFrameworkSnapshotMustMatchEveryIdentityField() {
        assertTrue(VdmDisplayProof.frameworkMatches(2, 1, 2, 1, 2000, flags))
        assertFalse(VdmDisplayProof.frameworkMatches(0, 1, 0, 1, 2000, flags))
        assertFalse(VdmDisplayProof.frameworkMatches(2, 0, 2, 0, 2000, flags))
        assertFalse(VdmDisplayProof.frameworkMatches(2, 1, 3, 1, 2000, flags))
        assertFalse(VdmDisplayProof.frameworkMatches(2, 1, 2, 2, 2000, flags))
        assertFalse(VdmDisplayProof.frameworkMatches(2, 1, 2, 1, 10000, flags))
        assertFalse(VdmDisplayProof.frameworkMatches(2, 1, 2, 1, 2000, 1 shl 7))
        assertFalse(VdmDisplayProof.frameworkMatches(2, 1, 2, 1, 2000, 1 shl 9))
    }

    @Test fun positiveLocalEvidenceDoesNotNeedHelper() {
        assertTrue(VdmDisplayProof.accepts(2, 1, flags, 1, 2000) { error("No fallback expected") })
    }

    @Test fun missingLocalEvidenceRequiresFreshIndependentConfirmation() {
        for ((group, owner) in listOf(null to null, 1 to null, null to 2000)) {
            var requests = 0
            assertTrue(VdmDisplayProof.accepts(2, 1, flags, group, owner) { requests++; true })
            assertFalse(VdmDisplayProof.accepts(2, 1, flags, group, owner) { requests++; false })
            assertEquals(2, requests)
        }
    }

    @Test fun explicitMismatchNeverCallsHelper() {
        val forbidden = { error("Mismatch must not be overridden") }
        assertFalse(VdmDisplayProof.accepts(2, 1, flags, 0, 2000, forbidden))
        assertFalse(VdmDisplayProof.accepts(2, 1, flags, 2, null, forbidden))
        assertFalse(VdmDisplayProof.accepts(2, 1, flags, null, 10000, forbidden))
        assertFalse(VdmDisplayProof.accepts(0, 1, flags, null, null, forbidden))
        assertFalse(VdmDisplayProof.accepts(2, 0, flags, null, null, forbidden))
        assertFalse(VdmDisplayProof.accepts(2, 1, 1 shl 7, null, null, forbidden))
    }
}
