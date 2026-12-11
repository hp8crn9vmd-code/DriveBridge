package com.headswap.desk.desktop

/**
 * DB-P03 step 2: lifecycle of one app in one owned surface (a pane or a child display), driven
 * only by events DriveBridge can observe. Pure and not thread-safe; feed it from one worker.
 *
 * States follow master plan section 05. SUSPENDED is listed but never entered: process suspension
 * is not observable with the APIs DriveBridge uses, so it is reported as unsupported, not guessed.
 * "Recovered" is a fact about a launch (it followed a failure), not a separate resting state.
 *
 * Stages are measured separately: request -> task placement on the owned display -> first frame.
 * A launch is warm when the app's task was already present on the owned display at request.
 */
class AppLifecycle {
    enum class State { NOT_RUNNING, LAUNCHING, VISIBLE, BACKGROUND, SUSPENDED, FAILED }

    enum class Failure { START_REJECTED, PLACEMENT_TIMEOUT, LEFT_OWNED_DISPLAY }

    /** Completed launch stages; null stage means it was not observed for this launch. */
    data class Launch(
        val warm: Boolean,
        val recovered: Boolean,
        val requestToPlacementNs: Long?,
        val requestToFirstFrameNs: Long,
    )

    var state = State.NOT_RUNNING
        private set
    var lastFailure: Failure? = null
        private set
    /** Task id on the owned display, when known; never a package name or other text. */
    var taskId: Int? = null
        private set

    private var requestNs = 0L
    private var placedNs: Long? = null
    private var warm = false
    private var recovering = false

    /** The user or the app manager asked to show this app. Returns false if already launching. */
    fun requested(nowNs: Long): Boolean {
        if (state == State.LAUNCHING) return false
        warm = state == State.VISIBLE || state == State.BACKGROUND
        recovering = state == State.FAILED
        state = State.LAUNCHING
        requestNs = nowNs
        placedNs = if (warm) nowNs else null
        lastFailure = null
        return true
    }

    /** The app's task was observed on the owned display; [task] is null when its id is not read. */
    fun placed(task: Int?, nowNs: Long) {
        require(task == null || task >= 0) { "task" }
        if (state == State.LAUNCHING && placedNs == null) placedNs = nowNs
        if (task != null && (state == State.LAUNCHING || taskId == null)) taskId = task
    }

    /** True while a launch has seen its placement but not yet its first frame. */
    val awaitingFirstFrame: Boolean get() = state == State.LAUNCHING && placedNs != null

    /** The first frame of the app was rendered on the owned surface; completes a launch. */
    fun firstFrame(nowNs: Long): Launch? {
        if (state != State.LAUNCHING) {
            if (state == State.BACKGROUND) state = State.VISIBLE
            return null
        }
        state = State.VISIBLE
        val placed = placedNs
        val launch = Launch(
            warm = warm,
            recovered = recovering,
            requestToPlacementNs = if (warm || placed == null) null else (placed - requestNs).coerceAtLeast(0),
            requestToFirstFrameNs = (nowNs - requestNs).coerceAtLeast(0),
        )
        recovering = false
        return launch
    }

    /** Another app now covers this surface; the task is still present. */
    fun covered() {
        if (state == State.VISIBLE) state = State.BACKGROUND
    }

    /** The launch could not complete, or the task left the owned display. */
    fun failed(reason: Failure) {
        if (state == State.NOT_RUNNING) return
        state = State.FAILED
        lastFailure = reason
        if (reason == Failure.LEFT_OWNED_DISPLAY) taskId = null
    }

    /** The task was removed (closed by the user or the system). */
    fun removed() {
        state = State.NOT_RUNNING
        taskId = null
        placedNs = null
        recovering = false
    }

    companion object {
        /** Process suspension cannot be observed here; reported instead of estimated. */
        const val SUSPENSION_SUPPORTED = false
    }
}
