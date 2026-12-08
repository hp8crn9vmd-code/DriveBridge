package com.headswap.desk.desktop

/** Diagnostics only: report the existing placement decision, not task restoration. */
internal object DashboardPlacementObservation {
    enum class Outcome { EXISTING_FOREGROUND, SUBMITTED_CONFIRMED, SUBMITTED_TIMEOUT }
    enum class TaskState { ABSENT, PRESENT, FOREGROUND, UNKNOWN }
    data class Ticket(val serial: Long, val handle: Int, val submittedAtMs: Long?)
    data class Report(val outcome: Outcome, val taskState: TaskState, val submissionToObservationMs: Long?)

    fun report(ticket: Ticket, currentSerial: Long, currentHandle: Int, ownerCurrent: Boolean,
        outcome: Outcome, state: Int?, observedAtMs: Long): Report? {
        if (!ownerCurrent || ticket.handle <= 0 || ticket.handle != currentHandle || ticket.serial != currentSerial) return null
        val taskState = when (state) {
            0 -> TaskState.ABSENT
            1 -> TaskState.PRESENT
            2 -> TaskState.FOREGROUND
            else -> TaskState.UNKNOWN
        }
        if ((outcome == Outcome.SUBMITTED_TIMEOUT) == (taskState == TaskState.FOREGROUND)) return null
        val elapsed = ticket.submittedAtMs?.takeIf { it >= 0 && observedAtMs >= it && outcome != Outcome.EXISTING_FOREGROUND }
            ?.let { observedAtMs - it }
        return Report(outcome, taskState, elapsed)
    }
}
