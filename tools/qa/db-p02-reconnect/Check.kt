package com.headswap.desk.diag

import com.headswap.desk.diag.SessionContinuityObservation.Transport
private var checks = 0
private fun verify(ok: Boolean, label: String) { check(ok) { label }; checks++ }
fun main() {
    val c = SessionContinuityObservation<Any>()
    val a = Any(); val b = Any(); val d = Any(); val e = Any()
    val initial = c.assigned(a, Transport.USB_AOA, 100, false)!!
    verify(initial.ordinal == 1L && initial.previousTransport == null, "initial")
    verify(initial.previousCloseToAssignmentMs == null && !initial.hostReservationReused, "cold no gap")
    verify(c.assigned(a, Transport.TCP6, 200, true) == null, "duplicate assignment ignored")
    verify(!c.ended(b, 300, true), "foreign close ignored")
    verify(c.ended(a, 500, true), "eligible close")
    verify(!c.ended(a, 600, true), "duplicate close ignored")
    val warm = c.assigned(b, Transport.USB_AOA, 800, true)!!
    verify(warm.ordinal == 2L && warm.previousTransport == Transport.USB_AOA, "same transport")
    verify(warm.previousCloseToAssignmentMs == 300L && warm.hostReservationReused, "warm reservation and measured gap")
    verify(!c.ended(a, 900, true), "late old close ignored")
    verify(c.ended(b, 1000, true), "next close")
    val cross = c.assigned(d, Transport.TCP6, 1000, false)!!
    verify(cross.previousTransport == Transport.USB_AOA && cross.transport == Transport.TCP6, "cross transport")
    verify(cross.previousCloseToAssignmentMs == 0L && !cross.hostReservationReused, "zero valid")
    verify(c.ended(d, 2000, false), "explicit stop not eligible")
    verify(c.assigned(e, Transport.USB_AOA, 2100, true)!!.previousCloseToAssignmentMs == null, "no stop correlation")
    verify(c.ended(e, 2200, true), "eligible again")
    val backward = c.assigned(a, Transport.UNKNOWN, 2199, false)!!
    verify(backward.previousTransport == Transport.USB_AOA && backward.previousCloseToAssignmentMs == null, "regression unknown")
    verify(c.ended(a, -1, true), "invalid close time")
    verify(c.assigned(b, Transport.TCP_DEBUG, 2300, true)!!.previousTransport == null, "invalid history not used")
    val replace = c.assigned(d, Transport.TCP6, 2400, false)!!
    verify(replace.previousTransport == null && replace.previousCloseToAssignmentMs == null, "replacement not reconnect")
    verify(!c.ended(b, 2500, true), "stale replacement close")
    verify(c.ended(d, 2600, true), "replacement owner closes")
    c.forget()
    verify(c.assigned(e, Transport.USB_AOA, 2700, false)!!.previousTransport == null, "stop clears gap")
    c.forget()
    verify(!c.ended(e, 2800, true), "destroy clears owner")
    verify(c.assigned(a, Transport.USB_AOA, 2900, false)!!.previousCloseToAssignmentMs == null, "new after forget")
    repeat(1000) { i ->
        val x = Any(); val y = Any()
        c.forget(); c.assigned(x, Transport.USB_AOA, i.toLong(), false)
        check(c.ended(x, i.toLong()+1,true))
        val s = c.assigned(y, Transport.TCP6, i.toLong()+2,true)!!
        check(s.previousCloseToAssignmentMs == 1L && s.previousTransport == Transport.USB_AOA)
        check(!c.ended(x, i.toLong()+3,true))
    }
    verify(true, "1000 lifecycle sequences")
    println("PASS $checks assertions")
}
