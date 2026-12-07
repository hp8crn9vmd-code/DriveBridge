package com.headswap.desk.aa

import com.headswap.desk.R

/**
 * Experimental Silence before guidance setting (developer section): how many milliseconds of zero samples the bridge
 * sends to CarLife immediately after TTS_INIT, allowing the head unit to open audio before speech starts. Auto uses 400 ms on VW
 * (20082120/20082122/20082134, h222), none on other head units. An explicit value applies to any head unit; None disables it.
 * The bridge reads the value for each TTS_INIT.
 */
enum class TtsPreroll(val titleRes: Int, val ms: Int?) {
    AUTO(R.string.tpreroll_auto, null),
    MS0(R.string.tpreroll_0, 0),
    MS100(R.string.tpreroll_100, 100),
    MS200(R.string.tpreroll_200, 200),
    MS400(R.string.tpreroll_400, 400);

    companion object {
        val DEFAULT = AUTO

        /** By name from preferences; unknown or empty values use the default. */
        fun parse(key: String?): TtsPreroll = values().firstOrNull { it.name == key } ?: DEFAULT
    }
}
