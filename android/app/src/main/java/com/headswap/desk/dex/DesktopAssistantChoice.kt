package com.headswap.desk.dex

/**
 * Chooses which default voice entries to try, in the order of the requested actions.
 *
 * - Only Activities Android resolved as the default for an action are passed in. This policy adds
 *   no package of its own and prefers no vendor.
 * - The platform chooser (package "android", shown when the user has set no default) and this app
 *   are never started as an assistant; nothing is guessed in their place.
 * - The same Activity resolved for both actions is tried once.
 */
internal object DesktopAssistantChoice {
    data class Candidate(val action: String, val packageName: String, val className: String, val usable: Boolean)

    private const val PLATFORM_PACKAGE = "android"

    fun select(resolved: List<Candidate>, ownPackage: String): List<Candidate> =
        resolved.filter { it.usable && it.packageName.isNotBlank() && it.className.isNotBlank() &&
            it.packageName != PLATFORM_PACKAGE && it.packageName != ownPackage }
            .distinctBy { it.packageName to it.className }
}
