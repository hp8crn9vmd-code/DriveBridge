package com.headswap.desk.aa

import java.util.Locale

import android.content.Context
import android.os.SystemClock
import com.headswap.desk.AnnexB
import com.headswap.desk.AppLog
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Transcoder self-check without AA or USB: `--es cmd transcode_test`. Selects the largest aa-*.h264 (raw Annex-B from AA, placed in getExternalFilesDir via adb push),
 * runs it through decoder -> encoder for about 10 s (30 fps, with a 3 s pause without input frames: encoder must
 * repeat frames), and logs input/output frames, fps, first output NALs and latency.
 *
 * Settings string arrives as the `opts` extra (passed to AaTranscoder as tuning) and is parsed by substring. Self-check tokens
 * (not passed to transcoder): `slowout=NN`, `resetevery=NN`, `burst`, `nopause`, `placeholder`, `phonly`.
 * Other tokens (`nogl`, `nobase`, `cbr`, `norealtime`, `nolowlat`) are passed unchanged to transcoder.
 *
 * Like the bridge, after frame loss (onNeedAaKeyFrame) or resetDecoder(), the check stops feeding P frames
 * and feeds the next IDR from the file with SPS/PPS.
 *
 * Launch (log in AppLog, `adb logcat -s HeadSwapDesk` or application log file; look for `transcode_test`):
 * ```
 * adb shell am start -n com.headswap.desk/.MainActivity --es cmd transcode_test
 * # slow head unit drain / busy bridge monitor: onEncoderFrame sleeps 20 ms (encoder -> GL -> decoder -> input loop).
 * # Expected: no stall, output frames continue (less frequently), drops and IDR requests occur
 * adb shell am start -n com.headswap.desk/.MainActivity --es cmd transcode_test --es opts "slowout=20"
 * adb shell am start -n com.headswap.desk/.MainActivity --es cmd transcode_test --es opts "slowout=80"
 * # resetDecoder() from another thread every 700 ms (like START after PAUSE). Expected: decoder recreated on next IDR, output resumes
 * adb shell am start -n com.headswap.desk/.MainActivity --es cmd transcode_test --es opts "resetevery=700"
 * # bursts: ten frames without delay, 330 ms pause (feed queue overflow). Expected: drops and IDR recovery, no hang
 * adb shell am start -n com.headswap.desk/.MainActivity --es cmd transcode_test --es opts "burst"
 * # all combined
 * adb shell am start -n com.headswap.desk/.MainActivity --es cmd transcode_test --es opts "slowout=30 resetevery=900 burst"
 * ```
 * Watchdog: encoder output silent for > 3 s outside scheduled pause -> `!!!!!! encoder output silent for N s`.
 * At end, SUMMARY2 and check `aa-trans-*` / `aa-gl-relay` threads two seconds after stop().
 */
object TranscodeSelfCheck {
    private const val TOTAL_MS = 10_000L
    private const val PAUSE_AT_FRAME = 90          // after 3 s at 30 fps
    private const val PAUSE_MS = 3_000L
    private const val FRAME_MS = 33L
    private const val BURST_FRAMES = 10
    private const val BURST_PAUSE_MS = 330L
    private const val SILENCE_MS = 3_000L
    private const val THREAD_CHECK_DELAY_MS = 2_000L

    fun run(ctx: Context, tuning: String = "") {
        Thread({ runBlocking(ctx, tuning) }, "transcode-test").start()
    }

    private fun runBlocking(ctx: Context, tuning: String) {
        val dir = ctx.getExternalFilesDir(null) ?: ctx.filesDir
        val file = dir.listFiles { f -> f.name.startsWith("aa-") && f.name.endsWith(".h264") }?.maxByOrNull { it.length() }
        if (file == null) {
            AppLog.i("transcode_test: no aa-*.h264 in $dir")
            return
        }
        val (cfg, aus) = H264Stream.split(file.readBytes())
        AppLog.i("transcode_test: file ${file.name} ${file.length() / 1024} KiB, access units ${aus.size} (IDR ${aus.count { it.idr }}), config ${cfg?.size ?: 0} bytes")
        if (cfg == null || aus.isEmpty()) {
            AppLog.i("transcode_test: missing SPS/PPS or frames")
            return
        }
        val firstIdr = aus.indexOfFirst { it.idr }
        if (firstIdr < 0) {
            AppLog.i("transcode_test: no IDR in file")
            return
        }

        // self-check tokens; pass string without them to transcoder
        val slowOutMs = Regex("""slowout=(\d+)""").find(tuning)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
        val resetEveryMs = Regex("""resetevery=(\d+)""").find(tuning)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
        val burst = Regex("""\bburst\b""").containsMatchIn(tuning)
        val tcTuning = tuning.replace(Regex("""\s*\b(?:slowout|resetevery)=\d+|\s*\bburst\b"""), "").trim()
        if (slowOutMs > 0 || resetEveryMs > 0 || burst) {
            AppLog.i("transcode_test: mode: slowout=$slowOutMs ms, resetevery=$resetEveryMs ms, burst=$burst; transcoder tuning='$tcTuning'")
        }

        // encoder output as sent to head unit (SPS/PPS joined only with first IDR, as in AaBridge.onEncoderFrame):
        // enc-out.h264 in same directory; inspect with ffmpeg on PC
        val dump = File(dir, "enc-out.h264").outputStream().buffered()
        var dumpGotIdr = false

        class Out : TranscodeOutput {
            val frames = AtomicLong()
            val keys = AtomicLong()
            val needKeys = AtomicLong()
            @Volatile var firstNals: List<Int>? = null
            @Volatile var csd: ByteArray? = null
            @Volatile var pauseStartFrames = -1L
            @Volatile var pauseEndFrames = -1L
            @Volatile var errors = 0
            @Volatile var gotIdr = false               // like AaBridge.gotIdr: false -> skip P frames, wait for IDR from file
            @Volatile var lastFrameMs = 0L             // last output frame time (0 means none yet)
            @Volatile var maxGapMs = 0L
            @Volatile var silentReported = false

            override fun onEncoderConfig(csd: ByteArray) {
                this.csd = csd
            }

            override fun onEncoderFrame(data: ByteArray, key: Boolean) {
                val now = SystemClock.elapsedRealtime()
                val prev = lastFrameMs
                if (prev > 0 && now - prev > maxGapMs) maxGapMs = now - prev
                lastFrameMs = now
                silentReported = false
                if (slowOutMs > 0) Thread.sleep(slowOutMs)      // slow head unit drain / busy bridge monitor
                if (frames.getAndIncrement() == 0L) {
                    val c = csd
                    firstNals = AnnexB.nalTypes(if (c != null) AnnexB.glue(c, data) else data)
                }
                if (key) keys.incrementAndGet()
                val c = csd
                synchronized(dump) {
                    if (!dumpGotIdr && !key) return
                    dump.write(if (!dumpGotIdr && c != null && !AnnexB.startsWithSps(data)) AnnexB.glue(c, data) else data)
                    dumpGotIdr = true
                }
            }

            override fun onTranscodeError(msg: String) {
                errors++
                AppLog.i("transcode_test: ERROR $msg")
            }

            override fun onNeedAaKeyFrame() {
                gotIdr = false
                needKeys.incrementAndGet()
                AppLog.i("transcode_test: decoder lost frame")
            }
        }

        val out = Out()
        // "placeholder": parallel second placeholder encoder, as in live session (VideoSource + transcoder)
        val ph = if (tuning.contains("placeholder")) try {
            com.headswap.desk.VideoSource(1280, 720, 30, 4_000_000, object : com.headswap.desk.VideoSource.Listener {
                override fun onConfig(csd: ByteArray) {}
                override fun onFrame(data: ByteArray, key: Boolean) {}
                override fun onError(msg: String, t: Throwable?) {
                    AppLog.e("transcode_test: placeholder ERROR $msg", t)
                }
            }, brandArtwork = com.headswap.desk.BrandArtwork.bitmap(ctx.resources)).also {
                it.banner = "test"; it.start(); AppLog.i("transcode_test: placeholder ${it.encoderName} started")
            }
        } catch (e: Exception) {
            AppLog.e("transcode_test: placeholder creation failed", e)
            null
        } else null
        if (tuning.contains("phonly")) {
            Thread.sleep(TOTAL_MS)
            ph?.let { AppLog.i("transcode_test: placeholder only, rendered ${it.framesRendered} frames"); it.stop() }
            return
        }
        val t = try {
            AaTranscoder(1280, 720, 30, 4_000_000, out, { AppLog.i("transcode_test: $it") }, tcTuning).also { it.start() }
        } catch (e: Exception) {
            AppLog.e("transcode_test: transcoder creation failed", e)
            return
        }
        var dropSum = 0L                                // drop count from statsLine (windows reset on each call)
        fun stats(): String {
            val s = t.statsLine()
            dropSum += Regex("""dropped (\d+)""").find(s)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
            return s
        }
        t.feedConfig(cfg)
        t.requestSyncFrame()
        val t0 = SystemClock.elapsedRealtime()
        var fed = 0
        var skippedP = 0                                // file P frames skipped while waiting for IDR
        var idx = firstIdr
        var pauseStartMs = -1L
        val pauseEndMs = AtomicLong(-1L)
        var lastStats = t0
        val inPause = AtomicBoolean(false)
        val active = AtomicBoolean(true)                // helper threads run while feeding
        val resets = AtomicInteger()
        val resetGen = AtomicInteger()                  // reset counter: feeding thread uses it to determine when to wait for IDR
        val silentEpisodes = AtomicInteger()
        val maxSilentMs = AtomicLong()

        // watchdog: encoder output silent for > 3 s outside scheduled pause
        val watch = Thread({
            try {
                while (active.get()) {
                    Thread.sleep(200)
                    if (inPause.get()) continue
                    val now = SystemClock.elapsedRealtime()
                    val ref = maxOf(out.lastFrameMs, t0, pauseEndMs.get())
                    val silent = now - ref
                    if (silent > SILENCE_MS && !out.silentReported) {
                        out.silentReported = true
                        silentEpisodes.incrementAndGet()
                        AppLog.i("transcode_test: !!!!!! encoder output silent for ${silent / 1000.0} s")
                    }
                    if (silent > SILENCE_MS && silent > maxSilentMs.get()) maxSilentMs.set(silent)
                }
            } catch (_: InterruptedException) {
            }
        }, "transcode-test-watch").also { it.isDaemon = true; it.start() }

        // resetevery: resetDecoder() from another thread, like bridge on START after PAUSE
        val resetter = if (resetEveryMs > 0) Thread({
            try {
                while (active.get()) {
                    Thread.sleep(resetEveryMs)
                    if (!active.get()) break
                    t.resetDecoder()
                    resetGen.incrementAndGet()
                    AppLog.i("transcode_test: resetDecoder #${resets.incrementAndGet()}")
                }
            } catch (_: InterruptedException) {
            }
        }, "transcode-test-reset").also { it.isDaemon = true; it.start() } else null

        var seenGen = 0
        var inBurst = 0
        while (SystemClock.elapsedRealtime() - t0 < TOTAL_MS) {
            if (fed == PAUSE_AT_FRAME && pauseStartMs < 0 && !tuning.contains("nopause")) {
                pauseStartMs = SystemClock.elapsedRealtime()
                out.pauseStartFrames = out.frames.get()
                AppLog.i("transcode_test: input pause ${PAUSE_MS / 1000} s (output frames before pause ${out.pauseStartFrames})")
                inPause.set(true)
                Thread.sleep(PAUSE_MS)
                val pauseEnd = SystemClock.elapsedRealtime()
                pauseEndMs.set(pauseEnd)
                inPause.set(false)
                out.pauseEndFrames = out.frames.get()
                AppLog.i("transcode_test: pause ended: over ${(pauseEnd - pauseStartMs) / 1000.0} s encoder produced ${out.pauseEndFrames - out.pauseStartFrames} frames = %.1f fps".format(Locale.ROOT, (out.pauseEndFrames - out.pauseStartFrames) * 1000.0 / (pauseEnd - pauseStartMs)))
            }
            val gen = resetGen.get()
            if (gen != seenGen) {                       // reset occurred: skip P until next IDR from file
                seenGen = gen
                out.gotIdr = false
            }
            if (idx >= aus.size) idx = firstIdr          // end of file: loop from IDR
            val au = aus[idx++]
            if (out.gotIdr) {
                t.feedFrame(au.data, fed * 33_333L)
                fed++
            } else if (au.idr) {
                // first IDR after start/frame loss/reset: SPS/PPS from config if missing in frame (transcoder forgot them after reset)
                val types = AnnexB.nalTypes(au.data)
                val payload = if (AnnexB.startsWithSps(au.data) && 8 in types) au.data else AnnexB.glue(cfg, au.data)
                out.gotIdr = true                        // before feedFrame: it may itself call onNeedAaKeyFrame
                t.feedFrame(payload, fed * 33_333L)
                fed++
                t.requestSyncFrame()
            } else {
                skippedP++
                continue                                 // IDR in AA dump about once per minute: advance without delay, like bridge over socket
            }
            if (SystemClock.elapsedRealtime() - lastStats >= 5000) {
                AppLog.i("transcode_test: ${stats()}")
                lastStats = SystemClock.elapsedRealtime()
            }
            if (burst) {
                if (++inBurst >= BURST_FRAMES) {
                    inBurst = 0
                    Thread.sleep(BURST_PAUSE_MS)
                }
            } else {
                Thread.sleep(FRAME_MS)
            }
        }
        Thread.sleep(500)
        val totalMs = SystemClock.elapsedRealtime() - t0
        AppLog.i("transcode_test: ${stats()}")
        val frames = out.frames.get()
        AppLog.i(
            "transcode_test SUMMARY: AA input=$fed frames, encoder output=$frames frames (keyframes ${out.keys.get()}), %.1f fps over %.1f s, ".format(Locale.ROOT, frames * 1000.0 / totalMs, totalMs / 1000.0) +
                "decoded=${t.totalDecoded.get()}, first output NALs (SPS+PPS joined with first frame)=${out.firstNals}, errors=${out.errors}, encoder=${t.encoderName}"
        )
        active.set(false)
        watch.interrupt()
        resetter?.interrupt()
        try {
            watch.join(1000)
            resetter?.join(2000)
        } catch (_: InterruptedException) {
        }
        AppLog.i(
            "transcode_test SUMMARY2: input=$fed (P skipped before IDR $skippedP), output=$frames, transcoder drops=$dropSum, IDR requests (onNeedAaKeyFrame)=${out.needKeys.get()}, " +
                "max output frame gap=${out.maxGapMs} ms, silence episodes>${SILENCE_MS / 1000} s=${silentEpisodes.get()}" +
                (if (silentEpisodes.get() > 0) " (!!!!!! max ${maxSilentMs.get() / 1000.0} s)" else "") + ", resets=${resets.get()}"
        )
        t.stop()
        synchronized(dump) { dump.close() }
        AppLog.i("transcode_test: encoder output saved to ${File(dir, "enc-out.h264")}")
        Thread.sleep(THREAD_CHECK_DELAY_MS)
        val leaked = Thread.getAllStackTraces().keys
            .filter { it.isAlive && (it.name.startsWith("aa-trans-") || it.name.startsWith("aa-gl-relay")) }
            .map { it.name }
        if (leaked.isEmpty()) AppLog.i("transcode_test: aa-trans-*/aa-gl-relay threads ended")
        else AppLog.i("transcode_test: !!!!!! threads did not end: ${leaked.joinToString(", ")}")
        ph?.let { AppLog.i("transcode_test: placeholder rendered ${it.framesRendered} frames"); it.stop() }
    }
}
