package com.headswap.desk.aa

import com.headswap.desk.R

/**
 * Music sample rate setting: Auto (48 kHz; 32 kHz for Hyundai CN7 head units) or a fixed rate for any head unit.
 * The bridge fixes the rate at MEDIA INIT, so changes apply at the next INIT (connection or new track).
 */
enum class MusicRate(val titleRes: Int, val hz: Int?) {
    AUTO(R.string.mrate_auto, null),
    HZ48(R.string.mrate_48, 48000),
    HZ44(R.string.mrate_44, 44100),
    HZ32(R.string.mrate_32, 32000),
    HZ24(R.string.mrate_24, 24000),
    HZ22(R.string.mrate_22, 22050);

    companion object {
        val DEFAULT = AUTO

        /** By name from preferences; unknown or empty values use the default. */
        fun parse(key: String?): MusicRate = values().firstOrNull { it.name == key } ?: DEFAULT
    }
}
