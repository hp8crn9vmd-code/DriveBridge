package com.headswap.desk.link

/**
 * CarLife transport properties. USB values match those before the abstraction was introduced.
 * kind appears in the log as the legacy transport field and in the WL log.
 */
class TransportCaps(
    /** usb-aoa, tcp-debug (one stream with outer header), tcp6 (six Baidu sockets without outer header). */
    val kind: String,
    /** Stream with outer header [chan u32][len u32] (USB AOA, debug-TCP). */
    val outerHeader: Boolean,
    /** One socket and writer per channel. */
    val separateSockets: Boolean,
    /** Disconnection arrives as a system event (USB_ACCESSORY_DETACHED), not just EOF. */
    val nativeDetach: Boolean,
) {
    companion object {
        val USB_AOA = TransportCaps("usb-aoa", outerHeader = true, separateSockets = false, nativeDetach = true)
        val TCP_DEBUG = TransportCaps("tcp-debug", outerHeader = true, separateSockets = false, nativeDetach = false)
        val TCP6 = TransportCaps("tcp6", outerHeader = false, separateSockets = true, nativeDetach = false)
    }
}

/**
 * CarLife transport at the channel and inner-message level (inner = 8/12-byte inner header plus body).
 * Protocol (CarLifeSession) is independent of wire layout: one stream with outer header or one socket per channel.
 */
interface CarTransport {
    val caps: TransportCaps
    /** True only after the USB fd itself returned EOF or a terminal read/write error. */
    val usbEndpointLost: Boolean get() = false
    /** A physical USB endpoint or a wireless channel was lost; explicit Stop is excluded. */
    val outputEndpointLost: Boolean get() = usbEndpointLost

    /** For log and screen: accessory or head unit address description. */
    val label: String

    /**
     * Start reading and writing. Sink calls are serialized (one thread at a time), including onWritten.
     * onClosed runs at most once and only for transport-side disconnection, not after close().
     */
    fun start(
        sink: (chan: Int, inner: ByteArray) -> Unit,
        onWritten: (chan: Int, inner: ByteArray) -> Unit,
        onClosed: (reason: String) -> Unit,
    )

    /**
     * Baidu-style writing: eight-byte outer header in one write, entire inner in one write (h242, Mobis CCNC).
     * Required only for streams with an outer header; transports without one ignore it.
     */
    fun setWholeWrites(on: Boolean) {}

    /** Nonblocking enqueue of inner message on the channel. */
    fun send(chan: Int, inner: ByteArray)

    /** Desktop frame: decide freshness immediately before writing its first fragment. */
    fun sendVideoFragment(inner: ByteArray, frame: VideoWrite, last: Boolean)

    /** Audio data may expire while waiting; framing/control messages must never be dropped. */
    fun sendTimed(chan: Int, inner: ByteArray, maxAgeMs: Long) = send(chan, inner)
    val audioExpiredPackets: Long get() = 0L
    /** Timed PCM evicted to enforce the waiting queue byte/packet budget. */
    val audioOverflowPackets: Long get() = 0L

    /** Close everything and wake threads. Idempotent; does not invoke onClosed. */
    fun close()

    /** Bytes received from head unit (all channels). */
    val rxBytes: Long

    /** Queued messages for channel chan (stream uses one shared queue for all channels). */
    fun queueSize(chan: Int): Int

    /**
     * Discard unwritten inner messages on channel chan matching [pred]; return count discarded.
     * Does not affect video counters (audio excluded). By default discards nothing.
     */
    fun dropQueued(chan: Int, pred: (ByteArray) -> Boolean): Int = 0

    /** Pending video includes the frame currently blocked in the transport write. */
    val queuedVideoBytes: Long
    val queuedVideoFrames: Int
    /** Age of the video write currently in progress, or zero when no video is being written. */
    val videoWriteAgeMs: Long get() = 0L

    /** Video drain rate, bytes/s (0 = not yet measured). */
    val drainBytesPerSec: Double

    /** Last completed rate update and monotonic timestamp; null when not observed. */
    val videoDrainSample: com.headswap.desk.aa.DrainMeter.Sample? get() = null
}

/** Only PCM DATA packets are allowed to expire, independent of a caller's chosen channel. */
internal object AudioPacketDeadline {
    fun deadline(chan: Int, inner: ByteArray, nowMs: Long, maxAgeMs: Long): Long {
        if (maxAgeMs <= 0 || inner.size < 12) return Long.MAX_VALUE
        val expected = when (chan) {
            3 -> 0x00030006
            4 -> 0x00040003
            5 -> 0x00050003
            else -> return Long.MAX_VALUE
        }
        if (com.headswap.desk.Wire.u32(inner, 8) != expected) return Long.MAX_VALUE
        return if (nowMs > Long.MAX_VALUE - maxAgeMs) Long.MAX_VALUE else nowMs + maxAgeMs
    }
}
