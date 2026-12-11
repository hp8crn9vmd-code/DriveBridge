package com.headswap.desk

import com.headswap.desk.aa.AaDensity
import com.headswap.desk.aa.VideoGeometry

/** Screen state; service and session write it, activity reads it (one process). */
object CarLifeState {
    @Volatile var status: String = "not started"
    @Volatile var accessory: String = "-"
    @Volatile var protocol: String = "-"
    @Volatile var auth: String = "-"
    @Volatile var video: String = "-"
    @Volatile var touch: String = "-"

    /** Video mode of the current or last session (actual, accounting for passthrough); null means no session yet. */
    @Volatile var videoMode: VideoGeometry? = null

    /** DB-P05: desktop picture fit against the receiver's request in the current or last session; null without one. */
    @Volatile var displayFit: com.headswap.desk.aa.DisplayFit? = null

    /** Manual AA DPI for the same session (AaDensity.AUTO uses the mode density). */
    @Volatile var densityOverride: Int = AaDensity.AUTO
    @Volatile var running: Boolean = false

    /** Current session uses Wi-Fi (TCP), not cable; false means no session or USB. */
    @Volatile var wirelessSession: Boolean = false

    /** Wireless (beta, branch B): current progress for the screen; null means disabled. */
    @Volatile var wireless: String? = null

    /** Branch A Bluetooth probe: head unit data received over RFCOMM `carlife`; null means not run. */
    @Volatile var btProbe: String? = null

    /** Automatic wireless mode: selected car is nearby over Bluetooth (written by BridgeService). */
    @Volatile var carAuto: Boolean = false

    /** Car Wi-Fi network request: idle / requesting / available / unavailable (written by BridgeService). */
    @Volatile var carNet: String = "idle"

    fun resetSession() {
        protocol = "-"
        auth = "-"
        video = "-"
        touch = "-"
    }

    fun summary(): String =
        "status: $status\naccessory: $accessory\nprotocol: $protocol\nauth: $auth\nvideo: $video\ntouch: $touch" +
            (wireless?.let { "\nwireless: $it" } ?: "")
}
