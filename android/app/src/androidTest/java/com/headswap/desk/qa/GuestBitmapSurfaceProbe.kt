package com.headswap.desk.qa

import android.app.Activity
import android.app.Instrumentation
import android.graphics.Bitmap
import android.graphics.Color
import android.media.ImageReader
import android.graphics.PixelFormat
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import com.headswap.desk.aa.AaTranscoder
import com.headswap.desk.aa.TranscodeOutput
import com.headswap.desk.virtualguest.GuestBitmapSurfaceWriter
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/** Actual Android Surface and production encoder test, with synthetic bitmap input only. */
internal object GuestBitmapSurfaceProbe {
    @JvmStatic fun run(test: Instrumentation) {
        val result = Bundle()
        try {
            check(Build.HARDWARE in listOf("ranchu", "goldfish") && Build.VERSION.SDK_INT == 37)
            val bitmap = Bitmap.createBitmap(320, 160, Bitmap.Config.ARGB_8888)
            try {
                bitmap.eraseColor(Color.RED)
                ImageReader.newInstance(320, 240, PixelFormat.RGBA_8888, 3).use { reader ->
                    GuestBitmapSurfaceWriter(reader.surface).use { writer ->
                        check(writer.write(bitmap))
                        val end = SystemClock.elapsedRealtime() + 5000
                        var verified = false
                        while (SystemClock.elapsedRealtime() < end && !verified) {
                            reader.acquireLatestImage()?.use { image ->
                                val p = image.planes[0]
                                fun rgb(x: Int, y: Int): Triple<Int, Int, Int> {
                                    val at = y * p.rowStride + x * p.pixelStride
                                    return Triple(p.buffer.get(at).toInt() and 255, p.buffer.get(at+1).toInt() and 255, p.buffer.get(at+2).toInt() and 255)
                                }
                                val center = rgb(160, 120)
                                val top = rgb(160, 10)
                                check(center.first > 240 && center.second < 15 && center.third < 15) { "Center bitmap pixels mismatch: $center" }
                                check(top.first < 15 && top.second < 15 && top.third < 15) { "Letterbox mismatch: $top" }
                                verified = true
                            }
                            if (!verified) SystemClock.sleep(20)
                        }
                        check(verified) { "No image buffer received" }
                        writer.close()
                        check(!writer.write(bitmap) && reader.surface.isValid)
                        result.putString("bitmapPixels", "PASS actual surface pixels and letterbox; closed writer rejects frames")
                    }
                }
                val output = LinkedBlockingQueue<Long>()
                val error = AtomicReference<String?>()
                val configs = java.util.concurrent.atomic.AtomicInteger()
                val stream = java.io.ByteArrayOutputStream()
                val streamLock = Any()
                fun append(bytes: ByteArray) = synchronized(streamLock) {
                    check(stream.size() + bytes.size <= 8 * 1024 * 1024) { "LAB stream limit exceeded" }
                    stream.write(bytes)
                }
                val target = object : TranscodeOutput {
                    override fun onEncoderConfig(csd: ByteArray) { if (csd.isNotEmpty()) { append(csd); configs.incrementAndGet() } }
                    override fun onEncoderFrame(data: ByteArray, key: Boolean) = Unit
                    override fun onEncoderFrameAt(data: ByteArray, key: Boolean, presentationUs: Long) {
                        if (data.isNotEmpty()) { append(data); output.offer(presentationUs) }
                    }
                    override fun onTranscodeError(msg: String) { error.set(msg) }
                    override fun onNeedAaKeyFrame() = Unit
                }
                val codec = AaTranscoder(640,480,5,500_000,target,tuning="repeat=10000000",
                    srcWidth=640,srcHeight=480,directSurface=true)
                try {
                    codec.start()
                    GuestBitmapSurfaceWriter(checkNotNull(codec.surfaceInput).surface).use { writer ->
                        check(writer.write(bitmap))
                        val first = checkNotNull(output.poll(8,TimeUnit.SECONDS)) { error.get() ?: "No encoded bitmap frame" }
                        bitmap.eraseColor(Color.GREEN)
                        check(writer.write(bitmap))
                        val end = SystemClock.elapsedRealtime()+8000
                        var later = false
                        while (SystemClock.elapsedRealtime()<end && !later) {
                            val next = output.poll(500,TimeUnit.MILLISECONDS)
                            later = next != null && next > first
                        }
                        check(later && configs.get()>0 && error.get()==null) { "Encoded stream verification failed: ${error.get()}" }
                        // Ensure the green frame has time to reach the encoder despite idle repeats.
                        repeat(6) { SystemClock.sleep(220); check(writer.write(bitmap)) }
                        SystemClock.sleep(400)
                        result.putString("bitmapToCodec","PASS bitmap Surface -> production OpenGL relay -> MediaCodec; content requires independent decode")
                    }
                } finally { codec.stop() }
                val encoded = synchronized(streamLock) { stream.toByteArray() }
                check(encoded.isNotEmpty())
                test.targetContext.openFileOutput("guest-bitmap-lab.h264", android.content.Context.MODE_PRIVATE).use { it.write(encoded) }
                result.putInt("encodedBytes",encoded.size)
            } finally { bitmap.recycle() }
            result.putString("outcome","GUEST_BITMAP_SURFACE_RUNTIME_VERIFIED")
        } catch (failure: Throwable) {
            result.putString("error",android.util.Log.getStackTraceString(failure))
        } finally {
            test.finish(if (result.containsKey("error")) Activity.RESULT_CANCELED else Activity.RESULT_OK,result)
        }
    }
}
