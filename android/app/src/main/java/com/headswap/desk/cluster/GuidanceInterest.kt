package com.headswap.desk.cluster

/** A new instance marks a new subscription lifetime, even after a rapid STOP/START. */
internal class GuidanceInterest(val mode: Mode) {
    enum class Mode { NONE, REQUESTED, ACTIVE }
}
