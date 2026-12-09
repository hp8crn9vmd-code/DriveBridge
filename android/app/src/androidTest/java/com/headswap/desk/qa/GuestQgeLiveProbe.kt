package com.headswap.desk.qa

import android.app.Activity
import android.app.Instrumentation
import android.content.*
import android.graphics.Bitmap
import android.os.*
import com.headswap.desk.virtualguest.*
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/** Real cross-process guest pixels delivered through CarLife while QGE remains visible. */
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
            bound=context.bindService(GuestQgeBinderSource.verifiedBindIntent(context),connection,Context.BIND_AUTO_CREATE)
            check(bound && connected.await(15,TimeUnit.SECONDS))
            val remote=checkNotNull(binder.get())
            var captured=0
            val packets = GuestQgeBinderSource(remote).use { source ->
                val deadline=SystemClock.elapsedRealtime()+40000
                fun refresh(): Boolean {
                    check(binder.get()===remote && remote.isBinderAlive)
                    return source.refresh()
                }
                var available=refresh()
                while(!available && SystemClock.elapsedRealtime()<deadline){
                    SystemClock.sleep(350)
                    available=refresh()
                }
                check(available) { "No actual QGE frame received over Binder" }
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
                GuestCarLifeReplay.record(File(context.filesDir,"qge-live.h264")) { surface, _ ->
                    GuestFramebufferPump(recording,GuestBitmapSurfaceWriter(surface)).use { pump ->
                        check(pump.pull(true)==GuestFramebufferPump.Result.PUBLISHED)
                        while(SystemClock.elapsedRealtime()<deadline && captured<3){
                            SystemClock.sleep(350)
                            if(refresh()) check(pump.pull(true)==GuestFramebufferPump.Result.PUBLISHED)
                        }
                        SystemClock.sleep(1000)
                    }
                }
            }
            result.putInt("liveSources",captured)
            result.putInt("carLifeVideoPackets",packets)
            result.putString("outcome","QGE_LIVE_CARLIFE_ENCODED_REQUIRES_DECODE")
        } catch(failure:Throwable){
            result.putString("error",android.util.Log.getStackTraceString(failure))
        } finally{
            if(bound)context.unbindService(connection)
            test.finish(if(result.containsKey("error"))Activity.RESULT_CANCELED else Activity.RESULT_OK,result)
        }
    }
}
