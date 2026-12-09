package com.headswap.desk.virtualguest

import android.graphics.Bitmap

/**
 * Owner-worker pull path for QGE-style frame sources. At most one reusable bitmap.
 * The native adapter must keep its VM handle alive until close has returned and
 * serialize VM start/stop with dimension queries and copy. No JNI ownership here.
 * Call pull only at the negotiated cadence; there is no queue or background timer.
 */
internal class GuestFramebufferPump(
    private val source: Source,
    private val writer: GuestBitmapSurfaceWriter
) : AutoCloseable {
    data class Size(val width: Int, val height: Int)
    interface Source {
        fun size(): Size
        /** Copy into the supplied bitmap. Zero means unavailable; other values identify a frame. */
        fun copyFrame(target: Bitmap): Int
    }
    enum class Result { PUBLISHED, UNCHANGED, UNAVAILABLE, RESIZED, PAUSED, CLOSED }
    private val owner = Thread.currentThread()
    private var bitmap: Bitmap? = null
    private var lastGeneration = 0
    private var closed = false
    private fun requireOwner() = check(Thread.currentThread() === owner)
    private fun reset() {
        bitmap?.recycle()
        bitmap = null
        lastGeneration = 0
    }

    fun pull(projectionAllowed: Boolean): Result {
        requireOwner()
        if (closed) return Result.CLOSED
        if (!projectionAllowed) {
            // Refresh the current frame on resume, even if the guest has not drawn.
            lastGeneration = 0
            return Result.PAUSED
        }
        val before = source.size()
        if (before.width <= 0 || before.height <= 0) {
            reset()
            return Result.UNAVAILABLE
        }
        require(before.width <= 4096 && before.height <= 4096 &&
            before.width.toLong() * before.height <= 8_388_608L) { "Guest framebuffer exceeds LAB allocation limit" }
        val existing = bitmap
        val frame = if (existing == null || existing.width != before.width || existing.height != before.height) {
            reset()
            Bitmap.createBitmap(before.width, before.height, Bitmap.Config.ARGB_8888).also { bitmap = it }
        } else existing
        val generation = source.copyFrame(frame)
        // Native width/height can change while a frame is being copied.
        if (source.size() != before) {
            reset()
            return Result.RESIZED
        }
        if (generation == 0) return Result.UNAVAILABLE
        if (generation == lastGeneration) return Result.UNCHANGED
        if (!writer.write(frame)) return Result.UNAVAILABLE
        lastGeneration = generation
        return Result.PUBLISHED
    }

    override fun close() {
        requireOwner()
        if (closed) return
        closed = true
        reset()
        writer.close()
    }
}
