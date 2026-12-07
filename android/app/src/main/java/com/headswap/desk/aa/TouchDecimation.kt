package com.headswap.desk.aa

import com.headswap.desk.R

/**
 * Experimental Touch decimation setting (developer section): how many single-finger MOVE events
 * the bridge skips before sending to AA. ×2 sends every second event (see [TouchDecimator]). An explicit value applies
 * to any head unit; off by default. The bridge reads the value for each event.
 */
enum class TouchDecimation(val titleRes: Int, val every: Int) {
    OFF(R.string.tdec_off, 1),
    X2(R.string.tdec_x2, 2);

    companion object {
        val DEFAULT = OFF

        /** By name from preferences; unknown or empty values use the default. */
        fun parse(key: String?): TouchDecimation = values().firstOrNull { it.name == key } ?: DEFAULT
    }
}
