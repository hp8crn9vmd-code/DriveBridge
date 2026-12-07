package com.headswap.desk.aa

import com.headswap.desk.AnnexB
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicInteger

class FakeTranscoder : VideoTranscoder {
    val configs = CopyOnWriteArrayList<ByteArray>()
    val frames = CopyOnWriteArrayList<ByteArray>()
    val resets = AtomicInteger()
    val syncs = AtomicInteger()
    val stops = AtomicInteger()

    /** Bridge calls in arrival order: config, frame:idr, frame:p, reset, sync, intro, stop. */
    val journal = CopyOnWriteArrayList<String>()
    override fun feedConfig(annexB: ByteArray) {
        journal.add("config")
        configs.add(annexB)
    }

    override fun feedFrame(annexB: ByteArray, ptsUs: Long) {
        journal.add(if (5 in AnnexB.nalTypes(annexB)) "frame:idr" else "frame:p")
        frames.add(annexB)
    }

    override fun resetDecoder() {
        journal.add("reset")
        resets.incrementAndGet()
    }

    override fun requestSyncFrame() {
        journal.add("sync")
        syncs.incrementAndGet()
    }

    override fun startIntro(banner: android.graphics.Bitmap) {
        journal.add("intro")
    }

    override fun statsLine() = "fake"
    override fun stop() {
        journal.add("stop")
        stops.incrementAndGet()
    }
}

class TranscodeLink : CarlifeLink {
    val sent = CopyOnWriteArrayList<ByteArray>()
    val texts = CopyOnWriteArrayList<String>()
    @Volatile var hides = 0
    @Volatile var accept = true
    var transcoder: FakeTranscoder? = FakeTranscoder()
    var created = 0
    var air = false
    override val isAir: Boolean get() = air
    override fun sendVideo(payload: ByteArray): Boolean {
        if (!accept) return false
        sent.add(payload)
        return true
    }

    override fun showPlaceholder(text: String) {
        texts.add(text)
    }

    override fun hidePlaceholder() {
        hides++
    }

    @Volatile var takeovers = 0
    override fun sendVideoTakeover(payload: ByteArray): Boolean {
        val ok = sendVideo(payload)
        if (ok) takeovers++
        return ok
    }

    val keySizes = CopyOnWriteArrayList<Int>()
    override fun onEncodedKeyFrame(size: Int) {
        keySizes.add(size)
    }

    override fun sendAudio(channel: Int, type: Int, payload: ByteArray) = true
    override fun sendModuleStatus(module: Int, status: Int) = true
    override fun createTranscoder(out: TranscodeOutput): VideoTranscoder? {
        created++
        return transcoder
    }
}

class AaTranscodeCoreTest {
    private val aaSps = Golden.hex("00000001 67 42c01f da0140")
    private val aaPps = Golden.hex("00000001 68 ce3c80")
    private val aaCfg = aaSps + aaPps
    private val aaIdr = Golden.hex("00000001 65") + ByteArray(100) { (it + 1).toByte() }
    private val aaP = Golden.hex("00000001 41") + ByteArray(30) { 0x22 }
    private val encCfg = Golden.hex("00000001 67 42001f ab 00000001 68 ce06e2")
    private val encIdr = Golden.hex("00000001 65") + ByteArray(200) { (it * 3).toByte() }
    private val encP = Golden.hex("00000001 41") + ByteArray(40) { 0x33 }
    private var now = 0L
    private val link = TranscodeLink()
    private val logs = CopyOnWriteArrayList<String>()
    private val core = AaBridgeCore({ l, _ -> logs.add(l) }, { now }).also {
        it.transcodeEnabled = true
        it.attach(link)
    }
    private val tr get() = link.transcoder!!

    private fun waitStop(t: FakeTranscoder) {
        val t0 = System.currentTimeMillis()
        while (t.stops.get() == 0 && System.currentTimeMillis() - t0 < 2000) Thread.sleep(10)
    }

    @Test
    fun startCreatesTranscoderRequestsSyncFeedsKnownConfig() {
        core.onCodecConfig(aaCfg)                              // config arrived before START
        core.onCarlifeStart()
        assertEquals(1, link.created)
        assertTrue(core.isTranscoding)
        assertEquals(1, tr.syncs.get())
        assertArrayEquals(aaCfg, tr.configs.last())
        // repeated START: same transcoder
        core.onCarlifeStart()
        assertEquals(1, link.created)
    }

    @Test
    fun mobisReportsEncoderIdrSizesToLinkOthersDoNot() {
        core.onHuInfo("Mobis", "CCNC", "NX4C", "CCNC")
        core.onCarlifeStart()
        core.onCodecConfig(aaCfg)
        core.onEncoderConfig(encCfg)
        core.onFrame(aaIdr, 1)
        core.onEncoderFrame(encIdr, true)                      // first IDR sent with SPS/PPS prepended
        assertEquals(listOf(encCfg.size + encIdr.size), link.keySizes.toList())
        core.onEncoderFrame(encP, false)                       // P is not sent to head unit
        core.onEncoderFrame(encIdr, true)
        assertEquals(listOf(encCfg.size + encIdr.size, encIdr.size), link.keySizes.toList())
    }

    @Test
    fun nonMobisNonVwDoesNotReportIdrSizes() {
        core.onCarlifeStart()
        core.onCodecConfig(aaCfg)
        core.onEncoderConfig(encCfg)
        core.onFrame(aaIdr, 1)
        core.onEncoderFrame(encIdr, true)
        core.onEncoderFrame(encIdr, true)
        assertTrue(link.keySizes.isEmpty())
    }

    /** Reach AA video in CarLife, then PAUSE: discard encoder output (like sendVideo=false while paused). */
    private fun playThenPause() {
        core.onCarlifeStart()
        core.onCodecConfig(aaCfg)
        core.onEncoderConfig(encCfg)
        core.onFrame(aaIdr, 1)
        core.onEncoderFrame(encIdr, true)
        assertEquals(AaBridgeCore.Source.AA, core.activeSource)
        core.onCarlifePause()
        link.accept = false
        core.onFrame(aaP, 2)
        core.onEncoderFrame(encP, false)
        link.accept = true
    }

    @Test
    fun airStartAfterPauseKeepsDecoderAndSendsEncoderIdrAtOnce() {
        link.air = true
        core.onHuInfo("VW BT 1420", "VW BT 1420")
        playThenPause()
        val fed = tr.frames.size
        val syncs = tr.syncs.get()
        val sent = link.sent.size
        core.onCarlifeStart()
        assertTrue(syncs < tr.syncs.get())                     // encoder IDR requested immediately
        core.onFrame(aaP, 3)                                   // AA P frames enter decoder, no wait for AA IDR
        assertEquals(fed + 1, tr.frames.size)
        core.onEncoderFrame(encP, false)                       // do not send encoder P before its IDR
        assertEquals(sent, link.sent.size)
        core.onEncoderFrame(encIdr, true)
        assertArrayEquals(encCfg + encIdr, link.sent.last())
        assertTrue(logs.any { it.contains("not waiting for AA") })
    }

    @Test
    fun airStartAfterPauseOnOtherHuStillWaitsForAaIdr() {
        link.air = true                                        // Mazda G6S wireless and others: as in main
        core.onHuInfo("Desay SV", "G6S")
        playThenPause()
        val fed = tr.frames.size
        core.onCarlifeStart()
        core.onFrame(aaP, 3)
        assertEquals(fed, tr.frames.size)
        assertFalse(logs.any { it.contains("not waiting for AA") })
    }

    @Test
    fun usbStartAfterPauseStillWaitsForAaIdr() {
        core.onHuInfo("VW BT 1420", "VW BT 1420")              // even Pavel's USB case retains previous behavior
        playThenPause()
        val fed = tr.frames.size
        core.onCarlifeStart()
        core.onFrame(aaP, 3)                                   // USB: as before, decoder waits for AA IDR
        assertEquals(fed, tr.frames.size)
        assertFalse(logs.any { it.contains("not waiting for AA") })
    }

    @Test
    fun disabledModeCreatesNoTranscoder() {
        core.transcodeEnabled = false
        core.onCarlifeStart()
        assertEquals(0, link.created)
        assertFalse(core.isTranscoding)
        core.onCodecConfig(aaCfg)
        core.onFrame(aaIdr, 1)                                 // passthrough as before: join and send
        assertArrayEquals(aaCfg + aaIdr, link.sent[0])
    }

    @Test
    fun passthroughWideRewritesSpsCrop() {
        val sc = byteArrayOf(0, 0, 0, 1)
        val sps = sc + byteArrayOf(0x67, 0x42, 0x80.toByte(), 0x1f, 0xda.toByte(), 0x01, 0x40, 0x16, 0xe9.toByte(), 0xa8.toByte(), 0x28, 0x30, 0x28, 0x36, 0x85.toByte(), 0x09, 0xa8.toByte())
        val pps = sc + byteArrayOf(0x68, 0xce.toByte(), 0x3c, 0x80.toByte())
        val idr = sc + byteArrayOf(0x65, 0x88.toByte(), 0x84.toByte(), 0x00, 0x21)
        val p = sc + byteArrayOf(0x41, 0x9a.toByte(), 0x01, 0x02)
        core.transcodeEnabled = false
        core.videoMode = VideoMode.WIDE_2_1                    // AA 1280x720, 40 px margins top and bottom
        core.onCarlifeStart()
        core.onCodecConfig(sps + pps)
        core.onFrame(idr, 1)
        core.onFrame(p, 2)
        core.onFrame(sps + pps + idr, 3)                       // IDR with its own SPS is also rewritten
        val first = link.sent[0]
        val info = SpsCrop.parse(first.copyOfRange(4, first.size - pps.size - idr.size))
        assertEquals(1280 to 640, info.visibleW to info.visibleH)
        assertArrayEquals(p, link.sent[1])
        assertArrayEquals(first, link.sent[2])
        assertTrue(logs.toString(), logs.any { it.contains("SPS crop") && it.contains("1280x640") })
    }

    @Test
    fun passthroughMarginsAtBottomCropsOnlyBottom() {
        val sc = byteArrayOf(0, 0, 0, 1)
        val sps = sc + byteArrayOf(0x67, 0x42, 0x80.toByte(), 0x1f, 0xda.toByte(), 0x01, 0x40, 0x16, 0xe9.toByte(), 0xa8.toByte(), 0x28, 0x30, 0x28, 0x36, 0x85.toByte(), 0x09, 0xa8.toByte())
        val pps = sc + byteArrayOf(0x68, 0xce.toByte(), 0x3c, 0x80.toByte())
        val idr = sc + byteArrayOf(0x65, 0x88.toByte(), 0x84.toByte(), 0x00, 0x21)
        core.transcodeEnabled = false
        core.videoMode = VideoMode.WIDE                        // AA 1280x720, entire 240 px margin at bottom
        core.marginsAtBottom = true
        core.onCarlifeStart()
        core.onCodecConfig(sps + pps)
        core.onFrame(idr, 1)
        val first = link.sent[0]
        val info = SpsCrop.parse(first.copyOfRange(4, first.size - pps.size - idr.size))
        assertEquals(0, info.top)
        assertEquals(240, info.bottom)
        val before = core.keyframeRequests
        now += 1000; core.tick()
        assertEquals(before, core.keyframeRequests)
        now += 1500; core.tick()                               // two seconds after first IDR: one repeat request
        assertEquals(before + 1, core.keyframeRequests)
        now += 5000; core.tick()
        assertEquals(before + 1, core.keyframeRequests)
    }

    @Test
    fun transcoderCreationFailureFallsBackToPassthrough() {
        link.transcoder = null
        core.onCarlifeStart()
        assertEquals(1, link.created)
        assertFalse(core.isTranscoding)
        core.onCodecConfig(aaCfg)
        core.onFrame(aaIdr, 1)
        assertArrayEquals(aaCfg + aaIdr, link.sent[0])
        assertTrue(logs.any { it.contains("fallback to passthrough") })
    }

    @Test
    fun aaFramesGoToDecoderOnlyFromIdrAndConfigIsGlued() {
        core.onCarlifeStart()
        core.onCodecConfig(aaCfg)
        core.onFrame(aaP, 1)                                   // do not feed decoder before IDR
        assertEquals(0, tr.frames.size)
        core.onFrame(aaIdr, 2)
        assertEquals(1, tr.frames.size)
        assertArrayEquals(aaCfg + aaIdr, tr.frames[0])         // IDR with SPS/PPS
        core.onFrame(aaP, 3)
        assertArrayEquals(aaP, tr.frames[1])
        assertEquals(0, link.sent.size)                        // only encoder output reaches CarLife
    }

    @Test
    fun encoderOutputGluesCsdWithFirstIdrDropsPBeforeAndSwitchesSource() {
        core.onCarlifeStart()
        core.onCodecConfig(aaCfg)
        core.onEncoderConfig(encCfg)
        core.onEncoderFrame(encIdr, true)                      // AA IDR not yet fed to decoder: ignore output
        assertEquals(0, link.sent.size)
        assertEquals(AaBridgeCore.Source.PLACEHOLDER, core.activeSource)
        core.onFrame(aaIdr, 1)                                 // encoder output now permitted
        core.onEncoderFrame(encP, false)                       // discard P before first output IDR
        assertEquals(0, link.sent.size)
        core.onEncoderFrame(encIdr, true)
        assertEquals(1, link.sent.size)
        assertArrayEquals(encCfg + encIdr, link.sent[0])       // SPS+PPS+IDR in one message
        assertEquals(listOf(7, 8, 5), AnnexB.nalTypes(link.sent[0]))
        assertEquals(AaBridgeCore.Source.AA, core.activeSource)
        assertEquals(1, link.hides)
        assertEquals(1, link.takeovers)                       // first AA IDR atomically disables placeholder frames
        core.onEncoderFrame(encP, false)
        assertArrayEquals(encP, link.sent[1])
    }

    @Test
    fun aaSessionEndResetsDecoderIgnoresRepeatedFramesAndNewAaIdrSwitchesBack() {
        core.onCarlifeStart()
        core.onCodecConfig(aaCfg)
        core.onEncoderConfig(encCfg)
        core.onFrame(aaIdr, 1)
        core.onEncoderFrame(encIdr, true)
        assertEquals(AaBridgeCore.Source.AA, core.activeSource)
        core.onAaEnded(established = true)
        assertEquals(1, tr.resets.get())
        assertEquals(AaBridgeCore.TEXT_AA_LOST, link.texts.last())
        assertEquals(AaBridgeCore.Source.PLACEHOLDER, core.activeSource)
        val before = link.sent.size
        core.onEncoderFrame(encP, false)                       // encoder repeats old frame: do not send to CarLife
        core.onEncoderFrame(encIdr, true)
        assertEquals(before, link.sent.size)
        // server restarted: new session, new config
        core.onAaConnecting()
        assertEquals(2, tr.resets.get())
        val cfg2 = Golden.hex("00000001 67 4d401f ac2c a5") + aaPps
        core.onCodecConfig(cfg2)
        core.onFrame(aaP, 5)
        assertEquals(1, tr.frames.size)                        // P not forwarded before IDR
        core.onFrame(aaIdr, 6)
        assertArrayEquals(cfg2 + aaIdr, tr.frames.last())
        core.onEncoderFrame(encIdr, true)
        assertArrayEquals(encCfg + encIdr, link.sent.last())
        assertEquals(AaBridgeCore.Source.AA, core.activeSource)
        assertEquals(2, link.hides)
    }

    @Test
    fun carlifeCloseStopsTranscoderAndNextStartCreatesNew() {
        core.onCarlifeStart()
        val first = tr
        core.onCarlifeClosed()
        waitStop(first)
        assertEquals(1, first.stops.get())
        assertFalse(core.isTranscoding)
        link.transcoder = FakeTranscoder()
        core.attach(link)
        core.onCarlifeStart()
        assertEquals(2, link.created)
        assertTrue(tr !== first)
    }

    @Test
    fun rejectedFrameRequestsSyncAndWaitsForNextIdr() {
        core.onCarlifeStart()
        core.onCodecConfig(aaCfg)
        core.onEncoderConfig(encCfg)
        core.onFrame(aaIdr, 1)
        core.onEncoderFrame(encIdr, true)
        val syncs = tr.syncs.get()
        link.accept = false
        core.onEncoderFrame(encP, false)
        link.accept = true
        assertEquals(syncs + 1, tr.syncs.get())
        core.onEncoderFrame(encP, false)                       // P disallowed after loss
        assertEquals(1, link.sent.size)
        core.onEncoderFrame(encIdr, true)
        assertEquals(2, link.sent.size)
        assertArrayEquals(encCfg + encIdr, link.sent[1])
    }

    @Test
    fun decoderLossRequestsAaKeyframeAndHuKeyframeRequestGoesToEncoder() {
        val peer = FakePeer()
        core.peer = peer
        core.onCarlifeStart()
        core.onCodecConfig(aaCfg)
        core.onFrame(aaIdr, 1)
        now = 10_000
        core.onNeedAaKeyFrame()
        core.onFrame(aaP, 2)
        assertEquals(1, tr.frames.size)                        // wait for IDR
        now += 2000
        core.tick()
        assertEquals(1, peer.keyframes)
        core.onCarlifeKeyFrameRequest()
        assertEquals(3, tr.syncs.get())                        // START, first AA IDR to decoder, head unit request
    }

    @Test
    fun transcoderErrorFallsBackToPassthrough() {
        core.onCarlifeStart()
        core.onCodecConfig(aaCfg)
        core.onFrame(aaIdr, 1)
        core.onTranscodeError("test")
        assertFalse(core.isTranscoding)
        core.onFrame(aaP, 2)                                   // now wait for IDR for passthrough
        assertEquals(0, link.sent.size)
        core.onFrame(aaIdr, 3)
        assertArrayEquals(aaCfg + aaIdr, link.sent[0])
    }

    @Test
    fun desktopEncoderFailureNeverSendsHighBitrateSourceDirectly() {
        core.desktopInputEnabled = true
        core.onCarlifeStart()
        core.onCodecConfig(aaCfg)
        core.onFrame(aaIdr, 1)
        core.onTranscodeError("encoder failed")
        assertNotNull(core.desktopVideoError)
        assertFalse(core.isTranscoding)
        core.onFrame(aaP, 2)
        core.onFrame(aaIdr, 3)
        core.onEncoderFrame(encIdr, true)
        core.onCarlifeStart()
        core.onFrame(aaIdr, 4)
        assertTrue(link.sent.isEmpty())
        assertTrue(link.texts.last().contains("encoder failed"))
        assertEquals(1, link.created)
    }

    @Test
    fun desktopEncoderCreationFailureNeverFallsBackToPassthrough() {
        core.desktopInputEnabled = true
        link.transcoder = null
        core.onCarlifeStart()
        core.onCodecConfig(aaCfg)
        core.onFrame(aaIdr, 1)
        assertNotNull(core.desktopVideoError)
        assertTrue(link.sent.isEmpty())
        assertFalse(logs.any { it.contains("fallback to passthrough") })
    }

    @Test
    fun desktopRejectsUnexpectedEncodedOutputSize() {
        core.desktopInputEnabled = true
        core.onCarlifeStart()
        core.onCodecConfig(aaCfg)
        core.onFrame(aaIdr, 1)
        val actual1080Sps = Golden.hex("00000001 6742c028d900780227e5c044000003000400000300f03c60c920")
        core.onEncoderConfig(actual1080Sps)
        core.onEncoderFrame(encIdr, true)
        core.onFrame(aaIdr, 2)
        assertTrue(core.desktopVideoError!!.contains("1920×1080"))
        assertTrue(link.sent.isEmpty())
    }

    @Test
    fun desktopNative720OutputStillReachesCarLife() {
        core.desktopInputEnabled = true
        core.onCarlifeStart()
        core.onCodecConfig(aaCfg)
        core.onFrame(aaIdr, 1)
        val actual720Config = Golden.hex("00000001 6742801fda014016e9a8283028368509a8 00000001 68ce3c80")
        core.onEncoderConfig(actual720Config)
        core.onEncoderFrame(encIdr, true)
        assertNull(core.desktopVideoError)
        assertArrayEquals(actual720Config + encIdr, link.sent.single())
        assertTrue(logs.any { it.contains("stage=carlife-encoder-sps") && it.contains("visible=1280x720") && it.contains("matches=true") })
    }

    @Test
    fun statsLogIsEmittedEveryFiveSecondsWithMode() {
        core.onCarlifeStart()
        core.onCodecConfig(aaCfg)
        core.onFrame(aaIdr, 1)
        now = 1000
        core.tick()
        now = 7000
        core.tick()
        assertTrue(logs.any { it.contains("video[transcoding]") && it.contains("fps") })
        core.transcodeEnabled = false
    }

    @Test
    fun passthroughLogsIdleWithoutKeepalive() {
        core.transcodeEnabled = false
        core.onCarlifeStart()
        core.onCodecConfig(aaCfg)
        now = 1000
        core.onFrame(aaIdr, 1)
        now = 1500
        core.tick()
        now = 9000                                             // static screen, no frames
        core.tick()
        assertTrue(logs.any { it.contains("video[passthrough]") && it.contains("AA idle") })
        assertEquals("send nothing while idle", 1, link.sent.size)
    }

    // --- bridge-to-transcoder contract: call order and callback handling (asynchronous transcoder feed) ---

    /** Only feed calls (config/frame:*) from log: order in which transcoder sees AA data. */
    private fun feedLog(t: FakeTranscoder) = t.journal.filter { it == "config" || it.startsWith("frame:") }

    /** Two concurrent threads must both finish within two seconds (otherwise stall/deadlock). */
    private fun runConcurrently(a: () -> Unit, b: () -> Unit) {
        val errors = CopyOnWriteArrayList<Throwable>()
        val go = CountDownLatch(1)
        val threads = listOf(a, b).mapIndexed { i, body ->
            Thread({
                go.await()
                try { body() } catch (e: Throwable) { errors.add(e) }
            }, "test-thread-$i").also { it.isDaemon = true; it.start() }
        }
        go.countDown()
        val t0 = System.currentTimeMillis()
        threads.forEach { it.join(maxOf(1, 2000 - (System.currentTimeMillis() - t0))) }
        threads.forEach { assertFalse("thread ${it.name} hung", it.isAlive) }
        assertTrue("thread exceptions: $errors", errors.isEmpty())
    }

    @Test
    fun startOrderConfigBeforeIdrAndNoPBeforeIdr() {
        core.onCarlifeStart()
        core.onCodecConfig(aaCfg)
        core.onFrame(aaP, 1)                                   // discard P before first IDR
        assertEquals(listOf("config"), feedLog(tr))
        core.onFrame(aaIdr, 2)
        core.onFrame(aaP, 3)
        core.onFrame(aaP, 4)
        assertEquals(listOf("config", "frame:idr", "frame:p", "frame:p"), feedLog(tr))
    }

    @Test
    fun bareIdrIsFedGluedWithKnownConfig() {
        core.onCarlifeStart()
        core.onCodecConfig(aaCfg)                              // config arrived earlier
        core.onFrame(aaIdr, 1)                                 // bare IDR: NAL 5 only
        assertEquals(listOf(5), AnnexB.nalTypes(aaIdr))
        assertEquals(1, tr.frames.size)
        assertEquals(listOf(7, 8, 5), AnnexB.nalTypes(tr.frames[0]))
        assertArrayEquals(aaCfg + aaIdr, tr.frames[0])
    }

    @Test
    fun needAaKeyFrameDropsPUntilNextIdrAndIdrGoesWithConfig() {
        core.onCarlifeStart()
        core.onCodecConfig(aaCfg)
        core.onFrame(aaIdr, 1)
        core.onFrame(aaP, 2)
        core.onNeedAaKeyFrame()                                // decoder lost frame
        core.onFrame(aaP, 3)
        core.onFrame(aaP, 4)
        core.onFrame(aaIdr, 5)
        core.onFrame(aaP, 6)
        assertEquals(listOf("config", "frame:idr", "frame:p", "frame:idr", "frame:p"), feedLog(tr))
        assertEquals(listOf(7, 8, 5), AnnexB.nalTypes(tr.frames[2]))
        assertArrayEquals(aaCfg + aaIdr, tr.frames[2])
        assertArrayEquals(aaP, tr.frames[3])
    }

    /** START after PAUSE: reset gotIdr, decoder waits for AA IDR (bridge does not reset decoder on START). */
    @Test
    fun startAfterPauseDropsPUntilIdr() {
        core.onCarlifeStart()
        core.onCodecConfig(aaCfg)
        core.onFrame(aaIdr, 1)
        core.onFrame(aaP, 2)
        core.onCarlifePause()
        core.onCarlifeStart()
        val fed = tr.frames.size
        core.onFrame(aaP, 3)
        assertEquals(fed, tr.frames.size)
        core.onFrame(aaIdr, 4)
        core.onFrame(aaP, 5)
        assertEquals(listOf("frame:idr", "frame:p", "frame:idr", "frame:p"), tr.journal.filter { it.startsWith("frame:") })
        assertArrayEquals(aaCfg + aaIdr, tr.frames[2])
    }

    /** Actual resetDecoder call from core: new AA session (onAaConnecting/onAaEnded): reset precedes IDR, discard P before IDR. */
    @Test
    fun aaReconnectResetsDecoderBeforeNextIdr() {
        core.onCarlifeStart()
        core.onCodecConfig(aaCfg)
        core.onFrame(aaIdr, 1)
        core.onFrame(aaP, 2)
        core.onAaConnecting()
        assertEquals(1, tr.resets.get())
        core.onFrame(aaP, 3)                                   // P after reset: not forwarded until IDR
        core.onCodecConfig(aaCfg)
        core.onFrame(aaIdr, 4)
        core.onFrame(aaP, 5)
        val j = tr.journal
        val reset = j.indexOf("reset")
        val idr2 = j.lastIndexOf("frame:idr")
        assertTrue("reset=$reset idr2=$idr2 journal=$j", reset in 0 until idr2)
        assertEquals(listOf("config", "frame:idr", "frame:p"), j.subList(reset + 1, j.size).filter { it == "config" || it.startsWith("frame:") })
        assertEquals("frame:p", j.last())
    }

    @Test
    fun transcodeErrorFromOtherThreadDoesNotHangAndStopsFeeding() {
        core.onCarlifeStart()
        core.onCodecConfig(aaCfg)
        core.onFrame(aaIdr, 1)
        val old = tr
        runConcurrently(
            { for (i in 0 until 200) { core.onFrame(aaP, 2L + i); Thread.sleep(1) } },
            { Thread.sleep(20); core.onTranscodeError("test") },
        )
        waitStop(old)
        assertEquals(1, old.stops.get())
        assertFalse(core.isTranscoding)
        val fed = feedLog(old).size
        core.onFrame(aaP, 1000)
        core.onFrame(aaIdr, 1001)
        assertEquals("old transcoder no longer fed", fed, feedLog(old).size)
        assertArrayEquals(aaCfg + aaIdr, link.sent.last())     // fallback to passthrough
    }

    @Test
    fun needAaKeyFrameFromOtherThreadDoesNotHangAndNextIdrIsFed() {
        core.onCarlifeStart()
        core.onCodecConfig(aaCfg)
        core.onFrame(aaIdr, 1)
        runConcurrently(
            { for (i in 0 until 200) { core.onFrame(aaP, 2L + i); Thread.sleep(1) } },
            { for (i in 0 until 20) { core.onNeedAaKeyFrame(); Thread.sleep(1) } },
        )
        val fed = tr.frames.size
        core.onFrame(aaP, 1000)                                // after last callback decoder waits for IDR
        assertEquals(fed, tr.frames.size)
        core.onFrame(aaIdr, 1001)
        assertEquals(fed + 1, tr.frames.size)
        assertArrayEquals(aaCfg + aaIdr, tr.frames.last())
        assertEquals("frame:idr", tr.journal.last { it.startsWith("frame:") })
        assertEquals(0, tr.stops.get())
    }
}

class H264StreamTest {
    private fun hex(s: String) = Golden.hex(s)

    @Test
    fun splitsAccessUnitsAndFindsConfig() {
        val sps = hex("00000001 67 42c01f da0140")
        val pps = hex("00000001 68 ce3c80")
        val idrA = hex("00000001 65 88 aa bb")                 // first_mb_in_slice = 0
        val idrB = hex("00000001 65 04 cc dd")                 // second slice of same picture (MSB = 0)
        val p1 = hex("00000001 41 9a 11")
        val p2 = hex("00000001 41 9a 22")
        val stream = sps + pps + idrA + idrB + p1 + p2
        val (cfg, aus) = H264Stream.split(stream)
        assertArrayEquals(sps + pps, cfg)
        assertEquals(3, aus.size)
        assertArrayEquals(sps + pps + idrA + idrB, aus[0].data)
        assertTrue(aus[0].idr)
        assertArrayEquals(p1, aus[1].data)
        assertFalse(aus[1].idr)
        assertArrayEquals(p2, aus[2].data)
    }

    @Test
    fun threeByteStartCodesAreNormalized() {
        val stream = hex("000001 67 42c01f da0140 000001 68 ce3c80 000001 65 88 aa 000001 41 9a 11")
        val (cfg, aus) = H264Stream.split(stream)
        assertNotNull(cfg)
        assertEquals(2, aus.size)
        assertEquals(listOf(7, 8, 5), AnnexB.nalTypes(aus[0].data))
    }

    @Test
    fun noConfigGivesNullConfig() {
        val (cfg, aus) = H264Stream.split(hex("00000001 41 9a 11"))
        assertNull(cfg)
        assertEquals(1, aus.size)
    }
}

class NoKeepaliveTest {
    @Test
    fun carLifeSessionNoLongerSendsEmptyVideoKeepalive() {
        val f = listOf(
            File("src/main/java/com/headswap/desk/CarLifeSession.kt"),
            File("app/src/main/java/com/headswap/desk/CarLifeSession.kt"),
        ).first { it.isFile }
        val text = f.readText()
        assertFalse("empty VIDEO_DATA (keepalive) must not be sent", text.contains("Wire.dataInner(Msg.VIDEO_DATA, unixSeconds(), null)"))
        assertFalse(text.contains("KEEPALIVE_IDLE_MS"))
    }
}
