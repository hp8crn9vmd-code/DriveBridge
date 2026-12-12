package com.headswap.desk.dex

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DesktopDuckMeterTest {
    /** A 20 ms stereo PCM16 buffer of constant magnitude (square wave). */
    private fun tone(amplitude: Int): ByteArray {
        val out = ByteArray(3840)
        for (i in out.indices step 2) {
            val s = if ((i / 4) % 2 == 0) amplitude else -amplitude
            out[i] = s.toByte(); out[i + 1] = (s shr 8).toByte()
        }
        return out
    }

    private fun play(m: DesktopDuckMeter, from: Long, to: Long, amplitude: Int, speech: Boolean? = null) {
        var t = from
        while (t < to) {
            if (speech != null) m.speech(t, speech)
            m.media(t, tone(amplitude))
            t += 20
        }
    }

    @Test fun measuresAttenuationOfMusicWhileGuidanceIsAudible() {
        val m = DesktopDuckMeter()
        play(m, 0, 2000, 10_000)
        m.promptStarted(2000)
        play(m, 2000, 3000, 1_000, speech = true)        // Android ducked music by 20 dB.
        play(m, 3000, 3800, 10_000, speech = false)       // Hangover after the prompt: music back, not judged.
        assertEquals(200L, m.promptEnded())
    }

    @Test fun louderOrUnchangedMusicReadsAsZeroAndSilencedMusicIsCapped() {
        val louder = DesktopDuckMeter()
        play(louder, 0, 1000, 5_000)
        louder.promptStarted(1000)
        play(louder, 1000, 1500, 10_000, speech = true)
        assertEquals(0L, louder.promptEnded())

        val silenced = DesktopDuckMeter()
        play(silenced, 0, 1000, 10_000)
        silenced.promptStarted(1000)
        play(silenced, 1000, 1500, 0, speech = true)
        assertEquals(DesktopDuckMeter.MAX_CENTIBELS, silenced.promptEnded())
    }

    @Test fun quietOrAbsentMusicAndPromptsWithoutOverlapAreNotJudged() {
        val quiet = DesktopDuckMeter()
        play(quiet, 0, 1000, 50)                          // About -56 dBFS: below the floor.
        quiet.promptStarted(1000)
        play(quiet, 1000, 1500, 10, speech = true)
        assertNull(quiet.promptEnded())

        val none = DesktopDuckMeter()
        none.promptStarted(0)
        play(none, 0, 500, 10_000, speech = true)
        assertNull("no music before the prompt", none.promptEnded())

        val noOverlap = DesktopDuckMeter()
        play(noOverlap, 0, 1000, 10_000)
        noOverlap.promptStarted(1000)
        noOverlap.speech(1000, false)
        play(noOverlap, 1200, 1500, 10_000)               // Guidance never audible: nothing measured.
        assertNull(noOverlap.promptEnded())
        assertNull("not in a prompt", noOverlap.promptEnded())
    }

    @Test fun onlyTheSecondBeforeThePromptIsTheReference() {
        val m = DesktopDuckMeter()
        play(m, 0, 5000, 1_000)                           // Quiet passage long before.
        play(m, 5000, 6000, 10_000)                       // Loud second right before.
        m.promptStarted(6000)
        play(m, 6000, 6500, 10_000, speech = true)
        assertEquals(0L, m.promptEnded())
        m.reset()
        assertNull(m.promptEnded())
    }
}
