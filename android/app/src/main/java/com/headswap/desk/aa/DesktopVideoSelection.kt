package com.headswap.desk.aa

import kotlin.math.roundToInt

/**
 * Limits apply only to a parent desktop; child map buffers have their own larger budget.
 * DB-P05: orientation-agnostic. Landscape, portrait and square sizes are bounded by their long and
 * short sides, so a portrait head unit gets its own size instead of a landscape fallback.
 */
object DesktopGeometryPolicy {
    const val MIN_LONG = 640
    const val MAX_LONG = 1920
    const val MIN_SHORT = 480
    const val MAX_SHORT = 1080
    const val MIN_DENSITY = 96
    const val MAX_DENSITY = 640
    fun accepts(width: Int, height: Int): Boolean =
        maxOf(width, height) in MIN_LONG..MAX_LONG && minOf(width, height) in MIN_SHORT..MAX_SHORT &&
            width % 2 == 0 && height % 2 == 0
    fun requireDimensions(width: Int, height: Int) {
        require(accepts(width, height)) {
            "A size with a long side of ${MIN_LONG}–${MAX_LONG} and a short side of ${MIN_SHORT}–${MAX_SHORT}, " +
                "with even dimensions, is required"
        }
    }
    fun requireDensity(density: Int) {
        require(density in MIN_DENSITY..MAX_DENSITY) { "Desktop density must be between $MIN_DENSITY and $MAX_DENSITY DPI" }
    }
    // Retain the previous automatic scale for existing 480p/720p/900p profiles: [shortSide] is the height in landscape.
    fun density(shortSide: Int): Int = (160.0 * shortSide / 900).roundToInt().coerceIn(120, MAX_DENSITY)
    /** Automatic scale from the short side, so a portrait desktop has the same dp width as its landscape twin's height. */
    fun density(width: Int, height: Int): Int = density(minOf(width, height))
}

enum class DesktopResolution(val title: String, val width: Int, val height: Int) {
    AUTO("Auto — as requested by the head unit", 1280, 720),
    R1024_768("1024 × 768", 1024, 768),
    R1280_720("1280 × 720", 1280, 720),
    R1600_900("1600 × 900", 1600, 900),
    R720_1280("720 × 1280 — portrait", 720, 1280),
    CUSTOM("Custom resolution", 1280, 720);
    companion object {
        val DEFAULT = R1280_720
        fun restore(value: String?): DesktopResolution = entries.firstOrNull { it.name == value } ?: DEFAULT
    }
}

/** Raw Surface, encoded pixels and touch space have identical dimensions. */
data class NativeDesktopGeometry(override val outW: Int, override val outH: Int) : VideoGeometry {
    init { DesktopGeometryPolicy.requireDimensions(outW, outH) }
    override val aaW = outW
    override val aaH = outH
    override val aaResolution = "${outW}x$outH"
    override val marginW = 0
    override val marginH = 0
    override val density = DesktopGeometryPolicy.density(outW, outH)
    override val bitrate = DesktopVideoQuality.BITRATE_CEILING_BPS
    override val label = "Desktop ${outW}x$outH"
    override fun describe(densityOverride: Int): String =
        "Desktop: Surface ${outW}x$outH -> CarLife ${outW}x$outH, dpi ${densityFor(densityOverride)}, without cropping or scaling"
}

/** Immutable preference snapshot; first INIT (or START fallback) locks one transport session. */
class DesktopVideoSelection(val resolution: DesktopResolution, val densityOverride: Int,
    val customWidth: Int = DesktopResolution.DEFAULT.width, val customHeight: Int = DesktopResolution.DEFAULT.height) {
    init {
        if (densityOverride != 0) DesktopGeometryPolicy.requireDensity(densityOverride)
        if (resolution == DesktopResolution.CUSTOM) DesktopGeometryPolicy.requireDimensions(customWidth, customHeight)
    }
    private var selected: NativeDesktopGeometry? = null
    /** DB-P05: fit of the locked geometry against the receiver's first request; null before [resolve]. */
    @get:Synchronized var fit: DisplayFit? = null
        private set
    fun initialGeometry() = if (resolution == DesktopResolution.CUSTOM) NativeDesktopGeometry(customWidth, customHeight)
        else NativeDesktopGeometry(resolution.width, resolution.height)
    @Synchronized fun resolve(width: Int = 0, height: Int = 0): NativeDesktopGeometry = selected ?: run {
        val result = if (resolution == DesktopResolution.AUTO && DesktopGeometryPolicy.accepts(width, height))
            NativeDesktopGeometry(width, height) else initialGeometry()
        selected = result
        fit = DisplayFit.of(resolution, width, height, result)
        result
    }
    // The legacy ADB path uses the AA R720 geometry, whose AA preset density is not our desktop AUTO scale.
    fun densityFor(mode: VideoGeometry): Int = if (densityOverride == 0) DesktopGeometryPolicy.density(mode.outW, mode.outH) else densityOverride
}
