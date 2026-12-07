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
        if (width !in MIN_PANE..3840 || height !in MIN_PANE..2160 ||
            maximumDockHeight < 0 || dockHeight < 0 || dividerPermille !in MIN_RATIO..MAX_RATIO) return null
        val dock = dockHeight.coerceAtMost(minOf(maximumDockHeight, height / 5))
        val contentHeight = height - dock
        val horizontal = width >= contentHeight
        val axis = if (horizontal) width else contentHeight
        val cross = if (horizontal) contentHeight else width
        if (axis < MIN_PANE * 2 || cross < MIN_PANE) return null
        val firstSize = (axis.toLong() * dividerPermille / 1000).toInt().coerceIn(MIN_PANE, axis - MIN_PANE)
        val secondSize = axis - firstSize
        val first = if (horizontal) Bounds(0, 0, firstSize, contentHeight) else Bounds(0, 0, width, firstSize)
        val second = if (horizontal) Bounds(firstSize, 0, secondSize, contentHeight)
            else Bounds(0, firstSize, width, secondSize)
        return Layout(first, second, Bounds(0, contentHeight, width, dock), horizontal)
    }
}
