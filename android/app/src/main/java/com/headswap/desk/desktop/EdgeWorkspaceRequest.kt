package com.headswap.desk.desktop

import com.headswap.desk.component.api.ProfileContract
import com.headswap.desk.component.api.WorkspaceBounds

/** Host-local request. Requested dimensions are already converted to the owned parent viewport. */
internal data class EdgeWorkspaceRequest private constructor(
    val edge: Int, val thickness: Int, val ratio: Int, val revision: Long
) {
    fun measure(width: Int, height: Int, maxDock: Int): WorkspaceBounds.Layout? {
        val position = when (edge) {
            ProfileContract.EDGE_BOTTOM -> WorkspaceBounds.Edge.BOTTOM
            ProfileContract.EDGE_TOP -> WorkspaceBounds.Edge.TOP
            ProfileContract.EDGE_LEFT -> WorkspaceBounds.Edge.LEFT
            ProfileContract.EDGE_RIGHT -> WorkspaceBounds.Edge.RIGHT
            else -> return null
        }
        val layout = WorkspaceBounds.measure(width, height, position, thickness, maxDock, ratio) ?: return null
        if (layout.dock().width() <= 0 || layout.dock().height() <= 0) return null
        return layout
    }

    companion object {
        fun fromWire(edge: Int, thickness: Int, ratio: Int, revision: Long): EdgeWorkspaceRequest? =
            if (ProfileContract.validWorkspace(edge, thickness, false, ratio, revision))
                EdgeWorkspaceRequest(edge, thickness, ratio, revision) else null
    }
}
