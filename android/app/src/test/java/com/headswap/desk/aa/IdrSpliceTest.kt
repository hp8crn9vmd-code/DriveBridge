package com.headswap.desk.aa

import com.headswap.desk.AnnexB
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executor

/**
 * Stream <name>_in.annexb: x264 Baseline, 12 frames, two slices per frame, only first is IDR; testsrc2 on left, solid fill on right
 * (our IDR uses both I_PCM and I16x16). <name>_in.yuv contains ffmpeg frames (I420) at coded size 96x64.
 * <name>_out.annexb is the same stream with local IDR after frames 5 and 10; verified by ffmpeg (-err_detect explode, framemd5):
 * 14 frames = original frames with 5 and 10 repeated; decoding from our IDR after losing the stream start gives the same frames.
 * idr_splice: 96x64 uncropped; idr_splice_crop: 96x56 with eight rows cropped in SPS, like AA 1920x1080 (1088 rows): YUV extracted
 * by ffmpeg with uncropped SPS (SpsCrop.uncrop), as received by the phone reference-picture decoder.
 */
open class SpliceStream(private val name: String) {
    val W = 96
    val H = 64
    val input: ByteArray by lazy { res("${name}_in.annexb") }
    val output: ByteArray by lazy { res("${name}_out.annexb") }
    private val yuv: ByteArray by lazy { res("${name}_in.yuv") }

    private fun res(file: String) = SpliceStream::class.java.getResourceAsStream("/aa/$file")!!.readBytes()

    fun picture(k: Int): IdrSplice.Picture {
        val fs = W * H * 3 / 2
        val o = k * fs
        return IdrSplice.Picture(W, H, yuv.copyOfRange(o, o + W * H), yuv.copyOfRange(o + W * H, o + W * H * 5 / 4), yuv.copyOfRange(o + W * H * 5 / 4, o + fs))
    }

    /** (SPS+PPS, frames as sent by AA: picture slices in one message). */
    fun split(): Pair<ByteArray, List<ByteArray>> {
        val cfg = ArrayList<ByteArray>()
        val aus = ArrayList<MutableList<ByteArray>>()
        for (n in IdrSplicer.nals(input)) {
            when (n[0].toInt() and 0x1F) {
                7, 8 -> cfg.add(n)
                1, 5 -> {
                    if (n[1].toInt() and 0x80 != 0) aus.add(ArrayList())      // first_mb_in_slice = 0 (ue "1")
                    aus.last().add(n)
                }
            }
        }
        return IdrSplicer.join(cfg) to aus.map { IdrSplicer.join(it) }
    }

    fun nalTypes(au: ByteArray) = IdrSplicer.nals(au).map { it[0].toInt() and 0x1F }
}

object SpliceAssets : SpliceStream("idr_splice")

object CropSpliceAssets : SpliceStream("idr_splice_crop")

class IdrSpliceTest {
    private fun hex(s: String) = ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16).toByte() }

    @Test
    fun spliceMatchesFfmpegVerifiedStream() = checkGolden(SpliceAssets)

    /** SPS crop: IDR from all 64 rows (hidden eight are also reference data); retain HU crop (ffmpeg sees 96x56). */
    @Test
    fun croppedSpliceMatchesFfmpegVerifiedStream() = checkGolden(CropSpliceAssets)

    @Test
    fun uncropRemovesOnlyCropping() {
        val x264Baseline1080 = hex("6742c028d900780227e5c044000003000400000300f03c60c920")
        assertEquals(SpsCrop.Info(1920, 1088, 0, 0, 0, 8, 2, 2), SpsCrop.parse(x264Baseline1080))
        val full = SpsCrop.uncrop(x264Baseline1080)
        assertEquals(SpsCrop.Info(1920, 1088, 0, 0, 0, 0, 2, 2), SpsCrop.parse(full))
        val a = IdrSplice.parseSps(x264Baseline1080)
        val b = IdrSplice.parseSps(full)
        assertEquals(listOf(a.log2Fn, a.pocType, a.maxRef, a.codedW, a.codedH), listOf(b.log2Fn, b.pocType, b.maxRef, b.codedW, b.codedH))
        assertTrue(full === SpsCrop.uncrop(full))               // uncropped: same array
        val cropCfg = CropSpliceAssets.split().first
        val spsNal = IdrSplicer.nals(cropCfg).first { it[0].toInt() and 0x1F == 7 }
        assertEquals(8, SpsCrop.parse(spsNal).bottom)
        assertEquals(0, SpsCrop.parse(SpsCrop.uncrop(spsNal)).bottom)
    }

    private fun checkGolden(assets: SpliceStream) {
        val sp = IdrSplicer()
        val out = ByteArrayOutputStream()
        val (cfg, aus) = assets.split()
        sp.onConfig(cfg)
        out.write(cfg)
        for ((k, au) in aus.withIndex()) {
            out.write(sp.process(au))
            if (k > 0 && k % 5 == 0) {
                assertNull(sp.blocker())
                val r = sp.build(assets.picture(k))
                assertTrue("I16x16 ${r.i16}", r.i16 > 0)
                assertTrue("PCM ${r.pcm}", r.pcm > 0)
                out.write(r.nal)
                sp.commit()
            }
        }
        assertEquals(2, sp.spliced)
        val want = assets.output
        // reference contains x264 SEI but split() does not: compare other NALs
        fun stream(b: ByteArray) = IdrSplicer.nals(b).filter { it[0].toInt() and 0x1F != 6 }.map { it.toList() }
        assertEquals(stream(want), stream(out.toByteArray()))
    }

    @Test
    fun framesAfterOwnIdrCountFromZero() {
        val sp = IdrSplicer()
        val (cfg, aus) = SpliceAssets.split()
        sp.onConfig(cfg)
        for (k in 0..3) sp.process(aus[k])
        sp.build(SpliceAssets.picture(3))
        sp.commit()
        val sps = IdrSplice.parseSps(IdrSplicer.nals(cfg)[0])
        for (k in 4..6) {
            val out = sp.process(aus[k])
            for (nal in IdrSplicer.nals(out)) {
                val r = IdrSplice.Bits(SpsCrop.removeEmulationPrevention(nal))
                r.skip(8); r.ue(); r.ue(); r.ue()
                assertEquals(k - 3, r.u(sps.log2Fn))
            }
        }
        // AA IDR clears offset: subsequent frames unchanged
        val idr = aus[0]
        assertTrue(idr === sp.process(idr))
        assertTrue(aus[1] === sp.process(aus[1]))
    }

    @Test
    fun repeatedIdrOfSamePictureKeepsShift() {
        val sp = IdrSplicer()
        val (cfg, aus) = SpliceAssets.split()
        sp.onConfig(cfg)
        for (k in 0..4) sp.process(aus[k])
        sp.build(SpliceAssets.picture(4)); sp.commit()
        val once = sp.process(aus[5])
        val sp2 = IdrSplicer()
        sp2.onConfig(cfg)
        for (k in 0..4) sp2.process(aus[k])
        sp2.build(SpliceAssets.picture(4)); sp2.commit()
        sp2.build(SpliceAssets.picture(4)); sp2.commit()    // static screen: same frame again
        assertArrayEquals(once, sp2.process(aus[5]))
    }

    @Test
    fun flatPictureIsI16AndSmall() {
        val sps = IdrSplice.parseSps(hex("6742c00ada189b0110000003001000000303c0f1226a"))
        val pps = IdrSplice.parsePps(hex("68ce0f2c80"))
        val w = sps.codedW
        val h = sps.codedH
        val flat = IdrSplice.Picture(w, h, ByteArray(w * h) { 77 }, ByteArray(w * h / 4) { 100 }, ByteArray(w * h / 4) { -100 })
        val r = IdrSplice.buildIdr(flat, sps, pps, 0)
        assertEquals(w * h / 256 - 1, r.i16)                    // first macroblock has no neighbors: DC = 128, not 77
        assertEquals(1, r.pcm)
        assertTrue("${r.nal.size} bytes", r.nal.size < 500)
        val noise = java.util.Random(1)
        val rough = IdrSplice.Picture(w, h, ByteArray(w * h).also { noise.nextBytes(it) }, ByteArray(w * h / 4).also { noise.nextBytes(it) }, ByteArray(w * h / 4).also { noise.nextBytes(it) })
        val r2 = IdrSplice.buildIdr(rough, sps, pps, 0)
        assertEquals(w * h / 256, r2.pcm)
        assertTrue(r2.nal.size >= w * h * 3 / 2)
    }

    /**
     * Compressed IDR (target 1500 bytes, two slices): idr_splice_lossy_out.annexb verified with ffmpeg (-err_detect explode): decodes,
     * our IDR without deblocking equals encoder reconstruction bit for bit; frames after IDR are ~48 dB relative to originals.
     */
    @Test
    fun lossyIdrMatchesFfmpegVerifiedStream() {
        val sp = IdrSplicer()
        val b = IdrBuilder(null, 2, 1500)
        val out = ByteArrayOutputStream()
        val (cfg, aus) = SpliceAssets.split()
        sp.onConfig(cfg)
        out.write(cfg)
        for ((k, au) in aus.withIndex()) {
            out.write(sp.process(au))
            if (k > 0 && k % 5 == 0) {
                val job = sp.prepare()!!
                val r = b.build(job, SpliceAssets.picture(k))
                assertEquals(22, r.qp)
                out.write(r.nal)
                sp.commit(job)
            }
        }
        fun stream(x: ByteArray) = IdrSplicer.nals(x).filter { it[0].toInt() and 0x1F != 6 }.map { it.toList() }
        val want = SpliceStream::class.java.getResourceAsStream("/aa/idr_splice_lossy_out.annexb")!!.readBytes()
        assertEquals(stream(want), stream(out.toByteArray()))
    }

    @Test
    fun builderRaisesQpWhenOverTargetAndKeepsLosslessWhenCheap() {
        val (cfg, aus) = SpliceAssets.split()
        val sp = IdrSplicer()
        sp.onConfig(cfg)
        sp.process(aus[0])
        val pic = SpliceAssets.picture(0)
        assertEquals(-1, IdrBuilder(null, 1).build(sp.prepare()!!, pic).qp)       // lossless fits within 300 KB
        val job = sp.prepare()!!
        val atStart = IdrIntra.encode(pic, job.sps, job.pps, job.idrPicId, IdrBuilder.START_QP, 1, null).slices.sumOf { it.size + 4 }
        assertTrue("$atStart bytes", atStart > 600)
        val tight = IdrBuilder(null, 1, 600)
        val r = tight.build(job, pic)
        assertTrue("QP ${r.qp}", r.qp > IdrBuilder.START_QP)
        assertTrue("${r.nal.size} bytes at QP ${r.qp}, initially $atStart bytes", r.nal.size < atStart)
        assertEquals(r.qp, tight.qp)                            // next frame starts at same QP
    }

    @Test
    fun manyReferenceFramesAreRefused() {
        val sp = IdrSplicer()
        sp.onConfig(AnnexB.normalize(hex("000000016742c00adb11ec0440000003004000000f03c489b8" + "0000000168ca83cb20")))
        val sps = IdrSplice.parseSps(hex("6742c00adb11ec0440000003004000000f03c489b8"))
        assertEquals(2, sps.maxRef)
        assertNotNull(IdrSplice.unsupported(sps, IdrSplice.parsePps(hex("68ca83cb20"))))
        assertEquals("no AA frames yet", sp.blocker())
    }
}

/** Reference-picture decoder for bridge tests: records only; test supplies pictures via onRefPicture. */
class FakeRefDecoder : RefPictureDecoder {
    val fed = CopyOnWriteArrayList<Long>()
    val configs = CopyOnWriteArrayList<ByteArray>()
    var stopped = false
    override fun feedConfig(annexB: ByteArray) {
        configs.add(annexB)
    }

    override fun feed(annexB: ByteArray, seq: Long) {
        fed.add(seq)
    }

    override fun stop() {
        stopped = true
    }
}

class IdrSpliceBridgeTest {
    private var now = 0L
    private val link = TranscodeLink()
    private val logs = CopyOnWriteArrayList<String>()
    private val dec = FakeRefDecoder()
    private var factoryCalls = 0
    /** Local IDR build: immediate on same thread by default; queueBuilds enqueues work for test to execute. */
    private var queueBuilds = false
    private val builds = ArrayList<Runnable>()
    private val core = AaBridgeCore({ l, _ -> logs.add(l) }, { now }).also {
        it.transcodeEnabled = false
        it.spliceMs = 2000
        it.spliceDrop = 0                                       // PR #115 tests: no frame drop before IDR
        it.refDecoderFactory = { _ -> factoryCalls++; dec }
        it.spliceExecutor = Executor { r -> if (queueBuilds) builds.add(r) else r.run() }
        it.attach(link)
    }
    private val split = SpliceAssets.split()
    private val cfg = split.first
    private val aus = split.second

    /** Decoder reached picture seq but did not copy it (no longer latest or not needed). */
    private fun passed(seq: Long) {
        core.wantsRefPicture(seq)
    }

    /** Decoder produced picture seq (one-based AA frame number), equal to stream frame seq-1. */
    private fun decoded(seq: Long) {
        assertTrue(core.wantsRefPicture(seq))
        core.onRefPicture(seq, SpliceAssets.picture((seq - 1).toInt()))
    }

    private fun startWith(frames: Int) {
        core.onCarlifeStart()
        core.onCodecConfig(cfg)
        for (k in 0 until frames) core.onFrame(aus[k], k.toLong())
    }

    @Test
    fun motionHoldsNextFrameUntilOwnIdrAndShiftsIt() {
        startWith(4)
        assertEquals(4, link.sent.size)
        assertEquals(listOf(1L, 2L, 3L, 4L), dec.fed)
        assertTrue(logs.toString(), logs.any { it.contains("local IDR: enabled") })
        passed(4)
        now = 1990
        core.onFrame(aus[4], 4)                                 // not due yet
        passed(5)
        now = 2000
        core.onFrame(aus[5], 5)                                 // AA sends frames: picture #6 becomes local IDR replacing this frame
        assertEquals(5, link.sent.size)
        core.onFrame(aus[6], 6)                                 // held until IDR
        assertEquals(5, link.sent.size)
        assertEquals(6, dec.fed.size)                           // not yet sent to decoder
        decoded(6)
        assertEquals(7, link.sent.size)
        assertEquals(listOf(7, 8, 5), SpliceAssets.nalTypes(link.sent[5]))     // first local IDR includes SPS/PPS
        assertFalse(aus[6].contentEquals(link.sent[6]))         // frame_num offset
        assertEquals(listOf(1, 1), SpliceAssets.nalTypes(link.sent[6]))
        assertEquals(7, dec.fed.size)
        assertTrue(logs.toString(), logs.any { it.contains("local IDR #1") && it.contains("AA frames waited") })
        // next after two seconds, bare
        passed(7)
        now = 3990
        core.onFrame(aus[7], 7)
        passed(8)
        now = 4000
        core.onFrame(aus[8], 8)
        decoded(9)
        assertEquals(listOf(5), SpliceAssets.nalTypes(link.sent.last()))
    }

    /** Static screen: build IDR in background, but AA sends frame first; IDR becomes stale and is not sent, frames were not held. */
    @Test
    fun backgroundIdrIsDroppedWhenAaSendsFrameMeanwhile() {
        startWith(3)
        decoded(3)
        queueBuilds = true
        now = 2000; core.tick()                                 // screen static for two seconds: background build
        assertEquals(1, builds.size)
        core.onFrame(aus[3], 3)                                 // not held
        assertEquals(4, link.sent.size)
        builds.removeAt(0).run()
        assertEquals(4, link.sent.size)                         // stale IDR not sent
        assertArrayEquals(aus[3], link.sent.last())             // and frame_num remains unchanged
        now = 32_000; core.tick()
        assertTrue(logs.toString(), logs.any { it.contains("over 30 s") && it.contains("stale (AA sent a frame) 1") })
    }

    /** Build exceeds time limit: send AA frames unchanged and discard completed IDR. */
    @Test
    fun slowBuildReleasesHeldFrames() {
        startWith(3)
        passed(3)
        now = 1990; core.onFrame(aus[3], 3)
        passed(4)
        now = 2000; core.onFrame(aus[4], 4)                      // frames flowing: frame to replace
        queueBuilds = true
        core.onFrame(aus[5], 5)
        decoded(5)
        assertEquals(1, builds.size)
        assertEquals(4, link.sent.size)
        now = 2300; core.tick()
        assertEquals(6, link.sent.size)
        assertArrayEquals(aus[5], link.sent.last())
        builds.removeAt(0).run()
        assertEquals(6, link.sent.size)
    }

    @Test
    fun staticScreenGetsIdrFromTick() {
        startWith(3)
        val requests = core.keyframeRequests
        decoded(3)                                              // latest picture already available
        now += 1000; core.tick()
        assertEquals(3, link.sent.size)
        now += 1000; core.tick()
        assertEquals(4, link.sent.size)
        assertEquals(5, SpliceAssets.nalTypes(link.sent.last()).last())
        now += 2000; core.tick()                                // screen still static: same frame again
        assertEquals(5, link.sent.size)
        assertEquals(requests, core.keyframeRequests)            // AA IDR repeat (h529) not needed
        assertTrue(logs.toString(), logs.any { it.contains("from AA not needed") })
        core.onFrame(aus[3], 3)
        assertEquals(6, link.sent.size)
        assertEquals(listOf(1, 1), SpliceAssets.nalTypes(link.sent.last()))
    }

    @Test
    fun lostFrameRecoversWithOwnIdrWithoutAaCycle() {
        startWith(3)
        link.accept = false
        core.onFrame(aus[3], 3)                                 // HU rejected frame: subsequent P frames disallowed
        link.accept = true
        val requests = core.keyframeRequests
        passed(4)
        now += 100
        core.onFrame(aus[4], 4)
        decoded(5)
        assertEquals(listOf(7, 8, 5), SpliceAssets.nalTypes(link.sent.last()))
        assertTrue(logs.toString(), logs.any { it.contains("head unit had no IDR") })
        core.onFrame(aus[5], 5)
        assertEquals(listOf(1, 1), SpliceAssets.nalTypes(link.sent.last()))
        now += 1000; core.tick()
        assertEquals(requests, core.keyframeRequests)            // AA VideoFocus cycle not needed
    }

    @Test
    fun missingPictureReleasesHeldFrames() {
        startWith(3)
        passed(3)
        now = 1990
        core.onFrame(aus[3], 3)
        passed(4)
        now = 2000
        core.onFrame(aus[4], 4)
        core.onFrame(aus[5], 5)
        assertEquals(4, link.sent.size)
        now += 400; core.tick()
        assertEquals(6, link.sent.size)
        assertArrayEquals(aus[5], link.sent.last())              // no local IDR: frames unchanged
        assertTrue(logs.toString(), logs.any { it.contains("did not arrive from decoder") })
    }

    /** Oct 27 drive (1080p, Qualcomm): frame copy failed; do not hold frames, repeat AA IDR as in h529. */
    @Test
    fun unavailablePictureDisablesSpliceAndKeepsAaKick() {
        startWith(3)
        val requests = core.keyframeRequests
        core.onRefUnavailable("decoder output 1920x1080 does not cover coded frame 1920x1088")
        assertTrue(dec.stopped)
        assertTrue(logs.toString(), logs.any { it.contains("disabled until AA session ends") })
        passed(3)
        now += 2000
        core.onFrame(aus[3], 3)
        core.onFrame(aus[4], 4)                                 // not held
        assertEquals(5, link.sent.size)
        core.tick()
        assertEquals(requests + 1, core.keyframeRequests)       // h529: repeat AA IDR after two seconds
        now += 5000; core.tick()
        assertEquals(5, link.sent.size)                         // no local IDR
        assertEquals(1, factoryCalls)                           // decoder not recreated
    }

    /** Oct 28 drive: decoder alive, phone slowed down; three misses do not disable insertion, pause five seconds and retry. */
    @Test
    fun repeatedMissingPicturesPauseSpliceThenRetry() {
        startWith(3)
        decoded(3)                                              // picture already received: insertion works
        assertTrue(core.spliceWorks)
        now = 2000
        var k = 3
        repeat(IdrSpliceBridgeTest.MISSES) {
            passed(k.toLong())
            now += 1000
            core.onFrame(aus[k], k.toLong())                    // due: wait for a picture that will not arrive
            k++
            now += 400; core.tick()
        }
        assertTrue(logs.toString(), logs.any { it.contains("pause ${AaBridgeCore.SPLICE_BACKOFF_MS} ms, then retry") })
        assertFalse(logs.toString(), logs.any { it.contains("disabled until AA session ends") })
        assertFalse(dec.stopped)
        assertFalse(core.spliceWorks)                           // h529 and h295 cover the pause
        // pause: do not hold frames or attempt local IDR
        val sent = link.sent.size
        now += AaBridgeCore.SPLICE_BACKOFF_MS - 1000
        passed(k.toLong())
        core.onFrame(aus[k], k.toLong())
        k++
        assertEquals(sent + 1, link.sent.size)
        assertFalse(core.spliceWorks)
        // pause ended: retry, picture received, IDR sent
        passed(k.toLong())
        now += 1300
        core.onFrame(aus[k], k.toLong())
        k++
        decoded(k.toLong())
        assertEquals(5, SpliceAssets.nalTypes(link.sent.last()).last())
        assertTrue(core.spliceWorks)
        assertEquals(1, factoryCalls)                           // decoder was not recreated
    }

    /** Misses continue after pause: insertion is not disabled, it pauses again. */
    @Test
    fun missesAfterPauseStartNewPause() {
        startWith(3)
        decoded(3)
        now = 2000
        var k = 3
        repeat(2) {
            repeat(IdrSpliceBridgeTest.MISSES) {
                passed(k.toLong())
                now += 1000
                core.onFrame(aus[k], k.toLong())
                k++
                now += 400; core.tick()
            }
            now += AaBridgeCore.SPLICE_BACKOFF_MS
        }
        assertEquals(2, logs.count { it.contains("then retry") })
        assertTrue(logs.toString(), logs.last { it.contains("then retry") }.contains("pauses this session 2"))
        assertFalse(logs.toString(), logs.any { it.contains("disabled until AA session ends") })
    }

    /** Decoder stalled (AA sends frames, no output): restart, no insertion until AA IDR, then resume. */
    @Test
    fun stalledDecoderIsRestarted() {
        now = 1000
        startWith(3)
        decoded(3)
        assertTrue(core.spliceWorks)
        var k = 3
        repeat(2) {                                             // lag of one or two frames is normal
            now += 1000
            core.onFrame(aus[k], k.toLong()); k++
            core.tick()
        }
        repeat(3) {                                             // lag above two: count from second such frame
            now += 1000
            core.onFrame(aus[k], k.toLong()); k++
            core.tick()
            assertFalse(logs.toString(), logs.any { it.contains("decoder stalled") })
        }
        assertFalse(dec.stopped)
        now += 1000
        core.onFrame(aus[k], k.toLong()); k++
        core.tick()
        assertTrue(logs.toString(), logs.any { it.contains("decoder stalled") && it.contains("restarting") })
        assertTrue(dec.stopped)
        assertFalse(core.spliceWorks)
        assertFalse(logs.toString(), logs.any { it.contains("disabled until AA session ends") })
        assertEquals(1, factoryCalls)
        // next AA frame: new decoder receives CODEC_CONFIG
        now += 1000
        core.onFrame(aus[k], k.toLong()); k++
        assertEquals(2, factoryCalls)
        assertEquals(2, dec.configs.size)
        assertFalse(core.spliceWorks)                           // waiting for AA IDR, no pictures
        // new decoder awaits IDR: do not restart again
        repeat(2) {
            now += 2000; core.tick()
        }
        assertEquals(1, logs.count { it.contains("decoder stalled") })
        assertEquals(2, factoryCalls)
        decoded(k.toLong())                                     // received IDR and produced picture
        assertTrue(core.spliceWorks)
    }

    /** Static screen, AA silent, decoder holds last frames: not a stall, do not restart. */
    @Test
    fun silentAaDoesNotRestartDecoder() {
        now = 1000
        startWith(3)
        decoded(3)
        for (k in 3..5) core.onFrame(aus[k], k.toLong())        // decoder output only frame 3, holds remaining frames
        repeat(12) {
            now += 1000; core.tick()
        }
        assertFalse(logs.toString(), logs.any { it.contains("decoder stalled") })
        assertFalse(dec.stopped)
    }

    @Test
    fun transcodeModeDoesNotSplice() {
        core.transcodeEnabled = true
        core.onCarlifeStart()
        core.onCodecConfig(cfg)
        core.onFrame(aus[0], 0)
        assertEquals(0, factoryCalls)
        assertTrue(dec.fed.isEmpty())
    }

    @Test
    fun aaReconnectStopsDecoder() {
        startWith(2)
        core.onAaEnded(true)
        assertTrue(dec.stopped)
    }

    companion object {
        const val MISSES = AaBridgeCore.SPLICE_MAX_MISSES
    }
}
