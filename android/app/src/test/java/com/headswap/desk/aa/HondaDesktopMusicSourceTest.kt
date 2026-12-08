package com.headswap.desk.aa

import org.junit.Assert.*
import org.junit.Test

class HondaDesktopMusicSourceTest {
    private class Fixture(channel: String = "20772115", desktop: Boolean = true) {
        val logs = mutableListOf<String>()
        val link = FakeLink()
        val peer = FakePeer()
        val core = AaBridgeCore({ line, _ -> logs.add(line) }, { 1000L }).also {
            it.attach(link)
            it.peer = peer
            it.desktopInputEnabled = desktop
            it.onHuStatistic(channel)
            it.onCarlifeStart()
        }
        fun pcm() = core.onAudioData(AapMessages.CH_AUDIO_MEDIA, ByteArray(3840) { 1 }, 1000000L)
        fun gateReopens() = logs.count { it.contains("MEDIA gate reopened without automatic PLAY") }
    }

    @Test fun explicitHondaReturnReopensOnlySinkAndMediaInitReportsActualState() {
        val f = Fixture()
        f.pcm()
        assertTrue(f.core.musicActive)
        assertFalse(f.core.onCarlifeMusicControl(0))
        val stopped = f.link.audio.size
        f.pcm()
        assertEquals(stopped, f.link.audio.size)
        assertFalse(f.core.onCarlifeMusicControl(1)) // no MEDIA INIT yet
        assertEquals(stopped, f.link.audio.size)
        assertFalse(f.core.onCarlifeMusicControl(1)) // duplicate request does not play anything
        assertEquals(1, f.gateReopens())
        assertFalse(f.peer.keys.contains(126))
        f.pcm()
        assertTrue(f.core.musicActive)
        assertTrue(f.link.audio.drop(stopped).any { it.type == CarlifeAudio.MEDIA_INIT })
        assertTrue(f.link.audio.drop(stopped).any { it.type == CarlifeAudio.MEDIA_DATA })
        assertTrue(f.core.onCarlifeMusicControl(1))
        assertFalse(f.peer.keys.contains(126))
    }

    @Test fun unrelatedReceiverAndNonDesktopPathRemainUnchanged() {
        for (f in listOf(Fixture("20772121"), Fixture(desktop = false))) {
            f.pcm()
            f.core.onCarlifeMusicControl(0)
            val stopped = f.link.audio.size
            assertFalse(f.core.onCarlifeMusicControl(1))
            f.pcm()
            assertEquals(stopped, f.link.audio.size)
            assertEquals(0, f.gateReopens())
            assertFalse(f.peer.keys.contains(126))
        }
    }

    @Test fun videoPauseAndDisabledUsbAudioDoNotReopenGate() {
        val paused = Fixture()
        paused.pcm()
        paused.core.onCarlifeMusicControl(0)
        paused.core.onCarlifePause()
        assertFalse(paused.core.onCarlifeMusicControl(1))
        assertEquals(0, paused.gateReopens())
        val disabled = Fixture()
        disabled.pcm()
        disabled.core.onCarlifeMusicControl(0)
        disabled.core.usbAudioEnabled = false
        assertFalse(disabled.core.onCarlifeMusicControl(1))
        assertEquals(0, disabled.gateReopens())
        disabled.core.usbAudioEnabled = true
        val stopped = disabled.link.audio.size
        disabled.pcm()
        assertEquals(stopped, disabled.link.audio.size)
    }

    @Test fun freshSessionDoesNotReuseReceiverIdentityOrIssuePlay() {
        val f = Fixture()
        f.core.onCarlifeMusicControl(0)
        val replacement = FakeLink()
        f.core.attach(replacement)
        f.core.onCarlifeStart()
        assertFalse(f.core.onCarlifeMusicControl(1))
        assertEquals(0, f.gateReopens())
        assertFalse(f.peer.keys.contains(126))
    }

    @Test fun repeatedHondaSourceSwitchesDoNotLeakMediaOrForcePlayback() {
        val f = Fixture()
        f.pcm()
        repeat(20) { cycle ->
            assertTrue(f.core.musicActive)
            assertFalse(f.core.onCarlifeMusicControl(0))
            val stopped = f.link.audio.size
            repeat(3) { f.pcm() }
            assertEquals(stopped, f.link.audio.size)
            assertFalse(f.core.onCarlifeMusicControl(1))
            assertFalse(f.core.onCarlifeMusicControl(1))
            assertEquals(cycle + 1, f.gateReopens())
            assertEquals(stopped, f.link.audio.size)
            f.pcm()
            assertTrue(f.core.musicActive)
            assertTrue(f.link.audio.drop(stopped).any { it.type == CarlifeAudio.MEDIA_INIT })
            assertTrue(f.link.audio.drop(stopped).any { it.type == CarlifeAudio.MEDIA_DATA })
            assertFalse(f.peer.keys.contains(126))
        }
    }

    @Test fun absentOrUnknownMusicStatusCannotReleaseHondaSourcePause() {
        val f = Fixture()
        f.pcm()
        assertFalse(f.core.onCarlifeMusicControl(0))
        val stopped = f.link.audio.size
        for (status in listOf(null, -1, 2, Int.MAX_VALUE)) {
            assertFalse(f.core.onCarlifeMusicControl(status))
            f.pcm()
            assertEquals(stopped, f.link.audio.size)
            assertEquals(0, f.gateReopens())
        }
        assertFalse(f.core.onCarlifeMusicControl(1))
        f.pcm()
        assertTrue(f.core.musicActive)
        assertEquals(1, f.gateReopens())
        assertFalse(f.peer.keys.contains(126))
    }
}
