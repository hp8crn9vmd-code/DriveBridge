package com.headswap.desk.dex
fun main() {
    var checks = 0
    fun verify(ok: Boolean) { check(ok); checks++ }
    val a = DesktopInputDiagnostics("test")
    verify(a.completed(1,0,2_000_000,5_000_000,3,true)==null)
    val report = a.completed(1,4_999_000_000,5_003_000_000,5_008_000_000,7,false)!!
    verify(report.contains("count=2 errors=1"))
    verify(report.contains("queueMs=3.00/max4.00"))
    verify(report.contains("injectMs=4.00/max5.00"))
    verify(report.contains("observedDepthMax=7"))
    verify(report.contains("queueP95Ms=unavailable"))
    val b = DesktopInputDiagnostics("test")
    b.completed(1,0,4_000_000_000,4_001_000_000,128,false)
    b.completed(2,4_500_000_000,4_501_000_000,4_502_000_000,1,true)
    val r2=b.completed(2,9_500_000_000,9_501_000_000,9_502_000_000,1,true)!!
    verify(r2.contains("generation=2 count=2 errors=0"))
    verify(r2.contains("queueMs=1.00/max1.00"))
    verify(r2.contains("observedDepthMax=1"))
    verify(DesktopInputDiagnostics("test").completed(4,0,1_000_000,6_001_000_000,1,false)!!.contains("injectMs=6000.00/max6000.00"))
    val c=DesktopInputDiagnostics("test")
    for(i in 1..20) c.completed(1, i*100_000_000L, i*101_000_000L,i*101_000_000L+2_000_000,1,true)
    verify(c.flush(2)==null)
    val r3=c.flush(1)!!
    verify(r3.contains("queueP95Ms=19.00 injectP95Ms=2.00"))
    verify(c.flush(1)==null)
    val d=DesktopInputDiagnostics("test")
    d.completed(1,3,2,4,1,true)
    val r4=d.flush(1)!!
    verify(r4.contains("queueMs=unavailable injectMs=unavailable"))
    verify(r4.contains("timed=0 invalidTiming=1"))
    val e=DesktopInputDiagnostics("test")
    repeat(4097){e.completed(1,0,0,0,0,true)}
    verify(e.flush(1)!!.contains("timed=4097 invalidTiming=0 queueP95Ms=unavailable"))
    val f=DesktopInputDiagnostics("test")
    repeat(8191){f.completed(1,0,0,0,0,true)}
    verify(f.completed(1,0,0,0,0,true)!!.contains("count=8192"))
    verify(f.flush(1)==null)
    val g=DesktopInputDiagnostics("test")
    g.completed(1,Long.MIN_VALUE,Long.MAX_VALUE,Long.MAX_VALUE,0,true)
    verify(g.flush(1)!!.contains("invalidTiming=1"))
    val lifecycle = DesktopInputDiagnostics("test")
    lifecycle.begin(10)
    lifecycle.completed(10,0,1_000_000,2_000_000,1,true)
    verify(lifecycle.retire(9)==null)
    verify(lifecycle.retire(10)!!.contains("count=1 errors=0"))
    verify(lifecycle.completed(10,0,1_000_000,2_000_000,1,false)==null)
    verify(lifecycle.flush(10)==null)
    verify(lifecycle.retire(10)==null)
    lifecycle.begin(11)
    lifecycle.completed(11,0,2_000_000,3_000_000,1,true)
    lifecycle.begin(11)
    verify(lifecycle.completed(10,0,100_000_000,200_000_000,100,false)==null)
    verify(lifecycle.retire(10)==null)
    val last = lifecycle.retire(11)!!
    verify(last.contains("generation=11 count=1 errors=0"))
    verify(last.contains("queueMs=2.00/max2.00"))
    verify(last.endsWith("windowEnd=retired"))
    val concurrent = DesktopInputDiagnostics("test")
    concurrent.begin(20)
    val workers = (1..4).map { Thread { repeat(100) { concurrent.completed(20,0,1,2,1,true) } } }
    workers.forEach { it.start() }; workers.forEach { it.join() }
    verify(concurrent.retire(20)!!.contains("count=400 errors=0"))
    println("PASS: $checks assertions")
}
