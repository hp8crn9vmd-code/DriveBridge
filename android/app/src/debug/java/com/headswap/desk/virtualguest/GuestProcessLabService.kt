package com.headswap.desk.virtualguest

import android.app.Service
import android.app.Application
import android.content.Intent
import android.os.*

/** Debug-only proof of a private VM worker process. No VM or native library loaded yet. */
class GuestProcessLabService : Service() {
    private val endpoint = object : Binder() {
        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            if (code != FIRST_CALL_TRANSACTION && code != FIRST_CALL_TRANSACTION + 1)
                return super.onTransact(code,data,reply,flags)
            check(Binder.getCallingUid()==Process.myUid())
            check(Application.getProcessName()==packageName+":guest_vm_lab")
            check(Build.HARDWARE in listOf("ranchu","goldfish") && Build.VERSION.SDK_INT==37)
            data.enforceInterface("com.drivebridge.lab.IGuestProcess.v1")
            data.enforceNoDataAvail()
            val response=checkNotNull(reply)
            response.writeNoException()
            if(code==FIRST_CALL_TRANSACTION){
                response.writeInt(Process.myPid())
                response.writeInt(Process.myUid())
                response.writeString(Application.getProcessName())
            } else {
                // Only the dedicated LAB process exits; never invoke native exit in the host.
                Handler(Looper.getMainLooper()).postDelayed({ Process.killProcess(Process.myPid()) },150)
            }
            return true
        }
    }
    override fun onBind(intent: Intent): IBinder = endpoint
}
