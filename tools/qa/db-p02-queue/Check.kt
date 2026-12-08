package com.headswap.desk.aa

import kotlin.random.Random
private var checks = 0
private fun verify(ok: Boolean, label: String) { check(ok) { label }; checks++ }
fun main() {
    fun snap(now: Long = 1000, bytes: Long = 200, packets: Int = 2, sample: DrainMeter.Sample? = null) =
        VideoQueueObservation.snapshot(now, bytes, packets, sample)
    val fresh = DrainMeter.Sample(2000.0, 1000)
    verify(snap().rateStatus == VideoQueueObservation.RateStatus.UNAVAILABLE, "no sample")
    verify(snap().estimatedBacklogMs == null, "nonempty unknown")
    verify(snap(bytes=0,packets=0).estimatedBacklogMs == 0.0, "empty zero")
    verify(snap(sample=fresh).estimatedBacklogMs == 100.0, "fresh estimate")
    verify(snap(sample=fresh).drainSampleAgeMs == 0L, "age zero")
    verify(snap(now=6000,sample=fresh).rateStatus == VideoQueueObservation.RateStatus.FRESH, "freshness boundary")
    verify(snap(now=6001,sample=fresh).let { it.rateStatus == VideoQueueObservation.RateStatus.STALE && it.estimatedBacklogMs == null && it.drainBytesPerSec == 2000.0 }, "stale historical rate only")
    verify(snap(now=999,sample=fresh).rateStatus == VideoQueueObservation.RateStatus.INVALID, "future timestamp")
    verify(snap(sample=DrainMeter.Sample(2000.0,-1)).drainSampleAgeMs == null, "negative timestamp")
    verify(snap(sample=DrainMeter.Sample(0.0,1000)).rateStatus == VideoQueueObservation.RateStatus.INVALID, "zero rate invalid")
    verify(snap(sample=DrainMeter.Sample(-1.0,1000)).estimatedBacklogMs == null, "negative rate invalid")
    verify(snap(sample=DrainMeter.Sample(Double.NaN,1000)).drainBytesPerSec == null, "nan rejected")
    verify(snap(sample=DrainMeter.Sample(Double.POSITIVE_INFINITY,1000)).drainBytesPerSec == null, "infinite rejected")
    verify(snap(bytes=-1,sample=fresh).let { it.pendingInnerBytes == null && it.estimatedBacklogMs == null }, "negative bytes")
    verify(snap(packets=-1,sample=fresh).let { it.pendingVideoPackets == null && it.estimatedBacklogMs == null }, "negative packets")
    verify(snap(bytes=0,packets=2,sample=fresh).estimatedBacklogMs == null, "inconsistent empty bytes")
    verify(snap(bytes=200,packets=0,sample=fresh).estimatedBacklogMs == null, "inconsistent empty packets")
    verify(snap(bytes=Long.MAX_VALUE,sample=fresh).estimatedBacklogMs!!.isFinite(), "large queue no integer overflow")
    verify(snap(bytes=Long.MAX_VALUE,sample=DrainMeter.Sample(Double.MIN_VALUE,1000)).estimatedBacklogMs == null, "nonfinite estimate suppressed")
    val meter = DrainMeter()
    verify(meter.diagnosticSample == null && meter.bytesPerSec == 0.0, "meter unmeasured")
    meter.onWrite(0,true,100,30_000_000)
    verify(meter.diagnosticSample == null, "partial window")
    meter.onWrite(1000,false,100,70_000_000)
    verify(meter.diagnosticSample == DrainMeter.Sample(1000.0,1000), "stream busy-time includes nonvideo")
    meter.onWrite(2000,false,100,100_000_000)
    verify(meter.diagnosticSample == DrainMeter.Sample(1000.0,1000), "empty video window not refreshed")
    meter.onWrite(3000,true,100,1_000_000)
    verify(meter.diagnosticSample == DrainMeter.Sample(1000.0,1000), "short busy window not refreshed")
    meter.onWrite(4000,true,300,100_000_000)
    verify(meter.diagnosticSample == DrainMeter.Sample(2000.0,4000), "same EWMA and new timestamp")
    // Deterministic original vs modified comparisons, including overflow and policy outputs.
    var comparisons = 0
    repeat(100) { seed ->
        val r = Random(seed)
        var now = 0L
        val before = OriginalDrainMeter()
        val after = DrainMeter()
        repeat(1000) {
            now += r.nextLong(0,200)
            val video = r.nextBoolean(); val bytes = r.nextInt(1,100000); val ns = r.nextLong(0,100_000_000)
            before.onWrite(now,video,bytes,ns); after.onWrite(now,video,bytes,ns)
            check(before.bytesPerSec.toBits() == after.bytesPerSec.toBits())
            val q = r.nextLong(0,1_000_000); val n = r.nextInt(0,50); val since = r.nextLong(-1,2500)
            val a = OriginalVideoQueueLimit.backlogMs(q,before.bytesPerSec)
            val b = VideoQueueLimit.backlogMs(q,after.bytesPerSec)
            check(a == b)
            check(OriginalVideoQueueLimit.overflow(n,q,before.bytesPerSec) == VideoQueueLimit.overflow(n,q,after.bytesPerSec))
            check(OriginalVideoQueueLimit.policyBacklogMs(a,since).toBits() == VideoQueueLimit.policyBacklogMs(b,since).toBits())
            comparisons++
        }
    }
    println("PASS $checks assertions; $comparisons original/candidate policy comparisons (4 outputs per operation)")
}
