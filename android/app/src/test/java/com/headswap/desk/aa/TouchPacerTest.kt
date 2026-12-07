package com.headswap.desk.aa

import org.junit.Assert.assertEquals
import org.junit.Test

class TouchPacerTest {
    private val timers = FakeTimers()
    private val out = ArrayList<Pair<Long, Int>>()     // send time, y * 10 + action
    private val pacer = TouchBurstPacer({ timers.now }, timers::schedule) { a, _, y, _, _ -> out.add(timers.now to (y * 10 + (a and 0xFF))) }

    private fun move(y: Int) = pacer.onTouch(AapMessages.TOUCH_MOVE, 100, y, 0, 0)

    /** Batch of n MOVE events with gap ms, as on Delphi. */
    private fun burst(from: Int, n: Int, gap: Long = 1) {
        for (i in 0 until n) {
            move(from + i)
            if (i < n - 1) timers.advance(gap)
        }
    }

    private fun moveTimes() = out.filter { it.second % 10 == AapMessages.TOUCH_MOVE }.map { it.first }

    @Test
    fun burstIsSpreadByItsOwnSize() {
        pacer.onTouch(AapMessages.TOUCH_DOWN, 100, 0, 0, 0)
        burst(1, 14)                                               // 0..13 ms; step 196 / 14 = 14 ms
        assertEquals(listOf(0L), moveTimes())                      // first MOVE immediately, remaining events wait
        timers.advance(196 - 13)
        assertEquals((0..13).map { it * 14L }, moveTimes())
        out.clear()
        burst(15, 7)                                               // short batch at gesture end: step 196 / 7 = 28 ms
        timers.advance(196)
        assertEquals((0..6).map { 196 + it * 28L }, moveTimes())
        assertEquals((15..21).map { it * 10 + AapMessages.TOUCH_MOVE }, out.map { it.second })
    }

    @Test
    fun slowBurstReplansOnEveryEvent() {
        pacer.onTouch(AapMessages.TOUCH_DOWN, 100, 0, 0, 0)
        burst(1, 14, gap = 2)                                      // batch spans 26 ms, longer than step
        timers.advance(196 - 26)
        // while batch incomplete, second MOVE used estimate 196 / 10; after final event, use 14 ms grid
        assertEquals(listOf(0L, 19L) + (2..13).map { it * 14L }, moveTimes())
    }

    @Test
    fun tailIsFlushedInOrderWhenNextBurstComesEarly() {
        burst(1, 14)
        timers.advance(100 - 13)                                   // sent 0, 14 .. 98: first eight
        assertEquals(8, out.size)
        burst(15, 2)
        assertEquals((1..15).map { it * 10 + AapMessages.TOUCH_MOVE }, out.map { it.second })
        assertEquals(List(7) { 100L }, out.drop(8).map { it.first })  // six-event tail and first MOVE of new batch
    }

    @Test
    fun fingerPauseDoesNotStretchInterval() {
        burst(1, 14)
        timers.advance(1000 - 13)                                  // finger paused: 1000 ms > 1.5 x 196
        out.clear()
        burst(15, 14)
        timers.advance(196)
        assertEquals((0..13).map { 1000 + it * 14L }, moveTimes())  // step remains 14 ms
    }

    @Test
    fun upFlushesQueueAndStopsTimer() {
        pacer.onTouch(AapMessages.TOUCH_DOWN, 100, 0, 0, 0)
        burst(1, 14)
        timers.advance(196 - 13)
        burst(15, 14)
        timers.advance(5)                                          // batch 196..209, second MOVE sent at 196 + 14
        val sent = out.size
        pacer.onTouch(AapMessages.TOUCH_UP, 100, 99, 0, 0)          // UP: flush queue first, then UP
        assertEquals((17..28).map { it * 10 + AapMessages.TOUCH_MOVE } + (99 * 10 + AapMessages.TOUCH_UP), out.drop(sent).map { it.second })
        timers.advance(1000)
        assertEquals(sent + 13, out.size)                          // timer sends nothing after UP
        assertEquals(1, pacer.bursts)
    }
}
