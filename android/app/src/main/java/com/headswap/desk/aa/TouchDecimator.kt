package com.headswap.desk.aa

/**
 * Single-finger MOVE decimation ([TouchDecimation] setting). Head units such as VW CNS2 Delphi send up to about 70 events per second,
 * while video runs at up to 30 fps and AA does not display extra points. Forward every nth consecutive single-finger MOVE, counting
 * from the first after the last different event. Keep a skipped MOVE pending: any other event (DOWN, UP,
 * second finger, MOVE with second-finger coordinates) first flushes it because the last point before finger release
 * must not be lost. Synchronous, no timers.
 */
class TouchDecimator(
    private val sink: (action: Int, x: Int, y: Int, px: Int, py: Int) -> Unit,
) {
    /** [receivedNs]: the held event's own receipt time (DB-P07 ingress), not the later message's. */
    private class Ev(val action: Int, val x: Int, val y: Int, val px: Int, val py: Int,
        val receivedNs: Long? = com.headswap.desk.dex.InputIngress.current())

    private val lock = Any()
    private var count = 0                      // single-finger MOVE events since the last different event
    private var pending: Ev? = null            // last skipped MOVE

    fun onTouch(action: Int, x: Int, y: Int, px: Int, py: Int, every: Int) = synchronized(lock) {
        val single = (action and 0xFF) == AapMessages.TOUCH_MOVE && px == 0 && py == 0 && action ushr 8 == 0
        if (every <= 1 || !single) {
            flushLocked()
            count = 0
            sink(action, x, y, px, py)
            return@synchronized
        }
        if (count++ % every == 0) {
            pending = null
            sink(action, x, y, px, py)
        } else {
            pending = Ev(action, x, y, px, py)
        }
    }

    /** Session closed: reset counter and pending MOVE. */
    fun reset() = synchronized(lock) {
        count = 0
        pending = null
    }

    private fun flushLocked() {
        val e = pending ?: return
        pending = null
        com.headswap.desk.dex.InputIngress.receivedAt(e.receivedNs) { sink(e.action, e.x, e.y, e.px, e.py) }
    }
}
