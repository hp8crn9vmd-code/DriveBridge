package com.headswap.desk.resource

import android.util.Log
import com.headswap.desk.desktop.AppProfiles
import java.util.concurrent.CopyOnWriteArrayList

/**
 * DB-P04 step 2: what DriveBridge releases under memory pressure. Master plan section 06: release
 * owned disposable resources first, then reduce nonessential work, and let Android manage
 * unrelated processes. Nothing here stops another app's process.
 *
 * Order:
 * - MODERATE or lower: nothing.
 * - LOW: owned caches that can be rebuilt on demand.
 * - CRITICAL: caches, then idle owned holders. An idle holder is one the user cannot see now.
 *   A holder whose app has the calls, navigation or media role is never released here.
 */
internal object PressureResponder {
    enum class Tier { CACHE, IDLE }

    interface Holder {
        val tier: Tier
        /** Role of the app the holder serves, or null when it serves none. */
        val role: AppProfiles.Role? get() = null
        /** True when the user cannot see what the holder keeps. Caches are always releasable. */
        fun idle(): Boolean = tier == Tier.CACHE
        fun release()
    }

    private val PROTECTED = setOf(AppProfiles.Role.CALLS, AppProfiles.Role.NAVIGATION, AppProfiles.Role.MEDIA)

    /** Pure: the holders to release at [level], caches first. */
    fun plan(level: MemoryPressure.Level, holders: List<Holder>): List<Holder> {
        val caches = holders.filter { it.tier == Tier.CACHE }
        return when (level) {
            MemoryPressure.Level.UNKNOWN, MemoryPressure.Level.NORMAL, MemoryPressure.Level.MODERATE -> emptyList()
            MemoryPressure.Level.LOW -> caches
            MemoryPressure.Level.CRITICAL -> caches + holders.filter {
                it.tier == Tier.IDLE && it.role !in PROTECTED && runCatching { it.idle() }.getOrDefault(false)
            }
        }
    }

    class Registry {
        private val holders = CopyOnWriteArrayList<Holder>()

        /** Returns the handle that removes [holder] again. */
        fun register(holder: Holder): AutoCloseable {
            holders += holder
            return AutoCloseable { holders.remove(holder) }
        }

        /** Releases what [plan] selects. A failing holder never stops the others. Returns the count. */
        fun respond(level: MemoryPressure.Level): Int {
            var released = 0
            for (holder in plan(level, holders.toList())) {
                try { holder.release(); released++ }
                catch (error: RuntimeException) { Log.w("DriveBridgeMemory", "Release failed: ${error.javaClass.simpleName}") }
            }
            return released
        }

        fun size(): Int = holders.size
    }

    val process = Registry()

    /** A cache that is rebuilt on its next use. */
    fun cache(release: () -> Unit): Holder = object : Holder {
        override val tier = Tier.CACHE
        override fun release() = release()
    }
}
