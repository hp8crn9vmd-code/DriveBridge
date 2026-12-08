package com.headswap.desk.desktop

import com.headswap.desk.desktop.DashboardPlacementObservation.Outcome
import com.headswap.desk.desktop.DashboardPlacementObservation.TaskState
import com.headswap.desk.desktop.DashboardPlacementObservation.Ticket
private var checks = 0
private fun verify(ok: Boolean, label: String) { check(ok) { label }; checks++ }
fun main() {
    val ticket = Ticket(3, 7, 100)
    fun report(outcome: Outcome = Outcome.SUBMITTED_CONFIRMED, state: Int? = 2, now: Long = 250,
        t: Ticket = ticket, serial: Long = 3, handle: Int = 7, owner: Boolean = true) =
        DashboardPlacementObservation.report(t,serial,handle,owner,outcome,state,now)
    verify(report()!!.submissionToObservationMs == 150L, "confirmed offset")
    verify(report()!!.taskState == TaskState.FOREGROUND, "confirmed foreground")
    verify(report(now=100)!!.submissionToObservationMs == 0L, "zero elapsed")
    verify(report(now=99)!!.submissionToObservationMs == null, "clock regression")
    verify(report(t=Ticket(3,7,-1))!!.submissionToObservationMs == null, "invalid start")
    verify(report(t=Ticket(3,7,null))!!.submissionToObservationMs == null, "unknown start")
    verify(report(outcome=Outcome.EXISTING_FOREGROUND)!!.submissionToObservationMs == null, "reuse not submitted")
    verify(report(outcome=Outcome.EXISTING_FOREGROUND)!!.outcome == Outcome.EXISTING_FOREGROUND, "reuse distinct")
    verify(report(outcome=Outcome.SUBMITTED_TIMEOUT,state=0)!!.taskState == TaskState.ABSENT, "timeout absent")
    verify(report(outcome=Outcome.SUBMITTED_TIMEOUT,state=1)!!.taskState == TaskState.PRESENT, "timeout present")
    verify(report(outcome=Outcome.SUBMITTED_TIMEOUT,state=null)!!.taskState == TaskState.UNKNOWN, "timeout unknown")
    verify(report(outcome=Outcome.SUBMITTED_TIMEOUT,state=99)!!.taskState == TaskState.UNKNOWN, "unexpected state")
    verify(report(outcome=Outcome.SUBMITTED_TIMEOUT,state=2) == null, "contradictory timeout")
    verify(report(state=1) == null, "not confirmed")
    verify(report(state=null) == null, "no task proof")
    verify(report(outcome=Outcome.EXISTING_FOREGROUND,state=0) == null, "reuse without proof")
    verify(report(serial=4) == null, "stale request")
    verify(report(handle=8) == null, "replaced lease")
    verify(report(owner=false) == null, "retired output")
    verify(report(t=Ticket(3,0,100),handle=0) == null, "no lease")
    repeat(1000) { i ->
        val current = Ticket(i.toLong(), i+1, i.toLong())
        check(report(t=current,serial=i.toLong(),handle=i+1,now=i.toLong()+10)!!.submissionToObservationMs == 10L)
        check(report(t=current,serial=i.toLong()+1,handle=i+1) == null)
        check(report(t=current,serial=i.toLong(),handle=i+2) == null)
    }
    verify(true,"1000 identity sequences")
    println("PASS $checks assertions")
}
