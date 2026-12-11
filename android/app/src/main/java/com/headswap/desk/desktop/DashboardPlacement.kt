package com.headswap.desk.desktop

/** Task placement, rather than successful startActivity, determines readiness. */
internal object DashboardPlacement {
    enum class Decision { WAIT, CONFIRMED, REPEAT, EXPIRED }

    /** A start that has not brought the app's existing task forward by then is requested once more. */
    const val REPEAT_AFTER_MS = 2_500L

    /**
     * [repeatable] is true only for a start that reuses the app's task (never for one that creates a
     * new task each time) and only until the single repeat is spent. A repeat needs the app's task
     * already on the child display (state 1) without being in front: another app kept or took the front.
     */
    fun decide(state: Int?, now: Long, deadline: Long, submittedAt: Long = now, repeatable: Boolean = false): Decision = when {
        // The app's own task in front counts even while another package's page is on top of it.
        state == 2 || state == com.headswap.desk.dex.DelegatedDesktopPolicy.OWN_TASK_FOREIGN_TOP -> Decision.CONFIRMED
        now >= deadline -> Decision.EXPIRED
        repeatable && state == 1 && now - submittedAt >= REPEAT_AFTER_MS -> Decision.REPEAT
        else -> Decision.WAIT
    }
}
