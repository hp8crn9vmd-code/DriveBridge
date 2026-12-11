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

    /** Projection route (Android Auto / CarPlay) is waiting for the head unit Wi-Fi to come up. */
    @Volatile var waitingForProjectionWifi: Boolean = false

    /** Projection route is waiting for the head unit to send its USB protocol version. */
    @Volatile var waitingForUsbVersion: Boolean = false

    /** Projection route is waiting for the head unit to open the video receiver. */
    @Volatile var waitingForVideoReceiver: Boolean = false

    /** Set the screen status line. A function so projection endpoints share one entry point. */
    fun setStatus(message: String) {
        status = message
    }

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
