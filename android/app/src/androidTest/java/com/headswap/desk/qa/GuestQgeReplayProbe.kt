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
import com.headswap.desk.virtualguest.GuestFramebufferPump
import android.graphics.Canvas
import java.io.File
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicReference
import java.util.concurrent.atomic.AtomicInteger

/** Replay pinned native QGE captures through the actual production encoder; not live VM IPC. */
internal object GuestQgeReplayProbe {
    @JvmStatic fun run(test: Instrumentation) {
        val result = Bundle()
        val frames = mutableListOf<Bitmap>()
        try {
            check(Build.HARDWARE in listOf("ranchu", "goldfish") && Build.VERSION.SDK_INT == 37)
            result.putString("binderParcel", GuestQgeParcelChecks.run())
            val input = File(test.targetContext.filesDir, "qge-replay")
            for (index in 0..2) {
                val file = File(input, "input-$index.png")
                check(file.isFile && file.length() in 1..20_000_000)
                val frame = checkNotNull(BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply {
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }))
                frames.add(frame)
                check(frame.width == 1280 && frame.height == 800 && frame.config == Bitmap.Config.ARGB_8888)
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
                    var selected = 0
                    var reads = 0
                    var available = false
                    var resizeDuringCopy = false
                    var reportedSize = GuestFramebufferPump.Size(1280,800)
                    val source = object : GuestFramebufferPump.Source {
                        override fun size() = reportedSize
                        override fun copyFrame(target: Bitmap): Int {
                            reads++
                            if (!available) return 0
                            Canvas(target).drawBitmap(frames[selected],0f,0f,null)
                            if (resizeDuringCopy) reportedSize = GuestFramebufferPump.Size(1280,799)
                            return selected + 1
                        }
                    }
                    GuestFramebufferPump(source,writer).use { pump ->
                        check(pump.pull(false)==GuestFramebufferPump.Result.PAUSED && reads==0)
                        check(pump.pull(true)==GuestFramebufferPump.Result.UNAVAILABLE)
                        available = true
                        resizeDuringCopy = true
                        check(pump.pull(true)==GuestFramebufferPump.Result.RESIZED)
                        resizeDuringCopy = false
                        reportedSize = GuestFramebufferPump.Size(1280,800)
                        frames.forEachIndexed { i, _ ->
                            selected = i
                            val before = count.get()
                            check(pump.pull(true)==GuestFramebufferPump.Result.PUBLISHED)
                            repeat(9) {
                                check(errors.get()==null) { errors.get() ?: "codec error" }
                                check(pump.pull(true)==GuestFramebufferPump.Result.UNCHANGED)
                                SystemClock.sleep(240)
                            }
                            check(count.get() > before) { "No encoded output during source $i" }
                        }
                        val readsBeforePause = reads
                        check(pump.pull(false)==GuestFramebufferPump.Result.PAUSED && reads==readsBeforePause)
                        check(pump.pull(true)==GuestFramebufferPump.Result.PUBLISHED)
                        SystemClock.sleep(600)
                        pump.close()
                        check(pump.pull(true)==GuestFramebufferPump.Result.CLOSED)
                        result.putString("framePump","PASS unavailable, resize race, duplicate suppression, pause, resume, close")
                        result.putInt("sourceCopies",reads)
                    }
                }
            } finally {
                codec.stop()
            }
            check(configs.get() > 0 && count.get() >= 3 && errors.get()==null)
            val bytes = synchronized(lock) { stream.toByteArray() }
            File(test.targetContext.filesDir,"qge-replay.h264").writeBytes(bytes)
            result.putInt("encodedFrames",count.get())
            result.putInt("encodedBytes",bytes.size)
            val packets = GuestCarLifeReplay.run(frames, File(test.targetContext.filesDir, "qge-carlife.h264"))
            result.putInt("carLifeVideoPackets", packets)
            result.putString("outcome","QGE_REPLAY_ENCODED_REQUIRES_INDEPENDENT_DECODE")
        } catch (failure: Throwable) {
            result.putString("error",android.util.Log.getStackTraceString(failure))
        } finally {
            frames.forEach { it.recycle() }
            test.finish(if (result.containsKey("error")) Activity.RESULT_CANCELED else Activity.RESULT_OK,result)
        }
    }
}
