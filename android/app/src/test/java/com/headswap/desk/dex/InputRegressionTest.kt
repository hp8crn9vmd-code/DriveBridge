package com.headswap.desk.dex

import com.headswap.desk.CarlifeTouch
import com.headswap.desk.Msg
import com.headswap.desk.PbWriter
import com.headswap.desk.aa.AaBridgeCore
import com.headswap.desk.aa.FakeLink
import com.headswap.desk.aa.FakePeer
import com.headswap.desk.aa.NativeDesktopGeometry
import com.headswap.desk.aa.TouchDecimation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * DB-P07 1,000-event input regression through the app's own code: receiver TOUCH_ACTION bytes ->
 * [CarlifeTouch] -> the session's forwarding rule -> [AaBridgeCore] (decimation, finger tracking,
 * mapping) -> [DesktopTouchState.contacts] (the connectors' conversion) -> [DesktopTouchState]
 * (the injection worker's contact state). Pane routing inside Android is not covered here.
 */
class InputRegressionTest {
    /** One receiver message: CarLife action (pointer index in the high byte) and coordinates. */
    private data class Sent(val action: Int, val x: Int, val y: Int, val px: Int = 0, val py: Int = 0) {
        val masked get() = action and 0xFF
    }

    private fun script(w: Int, h: Int, seed: Int): List<Sent> {
        val r = Random(seed)
        fun px() = 1 + r.nextInt(w - 1)
        fun py() = 1 + r.nextInt(h - 1)
        val out = ArrayList<Sent>()
        fun drag(moves: Int) {
            var x = px(); var y = py()
            out += Sent(0, x, y)
            repeat(moves) { x = px(); y = py(); out += Sent(2, x, y) }
            out += Sent(1, x, y)
        }
        while (1000 - out.size >= 14) when (r.nextInt(4)) {
            0 -> drag(0) // tap
            1 -> drag(1 + r.nextInt(9))
            2 -> { // two-finger gesture: DOWN, POINTER_DOWN, MOVEs, POINTER_UP of the second finger, UP
                var x = px(); var y = py(); var x2 = px(); var y2 = py()
                out += Sent(0, x, y)
                out += Sent(5 or (1 shl 8), x, y, x2, y2)
                repeat(1 + r.nextInt(6)) { x = px(); y = py(); x2 = px(); y2 = py(); out += Sent(2, x, y, x2, y2) }
                out += Sent(6 or (1 shl 8), x, y, x2, y2)
                out += Sent(1, x, y)
            }
            else -> { val x = px(); val y = py(); out += Sent(0, x, y); out += Sent(2, x, y); out += Sent(3, x, y) }
        }
        drag(1000 - out.size - 2)
        check(out.size == 1000)
        return out
    }

    private class Run(val injected: List<DesktopTouchState.Event>, val state: DesktopTouchState)

    private fun replay(sent: List<Sent>, w: Int, h: Int, decimation: TouchDecimation): Run {
        val core = AaBridgeCore({ _, _ -> }, { 0L }).also { it.attach(FakeLink()) }
        val peer = FakePeer()
        core.peer = peer
        core.desktopInputEnabled = true
        core.videoMode = NativeDesktopGeometry(w, h)
        core.touchDecimationProvider = { decimation }
        for (m in sent) {
            val body = PbWriter().int32(1, m.action).int32(2, m.x).int32(3, m.y).apply {
                if (m.px != 0 || m.py != 0) int32(4, m.px).int32(5, m.py)
            }.toByteArray()
            val t = checkNotNull(CarlifeTouch.parse(Msg.TOUCH_ACTION, body))
            assertEquals(m.action, t.action); assertEquals(m.x to m.y, t.x to t.y)
            // The session's forwarding rule (CarLifeSession.onTouch) for desktop input.
            if (t.masked in setOf(0, 1, 2, 5, 6) || t.masked == 3) core.onCarlifeTouch(t.action, t.x, t.y, t.px, t.py)
        }
        val state = DesktopTouchState()
        val injected = peer.events.flatMap { (action, index, points) ->
            // Every packet the bridge forwards is a valid gesture step: none is dropped by the connector.
            val c = DesktopTouchState.contacts(action, index, points, w, h)
            assertNotNull("action $action index $index", c)
            state.events(action, index, c!!.ids, c.xs, c.ys, w, h)
        }
        return Run(injected, state)
    }

    private fun expected(m: Sent): List<DesktopTouchState.Point> {
        val first = DesktopTouchState.Point(0, m.x.toFloat(), m.y.toFloat())
        return if (m.px != 0 || m.py != 0) listOf(first, DesktopTouchState.Point(1, m.px.toFloat(), m.py.toFloat()))
            else listOf(first)
    }

    @Test fun everyEventReachesTheDesktopInOrderWithExactCoordinatesInEveryOrientation() {
        for ((w, h) in listOf(1280 to 720, 720 to 1280, 1920 to 720, 1080 to 1080)) {
            val sent = script(w, h, seed = w * 31 + h)
            val run = replay(sent, w, h, TouchDecimation.OFF)
            assertEquals("${w}x$h", 1000, run.injected.size)
            for ((i, pair) in sent.zip(run.injected).withIndex()) {
                val (m, e) = pair
                assertEquals("${w}x$h #$i action", m.masked, e.action)
                assertEquals("${w}x$h #$i index", m.action ushr 8, e.actionIndex)
                // A cancel releases the live contacts at their last position, not the cancel packet's.
                if (m.masked != 3) assertEquals("${w}x$h #$i points", expected(m), e.points)
            }
            assertNull("${w}x$h: no contact left down", run.state.cancel())
            assertEquals(sent.count { it.masked == 0 }, run.injected.count { it.action == 1 || it.action == 3 })
        }
    }

    @Test fun decimationDropsOnlyIntermediateSingleFingerMovesAndKeepsTheLastPointBeforeRelease() {
        val (w, h) = 1280 to 720
        val sent = script(w, h, seed = 7)
        for (decimation in listOf(TouchDecimation.X2)) {
            val run = replay(sent, w, h, decimation)
            val sentOther = sent.filter { it.masked != 2 || it.px != 0 }
            val injectedOther = run.injected.filter { it.action != 2 || it.points.size == 2 }
            // Everything except single-finger MOVE arrives, in order, unchanged.
            assertEquals(sentOther.map { it.masked }, injectedOther.map { it.action })
            for ((m, e) in sentOther.zip(injectedOther)) if (m.masked != 3) assertEquals(expected(m), e.points)
            val singleMoves = sent.count { it.masked == 2 && it.px == 0 }
            val injectedMoves = run.injected.count { it.action == 2 && it.points.size == 1 }
            assertTrue("$decimation thins moves", injectedMoves < singleMoves)
            // The last point before each release is never lost: each UP follows a contact at its own position.
            for ((i, e) in run.injected.withIndex()) if (e.action == 1 && i > 0) {
                val before = run.injected[i - 1]
                assertEquals("$decimation UP #$i", e.points, before.points.take(1))
            }
            assertNull(run.state.cancel())
        }
    }

    @Test fun outOfDisplayCoordinatesAreClampedAndInvalidPacketsAreNeverInjected() {
        val (w, h) = 1280 to 720
        val far = com.headswap.desk.aa.TouchPoint(0, 5000, -3)
        val c = checkNotNull(DesktopTouchState.contacts(0, 0, listOf(far), w, h))
        assertEquals(1279f to 0f, c.xs[0] to c.ys[0])
        assertNull(DesktopTouchState.contacts(0, 0, emptyList(), w, h))
        assertNull(DesktopTouchState.contacts(5, 0, listOf(far), w, h)) // pointer action needs two contacts
        assertNull(DesktopTouchState.contacts(0, 0, listOf(far, far.copy(id = 1)), w, h)) // DOWN has one contact
        assertNull(DesktopTouchState.contacts(2, 0, listOf(far, far), w, h)) // duplicate ids
        assertNull(DesktopTouchState.contacts(0, 0, listOf(far), 0, h))
    }
}
