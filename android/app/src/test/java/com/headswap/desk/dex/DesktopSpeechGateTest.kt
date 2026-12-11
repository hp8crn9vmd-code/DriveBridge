package com.headswap.desk.dex

import android.media.AudioAttributes
import com.headswap.desk.dex.DesktopSpeechGate.Action
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopSpeechGateTest {
    @Test fun silenceWithoutGuidanceIsNeverSent() {
        val g = DesktopSpeechGate(hangoverMs = 800)
        for (t in 0L..10_000L step 20) assertEquals(Action.DROP, g.feed(false, t))
        assertFalse(g.isOpen)
        assertFalse("no STOP owed", g.close())
    }

    @Test fun promptStartsOnSoundCarriesShortPausesAndStopsAfterHangover() {
        val g = DesktopSpeechGate(hangoverMs = 800)
        assertEquals(Action.START_AND_SEND, g.feed(true, 1000))
        assertEquals(Action.SEND, g.feed(true, 1020))
        assertEquals(Action.SEND, g.feed(false, 1040))       // Pause between words is kept.
        assertEquals(Action.SEND, g.feed(false, 1600))
        assertEquals(Action.SEND, g.feed(true, 1620))         // Speech again resets the hangover.
        assertEquals(Action.SEND, g.feed(false, 1640))
        assertEquals(Action.SEND, g.feed(false, 2439))
        assertEquals(Action.SEND_AND_STOP, g.feed(false, 2440))
        assertFalse(g.isOpen)
        assertEquals(Action.DROP, g.feed(false, 2460))
        assertEquals(Action.START_AND_SEND, g.feed(true, 5000)) // Next prompt is a new stream.
    }

    @Test fun captureEndingInsideAPromptOwesExactlyOneStop() {
        val g = DesktopSpeechGate()
        g.feed(true, 0)
        assertTrue(g.close())
        assertFalse(g.close())
    }

    @Test fun separationMovesOnlyNavigationOutOfTheMusicMix() {
        assertArrayEquals(intArrayOf(AudioAttributes.USAGE_MEDIA, AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE,
            AudioAttributes.USAGE_ASSISTANT), DesktopAudioPolicy.mediaUsages(false))
        assertArrayEquals(intArrayOf(AudioAttributes.USAGE_MEDIA, AudioAttributes.USAGE_ASSISTANT),
            DesktopAudioPolicy.mediaUsages(true))
        assertEquals(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE, DesktopAudioPolicy.USAGE_NAVIGATION)
        assertEquals(com.headswap.desk.aa.AapMessages.CH_AUDIO_SPEECH, DesktopAudioPolicy.SPEECH_CHANNEL)
        assertEquals(com.headswap.desk.aa.AapMessages.CH_AUDIO_MEDIA, DesktopAudioPolicy.MEDIA_CHANNEL)
        assertEquals(640, DesktopAudioPolicy.SPEECH_SAMPLE_RATE * 2 / 50)   // 20 ms of mono PCM16.
        assertEquals(640, DesktopAudioPolicy.SPEECH_READ_BYTES)
    }
}
