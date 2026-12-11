package com.headswap.desk.aa

import com.headswap.desk.R
import java.util.Locale

/** Source frame rectangle in fractions (u rightward, v upward: v=1 is the top row; important for asymmetric cropping). */
data class VideoCrop(val u0: Float, val v0: Float, val u1: Float, val v1: Float) {
    val isNone: Boolean get() = this == NONE

    companion object {
        val NONE = VideoCrop(0f, 0f, 1f, 1f)
    }
}

/**
 * Video geometry: single source of truth for AA (SDR), CarLife output (INIT_DONE, encoder), crop and touch.
 * Captured once per connection (AaBridgeCore.videoMode) and reused thereafter without rereading preferences.
 * Implemented by preset [VideoMode] and user-defined [CustomVideoMode].
 */
interface VideoGeometry {
    /** AA resolution in SDR (SDR string in AapMessages.serviceDiscoveryResponse). */
    val aaResolution: String
    val aaW: Int
    val aaH: Int
    /** margin_width / margin_height in VideoConfiguration SDR (totals, split equally between edges). */
    val marginW: Int
    val marginH: Int
    val density: Int
    /** Frame size sent to the head unit (INIT_DONE and encoder). */
    val outW: Int
    val outH: Int
    val bitrate: Int

    /** Short log label: enum name or custom 2240x976. */
    val label: String

    /** Transcoder crop: central region without margins (AA draws the interface only inside it). */
    val crop: VideoCrop
        get() = if (marginW == 0 && marginH == 0) VideoCrop.NONE
        else VideoCrop(marginW / 2f / aaW, marginH / 2f / aaH, 1f - marginW / 2f / aaW, 1f - marginH / 2f / aaH)

    /**
     * Transcoder crop for this AA margin layout. With SPS cropping (h529), margins move to right and bottom, and the interface
     * is in the upper-left corner; if transcoding is forced (Mobis, Pioneer), the central region
     * [crop] would cut off the top of the interface and leave a black margin at bottom (h521). GL v increases upward: top frame rows
     * correspond to v from marginH/aaH to 1 (h242test6 with v 0..0.667 cropped the lower region).
     */
    fun cropFor(marginsAtBottom: Boolean): VideoCrop =
        if (!marginsAtBottom || crop.isNone) crop else VideoCrop(0f, marginH.toFloat() / aaH, 1f - marginW.toFloat() / aaW, 1f)

    /** Transcoder crop: in passthrough, WIDE is available only through SPS cropping ([spsCropable]). */
    val needsTranscode: Boolean get() = !crop.isNone

    /**
     * Margins can be removed in passthrough by editing SPS (h529): interface region matches head unit frame 1:1 without scaling,
     * and half of each margin is a multiple of the 4:2:0 crop unit (2 px).
     */
    val spsCropable: Boolean
        get() = !crop.isNone && outW == aaW - marginW && outH == aaH - marginH && (marginW / 2) % 2 == 0 && (marginH / 2) % 2 == 0

    /**
     * Geometry actually applied for the transcoding setting: passthrough supports SPS cropping only (h529).
     * The fallback keeps the orientation: R720 for landscape and square, P720 for portrait.
     */
    fun effective(transcode: Boolean): VideoGeometry =
        if (!transcode && needsTranscode && !spsCropable) VideoMode.passthroughFallback(outW, outH) else this

    /** Output label for UI: 1280×720. */
    val outLabel: String get() = "${outW}×$outH"

    /**
     * Head unit touch coordinates (outW×outH frame) -> AA coordinates. Sole location of this mapping.
     * With margins, AA expects touch coordinates in the interface region (without margins), not the whole frame:
     * margin/2 offset caused a 120 px downward miss (Desay G6S, log 2026-10-10). Thus use no offset, only clamp to region.
     * If interface region is scaled into head unit frame (WIDE_976: 1920×836 -> 2240×976), scale coordinates proportionally.
     * Without margins, use 1:1 unchanged, without clamping.
     */
    fun mapTouch(x: Int, y: Int): Pair<Int, Int> {
        if (marginW == 0 && marginH == 0) return x to y
        val cw = aaW - marginW
        val ch = aaH - marginH
        val sx = if (cw == outW) x else (x.toLong() * cw / outW).toInt()
        val sy = if (ch == outH) y else (y.toLong() * ch / outH).toInt()
        return sx.coerceIn(0, cw - 1) to sy.coerceIn(0, ch - 1)
    }

    /** Density sent in SDR: manual setting or mode density (AaDensity.AUTO). Does not affect crop or touch. */
    fun densityFor(densityOverride: Int): Int = if (densityOverride == AaDensity.AUTO) density else densityOverride

    /** AA SDR options for this geometry; densityOverride is manual AA interface DPI (AaDensity.AUTO = mode density). */
    fun sdOptions(fullAudio: Boolean, densityOverride: Int = AaDensity.AUTO, carMake: String? = null, marginsAtBottom: Boolean = false) = AapSdOptions(
        resolution = aaResolution, density = densityFor(densityOverride), marginW = marginW, marginH = marginH, fullAudio = fullAudio,
        carMake = carMake, marginsAtBottom = marginsAtBottom,
    )

    /** Log string. */
    fun describe(densityOverride: Int = AaDensity.AUTO): String
}

/** Video resolution preset. */
enum class VideoMode(
    val titleRes: Int,
    val subRes: Int,
    override val aaResolution: String,
    override val marginW: Int,
    override val marginH: Int,
    override val density: Int,
    override val outW: Int,
    override val outH: Int,
    override val bitrate: Int,
) : VideoGeometry {
    R800(R.string.video_r800_title, R.string.video_r800_sub, "800x480", 0, 0, 120, 800, 480, 4_000_000),
    /** 1024×600 is common on Chinese head units (Pioneer RM56E8B, h277): crop center 1024×600 from 1280×720 AA frame, 1:1. */
    R1024(R.string.video_r1024_title, R.string.video_r1024_sub, "1280x720", 256, 120, 160, 1024, 600, 2_000_000),
    R720(R.string.video_r720_title, R.string.video_r720_sub, "1280x720", 0, 0, 160, 1280, 720, 4_000_000),
    R1080(R.string.video_r1080_title, R.string.video_r1080_sub, "1920x1080", 0, 0, 240, 1920, 1080, 8_000_000),
    WIDE(R.string.video_wide_title, R.string.video_wide_sub, "1280x720", 0, 240, 160, 1280, 480, 4_000_000),
    /** 1728×648 is native Desay SV G6S (Mazda) screen: crop center from 1920×1080 AA frame, with margins on both axes. */
    WIDE_MID(R.string.video_wide_mid_title, R.string.video_wide_mid_sub, "1920x1080", 192, 432, 160, 1728, 648, 5_000_000),
    WIDE_HD(R.string.video_wide_hd_title, R.string.video_wide_hd_sub, "1920x1080", 0, 360, 160, 1920, 720, 6_000_000),
    /** 1920×640 is Citroen C5 X screen (head unit requests 1920×640, h269): crop central 1920×640 region from 1920×1080 AA frame. */
    WIDE_640(R.string.video_wide_640_title, R.string.video_wide_640_sub, "1920x1080", 0, 440, 160, 1920, 640, 6_000_000),
    /** 1280×640 is Skoda Octavia A8 Pro screen (SKODA CNS3 requests 1280×640, h292): crop central 1280×640 region from 1280×720 AA frame, 1:1. */
    WIDE_2_1(R.string.video_wide_2_1_title, R.string.video_wide_2_1_sub, "1280x720", 0, 80, 160, 1280, 640, 4_000_000),
    /** 2240×976 is CarLife window on VW CNS3 (Tiguan L Pro, 2240×1260 screen with OEM bars): crop central 1920×836 region from 1920×1080 AA frame and scale ×1.167. */
    WIDE_976(R.string.video_wide_976_title, R.string.video_wide_976_sub, "1920x1080", 0, 244, 160, 2240, 976, 8_000_000),
    /**
     * 1920×836 matches the aspect ratio of VW BT 1420 window (2240×976), without scaling (h529, Pavel): crop
     * 1920×836 region 1:1 from 1920×1080 AA frame, suitable for SPS cropping; the head unit scales it to 2240×976. Not shown as
     * a separate UI entry: this is WIDE_976 in passthrough ([effective]).
     */
    WIDE_836(R.string.video_wide_836_title, R.string.video_wide_836_sub, "1920x1080", 0, 244, 160, 1920, 836, 6_000_000),
    /** DB-P05 portrait: AA 720×1280 frame (protocol code 6), 1:1 without margins; density of its landscape twin R720. */
    P720(R.string.video_p720_title, R.string.video_p720_sub, "720x1280", 0, 0, 160, 720, 1280, 4_000_000),
    /** DB-P05 portrait: AA 1080×1920 frame (protocol code 7), 1:1 without margins; density of its landscape twin R1080. */
    P1080(R.string.video_p1080_title, R.string.video_p1080_sub, "1080x1920", 0, 0, 240, 1080, 1920, 8_000_000);

    override val aaW: Int = aaResolution.substringBefore('x').toInt()
    override val aaH: Int = aaResolution.substringAfter('x').toInt()
    override val label: String get() = name

    /**
     * Mode actually applied for the transcoding setting. WIDE_976 scales the region
     * and cannot use SPS cropping: passthrough uses WIDE_836 instead; head unit scales it to 2240×976 (h529).
     */
    override fun effective(transcode: Boolean): VideoMode = when {
        transcode -> this
        this == WIDE_976 -> WIDE_836
        needsTranscode && !spsCropable -> passthroughFallback(outW, outH)
        else -> this
    }

    /**
     * Log string: video mode WIDE: AA 1280x720 margins 0x240 density 160, CarLife 1280x480, crop v 0.167..0.833.
     * With manual DPI: density 200 (manual, auto 160).
     */
    override fun describe(densityOverride: Int): String {
        fun f(v: Float) = String.format(Locale.US, "%.3f", v)
        val cropText = if (crop.isNone) "no crop" else buildString {
            append("crop")
            if (crop.u0 != 0f) append(" u ${f(crop.u0)}..${f(crop.u1)}")
            if (crop.v0 != 0f) append(" v ${f(crop.v0)}..${f(crop.v1)}")
        }
        val dens = if (densityOverride == AaDensity.AUTO) "$density" else "$densityOverride (manual, auto $density)"
        return "video mode $name: AA $aaResolution margins ${marginW}x$marginH density $dens, CarLife ${outW}x$outH, $cropText"
    }

    companion object {
        val DEFAULT = R720

        /** Passthrough substitute for a geometry that needs the transcoder: same orientation, no margins. */
        fun passthroughFallback(outW: Int, outH: Int): VideoMode = if (outW < outH) P720 else R720

        /** By name from preferences; unknown or empty uses default. */
        fun parse(key: String?): VideoMode = values().firstOrNull { it.name == key } ?: DEFAULT
    }
}

/** Reason why a size is rejected for [CustomVideoMode]. */
/** DB-P05: sizes are bounded by their long and short side; any orientation is valid. */
enum class CustomResError { LONG_RANGE, SHORT_RANGE, ODD }

/**
 * Custom resolution (developer section): outW×outH head unit frame constructed like WIDE modes:
 * AA base frame (landscape and square: 800x480, 1280x720 or 1920x1080; portrait: 720x1280 or 1080x1920) + margins + central
 * crop and scaling in transcoder. Use smallest base frame of the same orientation that contains entire output = margins, scale 1:1.
 * For a long side over the largest frame, fit aspect ratio into that frame and scale region to output frame (like WIDE_976).
 * Without transcoding, a size is kept only when SPS cropping can carry it (region 1:1 with cropable margins, as WIDE_HD);
 * otherwise passthrough uses R720, or P720 for portrait. All fields except outW/outH are derived,
 * so value equality (data class) covers all geometry.
 * Constructor does not check range (allowing old presets like 1024x600); use [from] for user input.
 */
data class CustomVideoMode(override val outW: Int, override val outH: Int) : VideoGeometry {
    private val plate: Pair<Int, Int> = plateFor(outW, outH)
    private val area: Pair<Int, Int> = areaFor(outW, outH, plate)

    override val aaW: Int get() = plate.first
    override val aaH: Int get() = plate.second
    override val aaResolution: String get() = "${aaW}x$aaH"
    override val marginW: Int get() = plate.first - area.first
    override val marginH: Int get() = plate.second - area.second
    override val density: Int get() = DENSITY
    override val label: String get() = "custom ${outW}x$outH"

    /** AA interface region size (base frame without margins), scaled into output frame. */
    val areaW: Int get() = area.first
    val areaH: Int get() = area.second

    /** Bitrate scales with frame area: 4 Mbps at 1280x720, bounded to 2..8 Mbps. */
    override val bitrate: Int
        get() = (BASE_BITRATE.toLong() * outW * outH / (1280L * 720L)).coerceIn(MIN_BITRATE.toLong(), MAX_BITRATE.toLong()).toInt()

    /** Region-to-frame scale: 1.0 = 1:1. */
    val scale: Double get() = maxOf(outW.toDouble() / areaW, outH.toDouble() / areaH)

    /** Always true for a custom size: [effective] keeps it in passthrough only through SPS cropping, otherwise R720 or P720. */
    override val needsTranscode: Boolean get() = true

    override fun describe(densityOverride: Int): String {
        val dens = densityFor(densityOverride)
        val mbps = bitrate / 1_000_000.0
        val rate = if (bitrate % 1_000_000 == 0) "${bitrate / 1_000_000}M" else String.format(Locale.US, "%.1fM", mbps)
        return "custom ${outW}x$outH ← AA $aaResolution margins ${marginW}x$marginH ×${String.format(Locale.US, "%.3f", scale)} dpi $dens $rate"
    }

    companion object {
        /** Shortest allowed side, longest allowed side and largest allowed short side, in any orientation. */
        const val MIN_SIDE = 640
        const val MAX_LONG = 2240
        const val MAX_SHORT = 1080
        const val DENSITY = 160
        const val BASE_BITRATE = 4_000_000
        const val MIN_BITRATE = 2_000_000
        const val MAX_BITRATE = 8_000_000
        private val PLATES = listOf(800 to 480, 1280 to 720, 1920 to 1080)
        /** AA portrait frames (protocol codes 6 and 7). */
        private val PORTRAIT_PLATES = listOf(720 to 1280, 1080 to 1920)

        /** Why size is invalid; null means valid. Landscape limits are unchanged: width 640–2240, height 640–1080. */
        fun check(w: Int, h: Int): CustomResError? = when {
            maxOf(w, h) !in MIN_SIDE..MAX_LONG -> CustomResError.LONG_RANGE
            minOf(w, h) !in MIN_SIDE..MAX_SHORT -> CustomResError.SHORT_RANGE
            w % 2 != 0 || h % 2 != 0 -> CustomResError.ODD
            else -> null
        }

        /** Valid size -> mode, otherwise null. */
        fun from(w: Int, h: Int): CustomVideoMode? = if (check(w, h) == null) CustomVideoMode(w, h) else null

        /** Final geometry from preferences: use custom size if enabled and valid, otherwise preset. Invalid saved values fall back to preset. */
        fun resolve(enabled: Boolean, w: Int, h: Int, preset: VideoMode): VideoGeometry =
            (if (enabled) from(w, h) else null) ?: preset

        private fun platesFor(w: Int, h: Int) = if (w < h) PORTRAIT_PLATES else PLATES

        private fun plateFor(w: Int, h: Int): Pair<Int, Int> = platesFor(w, h).let { plates ->
            plates.firstOrNull { w <= it.first && h <= it.second } ?: plates.last()
        }

        private fun even(v: Double): Int = (Math.round(v / 2.0) * 2).toInt()

        private fun areaFor(w: Int, h: Int, plate: Pair<Int, Int>): Pair<Int, Int> {
            if (w <= plate.first && h <= plate.second) return w to h
            // does not fit any base frame: fit aspect ratio into the largest frame of the same orientation
            val (pw, ph) = platesFor(w, h).last()
            return if (w.toDouble() / h >= pw.toDouble() / ph) pw to even(pw.toDouble() * h / w)
            else even(ph.toDouble() * w / h) to ph
        }
    }
}

/**
 * Manual AA interface DPI (density field in VideoConfiguration SDR). Absolute value, not percentage of auto:
 * AA layout depends on width in dp = aaW * 160 / density, i.e. absolute density.
 */
object AaDensity {
    /** Do not override: mode density. */
    const val AUTO = 0
    const val MIN = 100
    const val MAX = 280
    const val STEP = 20

    /** Allowed manual values: 100, 120 .. 280. */
    val VALUES: List<Int> = (MIN..MAX step STEP).toList()

    /** From preferences: outside allowed steps/range uses auto. */
    fun parse(v: Int): Int = if (v in VALUES) v else AUTO

    /**
     * UI minus/plus step. From auto, choose nearest allowed value strictly below/above mode density
     * (if auto exceeds maximum allowed value, plus does nothing and minus selects maximum).
     * At range edge, retain current value.
     */
    fun step(current: Int, auto: Int, up: Boolean): Int {
        val base = if (current == AUTO) auto else current
        return if (up) VALUES.firstOrNull { it > base } ?: current
        else VALUES.lastOrNull { it < base } ?: current
    }
}
