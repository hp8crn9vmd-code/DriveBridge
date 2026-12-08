package com.headswap.desk.aa

import java.util.concurrent.CountDownLatch
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/** Lifecycle of the AA side of the bridge (implemented by AaConnector). */
interface AaLifecycle {
    fun start()

    /** Close AA cleanly (ByeBye, flush, EOF, close); invoke onDone from a separate thread once closed. */
    fun stop(onDone: () -> Unit)
}

/** A one-shot source may fail before its host receives the asynchronous failure callback. */
interface TerminalSource {
    val isTerminated: Boolean
}

/** Optional source capability. A true result accepts an asynchronous request, not a hardware ACK. */
interface DesktopPowerControl {
    fun setPhoneScreenOff(off: Boolean): Boolean
}

/** Navigation belongs only to a currently attached desktop session. */
interface DesktopNavigation {
    fun showDesktop(): Boolean
}

/** Recovery may cross a phone lock only for a backend that cannot fall back to its group. */
interface DesktopLockIsolation {
    val requiresIsolatedPhoneLock: Boolean
    /** Historical evidence from this connector's authenticated native display, not a preference. */
    val hadIsolatedDesktop: Boolean
}

/**
 * AA side of the bridge lives for the SERVICE lifetime, not one CarLife USB session. Physical USB loss (EIO)
 * closes the CarLife session, but the AA session stays warm for graceMs: if USB returns, the new
 * CarLife session reuses live AA (core.attach + START -> keyframe); otherwise, or if Stop is pressed,
 * AA closes cleanly. The single-use server 5277 must not receive a new connection while
 * the previous one is alive: one connector per host, and a new host waits for the previous host to close (previous).
 */
class BridgeHost(
    val core: AaBridgeCore,
    private val connector: AaLifecycle,
    private val scheduler: ScheduledExecutorService,
    private val log: (String, Boolean) -> Unit,
    private val graceMs: Long = GRACE_MS,
    private val previous: BridgeHost? = null,
    private val onTornDown: () -> Unit = {},
    private val previousStopTimeoutMs: Long = 15_000,
) {
    private var started = false
    private var tearingDown = false
    private var grace: ScheduledFuture<*>? = null
    private var graceOwner: Any? = null
    private val tornDownLatch = CountDownLatch(1)

    /** AA fully closed (ByeBye, EOF, close). */
    val isTornDown: Boolean get() = tornDownLatch.count == 0L

    /** Host closing or closed: attach new CarLife session to a new host. */
    @get:Synchronized
    val isDead: Boolean get() = tearingDown || (connector as? TerminalSource)?.isTerminated == true

    @get:Synchronized
    val isInGrace: Boolean get() = grace != null

    val canRecoverWhilePhoneLocked: Boolean get() = (connector as? DesktopLockIsolation)?.let {
        it.requiresIsolatedPhoneLock && it.hadIsolatedDesktop
    } == true

    fun awaitTornDown(timeoutMs: Long): Boolean = tornDownLatch.await(timeoutMs, TimeUnit.MILLISECONDS)

    /** Never create a source or apply a screen command to a retired / detached USB session. */
    @Synchronized
    fun setPhoneScreenOff(off: Boolean): Boolean {
        if (!started || isDead || grace != null) return false
        return (connector as? DesktopPowerControl)?.setPhoneScreenOff(off) ?: false
    }

    @Synchronized
    fun showDesktop(): Boolean {
        if (!started || isDead || grace != null) return false
        return (connector as? DesktopNavigation)?.showDesktop() ?: false
    }

    /** Claim a live source before constructing/attaching its next transport session. */
    @Synchronized
    fun reserveSession(): Boolean {
        if (isDead) return false
        grace?.let {
            it.cancel(false)
            grace = null
            graceOwner = null
            log("BRIDGE USB returned within grace period: reusing host reservation; source readiness not implied", true)
        }
        return true
    }

    /** New CarLife session: cancel grace; start AA for the first session. False means host already closing. */
    @Synchronized
    fun onUsbSessionStarted(): Boolean {
        if (!reserveSession()) return false
        if (!started) {
            started = true
            val prev = previous
            if (prev != null && !prev.isTornDown) {
                // single-use server 5277: new connection only after previous connection closes completely
                log("BRIDGE waiting for previous AA session to close fully before reconnecting", true)
                Thread({
                    val closed = prev.awaitTornDown(previousStopTimeoutMs)
                    synchronized(this) {
                        if (!tearingDown) {
                            if (closed && !isDead) connector.start()
                            else tearDown("previous source did not acknowledge closure; new startup canceled")
                        }
                    }
                }, "aa-host-start").start()
            } else {
                connector.start()
            }
        }
        return true
    }

    /** CarLife session closed. immediate (Stop button or bridge disabled) closes AA now; otherwise retain for graceMs. */
    @Synchronized
    fun onUsbSessionClosed(immediate: Boolean) {
        if (tearingDown) return
        if (immediate) {
            tearDown("stopped by user")
            return
        }
        grace?.cancel(false)
        val owner = Any()
        graceOwner = owner
        log("BRIDGE USB closed: keeping AA warm for ${graceMs} ms", true)
        AaState.status = "bridge: USB lost, AA alive for ${graceMs / 1000} s"
        grace = scheduler.schedule({ onGraceExpired(owner) }, graceMs, TimeUnit.MILLISECONDS)
    }

    private fun onGraceExpired(owner: Any) {
        synchronized(this) {
            // cancel(false) cannot recall a callback already dequeued by the scheduler.
            // That callback must not expire a later disconnect's grace period either.
            if (tearingDown || graceOwner !== owner) return
            grace = null
            graceOwner = null
            tearDown("USB did not return within ${graceMs} ms")
        }
    }

    /** Close AA now (Stop, service destroyed, mode changed). */
    @Synchronized
    fun shutdown(why: String) {
        if (tearingDown) return
        tearDown(why)
    }

    private fun tearDown(why: String) {
        tearingDown = true
        grace?.cancel(false)
        grace = null
        graceOwner = null
        log("BRIDGE closing AA ($why): ByeBye, flush, EOF, close", true)
        if (!started) {
            tornDownLatch.countDown()
            onTornDown()
            return
        }
        connector.stop {
            tornDownLatch.countDown()
            onTornDown()
        }
    }

    companion object {
        /** Duration to retain AA session after USB loss. */
        const val GRACE_MS = 8_000L
    }
}
