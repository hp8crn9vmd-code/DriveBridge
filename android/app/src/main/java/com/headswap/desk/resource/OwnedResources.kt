package com.headswap.desk.resource

/**
 * DB-P04 step 1: resources DriveBridge itself holds for embedded apps, counted from its own leases.
 *
 * [requestedPixels] is the sum of the requested child display sizes. It is not the size of the
 * producer's buffers, which the owning component chooses (for example a DPI-corrected buffer), and
 * it says nothing about the embedded apps' own memory.
 */
data class OwnedResources(
    val childDisplays: Int,
    val fullscreenDisplays: Int,
    val requestedPixels: Long,
    /**
     * Leases whose native producer has ended but which are still held: nothing can render into them,
     * so they should already be gone. Expected to be 0; anything else is a teardown leak.
     */
    val staleLeases: Int = 0,
) {
    init {
        require(childDisplays >= 0 && fullscreenDisplays in 0..childDisplays && requestedPixels >= 0 && staleLeases >= 0)
    }

    companion object {
        val NONE = OwnedResources(0, 0, 0)

        /** Builds a snapshot from (width, height, fullscreen) of each live lease. */
        fun of(leases: List<Triple<Int, Int, Boolean>>, staleLeases: Int = 0): OwnedResources = OwnedResources(
            childDisplays = leases.size,
            fullscreenDisplays = leases.count { it.third },
            requestedPixels = leases.sumOf { (w, h, _) -> require(w > 0 && h > 0) { "geometry" }; w.toLong() * h },
            staleLeases = staleLeases,
        )
    }
}
