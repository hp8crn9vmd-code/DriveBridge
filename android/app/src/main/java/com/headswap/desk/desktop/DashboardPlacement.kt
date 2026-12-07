package com.headswap.desk.desktop

/** Task placement, rather than successful startActivity, determines readiness. */
internal object DashboardPlacement {
    enum class Decision { WAIT, CONFIRMED, EXPIRED }
    fun decide(state: Int?, now: Long, deadline: Long): Decision = when {
        state == 2 -> Decision.CONFIRMED
        now >= deadline -> Decision.EXPIRED
        else -> Decision.WAIT
    }
}
