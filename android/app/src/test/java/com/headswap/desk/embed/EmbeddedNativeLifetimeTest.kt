package com.headswap.desk.embed

import android.graphics.SurfaceTexture
import android.os.IBinder
import android.view.Surface
import com.headswap.desk.dex.DesktopModePolicy
import com.headswap.desk.dex.IDexUserService
import java.lang.reflect.Proxy
import java.util.concurrent.Executors
import org.junit.Assert.*
import org.junit.Test

/** A dead intermediate producer must not authorize disposal while its native owner still lives. */
class EmbeddedNativeLifetimeTest {
    private class Life {
        var alive = true
        val binder = Proxy.newProxyInstance(IBinder::class.java.classLoader, arrayOf(IBinder::class.java)) { proxy, method, args ->
            when (method.name) {
                "isBinderAlive" -> alive
                "linkToDeath" -> null
                "unlinkToDeath" -> true
                "equals" -> proxy === args?.single()
                "hashCode" -> System.identityHashCode(proxy)
                else -> error(method.name)
            }
        } as IBinder
    }

    @Test fun helperDeathRetainsConsumerUntilNativeHostDeath() {
        val producer = Life()
        val native = Life()
        val consumer = Life()
        val owner = Any()
        val calls = Executors.newSingleThreadExecutor()
        val remote = object : IDexUserService.Default() {
            override fun asBinder() = producer.binder
            override fun createChildDisplay(surface: Surface, token: IBinder, width: Int, height: Int, density: Int) = 42
        }
        val surface = object : Surface(SurfaceTexture(false)) { override fun isValid() = true }
        try {
            EmbeddedSessionRegistry.activate(owner, remote, 9, calls, DesktopModePolicy.DRIVEDECK,
                128, false, nativeLifetime = native.binder)
            val handle = EmbeddedSessionRegistry.create(111, surface, consumer.binder, 9, 640, 480, 128)
            producer.alive = false
            assertThrows(IllegalStateException::class.java) { EmbeddedSessionRegistry.release(111, handle) }
            // The same retained lease is still owned by the original consumer, even after failure.
            assertThrows(SecurityException::class.java) { EmbeddedSessionRegistry.release(222, handle) }
            native.alive = false
            EmbeddedSessionRegistry.release(111, handle)
            EmbeddedSessionRegistry.release(111, handle) // Native-death acknowledgement remains idempotent.
        } finally {
            native.alive = false
            EmbeddedSessionRegistry.producerStopped(owner)
            calls.shutdownNow()
        }
    }

    @Test fun explicitNativeReleaseAckDoesNotRequireKillingReusableHost() {
        val producer = Life()
        val native = Life()
        val consumer = Life()
        val owner = Any()
        val calls = Executors.newSingleThreadExecutor()
        var releases = 0
        val remote = object : IDexUserService.Default() {
            override fun asBinder() = producer.binder
            override fun createChildDisplay(surface: Surface, token: IBinder, width: Int, height: Int, density: Int) = 42
            override fun closeChildDisplay(token: IBinder) { releases++ }
        }
        val surface = object : Surface(SurfaceTexture(false)) { override fun isValid() = true }
        try {
            EmbeddedSessionRegistry.activate(owner, remote, 9, calls, DesktopModePolicy.DRIVEDECK,
                128, false, nativeLifetime = native.binder)
            val handle = EmbeddedSessionRegistry.create(111, surface, consumer.binder, 9, 640, 480, 128)
            EmbeddedSessionRegistry.release(111, handle)
            assertEquals(1, releases)
            assertTrue(native.alive)
        } finally {
            EmbeddedSessionRegistry.producerStopped(owner)
            calls.shutdownNow()
        }
    }

    @Test fun ownedResourcesFollowCreateResizeAndRelease() {
        val producer = Life()
        val native = Life()
        val owner = Any()
        val calls = Executors.newSingleThreadExecutor()
        var next = 41
        val remote = object : IDexUserService.Default() {
            override fun asBinder() = producer.binder
            override fun createChildDisplay(surface: Surface, token: IBinder, width: Int, height: Int, density: Int) = ++next
            override fun createFullscreenChildDisplay(surface: Surface, token: IBinder, width: Int, height: Int, density: Int) = ++next
        }
        val surface = object : Surface(SurfaceTexture(false)) { override fun isValid() = true }
        try {
            EmbeddedSessionRegistry.activate(owner, remote, 9, calls, DesktopModePolicy.DRIVEDECK,
                128, false, nativeLifetime = native.binder)
            assertEquals(com.headswap.desk.resource.OwnedResources.NONE, EmbeddedSessionRegistry.ownedResources())
            val a = EmbeddedSessionRegistry.create(111, surface, Life().binder, 9, 640, 480, 128)
            // Full-screen windows belong to the host's own uid (android.os.Process.myUid() is 0 in JVM tests).
            val host = android.os.Process.myUid()
            val b = EmbeddedSessionRegistry.create(host, surface, Life().binder, 9, 800, 600, 128, fullscreen = true)
            assertEquals(com.headswap.desk.resource.OwnedResources(2, 1, 640L * 480 + 800L * 600),
                EmbeddedSessionRegistry.ownedResources())
            EmbeddedSessionRegistry.resize(111, a, 320, 240, 128)
            assertEquals(320L * 240 + 800L * 600, EmbeddedSessionRegistry.ownedResources().requestedPixels)
            EmbeddedSessionRegistry.release(host, b)
            assertEquals(com.headswap.desk.resource.OwnedResources(1, 0, 320L * 240), EmbeddedSessionRegistry.ownedResources())
            EmbeddedSessionRegistry.release(111, a)
            assertEquals(com.headswap.desk.resource.OwnedResources.NONE, EmbeddedSessionRegistry.ownedResources())
        } finally {
            EmbeddedSessionRegistry.producerStopped(owner)
            calls.shutdownNow()
        }
    }

    @Test fun teardownReturnsOwnedResourcesToZero() {
        val producer = Life()
        val native = Life()
        val owner = Any()
        val calls = Executors.newSingleThreadExecutor()
        var next = 60
        val remote = object : IDexUserService.Default() {
            override fun asBinder() = producer.binder
            override fun createChildDisplay(surface: Surface, token: IBinder, width: Int, height: Int, density: Int) = ++next
        }
        val surface = object : Surface(SurfaceTexture(false)) { override fun isValid() = true }
        try {
            EmbeddedSessionRegistry.activate(owner, remote, 9, calls, DesktopModePolicy.DRIVEDECK,
                128, false, nativeLifetime = native.binder)
            EmbeddedSessionRegistry.create(111, surface, Life().binder, 9, 640, 480, 128)
            EmbeddedSessionRegistry.create(111, surface, Life().binder, 9, 640, 480, 128)
            assertEquals(2, EmbeddedSessionRegistry.ownedResources().childDisplays)
            assertEquals(0, EmbeddedSessionRegistry.ownedResources().staleLeases)
            EmbeddedSessionRegistry.deactivate(owner)
            assertEquals(2, EmbeddedSessionRegistry.ownedResources().childDisplays) // Held until the producer confirms.
            native.alive = false
            EmbeddedSessionRegistry.producerStopped(owner)
            assertEquals(com.headswap.desk.resource.OwnedResources.NONE, EmbeddedSessionRegistry.ownedResources())
        } finally {
            native.alive = false
            EmbeddedSessionRegistry.producerStopped(owner)
            calls.shutdownNow()
        }
    }

    @Test fun leaseOfAnEndedProducerIsReportedStaleAndReclaimedByTheNextSession() {
        val oldProducer = Life(); val oldNative = Life()
        val newProducer = Life(); val newNative = Life()
        val oldOwner = Any(); val newOwner = Any()
        val calls = Executors.newSingleThreadExecutor()
        val old = object : IDexUserService.Default() {
            override fun asBinder() = oldProducer.binder
            override fun createChildDisplay(surface: Surface, token: IBinder, width: Int, height: Int, density: Int) = 70
        }
        val fresh = object : IDexUserService.Default() { override fun asBinder() = newProducer.binder }
        val surface = object : Surface(SurfaceTexture(false)) { override fun isValid() = true }
        try {
            EmbeddedSessionRegistry.activate(oldOwner, old, 9, calls, DesktopModePolicy.DRIVEDECK,
                128, false, nativeLifetime = oldNative.binder)
            EmbeddedSessionRegistry.create(111, surface, Life().binder, 9, 640, 480, 128)
            EmbeddedSessionRegistry.deactivate(oldOwner)
            // The native producer ended, but its owner never confirmed the stop: a teardown leak.
            oldNative.alive = false
            oldProducer.alive = false
            assertEquals(1, EmbeddedSessionRegistry.ownedResources().staleLeases)
            EmbeddedSessionRegistry.activate(newOwner, fresh, 9, calls, DesktopModePolicy.DRIVEDECK,
                128, false, nativeLifetime = newNative.binder)
            val deadline = System.nanoTime() + 5_000_000_000L
            while (EmbeddedSessionRegistry.ownedResources() != com.headswap.desk.resource.OwnedResources.NONE &&
                System.nanoTime() < deadline) Thread.sleep(10)
            assertEquals(com.headswap.desk.resource.OwnedResources.NONE, EmbeddedSessionRegistry.ownedResources())
        } finally {
            EmbeddedSessionRegistry.deactivate(newOwner)
            newNative.alive = false
            EmbeddedSessionRegistry.producerStopped(newOwner)
            EmbeddedSessionRegistry.producerStopped(oldOwner)
            calls.shutdownNow()
        }
    }
}
