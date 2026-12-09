package com.headswap.desk.qa

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.SystemClock
import android.view.Surface
import com.headswap.desk.CarLifeSession
import com.headswap.desk.Ch
import com.headswap.desk.Msg
import com.headswap.desk.SessionConfig
import com.headswap.desk.Wire
import com.headswap.desk.aa.AaBridgeCore
import com.headswap.desk.aa.DesktopResolution
import com.headswap.desk.aa.DesktopSurfaceListener
import com.headswap.desk.aa.DesktopVideoSelection
import com.headswap.desk.aa.SurfaceVideoInput
import com.headswap.desk.link.CarTransport
import com.headswap.desk.link.TransportCaps
import com.headswap.desk.link.VideoWrite
import com.headswap.desk.virtualguest.GuestBitmapSurfaceWriter
import com.headswap.desk.virtualguest.GuestFramebufferPump
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/** Deliver guest frames through the production CarLife session to a disposable receiver. */
internal object GuestCarLifeReplay {
    private class Receiver : CarTransport {
        override val caps = TransportCaps.USB_AOA
        override val label = "guest frame replay receiver"
        override val rxBytes = 0L
        override val queuedVideoBytes = 0L
        override val queuedVideoFrames = 0
        override val drainBytesPerSec = 0.0
        private lateinit var receive: (Int, ByteArray) -> Unit
        private lateinit var written: (Int, ByteArray) -> Unit
        private val stream = ByteArrayOutputStream()
        private var count = 0

        override fun queueSize(chan: Int) = 0
        override fun close() = Unit
        override fun start(
            sink: (Int, ByteArray) -> Unit, onWritten: (Int, ByteArray) -> Unit, onClosed: (String) -> Unit
        ) {
            receive = sink
            written = onWritten
        }

        fun startVideo() = receive(Ch.CMD, Wire.cmdInner(Msg.VIDEO_ENCODER_START, null))

        override fun send(chan: Int, inner: ByteArray) {
            if (chan == Ch.VIDEO) {
                val packet = checkNotNull(Wire.parseData(inner))
                check(!packet.truncated && packet.declaredLen == packet.data.size)
                if (packet.type == Msg.VIDEO_DATA && packet.data.isNotEmpty()) synchronized(this) {
                    check(stream.size() + packet.data.size <= 8 * 1024 * 1024)
                    stream.write(packet.data)
                    count++
                }
            }
            written(chan, inner)
        }

        override fun sendVideoFragment(inner: ByteArray, frame: VideoWrite, last: Boolean) {
            if (frame.begin()) {
                send(Ch.VIDEO, inner)
                if (last) frame.written()
            }
        }

        @Synchronized fun packets() = count
        @Synchronized fun streamBytes() = stream.toByteArray()
    }

    fun record(output: File, produce: (Surface, () -> Int) -> Unit): Int {
        val receiver = Receiver()
        val core = AaBridgeCore(log = { _, _ -> })
        val selection = DesktopVideoSelection(DesktopResolution.CUSTOM, 0, 640, 480)
        core.videoMode = selection.initialGeometry()
        val encoder = LinkedBlockingQueue<Pair<Long, SurfaceVideoInput>>()
        core.enableDesktopSurface(object : DesktopSurfaceListener {
            override fun onSurfaceAvailable(generation: Long, input: SurfaceVideoInput) {
                encoder.add(generation to input)
            }
            override fun onSurfaceClosing(generation: Long) = Unit
        })
        val session = CarLifeSession(receiver, SessionConfig(desktopVideo = selection), core, onClosed = {})
        try {
            session.start()
            receiver.startVideo()
            val (generation, surface) = checkNotNull(encoder.poll(15, TimeUnit.SECONDS)) {
                "CarLife START did not create an encoder surface"
            }
            check(surface.width == 640 && surface.height == 480)
            check(core.desktopSurfaceReady(generation))
            produce(surface.surface, receiver::packets)
            check(receiver.packets() > 0) { "No video received on the CarLife channel" }
            output.writeBytes(receiver.streamBytes())
            return receiver.packets()
        } finally {
            session.close("guest replay completed")
            val stopped = CountDownLatch(1)
            core.stopDesktopSurface { stopped.countDown() }
            check(stopped.await(10, TimeUnit.SECONDS)) { "CarLife surface closure did not complete" }
        }
    }

    fun run(frames: List<Bitmap>, output: File): Int = record(output) { surface, packets ->
        var selected = 0
        val source = object : GuestFramebufferPump.Source {
            override fun size() = GuestFramebufferPump.Size(1280, 800)
            override fun copyFrame(target: Bitmap): Int {
                Canvas(target).drawBitmap(frames[selected], 0f, 0f, null)
                return selected + 1
            }
        }
        GuestFramebufferPump(source, GuestBitmapSurfaceWriter(surface)).use { pump ->
            for (index in frames.indices) {
                selected = index
                val before = packets()
                check(pump.pull(true) == GuestFramebufferPump.Result.PUBLISHED)
                val deadline = SystemClock.elapsedRealtime() + 8000
                while (packets() == before && SystemClock.elapsedRealtime() < deadline) {
                    check(pump.pull(true) == GuestFramebufferPump.Result.UNCHANGED)
                    SystemClock.sleep(200)
                }
                check(packets() > before) { "No CarLife video received for source $index" }
                SystemClock.sleep(650)
            }
        }
    }
}
