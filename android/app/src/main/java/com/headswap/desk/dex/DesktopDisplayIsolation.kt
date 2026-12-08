package com.headswap.desk.dex

import android.content.Context
import android.hardware.display.DisplayManager
import android.os.PowerManager
import android.view.Display
import com.headswap.desk.AppLog

/** These are Display flags, not the similarly named VirtualDisplay flags. */
internal object DesktopDisplayIsolation {
    const val OWN_GROUP = 1 shl 8
    const val ALWAYS_UNLOCKED = 1 shl 9

    fun independent(flags: Int, group: Int?): Boolean = flags and ALWAYS_UNLOCKED != 0 &&
        (group?.let { it > 0 } ?: (flags and OWN_GROUP != 0))

    data class GroupRead(val id: Int?, val source: String)

    // The older Display.getDisplayInfo path is restricted on newer target SDKs.
    // A secondary framework read is allowed only when the original read is unavailable,
    // never to override an observed mismatch (including group 0).
    internal fun selectGroup(primary: GroupRead, alternate: () -> GroupRead): GroupRead {
        if (primary.id != null) return primary
        val second = alternate()
        return GroupRead(second.id, "primary=${primary.source}; alternate=${second.source}")
    }

    private fun globalDisplayField(display: Display, field: String): Result<Int> = runCatching {
        val id = display.displayId
        check(id > 0 && display.isValid) { "Display is not live" }
        val global = Class.forName("android.hardware.display.DisplayManagerGlobal")
        val manager = global.getMethod("getInstance").invoke(null)
        val info = checkNotNull(global.getMethod("getDisplayInfo", Int::class.javaPrimitiveType)
            .invoke(manager, id))
        check(info.javaClass.getField("displayId").getInt(info) == id) { "Display identity mismatch" }
        val value = info.javaClass.getField(field).getInt(info)
        check(display.isValid) { "Display ended during read" }
        value
    }

    private fun groupResult(read: Result<Int?>, source: String): GroupRead =
        GroupRead(read.getOrNull(), if (read.getOrNull() != null) source
            else "$source:${read.exceptionOrNull()?.javaClass?.simpleName ?: "unavailable"}")

    // Keep diagnostics at the exact failing stage without treating a failed read as proof.
    internal class GroupReadTrace(private val source: String) {
        private var stage = "start"
        fun <T> step(name: String, action: () -> T): T {
            stage = name
            return action()
        }
        fun read(action: GroupReadTrace.() -> Int?): GroupRead {
            val result = runCatching { action() }
            val group = result.getOrNull()
            return GroupRead(group, if (group != null) source
                else "$source:$stage:${result.exceptionOrNull()?.javaClass?.simpleName ?: "unavailable"}")
        }
    }

    fun readGroup(display: Display): GroupRead {
        val primary = GroupReadTrace("DisplayInfo.displayGroupId").read {
            val type = step("class") { Class.forName("android.view.DisplayInfo") }
            val info = step("constructor") { type.getConstructor().newInstance() }
            val method = step("method") { Display::class.java.getMethod("getDisplayInfo", type) }
            val valid = step("invoke") { method.invoke(display, info) }
            if (valid == false) null else {
                val field = step("field") { type.getField("displayGroupId") }
                step("value") { field.getInt(info) }
            }
        }
        return selectGroup(primary) {
            GroupReadTrace("DisplayManagerGlobal.displayGroupId").read {
                val id = step("liveness") {
                    display.displayId.also { check(it > 0 && display.isValid) { "Display is not live" } }
                }
                val global = step("class") { Class.forName("android.hardware.display.DisplayManagerGlobal") }
                val manager = step("instance") { global.getMethod("getInstance").invoke(null) }
                val method = step("method") { global.getMethod("getDisplayInfo", Int::class.javaPrimitiveType) }
                val info = step("invoke") { checkNotNull(method.invoke(manager, id)) }
                step("identity") { check(info.javaClass.getField("displayId").getInt(info) == id) }
                val field = step("groupField") { info.javaClass.getField("displayGroupId") }
                val value = step("groupValue") { field.getInt(info) }
                step("finalLiveness") { check(display.isValid) }
                value
            }
        }
    }

    fun groupId(display: Display): Int? = readGroup(display).id

    data class OwnerRead(val uid: Int?, val source: String)

    /** Use framework data only. A blocked reflection path is not a foreign UID. */
    fun readOwner(display: Display): OwnerRead {
        val direct = runCatching {
            Display::class.java.getMethod("getOwnerUid").invoke(display) as Int
        }
        direct.getOrNull()?.let { if (it >= 0) return OwnerRead(it, "Display.getOwnerUid") }
        val info = runCatching {
            val type = Class.forName("android.view.DisplayInfo")
            val value = type.getConstructor().newInstance()
            check(Display::class.java.getMethod("getDisplayInfo", type).invoke(display, value) == true)
            type.getField("ownerUid").getInt(value)
        }
        info.getOrNull()?.let { if (it >= 0) return OwnerRead(it, "DisplayInfo.ownerUid") }
        val global = globalDisplayField(display, "ownerUid")
        global.getOrNull()?.let { if (it >= 0) return OwnerRead(it, "DisplayManagerGlobal.ownerUid") }
        // AOSP Android 16 redacts owner fields from DisplayInfo.toString for non-system
        // UIDs. Never treat diagnostic text from an application process as ownership proof.
        return OwnerRead(null, "getter=${direct.exceptionOrNull()?.javaClass?.simpleName ?: "invalid"}; " +
            "info=${info.exceptionOrNull()?.javaClass?.simpleName ?: "invalid"}; " +
            "global=${global.exceptionOrNull()?.javaClass?.simpleName ?: "invalid"}")
    }

    fun ownerUid(display: Display): Int? = readOwner(display).uid

    fun confirmedIndependence(display: Display): Boolean? {
        if (display.displayId <= 0 || !display.isValid || display.flags and ALWAYS_UNLOCKED == 0) return false
        val group = groupId(display) ?: return null
        return independent(display.flags, group)
    }

    fun independent(display: Display): Boolean = display.displayId > 0 && display.isValid &&
        independent(display.flags, groupId(display))
}

/** A display-scoped lock must never hold the phone's group awake. Released with its input lease. */
internal class DesktopDisplayWakeLocks(private val context: Context) {
    private val locks = HashMap<Int, PowerManager.WakeLock>()

    fun hold(displayId: Int, verifiedGroup: Int? = null) {
        release(displayId)
        val display = context.getSystemService(DisplayManager::class.java).getDisplay(displayId) ?: return
        if (!display.isValid) return
        val localGroup = DesktopDisplayIsolation.groupId(display)
        if (verifiedGroup != null && localGroup != null && localGroup != verifiedGroup) return
        val group = localGroup ?: verifiedGroup
        val independent = DesktopDisplayIsolation.independent(display.flags, group)
        AppLog.i("DESKTOP LOCK: display=$displayId group=$group independent=$independent flags=0x${display.flags.toString(16)}", false)
        // Unknown group is not enough to risk a display0 lock, even when the flags claim independence.
        if (displayId <= 0 || !independent || group == null || group <= 0) return
        try {
            val power = context.getSystemService(PowerManager::class.java)
            @Suppress("DEPRECATION")
            val lock = PowerManager::class.java.getMethod("newWakeLock", Int::class.javaPrimitiveType,
                String::class.java, Int::class.javaPrimitiveType).invoke(power,
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK, "headswap-desk:display:$displayId", displayId) as PowerManager.WakeLock
            lock.setReferenceCounted(false)
            lock.acquire()
            locks[displayId] = lock
        } catch (error: Exception) {
            AppLog.i("DESKTOP LOCK: display=$displayId scoped wake lock unavailable (${error.javaClass.simpleName})", false)
        }
    }

    fun retain(alive: Set<Int>) { locks.keys.toList().filterNot(alive::contains).forEach(::release) }
    fun release(id: Int) { locks.remove(id)?.let { runCatching { if (it.isHeld) it.release() } } }
    fun close() { locks.keys.toList().forEach(::release) }
}
