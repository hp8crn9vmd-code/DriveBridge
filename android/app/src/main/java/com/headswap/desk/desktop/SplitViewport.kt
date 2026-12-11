package com.headswap.desk.desktop

/** Pure host-side geometry. Coordinates are relative to the owned projection, never the phone. */
internal object SplitViewport {
    const val MIN_PANE = 128
    const val MIN_RATIO = 250
    const val MAX_RATIO = 750

    data class Bounds(val left: Int, val top: Int, val width: Int, val height: Int)
    data class Layout(val first: Bounds, val second: Bounds, val dock: Bounds, val horizontal: Boolean)

    /** Null means the host cannot safely allocate two minimum-size windows in the current viewport.
     * The divider is a fraction of the available axis, not a fraction of the whole display. */
    fun measure(width: Int, height: Int, dockHeight: Int, maximumDockHeight: Int,
        dividerPermille: Int): Layout? {
        val layout = com.headswap.desk.component.api.WorkspaceBounds.measure(width, height,
            com.headswap.desk.component.api.WorkspaceBounds.Edge.BOTTOM, dockHeight, maximumDockHeight, dividerPermille)
            ?: return null
        fun bounds(rect: com.headswap.desk.component.api.WorkspaceBounds.Rect) =
            Bounds(rect.left(), rect.top(), rect.width(), rect.height())
        return Layout(bounds(layout.first()), bounds(layout.second()), bounds(layout.dock()), layout.horizontal())
    }
}
