package com.headswap.desk.link

private var checks = 0
private fun verify(ok: Boolean, message: String) { check(ok) { message }; checks++ }
fun main() {
    var now = 1_000_000L
    var trim = 0
    var failEmit = false
    val emitted = mutableListOf<Int>()
    val t = DesktopAvTimeline({ now }, { trim }) { _, bytes, _ ->
        if (failEmit) error("test callback")
        emitted += bytes.size
    }
    fun balanced() {
        val s = t.audioSnapshot()
        verify(s.submitted == s.rejectedLate+s.rejectedOversize+s.admitted, "submission conservation")
        verify(s.admitted == s.evictedBudget+s.expiredPending+s.cleared+s.handoffAttempts+s.pendingPackets, "admission conservation")
    }
    verify(t.audioSnapshot().submitted == 0L, "initial zero")
    t.reset(true)
    verify(!t.pcm(3, byteArrayOf(1), now-150_000), "late exact boundary")
    verify(!t.pcm(3, ByteArray(131073), now), "oversize")
    verify(!t.pcm(3, ByteArray(131073), now-150_000), "late precedence")
    verify(t.audioSnapshot().let { it.rejectedLate==2L && it.rejectedOversize==1L }, "classified rejection")
    repeat(97) { check(t.pcm(3, byteArrayOf(1), now)) }
    verify(t.audioSnapshot().let { it.admitted==97L && it.pendingPackets==96 && it.evictedBudget==1L && it.pendingInnerBytes==96 }, "packet budget")
    balanced()
    t.clearAudio()
    verify(t.audioSnapshot().let { it.cleared==96L && it.pendingPackets==0 && it.pendingInnerBytes==0 }, "explicit clear")
    balanced()
    check(t.pcm(3, ByteArray(100000), now)); check(t.pcm(3,ByteArray(100000),now))
    verify(t.audioSnapshot().let { it.evictedBudget==2L && it.pendingInnerBytes==100000 }, "byte budget")
    now+=150_000
    check(t.pcm(3, byteArrayOf(1), now))
    verify(t.audioSnapshot().let { it.expiredPending==1L && it.pendingPackets==1 }, "expiry while held")
    t.frame(now, true, 30)!!.apply { check(begin()); written() }
    verify(t.audioSnapshot().let { it.handoffAttempts==1L && it.handoffInnerBytes==1L && it.pendingPackets==0 }, "handed to callback")
    verify(emitted == listOf(1), "existing emission")
    balanced()
    t.reset(true); check(t.pcm(3, byteArrayOf(1,2),now))
    trim=1; check(t.pcm(3, byteArrayOf(1,2,3),now))
    verify(t.audioSnapshot().let { it.cleared==97L && it.pendingPackets==1 && it.pendingInnerBytes==3 }, "trim change clear")
    t.reset(false)
    verify(t.audioSnapshot().let { it.cleared==98L && it.pendingPackets==0 }, "pause clear")
    trim=0; check(t.pcm(3,byteArrayOf(1,2),now))
    verify(t.audioSnapshot().let { it.handoffAttempts==2L && it.handoffInnerBytes==3L }, "audio-only handoff")
    failEmit=true
    verify(runCatching { t.pcm(3,byteArrayOf(1,2,3,4),now) }.isFailure, "callback exception preserved")
    verify(t.audioSnapshot().let { it.handoffAttempts==3L && it.handoffInnerBytes==7L && it.pendingPackets==0 }, "attempt not delivery")
    balanced()
    failEmit=false; t.reset(true); check(t.pcm(3, byteArrayOf(1),now)); t.close()
    verify(t.audioSnapshot().let { it.cleared==99L && it.pendingPackets==0 }, "close clear")
    val final=t.audioSnapshot()
    verify(!t.pcm(3,byteArrayOf(1),now) && t.audioSnapshot()==final, "closed excluded")
    balanced()
    println("PASS $checks assertions")
}
