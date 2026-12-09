package com.headswap.desk.qa

import android.app.Activity
import android.app.Instrumentation
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import com.headswap.desk.aa.AaTranscoder
import com.headswap.desk.aa.TranscodeOutput
import com.headswap.desk.virtualguest.GuestBitmapSurfaceWriter
import java.io.File
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicReference
import java.util.concurrent.atomic.AtomicInteger

/** Replay pinned native QGE captures through the actual production encoder; not live VM IPC. */
internal object GuestQgeReplayProbe {
    @JvmStatic fun run(test: Instrumentation) {
        val result = Bundle()
        try {
            check(Build.HARDWARE in listOf("ranchu", "goldfish") && Build.VERSION.SDK_INT == 37)
            val input = File(test.targetContext.filesDir, "qge-replay")
            val frames = (0..2).map { index ->
                val file = File(input, "input-$index.png")
                check(file.isFile && file.length() in 1..20_000_000)
                checkNotNull(BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply {
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                })).also { check(it.width == 1280 && it.height == 800 && it.config == Bitmap.Config.ARGB_8888) }
            }
            val stream = ByteArrayOutputStream()
            val lock = Any()
            val errors = AtomicReference<String?>()
            val count = AtomicInteger()
            val configs = AtomicInteger()
            fun append(bytes: ByteArray) = synchronized(lock) {
                check(stream.size() + bytes.size <= 8 * 1024 * 1024)
                stream.write(bytes)
            }
            val output = object : TranscodeOutput {
                override fun onEncoderConfig(csd: ByteArray) { if (csd.isNotEmpty()) { append(csd); configs.incrementAndGet() } }
                override fun onEncoderFrame(data: ByteArray, key: Boolean) = Unit
                override fun onEncoderFrameAt(data: ByteArray, key: Boolean, presentationUs: Long) {
                    if (data.isNotEmpty()) { append(data); count.incrementAndGet() }
                }
                override fun onTranscodeError(msg: String) { errors.set(msg) }
                override fun onNeedAaKeyFrame() = Unit
            }
            val codec = AaTranscoder(640,480,5,1_500_000,output,tuning="repeat=10000000",
                srcWidth=640,srcHeight=480,directSurface=true)
            try {
                codec.start()
                GuestBitmapSurfaceWriter(checkNotNull(codec.surfaceInput).surface).use { writer ->
                    frames.forEachIndexed { i, bitmap ->
                        val before = count.get()
                        repeat(10) {
                            check(errors.get()==null) { errors.get() ?: "codec error" }
                            check(writer.write(bitmap))
                            SystemClock.sleep(240)
                        }
                        check(count.get() > before) { "No encoded output during source $i" }
                    }
                    SystemClock.sleep(600)
                }
            } finally {
                codec.stop()
                frames.forEach { it.recycle() }
            }
            check(configs.get() > 0 && count.get() >= 3 && errors.get()==null)
            val bytes = synchronized(lock) { stream.toByteArray() }
            File(test.targetContext.filesDir,"qge-replay.h264").writeBytes(bytes)
            result.putInt("encodedFrames",count.get())
            result.putInt("encodedBytes",bytes.size)
            result.putString("outcome","QGE_REPLAY_ENCODED_REQUIRES_INDEPENDENT_DECODE")
        } catch (failure: Throwable) {
            result.putString("error",android.util.Log.getStackTraceString(failure))
        } finally {
            test.finish(if (result.containsKey("error")) Activity.RESULT_CANCELED else Activity.RESULT_OK,result)
        }
    }
}
