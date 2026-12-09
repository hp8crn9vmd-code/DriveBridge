package com.headswap.desk.virtualguest

import android.app.Service
import android.app.Application
import android.content.Intent
import android.os.*

/** Debug-only proof of a private VM worker process. No VM or native library loaded yet. */
class GuestProcessLabService : Service() {
    private var startedNative = false
    private val endpoint = object : Binder() {
        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            if (code !in IBinder.FIRST_CALL_TRANSACTION..IBinder.FIRST_CALL_TRANSACTION+3)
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
            } else if(code==IBinder.FIRST_CALL_TRANSACTION+3) {
                synchronized(this@GuestProcessLabService) {
                    check(!startedNative)
                    val adapter=Class.forName("com.max2idea.android.qube.jni.VMExecutor")
                    val root=java.io.File(cacheDir,"native-loop-lab")
                    check(root.mkdir())
                    val socket=java.io.File(root,"qmp.sock")
                    check(socket.absolutePath.length<104)
                    startedNative=true
                    Thread({
                        try {
                            adapter.getMethod("runLab",String::class.java,String::class.java).invoke(
                                null,root.absolutePath,applicationInfo.nativeLibraryDir)
                        } catch(failure:Throwable) {
                            android.util.Log.e("GuestProcessLab","Native loop failed",failure)
                        } finally {
                            // QEMU is never reused in the same process after cleanup.
                            android.util.Log.i("GuestProcessLab","NATIVE_WORKER_EXIT pid="+Process.myPid())
                            Process.killProcess(Process.myPid())
                        }
                    },"guest-native-loop-lab").start()
                    response.writeString(socket.absolutePath)
                }
            } else if(code==IBinder.FIRST_CALL_TRANSACTION+2) {
                // Only compiled into the private debug process; require actual packaged libraries.
                System.loadLibrary("qube")
                val gfx=Class.forName("com.max2idea.android.qube.jni.QubeGfx")
                val width=gfx.getMethod("nativeGetWidth").invoke(null) as Int
                val height=gfx.getMethod("nativeGetHeight").invoke(null) as Int
                val bitmap=android.graphics.Bitmap.createBitmap(8,8,android.graphics.Bitmap.Config.ARGB_8888)
                val generation=try {
                    gfx.getMethod("nativeCopyFrame",android.graphics.Bitmap::class.java).invoke(null,bitmap) as Int
                } finally { bitmap.recycle() }
                // Nothing was booted. The actual JNI must report no active framebuffer.
                check(width==0 && height==0 && generation==0)
                System.loadLibrary("qemu-system-aarch64")
                response.writeInt(width)
                response.writeInt(height)
                response.writeInt(generation)
                response.writeString("PINNED_NATIVE_LIBRARIES_LOADED_NO_VM")
            } else {
                // Only the dedicated LAB process exits; never invoke native exit in the host.
                Handler(Looper.getMainLooper()).postDelayed({ Process.killProcess(Process.myPid()) },150)
            }
            return true
        }
    }
    override fun onBind(intent: Intent): IBinder = endpoint
}
