package com.headswap.desk.embed

import android.os.IBinder
import android.graphics.SurfaceTexture
import android.view.Surface
import com.headswap.desk.CarLifeState
import com.headswap.desk.dex.DesktopModePolicy
import com.headswap.desk.dex.IDexUserService
import java.lang.reflect.Proxy
import java.util.concurrent.Executors
import org.junit.Assert.assertEquals
import org.junit.Test

class EmbeddedGuidanceTest {
    private val adapter = "com.headswap.navigator.experimental"

    @Test fun anAdapterScopeCoversOnlyItsOwnVisibleLivePane() {
        val owner = Any()
        val calls = Executors.newSingleThreadExecutor()
        val visibility = GuidancePaneVisibility()
        val prior = CarLifeState.running
        var releases = 0
        val binder = Proxy.newProxyInstance(IBinder::class.java.classLoader, arrayOf(IBinder::class.java)) { proxy, m, args ->
            when (m.name) {
                "isBinderAlive", "unlinkToDeath" -> true
                "linkToDeath" -> null
                "equals" -> proxy === args.single()
                else -> error(m.name)
            }
        } as IBinder
        val remote = Proxy.newProxyInstance(IDexUserService::class.java.classLoader, arrayOf(IDexUserService::class.java)) { _, m, _ ->
            when (m.name) {
                "asBinder" -> binder
                "createChildDisplay" -> 42
                "launchChildApp" -> null
                "closeChildDisplay" -> { releases++; null }
                else -> error(m.name)
            }
        } as IDexUserService
        val surface = object : Surface(SurfaceTexture(false)) { override fun isValid() = true }
        try {
            assertEquals(emptySet<Int>(), EmbeddedSessionRegistry.adapterGuidanceScope(adapter).keys) // no session
            CarLifeState.running = true
            EmbeddedSessionRegistry.activate(owner, remote, 32, calls, DesktopModePolicy.ANDROID_DESKTOP, 160, false)
            val handle = EmbeddedSessionRegistry.create(111, surface, binder, 32, 800, 480, 160,
                ownDesktop = true, guidanceVisibility = visibility)
            EmbeddedSessionRegistry.launch(111, handle, adapter, "$adapter.MainActivity")
            assertEquals(setOf(42), EmbeddedSessionRegistry.adapterGuidanceScope(adapter).keys)
            // Another package never gains the pane's scope.
            assertEquals(emptySet<Int>(), EmbeddedSessionRegistry.adapterGuidanceScope("other.app").keys)
            visibility.show(false)
            assertEquals(emptySet<Int>(), EmbeddedSessionRegistry.adapterGuidanceScope(adapter).keys)
            visibility.show(true)
            assertEquals(setOf(42), EmbeddedSessionRegistry.adapterGuidanceScope(adapter).keys)
            visibility.close()
            visibility.show(true) // late callback after the Activity was destroyed
            assertEquals(emptySet<Int>(), EmbeddedSessionRegistry.adapterGuidanceScope(adapter).keys)
            EmbeddedSessionRegistry.release(111, handle)
            EmbeddedSessionRegistry.release(111, handle)
            assertEquals(1, releases)
        } finally {
            EmbeddedSessionRegistry.deactivate(owner)
            CarLifeState.running = prior
            calls.shutdownNow()
        }
    }
}
