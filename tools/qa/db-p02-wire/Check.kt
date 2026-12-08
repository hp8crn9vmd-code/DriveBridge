package com.headswap.desk.link

private var checks = 0
private fun verify(value: Boolean, label: String) {
    check(value) { label }; checks++
}
fun main() {
    val o = DesktopWireObservation()
    verify(o.snapshot(0) == null, "inactive")
    o.reset(true, -2_000_000)
    val empty = o.snapshot(-1_000_000)!!
    verify(empty.completed == 0L && empty.writesPerSecond == 0.0, "measured zero")
    verify(empty.meanPresentationToWriteUs == null && empty.maxPresentationToWriteUs == null, "no age samples")
    o.record(-2_100_000, -1_900_000, false)
    o.record(-1_900_000, -1_500_000, true)
    val short = o.snapshot(-1_500_000)!!
    verify(short.writesPerSecond == null, "short duration")
    val s = o.snapshot(-1_000_000)!!
    verify(s.completed == 2L && s.staleCompleted == 1L, "completion counts")
    verify(s.validAges == 2L && s.meanPresentationToWriteUs == 300_000.0 && s.maxPresentationToWriteUs == 400_000L, "exact age stats")
    verify(s.writesPerSecond == 2.0, "rate")
    o.record(0, -1_400_000, false)
    verify(o.snapshot(-1_000_000)!!.let { it.invalidAge == 1L && it.validAges == 2L && it.completed == 3L }, "future presentation invalid")
    o.record(-1_700_000, -1_600_000, false)
    verify(o.snapshot(-1_000_000)!!.let { it.invalidClock == 1L && it.invalidAge == 2L && it.writesPerSecond == null }, "clock regression")
    verify(o.snapshot(-1_500_000) == null, "regressed snapshot")
    o.reset(false, 0); o.record(0, 1, false)
    verify(o.snapshot(1) == null, "pause")
    o.reset(true, 0); verify(o.snapshot(1_000_000)!!.completed == 0L, "reset")
    o.record(0, 0, false)
    verify(o.snapshot(1_000_000)!!.let { it.validAges == 1L && it.meanPresentationToWriteUs == 0.0 && it.maxPresentationToWriteUs == 0L }, "valid zero age")
    var now = 1_000_000L
    val t = DesktopAvTimeline({ now }) { _, _, _ -> }
    verify(t.wireSnapshot() == null, "timeline initially inactive")
    t.reset(true)
    val first = t.frame(now, true, 30)!!
    verify(first.begin() && first.begin(), "fragment begin reuses admission")
    verify(t.wireSnapshot()!!.completed == 0L, "no completion on first fragments")
    now += 80_000; first.written()
    verify(t.wireSnapshot()!!.let { it.completed == 1L && it.meanPresentationToWriteUs == 80_000.0 }, "last fragment records")
    first.written(); verify(t.wireSnapshot()!!.completed == 1L, "duplicate callback not counted")
    val old = t.frame(now, false, 30)!!
    verify(old.begin(), "prior epoch admitted")
    t.reset(true); old.written()
    verify(t.wireSnapshot()!!.completed == 0L, "old epoch completion rejected")
    val rejected = t.frame(now, false, 30)!!
    verify(!rejected.begin(), "non-key rejected without reference")
    rejected.written(); verify(t.wireSnapshot()!!.completed == 0L, "rejected write excluded")
    val blocked = t.frame(now, true, 30)!!
    verify(blocked.begin(), "blocked write admitted")
    now += 600_000; blocked.written()
    verify(t.wireSnapshot()!!.let { it.completed == 1L && it.staleCompleted == 1L && it.maxPresentationToWriteUs == 600_000L }, "stale completion still observed")
    verify(t.frame(now, false, 30) == null, "existing stale recovery preserved")
    t.reset(false); verify(t.wireSnapshot() == null, "timeline paused")
    t.close(); t.reset(true); verify(t.wireSnapshot() == null, "terminal close")
    println("PASS $checks assertions")
}
