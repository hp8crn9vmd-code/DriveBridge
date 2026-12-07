package com.headswap.desk.aa

import com.headswap.desk.R

/**
 * Experimental Voice packet size setting (developer section): how the bridge splits speech PCM
 * (assistant response in VR, navigation guidance in TTS) before CarLife. Auto uses 1024 bytes on VW CNS2 Delphi (h425),
 * and Android Auto output on other head units (up to CarlifeAudio.MAX_CHUNK). Sizes are multiples of 2 (mono PCM16).
 * The bridge reads the value for each speech packet; changes apply immediately.
 */
enum class VoiceChunk(val titleRes: Int, val bytes: Int?) {
    AUTO(R.string.vchunk_auto, null),
    B2048(R.string.vchunk_2048, 2048),
    B1024(R.string.vchunk_1024, 1024),
    B512(R.string.vchunk_512, 512);

    companion object {
        val DEFAULT = AUTO

        /** By name from preferences; unknown or empty values use the default. */
        fun parse(key: String?): VoiceChunk = values().firstOrNull { it.name == key } ?: DEFAULT
    }
}
