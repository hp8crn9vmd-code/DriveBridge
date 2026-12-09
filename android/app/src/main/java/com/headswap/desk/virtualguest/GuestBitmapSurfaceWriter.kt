package com.headswap.desk.virtualguest

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.Surface

/**
 * CPU framebuffer compatibility path for a guest ARGB bitmap.
 * Writes only to a borrowed SurfaceTexture input (not directly to a codec Surface).
 * A single producer worker owns calls; close acknowledges that all writes have returned.
 * The caller retains ownership of both the bitmap and the Surface.
 * This is not a zero-copy or native VM backend.
 */
internal class GuestBitmapSurfaceWriter(private val surface: Surface) : AutoCloseable {
    private val owner = Thread.currentThread()
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private var closed = false

    private fun requireOwner() = check(Thread.currentThread() === owner) {
        "Guest surface writer requires its owning worker"
    }

    fun write(frame: Bitmap): Boolean {
        requireOwner()
        if (closed || !surface.isValid) return false
        require(!frame.isRecycled && frame.config == Bitmap.Config.ARGB_8888)
        require(frame.width in 1..4096 && frame.height in 1..4096)
        val canvas = surface.lockCanvas(null)
        try {
            val scale = minOf(canvas.width.toFloat() / frame.width, canvas.height.toFloat() / frame.height)
            val width = frame.width * scale
            val height = frame.height * scale
            val x = (canvas.width - width) / 2f
            val y = (canvas.height - height) / 2f
            canvas.drawColor(Color.BLACK)
            canvas.drawBitmap(frame, null, RectF(x, y, x + width, y + height), paint)
        } finally {
            surface.unlockCanvasAndPost(canvas)
        }
        return true
    }

    override fun close() {
        requireOwner()
        closed = true
        // Consumer owns the Surface: do not release or destroy it here.
    }
}
