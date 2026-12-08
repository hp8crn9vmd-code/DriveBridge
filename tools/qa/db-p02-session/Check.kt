package com.headswap.desk.diag

import com.headswap.desk.diag.SessionMilestones.Event
private var checks = 0
private fun verify(ok: Boolean, label: String) { check(ok) { label }; checks++ }
fun main() {
    var now = 1000L
    val s = SessionMilestones(now) { now }
    fun row(e: Event) = s.snapshot()!!.milestones.single { it.event == e }
    verify(s.snapshot()!!.elapsedMs == 0L, "zero session age")
    verify(s.snapshot()!!.milestones.size == 9, "bounded event set")
    verify(s.snapshot()!!.milestones.all { it.count == 0L && it.firstOffsetMs == null }, "not observed")
    s.record(Event.TRANSPORT_START_INVOKED)
    verify(row(Event.TRANSPORT_START_INVOKED).firstOffsetMs == 0L, "measured zero")
    now += 10; s.record(Event.PROTOCOL_REJECTED)
    verify(row(Event.PROTOCOL_ACCEPTED).count == 0L, "reject not accepted")
    now += 10; s.record(Event.PROTOCOL_ACCEPTED)
    verify(row(Event.PROTOCOL_ACCEPTED).firstOffsetMs == 20L, "protocol first")
    now += 10; s.record(Event.PROTOCOL_REPEATED); s.record(Event.PROTOCOL_REPEATED)
    verify(row(Event.PROTOCOL_REPEATED).let { it.count == 2L && it.firstOffsetMs == 30L }, "repeat count")
    verify(row(Event.PROTOCOL_ACCEPTED).count == 1L, "repeat not new acceptance")
    s.record(Event.AUTH_RESULT_UNPARSED)
    verify(row(Event.AUTH_RESULT_PARSED).count == 0L, "unparsed separate")
    now += 10; s.record(Event.AUTH_RESULT_PARSED)
    verify(row(Event.AUTH_RESULT_PARSED).firstOffsetMs == 40L, "parsed result only")
    now += 10; s.record(Event.VIDEO_START)
    verify(row(Event.FIRST_NONEMPTY_VIDEO_DATA_WRITE).count == 0L, "start not write")
    now += 10; s.videoWritten(); s.videoWritten()
    verify(row(Event.FIRST_NONEMPTY_VIDEO_DATA_WRITE).let { it.count == 1L && it.firstOffsetMs == 60L }, "first write once")
    now += 10; s.record(Event.VIDEO_PAUSE); s.record(Event.VIDEO_START); s.videoWritten()
    verify(row(Event.VIDEO_START).let { it.count == 2L && it.firstOffsetMs == 50L }, "restart does not reset first")
    verify(row(Event.VIDEO_PAUSE).count == 1L, "pause counted")
    verify(row(Event.FIRST_NONEMPTY_VIDEO_DATA_WRITE).count == 1L, "session first retained")
    now -= 20; s.record(Event.PROTOCOL_REPEATED)
    verify(s.snapshot()!!.elapsedMs == null, "regressed snapshot unavailable")
    verify(s.snapshot()!!.invalidClockSamples == 1L, "regressed event count")
    verify(row(Event.PROTOCOL_REPEATED).count == 3L, "event still observed")
    now = 1100; val terminal = s.close()!!
    verify(terminal.elapsedMs == 100L, "terminal age")
    s.record(Event.VIDEO_START); s.videoWritten()
    verify(s.close() == null && s.snapshot() == null, "terminal retirement")
    var clock = 9L
    val invalidFirst = SessionMilestones(10) { clock }
    invalidFirst.record(Event.VIDEO_START); clock = 12; invalidFirst.record(Event.VIDEO_START)
    verify(invalidFirst.snapshot()!!.milestones.single { it.event == Event.VIDEO_START }.let { it.count == 2L && it.firstOffsetMs == null }, "no invented first time")
    verify(SessionMilestones(-1) { 100L }.snapshot()!!.elapsedMs == null, "invalid start")
    val concurrent = SessionMilestones(0) { 100L }
    val threads = List(4) { Thread { repeat(2000) { concurrent.videoWritten(); concurrent.record(Event.PROTOCOL_REPEATED) } }.apply { start() } }
    threads.forEach { it.join() }
    verify(concurrent.snapshot()!!.milestones.single { it.event == Event.FIRST_NONEMPTY_VIDEO_DATA_WRITE }.count == 1L, "concurrent first")
    verify(concurrent.snapshot()!!.milestones.single { it.event == Event.PROTOCOL_REPEATED }.count == 8000L, "concurrent count")
    repeat(100) {
        val x = SessionMilestones(0) { 1L }; var end: SessionMilestones.Snapshot? = null
        val a = Thread { x.videoWritten() }; val b = Thread { end = x.close() }
        a.start(); b.start(); a.join(); b.join()
        check(end!!.milestones.single { it.event == Event.FIRST_NONEMPTY_VIDEO_DATA_WRITE }.count in 0L..1L)
        check(x.snapshot() == null && x.close() == null)
    }
    verify(true, "100 close races")
    println("PASS $checks assertions")
}
