package com.headswap.desk.desktop

import android.content.pm.ApplicationInfo

/**
 * DB-P03: per-app compatibility, priority and recovery profile, built only from outcomes the
 * app manager observes in desktop panes during this process.
 *
 * Privacy: profiles live in memory only. Package names are never written to disk, logged or sent
 * to telemetry, and the registry is bounded (the least recently used app is dropped first).
 *
 * Compatibility is what was observed, not a prediction:
 * - UNVERIFIED: no shown launch and fewer than [NOT_PLACED_AFTER] failures in a row.
 * - PLACES: every recent launch was shown.
 * - UNSTABLE: recent launches were both shown and failed.
 * - NOT_PLACED: no recent launch was shown and the last [NOT_PLACED_AFTER] or more failed.
 *
 * Priority roles follow master plan section 05 (keep calls, navigation and media running). The role
 * is recorded here; decisions that use it under resource pressure belong to DB-P06.
 */
internal object AppProfiles {
    /** Declaration order is priority, highest first. */
    enum class Role { CALLS, NAVIGATION, MEDIA, OTHER }

    enum class Compatibility { UNVERIFIED, PLACES, UNSTABLE, NOT_PLACED }

    enum class Outcome { SHOWN, START_REJECTED, PLACEMENT_TIMEOUT, LEFT_OWNED_DISPLAY }

    data class Snapshot(
        val role: Role,
        val shown: Int,
        val warmShown: Int,
        val startRejected: Int,
        val placementTimeouts: Int,
        val leftOwnedDisplay: Int,
        /** Shown launches that followed one or more failures of the same app. */
        val recovered: Int,
        val consecutiveFailures: Int,
        /** Held-back starts that the pane repeated once. */
        val repeats: Int,
        val compatibility: Compatibility,
    )

    const val CAPACITY = 64
    const val WINDOW = 8
    const val NOT_PLACED_AFTER = 3

    /** Role from the app's declared category and the user's default dialer; nothing is guessed. */
    fun role(category: Int, defaultDialer: Boolean): Role = when {
        defaultDialer -> Role.CALLS
        category == ApplicationInfo.CATEGORY_MAPS -> Role.NAVIGATION
        category == ApplicationInfo.CATEGORY_AUDIO || category == ApplicationInfo.CATEGORY_VIDEO -> Role.MEDIA
        else -> Role.OTHER
    }

    fun outranks(a: Role, b: Role): Boolean = a.ordinal < b.ordinal

    private class Profile(var role: Role) {
        var shown = 0
        var warmShown = 0
        var startRejected = 0
        var placementTimeouts = 0
        var leftOwnedDisplay = 0
        var recovered = 0
        var consecutiveFailures = 0
        var repeats = 0
        val recent = ArrayDeque<Boolean>(WINDOW)

        fun compatibility(): Compatibility {
            if (recent.isEmpty()) return Compatibility.UNVERIFIED
            val anyShown = recent.any { it }
            val anyFailed = recent.any { !it }
            return when {
                !anyFailed -> Compatibility.PLACES
                anyShown -> Compatibility.UNSTABLE
                consecutiveFailures >= NOT_PLACED_AFTER -> Compatibility.NOT_PLACED
                else -> Compatibility.UNVERIFIED
            }
        }

        fun snapshot() = Snapshot(role, shown, warmShown, startRejected, placementTimeouts, leftOwnedDisplay,
            recovered, consecutiveFailures, repeats, compatibility())
    }

    class Registry(private val capacity: Int = CAPACITY) {
        init { require(capacity > 0) { "capacity" } }
        private val profiles = object : LinkedHashMap<String, Profile>(16, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Profile>?) = size > capacity
        }

        private fun profile(pkg: String, role: Role?): Profile {
            require(pkg.isNotEmpty()) { "package" }
            val existing = profiles[pkg]
            if (existing != null) {
                if (role != null) existing.role = role
                return existing
            }
            return Profile(role ?: Role.OTHER).also { profiles[pkg] = it }
        }

        /** A launch of [pkg] was requested; [role] refreshes the recorded role when known. */
        @Synchronized fun requested(pkg: String, role: Role?) { profile(pkg, role) }

        /** One ended launch, or the loss of a shown app. */
        @Synchronized fun record(pkg: String, outcome: Outcome, warm: Boolean = false) {
            val p = profile(pkg, null)
            val success = outcome == Outcome.SHOWN
            when (outcome) {
                Outcome.SHOWN -> {
                    p.shown++
                    if (warm) p.warmShown++
                    if (p.consecutiveFailures > 0) p.recovered++
                    p.consecutiveFailures = 0
                }
                Outcome.START_REJECTED -> p.startRejected++
                Outcome.PLACEMENT_TIMEOUT -> p.placementTimeouts++
                Outcome.LEFT_OWNED_DISPLAY -> p.leftOwnedDisplay++
            }
            if (!success) p.consecutiveFailures++
            if (p.recent.size == WINDOW) p.recent.removeFirst()
            p.recent.addLast(success)
        }

        @Synchronized fun repeated(pkg: String) { profile(pkg, null).repeats++ }

        @Synchronized fun snapshot(pkg: String): Snapshot? = profiles[pkg]?.snapshot()

        @Synchronized fun size(): Int = profiles.size

        @Synchronized fun clear() = profiles.clear()
    }

    /** The profiles of this process. */
    val session = Registry()
}

/** The pane's error text, extended only when this process saw the app fail repeatedly. */
internal object PaneFailureText {
    fun of(base: String, profile: AppProfiles.Snapshot?): String =
        if (profile?.compatibility == AppProfiles.Compatibility.NOT_PLACED)
            "$base It has repeatedly failed to open in a desktop window; open it on the phone instead."
        else base
}
