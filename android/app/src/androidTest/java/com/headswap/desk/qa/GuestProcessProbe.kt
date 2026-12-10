package com.headswap.desk.qa

import android.app.Activity
import android.app.Instrumentation
import android.content.*
import android.os.*
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/** Real process boundary in one debug APK; not proof of VM execution. */
internal object GuestProcessProbe {
    private class Connection(private val context: Context): AutoCloseable, ServiceConnection {
        private val ready=CountDownLatch(1)
        private val ref=AtomicReference<IBinder?>()
        private var bound=false
        override fun onServiceConnected(name:ComponentName,service:IBinder){ref.set(service);ready.countDown()}
        override fun onServiceDisconnected(name:ComponentName){ref.set(null)}
        override fun onBindingDied(name:ComponentName){ref.set(null);ready.countDown()}
        override fun onNullBinding(name:ComponentName){ready.countDown()}
        fun connect():IBinder{
            val intent=Intent().setComponent(ComponentName(context.packageName,
                "com.headswap.desk.virtualguest.GuestProcessLabService"))
            bound=context.bindService(intent,this,Context.BIND_AUTO_CREATE)
            check(bound && ready.await(15,TimeUnit.SECONDS))
            return checkNotNull(ref.get())
        }
        override fun close(){if(bound){context.unbindService(this);bound=false}}
    }
    private fun transact(binder:IBinder,exit:Boolean=false):Triple<Int,Int,String>?{
        val data=Parcel.obtain()
        val reply=Parcel.obtain()
        try{
            data.writeInterfaceToken("com.drivebridge.lab.IGuestProcess.v1")
            check(binder.transact(IBinder.FIRST_CALL_TRANSACTION+if(exit)1 else 0,data,reply,0))
            reply.readException()
            val value=if(exit)null else Triple(reply.readInt(),reply.readInt(),checkNotNull(reply.readString()))
            reply.enforceNoDataAvail()
            return value
        }finally{data.recycle();reply.recycle()}
    }
    private fun checkNative(binder: IBinder) {
        val data=Parcel.obtain()
        val reply=Parcel.obtain()
        try {
            data.writeInterfaceToken("com.drivebridge.lab.IGuestProcess.v1")
            check(binder.transact(IBinder.FIRST_CALL_TRANSACTION+2,data,reply,0))
            reply.readException()
            check(reply.readInt()==0 && reply.readInt()==0 && reply.readInt()==0)
            check(reply.readString()=="PINNED_NATIVE_LIBRARIES_LOADED_NO_VM")
            reply.enforceNoDataAvail()
        } finally {data.recycle();reply.recycle()}
    }
    private fun verifyNativeLoop(binder:IBinder, context:Context, evidence:Bundle) {
        val data=Parcel.obtain()
        val reply=Parcel.obtain()
        val socketPath=try {
            data.writeInterfaceToken("com.drivebridge.lab.IGuestProcess.v1")
            check(binder.transact(IBinder.FIRST_CALL_TRANSACTION+3,data,reply,0))
            reply.readException()
            checkNotNull(reply.readString()).also { reply.enforceNoDataAvail() }
        } finally {data.recycle();reply.recycle()}
        check(socketPath==java.io.File(context.cacheDir,"native-loop-lab/qmp.sock").absolutePath)
        val deadline=SystemClock.elapsedRealtime()+20000
        var socket:android.net.LocalSocket?=null
        while(SystemClock.elapsedRealtime()<deadline && binder.isBinderAlive) {
            val attempt=android.net.LocalSocket()
            try {
                attempt.connect(android.net.LocalSocketAddress(socketPath,android.net.LocalSocketAddress.Namespace.FILESYSTEM))
                socket=attempt
                break
            } catch(_:java.io.IOException) { attempt.close(); SystemClock.sleep(150) }
        }
        checkNotNull(socket).use { qmp ->
            qmp.soTimeout=5000
            val input=qmp.inputStream.bufferedReader()
            val output=qmp.outputStream.bufferedWriter()
            fun receive():org.json.JSONObject=org.json.JSONObject(checkNotNull(input.readLine()))
            val greeting=receive()
            check(greeting.has("QMP"))
            evidence.putString("qmpStage","GREETING_RECEIVED")
            evidence.putString("qmpGreeting",greeting.toString())
            fun command(name:String,id:Int):org.json.JSONObject {
                evidence.putString("qmpStage","SENT_"+name)
                output.write(org.json.JSONObject().put("execute",name).put("id",id).toString()+"\r\n")
                output.flush()
                repeat(30) {
                    val msg=receive()
                    if(msg.optInt("id",-1)==id) {
                        evidence.putString("qmpLastReply",msg.toString())
                        check(!msg.has("error")) {msg.toString()}
                        evidence.putString("qmpStage","ACK_"+name)
                        return msg
                    }
                }
                error("Missing QMP reply")
            }
            command("qmp_capabilities",1)
            val version=command("query-version",2).getJSONObject("return").getJSONObject("qemu")
            check(version.getInt("major")==11 && version.getInt("minor")==1 && version.getInt("micro")==3)
            val state=command("query-status",3).getJSONObject("return")
            check(!state.getBoolean("running") && state.getString("status")=="prelaunch")
            // A real QMP response proves the native main loop is serving commands.
            command("quit",4)
        }
    }
    // One complete native boot/observation/cleanup task, separate from the
    // empty-machine process probe. QGE frames never establish guest setup.
    @JvmStatic fun runArm64FirstBoot(test:Instrumentation) = runArm64FirstBoot(test,false)
    @JvmStatic fun runArm64FirstBoot(test:Instrumentation, diagnostic:Boolean) {
        val result=Bundle()
        result.putString("resourceProfile",if(diagnostic) "DIAGNOSTIC_4096_4" else "BASELINE_2048_2")
        val context=test.targetContext
        val hostPid=Process.myPid()
        val hostUid=Process.myUid()
        val root=java.io.File(context.cacheDir,"arm64-first-boot")
        try {
            check(Build.HARDWARE in listOf("ranchu","goldfish") && Build.VERSION.SDK_INT==37)
            check(test.context.assets.list("")?.contains("require-native-lab")==true)
            Connection(context).use { connection ->
                val binder=connection.connect()
                val identity=checkNotNull(transact(binder))
                check(identity.first!=hostPid && identity.second==hostUid)
                result.putInt("workerPid",identity.first)
                val died=CountDownLatch(1)
                binder.linkToDeath({died.countDown()},0)
                val socketPath=call(binder,if(diagnostic)7 else 4) { reply -> checkNotNull(reply.readString()) }
                result.putString("qmpStage","WORKER_START_REQUESTED")
                check(socketPath==java.io.File(root,"qmp.sock").absolutePath)
                val deadline=SystemClock.elapsedRealtime()+180000
                var socket:android.net.LocalSocket?=null
                while(SystemClock.elapsedRealtime()<deadline && binder.isBinderAlive) {
                    val attempt=android.net.LocalSocket()
                    try {
                        attempt.connect(android.net.LocalSocketAddress(socketPath,android.net.LocalSocketAddress.Namespace.FILESYSTEM))
                        socket=attempt
                        break
                    } catch(_:java.io.IOException) { attempt.close(); SystemClock.sleep(500) }
                }
                checkNotNull(socket).use { qmp ->
                    qmp.soTimeout=15000
                    val input=qmp.inputStream.bufferedReader()
                    val output=qmp.outputStream.bufferedWriter()
                    fun receive()=org.json.JSONObject(checkNotNull(input.readLine()))
                    result.putString("qmpStage","SOCKET_CONNECTED")
                    check(receive().has("QMP"))
                    result.putString("qmpStage","GREETING_RECEIVED")
                    var id=0
                    fun commandReply(name:String, args:org.json.JSONObject?=null):org.json.JSONObject {
                        val expected=++id
                        result.putString("qmpStage","SENT_"+name)
                        val packet=org.json.JSONObject().put("execute",name).put("id",expected)
                        if(args!=null)packet.put("arguments",args)
                        output.write(packet.toString()+"\r\n")
                        output.flush()
                        repeat(100) {
                            val msg=receive()
                            if(msg.optInt("id",-1)==expected) {
                                result.putString("qmpLastReply",msg.toString().take(4096))
                                check(!msg.has("error")) { msg.toString() }
                                result.putString("qmpStage","ACK_"+name)
                                return msg
                            }
                        }
                        error("Missing QMP response: "+name)
                    }
                    fun command(name:String)=commandReply(name).getJSONObject("return")
                    command("qmp_capabilities")
                    val version=command("query-version").getJSONObject("qemu")
                    check(version.getInt("major")==11 && version.getInt("minor")==1 && version.getInt("micro")==3)
                    val initial=command("query-status")
                    check(!initial.getBoolean("running") &&
                            initial.getString("status")=="prelaunch") { initial.toString() }
                    val memory=command("query-memory-size-summary").getLong("base-memory")
                    val cpus=commandReply("query-cpus-fast").getJSONArray("return").length()
                    result.putLong("measuredGuestRamBytes",memory)
                    result.putInt("measuredGuestVcpus",cpus)
                    check(memory==(if(diagnostic)4096L else 2048L)*1024*1024 &&
                          cpus==(if(diagnostic)4 else 2)) { "Unexpected actual guest resources" }
                    result.putString("qmpStage","VERIFIED_PAUSED_GUEST")
                    command("cont")
                    val status=command("query-status")
                    check(status.getBoolean("running")) { status.toString() }
                    result.putString("nativeLoop","FULL_ARM64_GUEST_RUNNING_QMP")
                    val evidence=java.io.File(root,"frames")
                    check(evidence.mkdir())
                    val digests=linkedSetOf<String>()
                    var captured=0
                    val jitFile=java.io.File(root,"tcg-jit-samples.jsonl")
                    var jitSamples=0
                    var jitUnsupported=false
                    fun captureJit(sample:Int) {
                        if(!diagnostic || jitUnsupported)return
                        // Read-only, fixed HMP command through private QMP. Do not
                        // inspect guest memory, run guest shell commands, or change clocks.
                        try {
                            val response=commandReply("human-monitor-command",org.json.JSONObject().put("command-line","info jit")).getString("return")
                            val ok=response.contains("TB",ignoreCase=true) && response.contains("flush",ignoreCase=true)
                            jitFile.appendText(org.json.JSONObject().put("sample",sample).put("hostElapsedMs",SystemClock.elapsedRealtime()).put("recognized",ok).put("statistics",response.take(8192)).toString()+"\n")
                            if(ok)jitSamples++ else jitUnsupported=true
                        } catch(e:Exception) {
                            jitFile.appendText(org.json.JSONObject().put("sample",sample).put("recognized",false).put("error",e.javaClass.simpleName).toString()+"\n")
                            jitUnsupported=true
                        }
                        result.putInt("tcgJitSamples",jitSamples)
                    }
                    // Run 10's fourth Zygote starts at guest 904.95s and no
                    // boot action appears before the old 20-minute cutoff.
                    // Give the diagnostic guest 35 minutes even if the action
                    // never appears. Keep a 10-minute post-action observation
                    // when possible, bounded by a 45-minute absolute ceiling.
                    // Baseline remains 20 minutes; no stable boot inferred.
                    val serial=java.io.File(context.filesDir,"arm64-first-boot/guest-uart.log")
                    var serialOffset=0L
                    var incompleteLine=""
                    var firstBootSample=-1
                    var lastSample=if(diagnostic)70 else 40
                    var i=0
                    val observationStart=SystemClock.elapsedRealtime()
                    result.putInt("plannedLastSample",lastSample)
                    fun inspectBootAction(sample:Int) {
                        if(!diagnostic || firstBootSample>=0 || !serial.isFile)return
                        java.io.RandomAccessFile(serial,"r").use { file ->
                            check(file.length()>=serialOffset) { "Guest UART unexpectedly truncated" }
                            file.seek(serialOffset)
                            // Bound each read and retain an incomplete trailing line.
                            val count=minOf(file.length()-serialOffset,1024L*1024).toInt()
                            if(count==0)return
                            val data=ByteArray(count)
                            file.readFully(data)
                            serialOffset+=count
                            val lines=(incompleteLine+String(data,Charsets.UTF_8)).split('\n')
                            incompleteLine=lines.last().takeLast(4096)
                            if(lines.dropLast(1).any { line ->
                                Regex("^\\[\\s*\\d+(?:\\.\\d+)?\\].*init: processing action \\(sys\\.boot_completed=1\\) from ").containsMatchIn(line)
                            }) {
                                firstBootSample=sample
                                lastSample=minOf(90,maxOf(70,sample+20))
                                result.putInt("firstBootActionSample",sample)
                                result.putInt("plannedLastSample",lastSample)
                                result.putLong("bootActionObservedAtHostMs",SystemClock.elapsedRealtime()-observationStart)
                            }
                        }
                    }
                    try {
                        while(i<=lastSample) {
                            check(binder.isBinderAlive)
                            val state=command("query-status")
                            check(state.getBoolean("running")) { state.toString() }
                            val frame=call(binder,5) { reply ->
                                val generation=reply.readInt()
                                if(generation==0)null else Triple(generation,reply.readInt(),reply.readInt())
                            }
                            if(frame!=null) {
                                val current=java.io.File(root,"guest-frame.png")
                                check(current.length() in 1..(20L*1024*1024))
                                val bytes=current.readBytes()
                                val digest=java.security.MessageDigest.getInstance("SHA-256").digest(bytes)
                                    .joinToString("") { "%02x".format(it.toInt() and 255) }
                                if(digests.add(digest)) {
                                    java.io.File(evidence,"frame-"+i+".png").writeBytes(bytes)
                                    captured++
                                }
                            }
                            result.putInt("distinctGuestFrames",captured)
                            inspectBootAction(i)
                            if(i%10==0 || i==lastSample)captureJit(i)
                            result.putInt("lastObservedSample",i)
                            result.putLong("observationElapsedMs",SystemClock.elapsedRealtime()-observationStart)
                            if(firstBootSample>=0)result.putInt("postBootActionSamples",i-firstBootSample)
                            if(i<lastSample)SystemClock.sleep(30000)
                            i++
                        }
                        result.putString("bootActionObservedDuringCapture",(firstBootSample>=0).toString())
                        result.putString("postBootWindowComplete",(firstBootSample>=0 && i-1-firstBootSample>=20).toString())
                        check(captured>=2) { "No changing native guest framebuffer" }
                    } finally {
                        // This is a disposable first-boot observation, not a clean
                        // guest shutdown or persistence verification.
                        if(binder.isBinderAlive)command("quit")
                    }
                }
                // Native cleanup includes a complete hash checkpoint of the mutable
                // disk set. Allow this bounded storage flush to finish before death.
                check(died.await(180,TimeUnit.SECONDS))
                check(java.io.File(root,"native-clean-return.txt").readText()=="VM shutdown\n")
                check(Process.myPid()==hostPid && Process.myUid()==hostUid)
                result.putString("outcome","UNIFIED_APK_ARM64_QMP_AND_FRAMEBUFFER_OBSERVED")
            }
            result.putString("guestBootVerified","false")
            result.putString("persistentStorageVerified","false")
            result.putString("coldDiskReopenVerified","false")
            if(!diagnostic) {
                verifyColdDiskReopen(context,result.getInt("workerPid"),hostPid,hostUid,result)
            } else {
                result.putString("diskReopenStage","NOT_APPLICABLE_DIAGNOSTIC_FRESH_BOOT")
            }
        } catch(failure:Throwable) {
            result.putString("error",android.util.Log.getStackTraceString(failure))
        } finally {
            test.finish(if(result.containsKey("error"))Activity.RESULT_CANCELED else Activity.RESULT_OK,result)
        }
    }
    /**
     * Cold reopen of the baseline disk set in a fresh worker, without importing
     * any files. Checks real QEMU block devices while vCPUs are paused, then
     * shuts down the native loop. This is not Android app-data persistence.
     * Diagnostic-profile disks are intentionally not eligible for this gate.
     */
    private fun verifyColdDiskReopen(context:Context, firstPid:Int, hostPid:Int,
                                     hostUid:Int, result:Bundle) {
        val files=java.io.File(context.filesDir,"arm64-first-boot").canonicalFile
        val journal=java.io.File(files,"vm-lifecycle.txt")
        val before=journal.readText()
        check(before.startsWith("DRIVEBRIDGE_ARM64_STORAGE_V1\nNATIVE_RETURN\n"))
        result.putString("diskReopenStage","CHECKPOINT_PRESENT")
        val expected=mapOf("dbdisk0" to java.io.File(files,"vda.qcow2").canonicalPath,
            "dbdisk1" to java.io.File(files,"vdb.qcow2").canonicalPath)
        Connection(context).use { connection ->
            val binder=connection.connect()
            val identity=checkNotNull(transact(binder))
            check(identity.first!=firstPid && identity.first!=hostPid && identity.second==hostUid)
            result.putInt("reopenWorkerPid",identity.first)
            val died=CountDownLatch(1)
            binder.linkToDeath({died.countDown()},0)
            val socketPath=call(binder,6){reply->checkNotNull(reply.readString())}
            val root=checkNotNull(java.io.File(socketPath).parentFile).canonicalFile
            check(root.parentFile==context.cacheDir.canonicalFile &&
                  root.name.matches(Regex("arm64-resume-[0-9a-f-]{12}")) &&
                  java.io.File(root,"qmp.sock").canonicalPath==socketPath)
            result.putString("reopenRuntimeDirectory",root.name)
            val deadline=SystemClock.elapsedRealtime()+180000
            var socket:android.net.LocalSocket?=null
            while(SystemClock.elapsedRealtime()<deadline && binder.isBinderAlive) {
                val attempt=android.net.LocalSocket()
                try {
                    attempt.connect(android.net.LocalSocketAddress(socketPath,
                        android.net.LocalSocketAddress.Namespace.FILESYSTEM))
                    socket=attempt
                    break
                } catch(_:java.io.IOException) {
                    attempt.close()
                    SystemClock.sleep(500)
                }
            }
            checkNotNull(socket) { "Checkpointed VM did not expose QMP" }.use { qmp ->
                qmp.soTimeout=15000
                val input=qmp.inputStream.bufferedReader()
                val output=qmp.outputStream.bufferedWriter()
                fun receive()=org.json.JSONObject(checkNotNull(input.readLine()))
                check(receive().has("QMP"))
                var id=0
                fun command(name:String):Any {
                    val expectedId=++id
                    output.write(org.json.JSONObject().put("execute",name)
                        .put("id",expectedId).toString()+"\r\n")
                    output.flush()
                    repeat(100) {
                        val msg=receive()
                        if(msg.optInt("id",-1)==expectedId) {
                            check(!msg.has("error")) { msg.toString() }
                            return msg.get("return")
                        }
                    }
                    error("Missing cold-reopen QMP response: "+name)
                }
                command("qmp_capabilities")
                try {
                    val state=command("query-status") as org.json.JSONObject
                    check(!state.getBoolean("running") && state.getString("status")=="prelaunch")
                    val version=(command("query-version") as org.json.JSONObject).getJSONObject("qemu")
                    check(version.getInt("major")==11 && version.getInt("minor")==1 &&
                          version.getInt("micro")==3)
                    val blocks=command("query-block") as org.json.JSONArray
                    val found=linkedSetOf<String>()
                    for(i in 0 until blocks.length()) {
                        val block=blocks.getJSONObject(i)
                        val inserted=block.optJSONObject("inserted") ?: continue
                        val image=inserted.optJSONObject("image") ?: continue
                        val name=block.optString("device")
                        if(name !in expected)continue
                        check(image.getString("filename")==expected.getValue(name))
                        check(image.getString("format")=="qcow2" && !inserted.getBoolean("ro"))
                        check(found.add(name)) { "Duplicate guest disk: "+name }
                    }
                    check(found==expected.keys) { "Actual resumed disk mapping incomplete: "+found }
                    result.putInt("reopenedQcowDisks",found.size)
                    result.putString("diskReopenStage","ACTUAL_QMP_DISKS_VERIFIED")
                } finally {
                    if(binder.isBinderAlive)command("quit")
                }
            }
            check(died.await(180,TimeUnit.SECONDS) && !binder.isBinderAlive)
            check(java.io.File(root,"native-clean-return.txt").readText()=="VM shutdown\n")
            check(journal.readText().startsWith("DRIVEBRIDGE_ARM64_STORAGE_V1\nNATIVE_RETURN\n"))
            check(Process.myPid()==hostPid && Process.myUid()==hostUid)
            result.putString("diskReopenStage","COLD_REOPEN_AND_NATIVE_RETURN_VERIFIED")
            result.putString("coldDiskReopenVerified","true")
        }
    }

    private fun <T> call(binder:IBinder,offset:Int,decode:(Parcel)->T):T {
        val data=Parcel.obtain()
        val reply=Parcel.obtain()
        try {
            data.writeInterfaceToken("com.drivebridge.lab.IGuestProcess.v1")
            check(binder.transact(IBinder.FIRST_CALL_TRANSACTION+offset,data,reply,0))
            reply.readException()
            val value=decode(reply)
            reply.enforceNoDataAvail()
            return value
        } finally {data.recycle();reply.recycle()}
    }
    @JvmStatic fun run(test:Instrumentation){
        val result=Bundle()
        try{
            check(Build.HARDWARE in listOf("ranchu","goldfish") && Build.VERSION.SDK_INT==37)
            val context=test.targetContext
            val hostPid=Process.myPid()
            val hostUid=Process.myUid()
            val component=ComponentName(context.packageName,"com.headswap.desk.virtualguest.GuestProcessLabService")
            val info=context.packageManager.getServiceInfo(component,0)
            check(!info.exported && info.processName==context.packageName+":guest_vm_lab")
            var oldPid=0
            Connection(context).use { connection ->
                val binder=connection.connect()
                val first=checkNotNull(transact(binder))
                oldPid=first.first
                check(oldPid!=hostPid && first.second==hostUid && first.third==info.processName)
                val requireNative=test.context.assets.list("")?.contains("require-native-lab") == true
                if(requireNative) {
                    checkNative(binder)
                    result.putString("nativeLoad","PINNED_NATIVE_LIBRARIES_LOADED_NO_VM")
                }
                val died=CountDownLatch(1)
                binder.linkToDeath({died.countDown()},0)
                if(requireNative) {
                    verifyNativeLoop(binder,context,result)
                    result.putString("nativeLoop","QMP_11_1_3_PRELAUNCH_QUIT_VERIFIED")
                } else transact(binder,true)
                check(died.await(15,TimeUnit.SECONDS) && !binder.isBinderAlive)
                if(requireNative) check(java.io.File(context.cacheDir,"native-loop-lab/native-clean-return.txt").readText()=="VM shutdown\n") { "Native clean return not confirmed" }
                check(Process.myPid()==hostPid && Process.myUid()==hostUid)
            }
            Connection(context).use { connection ->
                val replacement=connection.connect()
                val next=checkNotNull(transact(replacement))
                check(next.first!=hostPid && next.first!=oldPid && next.second==hostUid && next.third==info.processName)
                check(Process.myPid()==hostPid)
                result.putInt("hostPid",hostPid)
                result.putInt("firstGuestPid",oldPid)
                result.putInt("replacementGuestPid",next.first)
            }
            result.putString("outcome","PRIVATE_GUEST_PROCESS_DEATH_AND_RESTART_VERIFIED")
        }catch(failure:Throwable){result.putString("error",android.util.Log.getStackTraceString(failure))}
        finally{test.finish(if(result.containsKey("error"))Activity.RESULT_CANCELED else Activity.RESULT_OK,result)}
    }
}
