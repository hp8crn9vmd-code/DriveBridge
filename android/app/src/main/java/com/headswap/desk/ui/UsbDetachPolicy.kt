package com.headswap.desk.ui

import android.content.Context
import android.content.IntentFilter

/** Absence must be observed successfully; an IO error or old broadcast alone is not a detach. */
internal object UsbDetachPolicy {
    /** Platform action for the sticky broadcast that carries the physical cable state. */
    const val USB_STATE = "android.hardware.usb.action.USB_STATE"

    fun confirmedDetached(ownedUsbSession: Boolean, compatibleAccessoryPresent: Boolean?): Boolean =
        ownedUsbSession && compatibleAccessoryPresent == false

    /**
     * Projection variant: a detach is confirmed only when the accessory is absent AND the cable
     * itself reports disconnected. During an AOA mode switch the accessory can disappear for a
     * moment while the cable stays up; treating that as a detach would drop a live session, so the
     * cable state gates it. The two-argument form above is kept for the CarLife scan, unchanged.
     */
    fun confirmedDetached(
        ownedUsbSession: Boolean,
        compatibleAccessoryPresent: Boolean?,
        cableConnected: Boolean,
    ): Boolean = ownedUsbSession && compatibleAccessoryPresent == false && !cableConnected

    /** Reads the "connected" extra of the sticky [USB_STATE] broadcast; absent broadcast = unknown = false. */
    fun cableConnected(context: Context): Boolean =
        context.registerReceiver(null, IntentFilter(USB_STATE))
            ?.getBooleanExtra("connected", false) ?: false
}

/** Physical detach stops projection polling, but does not revoke access or disable the next CarLife attach. */
internal class UsbDetachedIdle {
    var idle = false
        private set

    fun detached() { idle = true }
    fun observeCompatibleAccessory(present: Boolean) { if (present) idle = false }
    fun explicitConnect() { idle = false }
}
