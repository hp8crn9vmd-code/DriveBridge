package com.headswap.desk.diag

private var checks = 0
private fun verify(ok: Boolean, name: String) { check(ok) { name }; checks++ }
fun main() {
    val a = AudioWriteObservation(1000)
    fun media(n: Int, now: Long) = a.completed(3, 0x00030006, n, n, now)
    fun lane(c: Int, now: Long = 2000) = a.snapshot(now)!!.channels[c]
    verify(a.snapshot(999) == null, "before start")
    verify(a.snapshot(1000)!!.channels.size == 3, "fixed channels")
    verify(lane(0, 1999).packetsPerSecond == null, "short interval")
    verify(lane(0).let { it.packetsPerSecond == 0.0 && it.payloadBitsPerSecond == 0.0 && it.firstWriteMs == null }, "measured zero")
    for (p in listOf(3 to 0x00030001, 3 to 0x00030002, 3 to 0x00030003, 3 to 0x00030004,
        4 to 0x00040001, 4 to 0x00040002, 5 to 0x00050002, 5 to 0x00050004, 5 to 0x00058001,
        2 to 0x00030006, 3 to 0x00040003, 4 to 0x00050003, 7 to 0x00030006))
        a.completed(p.first,p.second,4,4,1100)
    verify(a.snapshot(2000)!!.channels.all { it.packets == 0L && it.invalidLengths == 0L }, "controls, inbound mic and wrong channel excluded")
    media(0,1100)
    verify(lane(0).let { it.emptyDataMessages == 1L && it.packets == 0L }, "empty data separately")
    a.completed(3,0x00030006,-1,4,1100)
    a.completed(3,0x00030006,8,4,1100)
    a.completed(3,0x00030006,4,8,1100)
    a.completed(3,0x00030006,0,-1,1100)
    verify(lane(0).let { it.invalidLengths == 4L && it.payloadBytes == 0L }, "malformed lengths excluded")
    media(100,1200); media(300,1500)
    verify(lane(0).let { it.packets == 2L && it.payloadBytes == 400L && it.firstWriteMs == 200L }, "media data and first callback")
    verify(lane(0).let { it.packetsPerSecond == 2.0 && it.payloadBitsPerSecond == 3200.0 }, "session rates")
    a.completed(4,0x00040003,50,50,1300)
    a.completed(5,0x00050003,75,75,1400)
    verify(lane(1).let { it.channel == AudioWriteObservation.Channel.TTS && it.packets == 1L && it.payloadBytes == 50L }, "TTS lane")
    verify(lane(2).let { it.channel == AudioWriteObservation.Channel.VR && it.packets == 1L && it.payloadBytes == 75L }, "VR lane")
    verify(a.snapshot(1499) == null, "snapshot before latest valid callback")
    media(10,1400)
    verify(lane(0).let { it.packets == 3L && it.payloadBytes == 410L && it.invalidTimestamps == 1L }, "clock regression retains completed byte counts")
    verify(lane(0).let { it.packetsPerSecond == null && it.payloadBitsPerSecond == null && it.firstWriteMs == 200L }, "invalid timing suppresses rates")
    verify(lane(1).packetsPerSecond == 1.0, "independent lane timing")
    media(20,1500)
    verify(lane(0).let { it.packets == 4L && it.invalidTimestamps == 1L }, "same timestamp valid")
    val end = a.close(2000)!!
    verify(end.channels[0].payloadBytes == 430L, "terminal snapshot")
    media(100,2100)
    verify(a.snapshot(2100) == null && a.close(2100) == null, "terminal collector")
    verify(AudioWriteObservation(-1).snapshot(2000) == null, "invalid start")
    val b=AudioWriteObservation(0)
    val threads=(0 until 4).map { Thread { repeat(2000) { b.completed(3,0x00030006,128,128,100) } }.apply { start() } }
    threads.forEach { it.join() }
    verify(b.snapshot(1000)!!.channels[0].let { it.packets == 8000L && it.payloadBytes == 1024000L && it.invalidTimestamps == 0L }, "concurrent completions")
    verify(b.snapshot(1000)!!.channels.drop(1).all { it.packets == 0L }, "other lanes untouched")
    println("PASS $checks assertions")
}
