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
    @Volatile private var phoneSession = false
    private fun phoneLabAllowed(): Boolean = Build.VERSION.SDK_INT == 37 &&
        Process.is64Bit() && Build.SUPPORTED_ABIS.firstOrNull() == "arm64-v8a" &&
        (applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0 &&
        assets.list("")?.contains("allow-phone-arm64-lab") == true

    /** LAB admission only: verify capacity from inside the actual VM worker. */
    private fun checkWorkerCapacity(diagnostic: Boolean, runtime: java.io.File) {
        val guestCpus = if (diagnostic) 4 else 2
        val guestBytes = (if (diagnostic) 4096L else 2048L) * 1024 * 1024
        val cpus = Runtime.getRuntime().availableProcessors()
        val manager = checkNotNull(getSystemService(android.app.ActivityManager::class.java))
        val memory = android.app.ActivityManager.MemoryInfo()
        manager.getMemoryInfo(memory)
        // Retain the Android low-memory threshold plus a conservative 512 MiB
        // for the host, native translation cache and frame capture. Admission
        // does not guarantee that later allocations will succeed.
        val translationCacheReserve = if (diagnostic) 512L * 1024 * 1024 else 0L
        val reserve = maxOf(memory.threshold, 512L * 1024 * 1024) + translationCacheReserve
        val admitted = cpus >= guestCpus && !memory.lowMemory &&
            memory.availMem >= guestBytes + reserve
        java.io.File(runtime, "worker-capacity.json").writeText(
            org.json.JSONObject()
                .put("workerAvailableProcessors", cpus)
                .put("hostTotalMemoryBytes", memory.totalMem)
                .put("hostAvailableMemoryBytes", memory.availMem)
                .put("hostLowMemory", memory.lowMemory)
                .put("hostReserveBytes", reserve)
                .put("additionalDiagnosticTcgReserveBytes", translationCacheReserve)
                .put("requestedGuestMemoryBytes", guestBytes)
                .put("requestedGuestVcpus", guestCpus)
                .put("admitted", admitted).toString()+"\n")
        check(admitted) { "LAB worker capacity insufficient; native guest not started" }
    }

    /** Prepare the same private QEMU data directory for first boot and resume. */
    private fun prepareNativeRoms(runtime: java.io.File) {
        val roms=listOf(
            Triple("vgabios-virtio.bin",39424,"02853140c262001ecb7245b151ffe47a0f0c79767a6fb2a9eb60f5f1938c5cee"),
            Triple("vgabios-ramfb.bin",28672,"24f6b98b2c263f3f562b1180df23e949f7dd27f194fa26aeba27f36bbf6265c6"),
            Triple("efi-virtio.rom",160768,"26be36901db7f8181c306cc62bd74891d8646528965a78e40cceadba5dd7c8e7"),
            Triple("pxe-virtio.rom",60416,"6994337fe07783a6233072e33771dc4f58260edc3269debe677a5227b264bfdc"),
            Triple("keymaps/en-us",27086,"52cf4c523e686078699ed58761c7e1443080305237a5f67a3716832570c5c8e5"))
        for ((name,size,digest) in roms) {
            val target=java.io.File(runtime,name)
            check(target.canonicalPath.startsWith(runtime.canonicalPath+"/"))
            val parent=checkNotNull(target.parentFile)
            check(parent.isDirectory || parent.mkdirs())
            check(target.createNewFile())
            val sha=java.security.MessageDigest.getInstance("SHA-256")
            var total=0
            assets.open("db-guest-roms/"+name).use { input ->
                java.io.FileOutputStream(target).use { out ->
                    val buffer=ByteArray(32768)
                    while(true) {
                        val n=input.read(buffer)
                        if(n<0)break
                        total+=n
                        check(total<=size)
                        sha.update(buffer,0,n)
                        out.write(buffer,0,n)
                    }
                    out.fd.sync()
                }
            }
            check(total==size && sha.digest().joinToString("") { "%02x".format(it.toInt() and 255) }==digest)
        }
        check(java.io.File(runtime,"var/tmp").mkdirs())
        android.util.Log.i("GuestProcessLab","ARM64_NATIVE_ROM_INPUTS_VERIFIED "+roms.size)
    }

    private val endpoint = object : Binder() {
        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            if (code !in IBinder.FIRST_CALL_TRANSACTION..IBinder.FIRST_CALL_TRANSACTION+9)
                return super.onTransact(code,data,reply,flags)
            check(Binder.getCallingUid()==Process.myUid())
            check(Application.getProcessName()==packageName+":guest_vm_lab")
            val emulator = Build.HARDWARE in listOf("ranchu","goldfish") && Build.VERSION.SDK_INT==37
            val offset=code-IBinder.FIRST_CALL_TRANSACTION
            // Preserve the existing emulator-only commands; real ARM64 LAB builds
            // may explicitly start/resume and inspect their own framebuffer only.
            check(if(emulator) offset in 0..7 else phoneLabAllowed() && offset in listOf(0,5,8,9))
            data.enforceInterface("com.drivebridge.lab.IGuestProcess.v1")
            data.enforceNoDataAvail()
            val response=checkNotNull(reply)
            response.writeNoException()
            if(code==FIRST_CALL_TRANSACTION){
                response.writeInt(Process.myPid())
                response.writeInt(Process.myUid())
                response.writeString(Application.getProcessName())
            } else if(code==IBinder.FIRST_CALL_TRANSACTION+4 || code==IBinder.FIRST_CALL_TRANSACTION+6 || code==IBinder.FIRST_CALL_TRANSACTION+7 || offset==8 || offset==9) {
                synchronized(this@GuestProcessLabService) {
                    check(!startedNative)
                    // Paths cannot be supplied by the binder caller. These are
                    // fixed private directories in the disposable debug install.
                    val files=java.io.File(filesDir,"arm64-first-boot")
                    val resume=offset==6 || offset==9
                    val diagnostic=offset==7
                    val isPhone=offset==8 || offset==9
                    val runtimeName=if(resume) "arm64-resume-"+java.util.UUID.randomUUID().toString().take(12)
                        else if(isPhone) "arm64-phone-"+java.util.UUID.randomUUID().toString().take(12)
                        else "arm64-first-boot"
                    val runtime=java.io.File(cacheDir,runtimeName)
                    check(files.isDirectory && runtime.mkdir())
                    val socket=java.io.File(runtime,"qmp.sock")
                    check(socket.absolutePath.length<104)
                    val adapter=Class.forName("com.max2idea.android.qube.jni.VMExecutor")
                    val method=adapter.getMethod(if(resume) "runArm64Resume" else if(diagnostic) "runArm64Diagnostic" else "runArm64FirstBoot",
                        String::class.java,String::class.java,String::class.java)
                    startedNative=true
                    activeRuntime=runtime
                    phoneSession=isPhone
                    fullGuestStarted=true
                    Thread({
                        try {
                            android.util.Log.i("GuestProcessLab",if(diagnostic) "ARM64_PROFILE_DIAGNOSTIC_4096_4" else "ARM64_PROFILE_BASELINE_2048_2")
                            checkWorkerCapacity(diagnostic, runtime)
                            prepareNativeRoms(runtime)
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
                    response.writeString(if(isPhone) socket.canonicalPath else socket.absolutePath)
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
    override fun onUnbind(intent: Intent): Boolean {
        // Last controller disappeared without finishing QMP cleanup. Kill only
        // this disposable phone worker; its ACTIVE journal blocks unsafe reuse.
        if(phoneSession && fullGuestStarted) Process.killProcess(Process.myPid())
        return super.onUnbind(intent)
    }
    override fun onDestroy() {
        if(phoneSession && fullGuestStarted) Process.killProcess(Process.myPid())
        super.onDestroy()
    }
}
