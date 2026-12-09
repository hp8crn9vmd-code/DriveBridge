package com.headswap.desk.qa

import android.app.Activity
import android.app.Instrumentation
import android.content.*
import android.graphics.Bitmap
import android.os.*
import com.headswap.desk.aa.AaTranscoder
import com.headswap.desk.aa.TranscodeOutput
import com.headswap.desk.virtualguest.*
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/** Real cross-process guest pixels, while the QGE LAB activity remains visible. */
internal object GuestQgeLiveProbe {
    @JvmStatic fun run(test: Instrumentation) {
        val result=Bundle()
        val context=test.targetContext
        val binder=AtomicReference<IBinder?>()
        val connected=CountDownLatch(1)
        val connection=object:ServiceConnection {
            override fun onServiceConnected(name:ComponentName, service:IBinder) { binder.set(service);connected.countDown() }
            override fun onServiceDisconnected(name:ComponentName) { binder.set(null) }
            override fun onBindingDied(name:ComponentName) { binder.set(null);connected.countDown() }
            override fun onNullBinding(name:ComponentName) { connected.countDown() }
        }
        var bound=false
        try {
            check(Build.HARDWARE in listOf("ranchu","goldfish") && Build.VERSION.SDK_INT==37)
            bound=context.bindService(Intent().setComponent(ComponentName("com.qubevm.main.lab",
                "com.max2idea.android.qube.main.DriveBridgeFrameLabService")),connection,Context.BIND_AUTO_CREATE)
            check(bound && connected.await(15,TimeUnit.SECONDS))
            val remote=checkNotNull(binder.get())
            val stream=ByteArrayOutputStream()
            val lock=Any()
            val error=AtomicReference<String?>()
            val frames=AtomicInteger()
            val configs=AtomicInteger()
            fun append(bytes:ByteArray)=synchronized(lock){
                check(stream.size()+bytes.size<=8*1024*1024)
                stream.write(bytes)
            }
            val output=object:TranscodeOutput{
                override fun onEncoderConfig(csd:ByteArray){if(csd.isNotEmpty()){append(csd);configs.incrementAndGet()}}
                override fun onEncoderFrame(data:ByteArray,key:Boolean)=Unit
                override fun onEncoderFrameAt(data:ByteArray,key:Boolean,presentationUs:Long){
                    if(data.isNotEmpty()){append(data);frames.incrementAndGet()}
                }
                override fun onTranscodeError(msg:String){error.set(msg)}
                override fun onNeedAaKeyFrame()=Unit
            }
            val codec=AaTranscoder(640,480,5,1_500_000,output,tuning="repeat=10000000",
                srcWidth=640,srcHeight=480,directSurface=true)
            var captured=0
            try {
                codec.start()
                GuestQgeBinderSource(remote).use { source ->
                    val recording=object:GuestFramebufferPump.Source{
                        override fun size()=source.size()
                        override fun copyFrame(target:Bitmap):Int{
                            val generation=source.copyFrame(target)
                            if(generation!=0 && captured<3){
                                File(context.filesDir,"qge-live-source-$captured.png").outputStream().use {
                                    check(target.compress(Bitmap.CompressFormat.PNG,100,it))
                                }
                                captured++
                            }
                            return generation
                        }
                    }
                    GuestFramebufferPump(recording,GuestBitmapSurfaceWriter(checkNotNull(codec.surfaceInput).surface)).use { pump ->
                        val deadline=SystemClock.elapsedRealtime()+40000
                        while(SystemClock.elapsedRealtime()<deadline && captured<3){
                            check(binder.get()===remote && remote.isBinderAlive && error.get()==null)
                            if(source.refresh()) check(pump.pull(true)==GuestFramebufferPump.Result.PUBLISHED)
                            SystemClock.sleep(350)
                        }
                        check(captured>0) { "No actual QGE frame received over Binder" }
                        SystemClock.sleep(1000)
                    }
                }
            } finally {codec.stop()}
            check(frames.get()>0 && configs.get()>0 && error.get()==null)
            val bytes=synchronized(lock){stream.toByteArray()}
            File(context.filesDir,"qge-live.h264").writeBytes(bytes)
            result.putInt("liveSources",captured)
            result.putInt("encodedFrames",frames.get())
            result.putString("outcome","QGE_LIVE_BINDER_ENCODED_REQUIRES_DECODE")
        } catch(failure:Throwable){
            result.putString("error",android.util.Log.getStackTraceString(failure))
        } finally{
            if(bound)context.unbindService(connection)
            test.finish(if(result.containsKey("error"))Activity.RESULT_CANCELED else Activity.RESULT_OK,result)
        }
    }
}
