package com.headswap.desk.aa

import android.content.Context
import com.headswap.desk.AppLog
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/**
 * Debug probe `--es cmd aa_probe`: real AA session (AapSession, as in bridge) to 127.0.0.1:5277 without CarLife or USB.
 * Count and discard video (session sends ack). After PROBE_MS close session cleanly (ByeBye, EOF, close):
 * server 5277 is single-use. Probe verifies loopback access with targetSdk 37 (Local Network Permission).
 * Do not run while bridge is active: server accepts only one connection.
 */
object AaProbe {
    private const val TAG = "AAPROBE"
    private const val PROBE_MS = 15_000L
    private const val CLOSE_WAIT_MS = 20_000L

    @Volatile private var running = false

    private class CountingSink : AaVideoSink {
        val configs = AtomicLong()
        val frames = AtomicLong()
        val bytes = AtomicLong()

        override fun onCodecConfig(annexB: ByteArray) {
            configs.incrementAndGet()
            bytes.addAndGet(annexB.size.toLong())
        }

        override fun onFrame(annexB: ByteArray, ptsUs: Long) {
            frames.incrementAndGet()
            bytes.addAndGet(annexB.size.toLong())
        }
    }

    fun run(ctx: Context) {
        val app = ctx.applicationContext
        synchronized(this) {
            if (running) {
                AppLog.i("$TAG already running, skipping")
                return
            }
            running = true
        }
        Thread({
            try {
                probe(app)
            } catch (e: Throwable) {
                AppLog.i("$TAG RESULT: probe failed ${e.javaClass.simpleName}: ${e.message}")
            } finally {
                running = false
            }
        }, "aa-probe").start()
    }

    private fun probe(ctx: Context) {
        val host = AapOptions().host
        val port = AapOptions().port
        AppLog.i("$TAG start: AA session probe to $host:$port (${PROBE_MS / 1000} s)")
        val loaded = try {
            AaCreds.load(ctx, AaPrefs(ctx).certSet)
        } catch (e: Throwable) {
            AppLog.i("$TAG RESULT: certificates failed to load ${e.javaClass.simpleName}: ${e.message}")
            return
        }
        val sink = CountingSink()
        val ended = CountDownLatch(1)
        // session thread writes; read after ended.await (latch provides happens-before)
        var endReason = "-"
        var endOk = false
        var discovery = false
        val channelOpens = AtomicLong()
        var connectLogged = false
        var connectError: String? = null

        val log: (String, Boolean) -> Unit = { line, ui ->
            AppLog.i(line, ui)
            when {
                line.startsWith("AA TCP \u043f\u043e\u0434\u043a\u043b\u044e\u0447\u0435\u043d\u043e") && !connectLogged -> {
                    connectLogged = true
                    AppLog.i("$TAG connect OK $host:$port")
                }
                line.startsWith("AA \u0441\u0435\u0440\u0432\u0435\u0440 ") && line.contains("\u043d\u0435\u0434\u043e\u0441\u0442\u0443\u043f\u0435\u043d") -> {
                    connectError = line
                    AppLog.i("$TAG connect FAIL: $line")
                }
                line.startsWith("AA \u043e\u0448\u0438\u0431\u043a\u0430 \u0441\u043e\u043a\u0435\u0442\u0430:") || line.startsWith("AA \u0441\u0431\u043e\u0439:") || line.startsWith("AA TLS \u043e\u0448\u0438\u0431\u043a\u0430:") -> {
                    if (!connectLogged) connectError = line
                    AppLog.i("$TAG ERROR: $line")
                }
                line.contains("RX CONTROL(0) SERVICE_DISCOVERY_REQUEST") && !discovery -> {
                    discovery = true
                    AppLog.i("$TAG service discovery: phone request received, SDR sent")
                }
                line.contains("RX ") && line.contains("CHANNEL_OPEN_REQUEST") -> {
                    AppLog.i("$TAG channel opened #${channelOpens.incrementAndGet()}: $line")
                }
            }
        }

        val session = AapSession(
            loaded.creds, sink,
            AapOptions(sdProvider = { VideoMode.DEFAULT.sdOptions(fullAudio = false) }),
            log,
            onEstablished = { AppLog.i("$TAG TLS + AuthComplete passed, session established") },
            onFirstVideo = { AppLog.i("$TAG first video frame received") },
            onEnd = { reason, ok ->
                endReason = reason
                endOk = ok
                ended.countDown()
            },
        )
        session.start()
        val endedEarly = ended.await(PROBE_MS, TimeUnit.MILLISECONDS)
        if (!endedEarly) {
            AppLog.i("$TAG ${PROBE_MS / 1000} s elapsed, closing session cleanly (ByeBye)")
            session.requestStop("probe completed")
            if (!ended.await(CLOSE_WAIT_MS, TimeUnit.MILLISECONDS)) AppLog.i("$TAG session did not close within ${CLOSE_WAIT_MS / 1000} s")
        }
        val s = session.stats
        val verdict = when {
            !session.connected -> "FAIL connect: ${connectError ?: endReason}"
            session.videoStarted && sink.frames.get() > 0 -> "OK, video flowing"
            session.videoStarted -> "partial: MEDIA_START received, no frames"
            session.established -> "partial: session established, video not started"
            else -> "partial: TCP connected, session not established ($endReason)"
        }
        AppLog.i(
            "$TAG RESULT: $verdict | connected=${session.connected} established=${session.established} discovery=$discovery " +
                "channelOpens=${channelOpens.get()} videoStarted=${session.videoStarted} " +
                "video config=${sink.configs.get()} frames=${sink.frames.get()} bytes=${sink.bytes.get()} " +
                "rx=${s.rxFrames} tx=${s.txFrames} | clean close=$endOk, reason: $endReason"
        )
    }
}
