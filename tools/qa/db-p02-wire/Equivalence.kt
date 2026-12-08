package com.headswap.desk.link

import kotlin.random.Random

/** Compare original vs instrumented timeline, with deterministic clocks and input sequence. */
fun main() {
    var comparisons = 0
    repeat(200) { seed ->
        val rng = Random(seed)
        var now = 1_000_000L
        var trim = 0
        val beforeOut = mutableListOf<Triple<Int, Int, Long>>()
        val afterOut = mutableListOf<Triple<Int, Int, Long>>()
        val before = OriginalTimeline({ now }, { trim }) { c,b,t -> beforeOut += Triple(c,b[0].toInt(),t) }
        val after = DesktopAvTimeline({ now }, { trim }) { c,b,t -> afterOut += Triple(c,b[0].toInt(),t) }
        val pending = mutableListOf<Pair<OriginalVideoWrite, VideoWrite>>()
        before.reset(true); after.reset(true)
        repeat(200) {
            now += rng.nextLong(0, 80_000)
            when (rng.nextInt(8)) {
                0,1 -> {
                    val pts = now - rng.nextLong(-10_000, 550_000)
                    val key = rng.nextBoolean(); val fps = rng.nextInt(1,61)
                    val a = before.frame(pts,key,fps); val b = after.frame(pts,key,fps)
                    check((a==null)==(b==null)); if (a!=null && b!=null) pending += a to b
                }
                2 -> if (pending.isNotEmpty()) {
                    val (a,b)=pending[rng.nextInt(pending.size)]
                    check(a.begin()==b.begin())
                }
                3 -> if (pending.isNotEmpty()) {
                    val (a,b)=pending.removeAt(0)
                    check(a.begin()==b.begin()); a.written(); b.written()
                }
                4,5 -> {
                    val pts=now-rng.nextLong(0,250_000); val chan=rng.nextInt(3,6)
                    val data=byteArrayOf(rng.nextInt(128).toByte())
                    check(before.pcm(chan,data,pts)==after.pcm(chan,data,pts))
                }
                6 -> { val active=rng.nextBoolean(); before.reset(active); after.reset(active) }
                7 -> trim=rng.nextInt(0,2100)
            }
            check(before.diagnostics()==after.diagnostics())
            check(beforeOut==afterOut)
            comparisons++
        }
        before.close(); after.close()
        check(before.diagnostics()==after.diagnostics())
    }
    println("PASS 200 deterministic sequences, $comparisons operation-state/output comparisons")
}
