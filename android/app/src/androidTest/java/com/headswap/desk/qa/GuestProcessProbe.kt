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
                transact(binder,true)
                check(died.await(15,TimeUnit.SECONDS) && !binder.isBinderAlive)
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
