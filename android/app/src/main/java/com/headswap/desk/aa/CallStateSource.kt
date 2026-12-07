package com.headswap.desk.aa

/** Phone call state (PhoneCalls over TelephonyManager on device; a stub in JVM tests). */
interface CallStateSource {
    /** Subscription: [onState] receives TelephonyManager.CALL_STATE_* (0 IDLE, 1 RINGING, 2 OFFHOOK). False means subscription failed (permission missing). */
    fun start(onState: (Int) -> Unit): Boolean

    fun stop()

    object NONE : CallStateSource {
        override fun start(onState: (Int) -> Unit) = false
        override fun stop() = Unit
    }

    companion object {
        /** API level at which TelephonyCallback requires READ_PHONE_STATE; below it PhoneStateListener works without permission. */
        const val PERMISSION_SDK = 31

        /** Listen to telephony if Report calls to head unit is enabled and READ_PHONE_STATE is granted on API 31+. */
        fun shouldListen(enabled: Boolean, sdk: Int, permissionGranted: Boolean) =
            enabled && (sdk < PERMISSION_SDK || permissionGranted)

        const val IDLE = 0
        const val RINGING = 1
        const val OFFHOOK = 2
    }
}
