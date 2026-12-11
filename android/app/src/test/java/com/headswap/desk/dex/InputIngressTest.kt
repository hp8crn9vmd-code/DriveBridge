package com.headswap.desk.dex

import com.headswap.desk.aa.AapMessages
import com.headswap.desk.aa.TouchDecimator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.concurrent.thread

class InputIngressTest {
    @Test fun receiptTimeIsScopedToTheHandlingThreadAndRestored() {
        assertNull(InputIngress.current())
        InputIngress.receivedAt(100L) {
            assertEquals(100L, InputIngress.current())
            var other: Long? = -1L
            thread { other = InputIngress.current() }.join()
            assertNull(other) // A worker or timer thread never inherits a receipt time.
            InputIngress.receivedAt(200L) { assertEquals(200L, InputIngress.current()) }
            assertEquals(100L, InputIngress.current())
            InputIngress.receivedAt(null) { assertNull(InputIngress.current()) }
            assertEquals(100L, InputIngress.current())
        }
        assertNull(InputIngress.current())
        runCatching { InputIngress.receivedAt(300L) { throw IllegalStateException() } }
        assertNull(InputIngress.current()) // Restored after a failure too.
    }

    @Test fun aHeldMoveIsReleasedWithItsOwnReceiptTimeNotTheLaterMessages() {
        val seen = ArrayList<Pair<String, Long?>>()
        val dec = TouchDecimator { a, _, y, _, _ ->
            val name = if ((a and 0xFF) == AapMessages.TOUCH_UP) "U" else if ((a and 0xFF) == AapMessages.TOUCH_DOWN) "D" else "M$y"
            seen += name to InputIngress.current()
        }
        fun at(ns: Long, action: Int, y: Int) = InputIngress.receivedAt(ns) { dec.onTouch(action, 10, y, 0, 0, 3) }
        at(1, AapMessages.TOUCH_DOWN, 0)
        at(2, AapMessages.TOUCH_MOVE, 1) // forwarded
        at(3, AapMessages.TOUCH_MOVE, 2) // held
        at(4, AapMessages.TOUCH_MOVE, 3) // held, replaces
        at(9, AapMessages.TOUCH_UP, 0)   // flushes the held MOVE first
        assertEquals(listOf<Pair<String, Long?>>("D" to 1L, "M1" to 2L, "M3" to 4L, "U" to 9L), seen)
    }
}
