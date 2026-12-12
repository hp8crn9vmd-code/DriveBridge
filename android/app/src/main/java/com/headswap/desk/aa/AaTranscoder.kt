package com.headswap.desk.aa

import java.util.Locale

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.Surface
import com.headswap.desk.AnnexB
import com.headswap.desk.AppLog
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * AA H.264 -> MediaCodec decoder (output to Surface) -> AVC Baseline encoder input Surface -> CarLife.
 * Zero-copy via Surface. Encoder lives from start() to stop() (entire CarLife session) and automatically
 * repeats the last frame every 100 ms on static images (KEY_REPEAT_PREVIOUS_FRAME_AFTER, as in
 * MD Baidu: core/screen/video/Recorder.java:1364), so the head unit does not run out of frames. Decoder is created
 * lazily on first AA IDR and recreated on new SPS or resetDecoder().
 *
 * feedFrame/feedConfig/resetDecoder do not block caller (AA thread under bridge monitor): enqueue in
 * [FeedQueue]; aa-trans-feed thread executes createDecoder, dequeueInputBuffer and queueInputBuffer.
 * Queue of [FeedQueue.DEFAULT_MAX_FRAMES] frames (~0.5 s at 30 fps: during decoder creation, 80–300 ms, frames accumulate instead of
 * being dropped); on overflow drop frames until next IDR and notify bridge via onNeedAaKeyFrame.
 * Callbacks [out] are not called under lock. "nofeedthread" in tuning selects old synchronous caller-thread path.
 */
class AaTranscoder(
    private val width: Int,
    private val height: Int,
    /** Initial target frame rate: encoder KEY_FRAME_RATE and GL relay gate; subsequently changed through [setTargetFps]. */
    private val fps: Int,
    private val bitrate: Int,
    private val out: TranscodeOutput,
    private val log: (String) -> Unit = { AppLog.i(it, false) },
    /** Experiments: "vbr", "repeat=NNN" (us), "norealtime", "nolowlat", "nobase", "nofeedthread". */
    private val tuning: String = "",
    /** AA input frame size (decoder hint) and crop region; default input = output without cropping. */
    private val srcWidth: Int = width,
    private val srcHeight: Int = height,
    private val crop: VideoCrop = VideoCrop.NONE,
    /** Encoder as in Baidu (MediaFormatUtils :41-60): Baseline, level 256 (AVCLevel3), VBR, I-frame interval 1 s, frame repeat 100 ms; caller sets fps and bitrate. */
    private val baidu: Boolean = false,
    /** Virtual display -> GL -> one encoder. No decoder or compressed-input thread is created. */
    private val directSurface: Boolean = false,
    /** Validate the requested ceiling even when thermal protection starts the encoder at a lower rate. */
    private val capabilityFps: Int = fps,
) : VideoTranscoder {
    private var encoder: MediaCodec? = null
    private var surface: Surface? = null
    private var relay: GlRelay? = null
    private var lastRedraws = 0L
    private var lastGated = 0L
    @Volatile private var target = fps
    @Volatile private var curBitrate = bitrate
    private var bitrateMode = -1                       // configured encoder mode (-1 = unspecified/unknown)
    @Volatile private var bitrateFailed = false
    private var encThread: Thread? = null
    @Volatile private var running = false
    private var encoderNote = ""
    var encoderName = "?"
        private set

    private val lock = Any()
    private var decoder: Dec? = null
    private var sps: ByteArray? = null
    private var pps: ByteArray? = null
    private var decoderCfg: ByteArray? = null          // SPS+PPS used to create current decoder
    private var cfgStale = false
    private var needIdr = true

    // feed thread: all decoder work moves here from AA thread
    private val threaded = !directSurface && !tuning.contains("nofeedthread")
    private val queue = FeedQueue()
    private var feedThread: Thread? = null

    /** Frame processing result under lock; caller invokes [out] after releasing lock. */
    private sealed class Outcome {
        object None : Outcome()
        object Skip : Outcome()                      // frame skipped, no callback needed
        object NeedIdr : Outcome()
        class Error(val msg: String) : Outcome()
    }

    // window statistics
    private val inTimes = ConcurrentHashMap<Long, Long>()
    private val winIn = AtomicLong()
    private val winDecoded = AtomicLong()
    private val winOut = AtomicLong()
    private val winDrop = AtomicLong()
    private val winDecLatUs = AtomicLong()
    private val winEncLatUs = AtomicLong()
    private val winEncLatN = AtomicLong()
    private var winStartMs = SystemClock.elapsedRealtime()
    val totalIn = AtomicLong()
    val totalDecoded = AtomicLong()
    val totalOut = AtomicLong()

    @Synchronized
    fun start() {
        if (running) return
        require(!directSurface || (srcWidth == width && srcHeight == height && crop.isNone)) {
            "Direct desktop input must use native output geometry without crop"
        }
        val c = if (directSurface) MediaCodec.createByCodecName(
            DesktopEncoderSupport.encoderName(width, height, maxOf(fps, capabilityFps), bitrate))
            else MediaCodec.createEncoderByType(MIME)
        encoderName = c.name
        var configured = false
        var lastErr: Exception? = null
        // Baidu format: try level 256 first, on rejection retry without it (log rejection), then normal fallback sequence
        val levels = if (baidu) listOf(BAIDU_WITH_LEVEL, BAIDU_NO_LEVEL, 0, 1, 2) else listOf(0, 1, 2)
        for ((attempt, level) in levels.withIndex()) {
            try {
                if (attempt > 0) c.reset()
                c.configure(format(level), null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                encoderNote = when (level) {
                    BAIDU_WITH_LEVEL -> "baidu: baseline+level256+VBR+repeat100ms"
                    BAIDU_NO_LEVEL -> "baidu: baseline+VBR+repeat100ms, without level"
                    0 -> "baseline+CBR+noB+repeat100ms+realtime"
                    1 -> "baseline+CBR+noB+repeat100ms"
                    else -> "minimal format+repeat100ms"
                }
                configured = true
                break
            } catch (e: Exception) {
                lastErr = e
                log("transcoder: configure level $level failed: ${e.javaClass.simpleName}: ${e.message}")
            }
        }
        if (!configured) {
            try {
                c.release()
            } catch (_: Exception) {
            }
            throw lastErr ?: IllegalStateException("encoder configure")
        }
        var inSurface: Surface? = null
        try {
            inSurface = c.createInputSurface()
            c.start()
        } catch (e: Exception) {
            // codec and Surface not stored in fields yet: stop() cannot see them; release hardware encoder here
            try {
                inSurface?.release()
            } catch (_: Exception) {
            }
            try {
                c.release()
            } catch (_: Exception) {
            }
            throw e
        }
        surface = inSurface
        encoder = c
        // bitrate mode: CBR/VBR accept PARAMETER_KEY_VIDEO_BITRATE live, CQ does not; level 2 leaves mode unspecified
        bitrateMode = try {
            c.inputFormat.getInteger(MediaFormat.KEY_BITRATE_MODE)
        } catch (_: Exception) {
            -1
        }
        if (directSurface || !tuning.contains("nogl")) {
            // decoder -> GL relay -> encoder Surface: relay redraws last static frame (>= 10 fps)
            try {
                relay = GlRelay(surface!!, width, height, REDRAW_IDLE_MS, log, srcWidth, srcHeight, crop, target,
                    limitHighFps = directSurface, preserveSourceTimestamps = directSurface).also { it.start() }
            } catch (e: Exception) {
                if (directSurface) {
                    // Direct input depends on GL for pacing and idle redraw. Never silently
                    // switch to an unpaced surface or leave a configured codec allocated.
                    stop()
                    throw IllegalStateException("Desktop GL input could not be created", e)
                }
                log("transcoder: GL relay failed to start (${e.message}), decoder writes directly to encoder")
                relay = null
            }
        }
        if (relay == null && !crop.isNone) log("transcoder: !!!!!! cropping unavailable without GL relay; entire AA frame will be scaled")
        running = true
        encThread = Thread({ encodeLoop(c) }, "aa-trans-enc").also { it.start() }
        if (threaded) {
            queue.clear()
            feedThread = Thread({ feedLoop() }, "aa-trans-feed").also { it.start() }
        }
        log("transcoder: encoder $encoderName ${width}x$height (input ${if (directSurface) "DeX Surface, single encode" else "AA"} ${srcWidth}x$srcHeight${if (crop.isNone) "" else ", crop $crop"}) ${fps}fps ${bitrate / 1000}kbps ($encoderNote)")
    }

    override val surfaceInput: SurfaceVideoInput?
        @Synchronized get() {
            if (!directSurface || !running) return null
            val input = relay?.inputSurface ?: return null
            return object : SurfaceVideoInput { override val surface: Surface = input }
        }

    override val targetFps: Int get() = target

    /** Live target frame rate: GL relay gate only; no codec recreation (KEY_FRAME_RATE remains initial value). */
    override fun setTargetFps(fps: Int) {
        if (directSurface && fps > maxOf(capabilityFps, target)) DesktopEncoderSupport.requireSupported(
            checkNotNull(encoder) { "Desktop encoder not created yet" }.codecInfo, width, height, fps, curBitrate)
        val old = target
        target = fps
        val r = relay
        if (r != null) r.setTargetFps(fps) else log("transcoder: cannot limit frame rate without GL relay; target fps $fps reported in statistics only")
        log("transcoder: target fps $old -> $fps")
    }

    override val currentBitrate: Int get() = curBitrate

    /** Live bitrate via setParameters (no recreation). CQ or codec exception: log once, do not retry. */
    override fun setBitrate(bps: Int) {
        if (bitrateFailed || bps == curBitrate) return
        val c = encoder ?: return
        if (bitrateMode == MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_CQ) {
            bitrateFailed = true
            log("transcoder: encoder uses BITRATE_MODE_CQ; live bitrate changes unavailable")
            return
        }
        try {
            c.setParameters(Bundle().apply { putInt(MediaCodec.PARAMETER_KEY_VIDEO_BITRATE, bps) })
            curBitrate = bps
        } catch (e: Exception) {
            bitrateFailed = true
            log("transcoder: setParameters(VIDEO_BITRATE=$bps) failed; no further bitrate changes: ${e.javaClass.simpleName}: ${e.message}")
        }
    }

    private fun format(level: Int): MediaFormat {
        val f = MediaFormat.createVideoFormat(MIME, width, height)
        f.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
        f.setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
        f.setInteger(MediaFormat.KEY_FRAME_RATE, fps)
        f.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        // Encoder lookahead is expressed in frames. Keep the existing capability fallback
        // (levels 1 and 2) for encoders that reject the optional zero-latency request.
        if (directSurface && (level == 0 || level == BAIDU_WITH_LEVEL || level == BAIDU_NO_LEVEL))
            f.setInteger(MediaFormat.KEY_LATENCY, 0)
        // as in Baidu (Recorder.java:1364, MediaFormatUtils.java:48): static frame repeats every 100 ms
        val repeat = Regex("""repeat=(\d+)""").find(tuning)?.groupValues?.get(1)?.toLong() ?: REPEAT_AFTER_US
        f.setLong(MediaFormat.KEY_REPEAT_PREVIOUS_FRAME_AFTER, repeat)
        if (level == BAIDU_WITH_LEVEL || level == BAIDU_NO_LEVEL) {
            f.setInteger(MediaFormat.KEY_PROFILE, MediaCodecInfo.CodecProfileLevel.AVCProfileBaseline)
            f.setInteger(MediaFormat.KEY_BITRATE_MODE, MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR)
            if (level == BAIDU_WITH_LEVEL) f.setInteger(MediaFormat.KEY_LEVEL, MediaCodecInfo.CodecProfileLevel.AVCLevel3)
            f.setInteger(MediaFormat.KEY_MAX_B_FRAMES, 0)
            f.setInteger(MediaFormat.KEY_PRIORITY, 0)
            if (Build.VERSION.SDK_INT >= 30) f.setInteger(MediaFormat.KEY_LOW_LATENCY, 1)
            return f
        }
        if (level <= 1 && !tuning.contains("nobase")) {
            f.setInteger(MediaFormat.KEY_PROFILE, MediaCodecInfo.CodecProfileLevel.AVCProfileBaseline)
            // VBR: during AA logo-to-maps dissolve, CBR c2.qti produced P frames up to 129 KB (~4x AA source, ~850 KB in 0.3 s)
            // and head unit displayed bands; VBR on same stream limits peaks to ~40 KB with same image (transcode_test, 2026-10-12)
            f.setInteger(
                MediaFormat.KEY_BITRATE_MODE,
                if (tuning.contains("cbr")) MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_CBR else MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR
            )
            f.setInteger(MediaFormat.KEY_MAX_B_FRAMES, 0)
        }
        if (level == 0) {
            if (!tuning.contains("norealtime")) f.setInteger(MediaFormat.KEY_PRIORITY, 0)   // realtime
            if (Build.VERSION.SDK_INT >= 30 && !tuning.contains("nolowlat")) f.setInteger(MediaFormat.KEY_LOW_LATENCY, 1)
        }
        return f
    }

    // ---------------- AA input ----------------

    /** Nonblocking: in threaded mode enqueue; feed thread parses SPS/PPS. */
    override fun feedConfig(annexB: ByteArray) {
        if (directSurface) return
        if (threaded) queue.post(FeedItem.Config(annexB)) else processConfig(annexB)
    }

    private fun processConfig(annexB: ByteArray) {
        val (s, p) = H264Stream.spsPps(annexB)
        if (s == null || p == null) return
        synchronized(lock) {
            val changed = sps?.contentEquals(s) != true || pps?.contentEquals(p) != true
            sps = s
            pps = p
            if (changed && decoder != null) cfgStale = true     // decoder recreated on next IDR
        }
    }

    /**
     * Nonblocking (O(1)): enqueue in threaded mode. Full queue -> drop frames until IDR,
     * bridge receives onNeedAaKeyFrame once per episode. Callback runs on caller thread outside lock.
     */
    override fun feedFrame(annexB: ByteArray, ptsUs: Long) {
        if (directSurface) return
        if (!running) return
        winIn.incrementAndGet()
        totalIn.incrementAndGet()
        val idr = 5 in AnnexB.nalTypes(annexB)
        val f = FeedItem.Frame(annexB, ptsUs, idr, SystemClock.elapsedRealtimeNanos())
        if (!threaded) {
            report(processFrame(f))
            return
        }
        when (queue.offerFrame(f)) {
            Offer.ACCEPTED -> {}
            Offer.DROPPED_FULL -> {
                winDrop.incrementAndGet()
                log("transcoder: feed queue full (decoder cannot keep up), dropping frames until next IDR")
                out.onNeedAaKeyFrame()
            }
            Offer.DROPPED_GATED -> winDrop.incrementAndGet()
        }
    }

    /** Processing result callbacks; outside lock only. */
    private fun report(o: Outcome) {
        when (o) {
            Outcome.NeedIdr -> out.onNeedAaKeyFrame()
            is Outcome.Error -> out.onTranscodeError(o.msg)
            Outcome.None, Outcome.Skip -> {}
        }
    }

    /** Feed one frame to decoder (create on IDR). Under lock, return result without invoking [out]. */
    private fun processFrame(f: FeedItem.Frame): Outcome = synchronized(lock) {
        val annexB = f.annexB
        val ptsUs = f.ptsUs
        val idr = f.idr
        if (decoder == null || (cfgStale && idr)) {
            if (!idr) {
                winDrop.incrementAndGet()
                return Outcome.Skip                  // decoder needs IDR to start
            }
            val created = createDecoder(annexB)
            if (created !== Outcome.None) return created
        }
        if (needIdr && !idr) {
            winDrop.incrementAndGet()
            return Outcome.Skip
        }
        val d = decoder ?: return Outcome.Skip
        val idx = try {
            d.codec.dequeueInputBuffer(15_000)
        } catch (e: Exception) {
            return Outcome.Error("decoder: dequeueInputBuffer: ${e.message}")
        }
        if (idx < 0) {
            // decoder cannot keep up: frame lost; no further P frames, wait for AA IDR
            winDrop.incrementAndGet()
            needIdr = true
            return Outcome.NeedIdr
        }
        val buf = d.codec.getInputBuffer(idx)
        if (buf == null || buf.capacity() < annexB.size) {
            d.codec.queueInputBuffer(idx, 0, 0, ptsUs, 0)
            // frame lost, as with missing input buffer: subsequent P frames would decode incorrectly; wait for AA IDR
            winDrop.incrementAndGet()
            needIdr = true
            return Outcome.NeedIdr
        }
        buf.clear()
        buf.put(annexB)
        inTimes[ptsUs] = f.atNs                      // from AA arrival: feed queue wait counts toward decoder latency
        if (inTimes.size > 256) inTimes.keys.take(128).forEach { inTimes.remove(it) }
        try {
            d.codec.queueInputBuffer(idx, 0, annexB.size, ptsUs, 0)
            if (idr) needIdr = false
            Outcome.None
        } catch (e: Exception) {
            Outcome.Error("decoder: queueInputBuffer: ${e.message}")
        }
    }

    /** Feed thread: consumes queued frames and commands, owns decoder operations. */
    private fun feedLoop() {
        try {
            while (true) {
                val item = queue.take(500) ?: if (running) continue else break
                if (item is FeedItem.Stop) break
                if (!running) continue               // stopping: do not touch decoder; exit on Stop or timeout
                try {
                    when (item) {
                        is FeedItem.Frame -> report(processFrame(item))
                        is FeedItem.Config -> processConfig(item.annexB)
                        FeedItem.Reset -> processReset()
                        FeedItem.Stop -> {}
                    }
                } catch (e: Exception) {
                    out.onTranscodeError("feed thread: ${e.javaClass.simpleName}: ${e.message}")
                }
            }
        } finally {
            // on any exit (Stop, timeout after running=false, unhandled exception), owning thread releases decoder
            synchronized(lock) { releaseDecoderLocked() }
        }
    }

    /** Create decoder from SPS/PPS (CODEC_CONFIG or IDR itself). Under lock. None means created. */
    private fun createDecoder(idrFrame: ByteArray): Outcome {
        releaseDecoderLocked()
        var s = sps
        var p = pps
        if (s == null || p == null) {
            val (s2, p2) = H264Stream.spsPps(idrFrame)
            s = s2
            p = p2
        }
        if (s == null || p == null) {
            log("transcoder: missing decoder SPS/PPS, waiting")
            return Outcome.Skip
        }
        val surf = relay?.inputSurface ?: surface ?: return Outcome.Skip
        return try {
            val f = MediaFormat.createVideoFormat(MIME, srcWidth, srcHeight)
            f.setByteBuffer("csd-0", ByteBuffer.wrap(s))
            f.setByteBuffer("csd-1", ByteBuffer.wrap(p))
            f.setInteger(MediaFormat.KEY_PRIORITY, 0)
            if (Build.VERSION.SDK_INT >= 30) f.setInteger(MediaFormat.KEY_LOW_LATENCY, 1)
            f.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 512 * 1024)
            val c = MediaCodec.createDecoderByType(MIME)
            try {
                try {
                    c.configure(f, surf, null, 0)
                } catch (e: Exception) {
                    // without low-latency/priority (not accepted by all decoders)
                    c.reset()
                    val f2 = MediaFormat.createVideoFormat(MIME, srcWidth, srcHeight)
                    f2.setByteBuffer("csd-0", ByteBuffer.wrap(s))
                    f2.setByteBuffer("csd-1", ByteBuffer.wrap(p))
                    c.configure(f2, surf, null, 0)
                }
                c.start()
            } catch (e: Exception) {
                // decoder not stored in decoder field yet: releaseDecoderLocked() cannot release it
                try {
                    c.release()
                } catch (_: Exception) {
                }
                throw e
            }
            val d = Dec(c)
            d.thread = Thread({ decodeLoop(d) }, "aa-trans-dec").also { it.start() }
            decoder = d
            decoderCfg = s + p
            cfgStale = false
            needIdr = true
            log("transcoder: decoder ${c.name} created (SPS ${s.size} bytes, PPS ${p.size} bytes)")
            Outcome.None
        } catch (e: Exception) {
            Outcome.Error("decoder creation failed: ${e.javaClass.simpleName}: ${e.message}")
        }
    }

    private class Dec(val codec: MediaCodec) {
        @Volatile var alive = true
        var thread: Thread? = null
    }

    private fun decodeLoop(d: Dec) {
        val info = MediaCodec.BufferInfo()
        try {
            while (d.alive && running) {
                val idx = d.codec.dequeueOutputBuffer(info, 20_000)
                if (idx >= 0) {
                    val render = info.size > 0
                    val inAt = inTimes.remove(info.presentationTimeUs)
                    d.codec.releaseOutputBuffer(idx, render)
                    if (render) {
                        winDecoded.incrementAndGet()
                        totalDecoded.incrementAndGet()
                        if (inAt != null) winDecLatUs.addAndGet((SystemClock.elapsedRealtimeNanos() - inAt) / 1000)
                    }
                } else if (idx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    log("transcoder: decoder output format ${d.codec.outputFormat}")
                }
            }
        } catch (e: Exception) {
            if (d.alive && running) out.onTranscodeError("decoder loop: ${e.javaClass.simpleName}: ${e.message}")
        }
    }

    /** Nonblocking: in threaded mode enqueue command after accepted frames, which are processed before reset. */
    override fun resetDecoder() {
        if (directSurface) return
        if (threaded) queue.post(FeedItem.Reset) else processReset()
    }

    private fun processReset() {
        synchronized(lock) {
            releaseDecoderLocked()
            relay?.clear()
            sps = null
            pps = null
            needIdr = true
        }
    }

    private fun releaseDecoderLocked() {
        val d = decoder ?: return
        decoder = null
        d.alive = false
        try {
            d.thread?.join(500)
        } catch (_: InterruptedException) {
        }
        try {
            d.codec.stop()
        } catch (_: Exception) {
        }
        try {
            d.codec.release()
        } catch (_: Exception) {
        }
        inTimes.clear()
    }

    // ---------------- encoder output ----------------

    private fun encodeLoop(c: MediaCodec) {
        val info = MediaCodec.BufferInfo()
        try {
            while (running) {
                val idx = c.dequeueOutputBuffer(info, 50_000)
                if (idx >= 0) {
                    val buf = c.getOutputBuffer(idx)
                    if (buf != null && info.size > 0) {
                        val arr = ByteArray(info.size)
                        buf.position(info.offset)
                        buf.limit(info.offset + info.size)
                        buf.get(arr)
                        val data = AnnexB.normalize(arr)
                        if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) {
                            out.onEncoderConfig(data)
                        } else {
                            val lat = System.nanoTime() - info.presentationTimeUs * 1000
                            if (lat in 0..2_000_000_000L) {
                                winEncLatUs.addAndGet(lat / 1000)
                                winEncLatN.incrementAndGet()
                            }
                            winOut.incrementAndGet()
                            totalOut.incrementAndGet()
                            out.onEncoderFrameAt(data, info.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME != 0, info.presentationTimeUs)
                        }
                    }
                    c.releaseOutputBuffer(idx, false)
                }
            }
        } catch (e: Exception) {
            if (running) out.onTranscodeError("encoder loop: ${e.javaClass.simpleName}: ${e.message}")
        }
    }

    override fun startIntro(banner: android.graphics.Bitmap) {
        relay?.startIntro(banner)
    }

    override fun requestSyncFrame() {
        try {
            encoder?.setParameters(Bundle().apply { putInt(MediaCodec.PARAMETER_KEY_REQUEST_SYNC_FRAME, 0) })
        } catch (e: Exception) {
            log("transcoder: requestSyncFrame: ${e.message}")
        }
    }

    override fun statsLine(): String {
        val now = SystemClock.elapsedRealtime()
        val sec = maxOf((now - winStartMs) / 1000.0, 0.001)
        winStartMs = now
        val inN = winIn.getAndSet(0)
        val dec = winDecoded.getAndSet(0)
        val outN = winOut.getAndSet(0)
        val drop = winDrop.getAndSet(0)
        val decLat = winDecLatUs.getAndSet(0)
        val encLat = winEncLatUs.getAndSet(0)
        val encN = winEncLatN.getAndSet(0)
        val decMs = if (dec > 0) decLat / dec / 1000.0 else 0.0
        val encMs = if (encN > 0) encLat / encN / 1000.0 else 0.0
        val r = relay
        val redrawsNow = r?.redraws?.get() ?: 0L
        val repeats = if (r != null) redrawsNow - lastRedraws else maxOf(outN - dec, 0)
        lastRedraws = redrawsNow
        val gatedNow = r?.gated?.get() ?: 0L
        val gatedWin = gatedNow - lastGated
        lastGated = gatedNow
        val queueNote = if (threaded) ", max feed queue ${queue.resetMaxPending()}" else ""
        if (directSurface) return "Surface: single encode over %.1f s, encoder output %d (%.1f fps), GL repeats %d, held by fps gate %d, dropped %d; output frame age %.1f ms"
            .format(Locale.ROOT, sec, outN, outN / sec, repeats, gatedWin, drop, encMs) +
            "; sourcePTS fallback=${r?.sourceTimeFallbacks ?: 0} rejected=${r?.sourceTimeRejected ?: 0} monotonic=${r?.sourceTimeClamps ?: 0}"
        return ("transcode over %.1f s: AA input %d, decoded %d, encoder output %d (%.1f fps), repeats (GL redraws) %d, held by fps gate %d, dropped %d; latency decoder %.1f ms + encoder %.1f ms = %.1f ms"
            .format(Locale.ROOT, sec, inN, dec, outN, outN / sec, repeats, gatedWin, drop, decMs, encMs, decMs + encMs)) + queueNote
    }

    @Synchronized
    override fun stop() {
        if (!running && encoder == null) return
        running = false
        var decoderReleased = false
        val ft = feedThread
        feedThread = null
        if (ft != null) {
            queue.post(FeedItem.Stop)
            if (ft !== Thread.currentThread()) {
                try {
                    ft.join(1500)
                } catch (_: InterruptedException) {
                }
            }
            decoderReleased = !ft.isAlive
            if (ft.isAlive) log("transcoder: !!!!!! feed thread did not end within 1.5 s; releasing decoder directly")
        }
        if (!decoderReleased) synchronized(lock) { releaseDecoderLocked() }
        try {
            relay?.stop()
        } catch (_: Exception) {
        }
        relay = null
        try {
            encThread?.join(1000)
        } catch (_: InterruptedException) {
        }
        try {
            encoder?.stop()
        } catch (_: Exception) {
        }
        try {
            encoder?.release()
        } catch (_: Exception) {
        }
        try {
            surface?.release()
        } catch (_: Exception) {
        }
        encoder = null
        surface = null
    }

    companion object {
        const val MIME = "video/avc"
        const val REPEAT_AFTER_US = 100_000L

        /** Baidu-format configure attempts: with and without KEY_LEVEL=AVCLevel3 (256). */
        private const val BAIDU_WITH_LEVEL = -2
        private const val BAIDU_NO_LEVEL = -1

        /** Relay redraws last frame after this many ms without new frames (like Baidu repeat-previous-frame-after). */
        const val REDRAW_IDLE_MS = 100L
    }
}
