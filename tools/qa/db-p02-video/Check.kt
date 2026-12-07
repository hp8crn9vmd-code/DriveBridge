package com.headswap.desk.diag

fun main() {
    var checks = 0
    fun verify(ok: Boolean) { check(ok); checks++ }
    val m = VideoWriteObservation()
    verify(m.snapshot(0) == null)
    m.completed(100, 1)
    m.start(100)
    verify(m.snapshot(100)!!.firstWriteMs == null)
    verify(m.snapshot(999)!!.packetsPerSecond == null)
    verify(m.snapshot(1100)!!.packetsPerSecond == 0.0)
    m.completed(0, 200); m.completed(-1, 200)
    verify(m.snapshot(1100)!!.packets == 0L)
    m.completed(100, 200); m.completed(200, 300)
    val s = m.snapshot(1100)!!
    verify(s.packets == 2L && s.payloadBytes == 300L)
    verify(s.firstWriteMs == 100L)
    verify(s.packetsPerSecond == 2.0 && s.payloadBitsPerSecond == 2400.0)
    verify(m.snapshot(299) == null)
    m.completed(100, 299)
    verify(m.snapshot(1100)!!.invalidTimestamps == 1L)
    verify(m.snapshot(1100)!!.packetsPerSecond == null)
    verify(m.snapshot(1100)!!.packets == 2L)
    m.pause(); m.completed(400, 1200)
    verify(m.snapshot(1300) == null)
    m.start(1300)
    verify(m.snapshot(2300)!!.let { it.packets == 0L && it.firstWriteMs == null && it.invalidTimestamps == 0L })
    m.completed(150, 1300)
    verify(m.snapshot(1300)!!.firstWriteMs == 0L)
    m.start(1400)
    verify(m.snapshot(2400)!!.payloadBytes == 0L)
    m.close(); m.start(2500); m.completed(100, 2600)
    verify(m.snapshot(3500) == null)
    val invalid = VideoWriteObservation()
    invalid.start(-1)
    verify(invalid.snapshot(1000) == null)
    val concurrent = VideoWriteObservation()
    concurrent.start(0)
    val workers = (1..4).map { Thread { repeat(1000) { concurrent.completed(100, 1) } } }
    workers.forEach { it.start() }; workers.forEach { it.join() }
    verify(concurrent.snapshot(1000)!!.let { it.packets == 4000L && it.payloadBytes == 400000L })
    println("PASS: $checks assertions")
}
