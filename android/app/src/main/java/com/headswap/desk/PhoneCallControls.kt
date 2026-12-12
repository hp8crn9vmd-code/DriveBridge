package com.headswap.desk

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.telecom.TelecomManager
import com.headswap.desk.aa.CallStateSource

/** DB-P08: the call actions DriveBridge may offer. Placing calls and reading numbers are out of scope. */
enum class CallAction { ACCEPT, REJECT, END }

/**
 * Which actions are offered for an Android call state. Actions exist only with the user's opt-in
 * and both runtime permissions: READ_PHONE_STATE (to know the state) and ANSWER_PHONE_CALLS (the
 * documented permission for TelecomManager.acceptRingingCall and endCall). The default dialer
 * keeps its role; DriveBridge only asks Telecom to act on the current call.
 */
object CallControlPolicy {
    fun actions(state: Int, enabled: Boolean, statePermission: Boolean, answerPermission: Boolean): Set<CallAction> {
        if (!enabled || !statePermission || !answerPermission) return emptySet()
        return when (state) {
            CallStateSource.RINGING -> setOf(CallAction.ACCEPT, CallAction.REJECT)
            CallStateSource.OFFHOOK -> setOf(CallAction.END)
            else -> emptySet()
        }
    }

    val PERMISSIONS = arrayOf(Manifest.permission.READ_PHONE_STATE, Manifest.permission.ANSWER_PHONE_CALLS)
}

/** Outcome of one requested action, without any call detail. */
enum class CallControlResult { DONE, NOT_OFFERED, FAILED }

/** Telecom-backed call actions. The state is re-checked by the caller's policy before each action. */
class PhoneCallControls(context: Context) {
    private val app = context.applicationContext
    private val telecom = app.getSystemService(TelecomManager::class.java)

    fun permissionsGranted(): Boolean =
        CallControlPolicy.PERMISSIONS.all { app.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    fun offered(state: Int, enabled: Boolean): Set<CallAction> {
        val statePermission = app.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
        val answerPermission = app.checkSelfPermission(Manifest.permission.ANSWER_PHONE_CALLS) == PackageManager.PERMISSION_GRANTED
        return CallControlPolicy.actions(state, enabled, statePermission, answerPermission)
    }

    // acceptRingingCall and endCall are deprecated in favour of InCallService (a dialer role), which
    // DriveBridge does not take; both remain the documented API for ANSWER_PHONE_CALLS holders.
    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    fun perform(action: CallAction, state: Int, enabled: Boolean): CallControlResult {
        if (action !in offered(state, enabled)) {
            AppLog.i("calls: ${action.name} not offered in state $state")
            return CallControlResult.NOT_OFFERED
        }
        val tm = telecom ?: return CallControlResult.FAILED
        return try {
            val ok = when (action) {
                CallAction.ACCEPT -> { tm.acceptRingingCall(); true }
                CallAction.REJECT, CallAction.END -> tm.endCall()
            }
            AppLog.i("calls: ${action.name} ${if (ok) "requested" else "refused by Android"}")
            if (ok) CallControlResult.DONE else CallControlResult.FAILED
        } catch (e: SecurityException) {
            AppLog.i("calls: ${action.name} refused: permission revoked")
            CallControlResult.FAILED
        }
    }
}
