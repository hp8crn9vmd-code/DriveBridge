package com.headswap.desk.link

import org.junit.Assert.*
import org.junit.Test

class DesktopAvTimelineTest {
    @Test fun slowerEncoderCanStartAndReestablishItsBaselineWithoutReplayingStaleFrames() {
        var now = 1_000_000L
        val t = DesktopAvTimeline({ now }) { _, _, _ -> }
        t.reset(true)
        fun written(age: Long, key: Boolean) {
            t.frame(now - age, key, 30)!!.apply { assertTrue(begin()); written() }
        }
        written(210_000, true)
        now += 50_000; written(225_000, false)
        now += 400_000
        assertNull(t.frame(now - 390_000, false, 30))
        assertNull(t.frame(now - 501_000, true, 30))
        written(400_000, true)
        now += 40_000; written(405_000, false)
    }
    @Test fun everyJudgedFrameIsObservedWithItsStageTimesOrAsStale() {
        var now = 1_000_000L
        val seen = mutableListOf<FrameTiming?>()
        val t = DesktopAvTimeline({ now }, observe = { seen += it }) { _, _, _ -> }
        t.reset(true)
        // Written within budget: capture -> encoded (handed over) -> write start -> write end.
        val idr = t.frame(now - 20_000, true, 30)!!
        now += 3_000; assertTrue(idr.begin())
        now += 5_000; idr.written()
        assertEquals(listOf<FrameTiming?>(FrameTiming(20_000, 3_000, 5_000)), seen)
        assertEquals(28_000L, seen.last()!!.ageUs)
        // A fragmented access unit is judged once; its queue wait ends at the first fragment.
        val p = t.frame(now - 10_000, false, 30)!!
        assertTrue(p.begin()); now += 4_000; assertTrue(p.begin()); p.written()
        assertEquals(FrameTiming(10_000, 0, 4_000), seen.last())
        // A presentation time ahead of the clock gives zero stages, never negative ones.
        val future = t.frame(now + 2_000, false, 30)!!
        assertTrue(future.begin()); future.written()
        assertEquals(FrameTiming(0, 0, 0), seen.last())
        // Too old at admission: stale.
        assertNull(t.frame(now - 600_000, true, 30))
        assertNull(seen.last())
        // Behind a broken reference chain: stale.
        assertNull(t.frame(now, false, 30))
        assertNull(seen.last())
        // Too old by the end of a blocked write: stale.
        val slow = t.frame(now, true, 30)!!
        assertTrue(slow.begin()); now += 600_000; slow.written()
        assertNull(seen.last())
        // Too old at write start: stale.
        val late = t.frame(now, true, 30)!!
        now += 600_000
        assertFalse(late.begin())
        assertNull(seen.last())
        assertEquals(7, seen.size)
        // Frames discarded by a reset are not judged.
        val dropped = t.frame(now, true, 30)!!
        t.reset(true)
        assertFalse(dropped.begin())
        dropped.written()
        assertEquals(7, seen.size)
        assertThrows(IllegalArgumentException::class.java) { FrameTiming(-1, 0, 0) }
    }
    @Test fun everyJudgedPcmPacketIsObservedWithItsAgeOrAsStale() {
        var now = 1_000_000L
        val ages = mutableListOf<Long?>()
        val sent = mutableListOf<Int>()
        val t = DesktopAvTimeline({ now }, observeAudio = { ages += it }) { _, b, _ -> sent += b[0].toInt() }
        t.reset(true)
        t.frame(now, true, 30)!!.apply { assertTrue(begin()); written() } // a picture: audio may flow
        // Released at its own time: handed over with its capture age.
        assertTrue(t.pcm(3, byteArrayOf(1), now - 20_000))
        assertEquals(listOf(1), sent)
        assertEquals(listOf<Long?>(20_000L), ages)
        // Too old on arrival: skipped, stale.
        assertFalse(t.pcm(3, byteArrayOf(2), now - 1_000_000))
        assertEquals(null, ages.last())
        // Held behind a stalled video write, then too old by the time it could leave: dropped, stale.
        val blocked = t.frame(now, false, 30)!!
        assertTrue(blocked.begin())
        assertTrue(t.pcm(3, byteArrayOf(3), now + 10_000))
        assertEquals(2, ages.size) // still held, not judged
        now += 400_000
        blocked.written()
        assertEquals(null, ages.last())
        assertEquals(3, ages.size)
        // Cleared by a reset: never judged.
        t.frame(now, true, 30)!!.apply { assertTrue(begin()); written() }
        val stall = t.frame(now, false, 30)!!
        assertTrue(stall.begin())
        assertTrue(t.pcm(3, byteArrayOf(4), now + 10_000))
        val judged = ages.size
        t.reset(true)
        assertEquals(judged, ages.size)
        assertTrue(ages.filterNotNull().all { it >= 0 })
    }

    @Test fun stalledVideoCannotReplayAnOldGopOrLetPcmRunAhead() {
        var now = 1_000_000L
        val heard = mutableListOf<Int>()
        val t = DesktopAvTimeline({ now }) { _, bytes, ttl -> assertTrue(ttl > 0); heard += bytes[0].toInt() }
        t.reset(true)
        t.frame(now, true, 30)!!.apply { assertTrue(begin()); written() }
        val blocked = t.frame(now, false, 30)!!
        assertTrue(blocked.begin())
        val waiting = t.frame(now, false, 30)!!
        repeat(60) { now += 20_000; t.pcm(3, byteArrayOf(it.toByte()), now) }
        assertTrue(heard.all { it < 2 })
        blocked.written()
        assertFalse(waiting.begin())
        assertNull(t.frame(now, false, 30))
        val idr = t.frame(now, true, 30)!!
        assertTrue(idr.begin())
        now += 10_000
        assertTrue(idr.begin()) // even a fragmented access unit makes one admission decision
        idr.written()
        assertTrue(heard.last() >= 58 && heard.none { it in 2..49 })
        assertTrue(t.frame(now, false, 30)!!.begin())
    }
    @Test fun steadyStreamUsesMeasuredVideoLatencyAndStaticPictureDoesNotMuteMusic() {
        var now = 1_000_000L
        val sent = mutableListOf<Long>()
        val t = DesktopAvTimeline({ now }) { _, _, _ -> sent += now }
        t.reset(true); val f = t.frame(now, true, 30)!!
        assertTrue(f.begin()); t.pcm(3, byteArrayOf(1), now)
        now += 90_000; assertTrue(sent.isEmpty()); f.written()
        assertEquals(listOf(now), sent)
        repeat(40) { now += 20_000; t.pcm(3, byteArrayOf(1), now) }
        assertTrue(sent.size in 34..38)
    }
    @Test fun startupDoesNotPlayASecondOfUnmatchedSoundBeforeFirstPicture() {
        var now = 2_000_000L; val heard = mutableListOf<Int>()
        val t = DesktopAvTimeline({ now }) { _, b, _ -> heard += b[0].toInt() }
        t.reset(true)
        repeat(70) { now += 20_000; t.pcm(3, byteArrayOf(it.toByte()), now) }
        assertTrue(heard.isEmpty())
        t.frame(now, true, 30)!!.apply { assertTrue(begin()); written() }
        assertTrue(heard.isNotEmpty() && heard.all { it >= 62 })
    }
    @Test fun receiverTrimIsOptionalBoundedAndDoesNotReplayOldAudioOnChange() {
        var now = 2_000_000L; var trim = 1500; val heard = mutableListOf<Int>()
        val t = DesktopAvTimeline({ now }, { trim }) { _, b, _ -> heard += b[0].toInt() }
        t.reset(true); t.frame(now, true, 30)!!.apply { assertTrue(begin()); written() }
        repeat(75) { t.pcm(3, byteArrayOf(it.toByte()), now); now += 20_000 }
        assertTrue(heard.isEmpty()); t.pcm(3, byteArrayOf(75), now); assertEquals(listOf(0), heard)
        trim = 0; now += 20_000
        t.pcm(3, byteArrayOf(76), now); assertEquals(listOf(0, 76), heard)
    }
    @Test fun pauseAndReplacementCancelOldFragmentsAndPcm() {
        var now = 1_000_000L; val sent = mutableListOf<Int>()
        val t = DesktopAvTimeline({ now }) { _, b, _ -> sent += b[0].toInt() }
        t.reset(true)
        val old = t.frame(now, true, 30)!!
        t.pcm(3, byteArrayOf(1), now)
        t.reset(false)
        assertFalse(old.begin()); old.written()
        t.pcm(3, byteArrayOf(2), now); assertEquals(listOf(2), sent)
        t.close(); now += 10_000; assertFalse(t.pcm(3, byteArrayOf(3), now))
    }
}
