package com.headswap.desk.aa

import com.headswap.desk.AnnexB

/** A producer may render directly into this surface; its lifetime belongs to the encoder. */
interface SurfaceVideoInput {
    val surface: android.view.Surface
    val width: Int get() = DesktopVideoGeometry.WIDTH
    val height: Int get() = DesktopVideoGeometry.HEIGHT
    val density: Int get() = DesktopVideoGeometry.density
}

/** All callbacks run in order on a worker, never under the bridge monitor. */
interface DesktopSurfaceListener {
    fun onSurfaceAvailable(generation: Long, input: SurfaceVideoInput)

    /** Release the matching virtual display before returning, before its consumer is destroyed. */
    fun onSurfaceClosing(generation: Long)
    fun onFirstFrame(generation: Long) {}
}

/** Transcoder output destination (implemented by bridge core). Calls originate on MediaCodec threads. */
interface TranscodeOutput {
    /** Encoder SPS+PPS (Annex-B, four-byte start codes). */
    fun onEncoderConfig(csd: ByteArray)

    /** Encoder frame (Annex-B). */
    fun onEncoderFrame(data: ByteArray, key: Boolean)

    fun onEncoderFrameAt(data: ByteArray, key: Boolean, presentationUs: Long) = onEncoderFrame(data, key)

    fun onTranscodeError(msg: String)

    /** Decoder needs a new AA IDR (frame lost). */
    fun onNeedAaKeyFrame()
}

/**
 * AA H.264 -> decoder (Surface) -> encoder input Surface -> H.264 for CarLife. Implemented with MediaCodec
 * (AaTranscoder); bridge core uses an interface so logic can be tested on the JVM.
 */
interface VideoTranscoder {
    /** Non-null only for an encoder accepting raw surface frames instead of compressed AA video. */
    val surfaceInput: SurfaceVideoInput? get() = null

    /**
     * AA CODEC_CONFIG (SPS+PPS). New SPS recreates the decoder at the next IDR.
     * Nonblocking, processed on the transcoder thread; "nofeedthread" in tuning selects the legacy synchronous path.
     */
    fun feedConfig(annexB: ByteArray)

    /**
     * AA frame (access unit). The first decoder frame must be an IDR.
     * Nonblocking, processed on the transcoder thread (full queue drops frames until IDR, onNeedAaKeyFrame);
     * "nofeedthread" in tuning selects the legacy synchronous path.
     */
    fun feedFrame(annexB: ByteArray, ptsUs: Long)

    /**
     * Reset decoder (new AA session): encoder stays alive. Nonblocking, runs on the transcoder thread
     * after accepted frames; "nofeedthread" in tuning selects the legacy synchronous path.
     */
    fun resetDecoder()

    fun requestSyncFrame()

    /** Start placeholder-to-AA zoom/dissolve at the next frame. No operation without GL. */
    fun startIntro(banner: android.graphics.Bitmap) {}

    /** Target output frame rate (0 = unlimited). */
    val targetFps: Int get() = 0

    /** Change target frame rate live without recreating the codec. */
    fun setTargetFps(fps: Int) {}

    /** Current encoder bitrate, bits/s (0 = unknown). */
    val currentBitrate: Int get() = 0

    /** Change encoder bitrate live (adapt to head unit drain rate), without recreating codec. Does not throw errors. */
    fun setBitrate(bps: Int) {}

    /** Statistics for the window since previous call (decoder-to-encoder delay, fps, repeats). */
    fun statsLine(): String

    fun stop()
}

/** Annex-B H.264 stream parsing (pure JVM logic): NALs and access units. */
object H264Stream {
    class AccessUnit(val data: ByteArray, val idr: Boolean)

    /** All NALs in the stream, each with a four-byte start code. */
    fun nalUnits(stream: ByteArray): List<ByteArray> {
        val d = AnnexB.normalize(stream)
        val starts = ArrayList<Int>()
        var i = 0
        while (i + 3 < d.size) {
            if (d[i].toInt() == 0 && d[i + 1].toInt() == 0 && d[i + 2].toInt() == 0 && d[i + 3].toInt() == 1) {
                starts.add(i)
                i += 4
            } else {
                i++
            }
        }
        val res = ArrayList<ByteArray>()
        for ((k, s) in starts.withIndex()) {
            val e = if (k + 1 < starts.size) starts[k + 1] else d.size
            res.add(d.copyOfRange(s, e))
        }
        return res
    }

    fun nalType(nal: ByteArray): Int = if (nal.size > 4) nal[4].toInt() and 0x1F else -1

    /** First SPS and PPS from configuration or stream. */
    fun spsPps(stream: ByteArray): Pair<ByteArray?, ByteArray?> {
        val nals = nalUnits(stream)
        return Pair(nals.firstOrNull { nalType(it) == 7 }, nals.firstOrNull { nalType(it) == 8 })
    }

    /**
     * Splits stream into access units: a new picture starts at a slice with first_mb_in_slice == 0
     * (high bit of the first byte after NAL header = 1), or SPS/PPS/SEI/AUD after slices.
     * Returns (first frame SPS+PPS, AU list).
     */
    fun split(stream: ByteArray): Pair<ByteArray?, List<AccessUnit>> {
        val nals = nalUnits(stream)
        val aus = ArrayList<AccessUnit>()
        var cur = ArrayList<ByteArray>()
        var curVcl = false
        var curIdr = false
        fun flush() {
            if (cur.isNotEmpty() && curVcl) {
                val size = cur.sumOf { it.size }
                val out = ByteArray(size)
                var p = 0
                for (n in cur) {
                    System.arraycopy(n, 0, out, p, n.size)
                    p += n.size
                }
                aus.add(AccessUnit(out, curIdr))
            }
            cur = ArrayList()
            curVcl = false
            curIdr = false
        }
        for (n in nals) {
            val t = nalType(n)
            when (t) {
                1, 5 -> {
                    val firstSlice = n.size > 5 && (n[5].toInt() and 0x80) != 0
                    if (curVcl && firstSlice) flush()
                    cur.add(n)
                    curVcl = true
                    if (t == 5) curIdr = true
                }
                6, 7, 8, 9 -> {
                    if (curVcl) flush()
                    cur.add(n)
                }
                else -> cur.add(n)
            }
        }
        flush()
        val cfgNals = nals.filter { nalType(it) == 7 || nalType(it) == 8 }
        val sps = cfgNals.firstOrNull { nalType(it) == 7 }
        val pps = cfgNals.firstOrNull { nalType(it) == 8 }
        val cfg = if (sps != null && pps != null) sps + pps else null
        return Pair(cfg, aus)
    }
}
