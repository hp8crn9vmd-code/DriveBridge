package com.headswap.desk.aa

/**
 * DB-P05: how the projected desktop fits the head unit's requested picture, stated explicitly.
 * Never a fullscreen claim when the picture differs from what the receiver asked for.
 *
 * The receiver's request is the only area evidence here; whether that request covers the whole
 * physical panel is a vehicle question this class does not answer.
 */
data class DisplayFit(
    val requestedWidth: Int,
    val requestedHeight: Int,
    val appliedWidth: Int,
    val appliedHeight: Int,
    val status: Status,
    val reason: Reason?,
) {
    enum class Status {
        /** The picture is exactly the size the receiver asked for. */
        NATIVE,
        /** The user chose a fixed size; it differs from the receiver's request (or none was made). */
        USER_SIZE,
        /** Auto could not use the receiver's request; the safe default was used instead. */
        FALLBACK,
    }

    /** Why a requested size was not used. Orientation is never a reason: portrait is supported (DB-P05). */
    enum class Reason { NOT_REPORTED, TOO_SMALL, TOO_LARGE, ODD_DIMENSION }

    val matchesRequest: Boolean get() = status == Status.NATIVE

    fun describe(): String {
        val requested = if (requestedWidth > 0 && requestedHeight > 0) "${requestedWidth}x$requestedHeight" else "none"
        return "requested $requested, applied ${appliedWidth}x$appliedHeight, fit ${status.name}" +
            (reason?.let { " (${it.name})" } ?: "")
    }

    companion object {
        /** Why [DesktopGeometryPolicy] rejects a requested size, or null when it accepts it. */
        fun rejection(width: Int, height: Int): Reason? = when {
            width <= 0 || height <= 0 -> Reason.NOT_REPORTED
            maxOf(width, height) > DesktopGeometryPolicy.MAX_LONG || minOf(width, height) > DesktopGeometryPolicy.MAX_SHORT -> Reason.TOO_LARGE
            maxOf(width, height) < DesktopGeometryPolicy.MIN_LONG || minOf(width, height) < DesktopGeometryPolicy.MIN_SHORT -> Reason.TOO_SMALL
            width % 2 != 0 || height % 2 != 0 -> Reason.ODD_DIMENSION
            else -> null
        }

        fun of(resolution: DesktopResolution, requestedWidth: Int, requestedHeight: Int, applied: VideoGeometry): DisplayFit {
            val exact = applied.outW == requestedWidth && applied.outH == requestedHeight
            val (status, reason) = when {
                exact -> Status.NATIVE to null
                resolution != DesktopResolution.AUTO -> Status.USER_SIZE to rejection(requestedWidth, requestedHeight)
                else -> Status.FALLBACK to (rejection(requestedWidth, requestedHeight) ?: Reason.NOT_REPORTED)
            }
            return DisplayFit(requestedWidth.coerceAtLeast(0), requestedHeight.coerceAtLeast(0),
                applied.outW, applied.outH, status, reason)
        }
    }
}
