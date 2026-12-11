package com.headswap.desk.cluster

/** road is the next manoeuvre's street from a known navigation field, or empty; never an instruction fallback. */
internal data class ClusterNavigationHint(val nextTurn: Int, val road: String, val distanceMeters: Int?, val timeSeconds: Int? = null)
