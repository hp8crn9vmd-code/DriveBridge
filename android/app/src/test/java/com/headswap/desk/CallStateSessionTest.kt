package com.headswap.desk

import com.headswap.desk.aa.AaBridgeCore
import com.headswap.desk.aa.CallStateSource
import com.headswap.desk.dex.DesktopCallState
import com.headswap.desk.link.CarTransport
import com.headswap.desk.link.TransportCaps
import java.util.concurrent.CopyOnWriteArrayList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CallStateSessionTest {
    private class Peer : CarTransport {
        override val caps = TransportCaps.USB_AOA
        override val label = "test CarLife HU"
        override val rxBytes = 0L
        override val queuedVideoBytes = 0L
        override val queuedVideoFrames = 0
        override val drainBytesPerSec = 0.0
        override fun queueSize(chan: Int) = 0
        override fun close() {}
        override fun start(sink: (Int, ByteArray) -> Unit, onWritten: (Int, ByteArray) -> Unit, onClosed: (String) -> Unit) {}
        override fun sendVideoFragment(inner: ByteArray, frame: com.headswap.desk.link.VideoWrite, last: Boolean) {}
        override fun send(chan: Int, inner: ByteArray) {}
    }

    private class Calls : CallStateSource {
        var listener: ((Int) -> Unit)? = null
        var stopped = false
        override fun start(onState: (Int) -> Unit): Boolean { listener = onState; return true }
        override fun stop() { stopped = true }
    }

    private fun waitFor(condition: () -> Boolean) {
        val end = System.nanoTime() + 2_000_000_000L
        while (!condition()) {
            check(System.nanoTime() < end) { "timed out" }
            Thread.sleep(5)
        }
    }

    private fun run(report: Boolean): List<String> {
        val logs = CopyOnWriteArrayList<String>()
        val calls = Calls()
        val session = CarLifeSession(Peer(), SessionConfig(), AaBridgeCore(log = { l, _ -> logs.add(l) }), calls = calls,
            reportCallsToHu = report, onClosed = {})
        try {
            session.start()
            calls.listener!!(CallStateSource.RINGING)
            waitFor { DesktopCallState.state == CallStateSource.RINGING }
            calls.listener!!(CallStateSource.OFFHOOK)
            waitFor { DesktopCallState.state == CallStateSource.OFFHOOK }
        } finally { session.close("test finished") }
        assertEquals("a closed session leaves no call to control", CallStateSource.IDLE, DesktopCallState.state)
        assertTrue(calls.stopped)
        return logs.filter { it.startsWith("BRIDGE call") }
    }

    @Test fun callControlsAloneSeeTheCallWithoutReportingItToTheHeadUnit() {
        assertEquals(emptyList<String>(), run(report = false))
    }

    @Test fun reportingStillReachesTheBridgeWhenItsOptInIsOn() {
        assertTrue(run(report = true).isNotEmpty())
    }
}
