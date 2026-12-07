package com.headswap.desk.desktop

import com.headswap.desk.component.api.ProfileContract
import com.headswap.desk.component.api.WorkspaceBounds
import org.junit.Assert.*
import org.junit.Test

class EdgeWorkspaceRequestTest {
    @Test fun explicitWireEdgesMapToOwnedProjectionBounds() {
        val expected = listOf(WorkspaceBounds.Rect(0,672,1280,48),
            WorkspaceBounds.Rect(0,0,1280,48), WorkspaceBounds.Rect(0,0,48,720),
            WorkspaceBounds.Rect(1232,0,48,720))
        for (edge in 0..3) {
            val req = requireNotNull(EdgeWorkspaceRequest.fromWire(edge,48,500,1))
            assertEquals(expected[edge],req.measure(1280,720,96)?.dock())
        }
    }
    @Test fun invalidOrInsufficientWorkspaceCannotHideControls() {
        assertNull(EdgeWorkspaceRequest.fromWire(4,48,500,1))
        assertNull(EdgeWorkspaceRequest.fromWire(0,0,500,1))
        assertNull(EdgeWorkspaceRequest.fromWire(0,48,500,0))
        assertNull(EdgeWorkspaceRequest.fromWire(0,48,751,1))
        val req = requireNotNull(EdgeWorkspaceRequest.fromWire(ProfileContract.EDGE_TOP,48,500,1))
        assertNull(req.measure(200,200,96))
        assertNull(req.measure(1280,720,0))
    }
}
