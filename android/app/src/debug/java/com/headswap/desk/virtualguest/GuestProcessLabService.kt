package com.headswap.desk.virtualguest

import android.app.Service
import android.app.Application
import android.content.Intent
import android.os.*

/** Debug-only private VM worker. Empty native probe and verified full ARM64 boot are separate. */
class GuestProcessLabService : Service() {
    private var startedNative = false
    @Volatile private var fullGuestStarted = false
    @Volatile private var activeRuntime: java.io.File? = null
    private val frameLock = Any()
    private val endpoint = object : Binder() {
        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            if (code !in IBinder.FIRST_CALL_TRANSACTION..IBinder.FIRST_CALL_TRANSACTION+6)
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
            } else if(code==IBinder.FIRST_CALL_TRANSACTION+4 || code==IBinder.FIRST_CALL_TRANSACTION+6) {
                synchronized(this@GuestProcessLabService) {
                    check(!startedNative)
                    // Paths cannot be supplied by the binder caller. These are
                    // fixed private directories in the disposable debug install.
                    val files=java.io.File(filesDir,"arm64-first-boot")
                    val resume=code==IBinder.FIRST_CALL_TRANSACTION+6
                    val runtimeName=if(resume) "arm64-resume-"+java.util.UUID.randomUUID().toString().take(12)
                        else "arm64-first-boot"
                    val runtime=java.io.File(cacheDir,runtimeName)
                    check(files.isDirectory && runtime.mkdir())
                    val socket=java.io.File(runtime,"qmp.sock")
                    check(socket.absolutePath.length<104)
                    val adapter=Class.forName("com.max2idea.android.qube.jni.VMExecutor")
                    val method=adapter.getMethod(if(resume) "runArm64Resume" else "runArm64FirstBoot",
                        String::class.java,String::class.java,String::class.java)
                    startedNative=true
                    activeRuntime=runtime
                    fullGuestStarted=true
                    Thread({
                        try {
                            method.invoke(null,files.canonicalPath,runtime.canonicalPath,
                                applicationInfo.nativeLibraryDir)
                        } catch(failure:Throwable) {
                            android.util.Log.e("GuestProcessLab","Full ARM64 guest failed",failure)
                            try {
                                java.io.File(runtime,"first-boot-error.txt").writeText(
                                    android.util.Log.getStackTraceString(failure).take(8192))
                            } catch(_:Exception) {}
                        } finally {
                            synchronized(frameLock) { fullGuestStarted=false; activeRuntime=null }
                            android.util.Log.i("GuestProcessLab","ARM64_WORKER_EXIT pid="+Process.myPid())
                            Process.killProcess(Process.myPid())
                        }
                    },"guest-arm64-first-boot").start()
                    response.writeString(socket.absolutePath)
                }
            } else if(code==IBinder.FIRST_CALL_TRANSACTION+5) {
                // A bounded private snapshot, not a Binder bitmap and not a
                // screen capture of the surrounding Android host.
                synchronized(frameLock) {
                    check(fullGuestStarted)
                    val gfx=Class.forName("com.max2idea.android.qube.jni.QubeGfx")
                    val width=gfx.getMethod("nativeGetWidth").invoke(null) as Int
                    val height=gfx.getMethod("nativeGetHeight").invoke(null) as Int
                    if(width<=0 || height<=0) {
                        response.writeInt(0)
                    } else {
                        check(width<=2048 && height<=2048)
                        val bitmap=android.graphics.Bitmap.createBitmap(width,height,
                            android.graphics.Bitmap.Config.ARGB_8888)
                        try {
                            val generation=gfx.getMethod("nativeCopyFrame",
                                android.graphics.Bitmap::class.java).invoke(null,bitmap) as Int
                            response.writeInt(generation)
                            if(generation!=0) {
                                val root=checkNotNull(activeRuntime)
                                val tmp=java.io.File(root,"guest-frame.partial")
                                val target=java.io.File(root,"guest-frame.png")
                                java.io.FileOutputStream(tmp).use { out ->
                                    check(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out))
                                    out.fd.sync()
                                }
                                check(tmp.renameTo(target))
                                response.writeInt(width)
                                response.writeInt(height)
                            }
                        } finally { bitmap.recycle() }
                    }
                }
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
                // Never kill a running full guest via the empty-process exit command.
                check(!fullGuestStarted)
                // Only the dedicated LAB process exits; never invoke native exit in the host.
                Handler(Looper.getMainLooper()).postDelayed({ Process.killProcess(Process.myPid()) },150)
            }
            return true
        }
    }
    override fun onBind(intent: Intent): IBinder = endpoint
}
