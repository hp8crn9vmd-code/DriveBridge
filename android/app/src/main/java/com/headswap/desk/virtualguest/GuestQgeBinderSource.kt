package com.headswap.desk.virtualguest

import android.graphics.Bitmap
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.PermissionInfo
import android.os.IBinder
import android.os.Parcel
import android.os.SharedMemory

/**
 * Experimental consumer of the signature-restricted QGE LAB binder.
 * Caller owns connection/death monitoring and must discard this instance on disconnect.
 * Uses a single bounded reusable bitmap and never maps writable memory.
 */
internal class GuestQgeBinderSource(private val remote: IBinder) : GuestFramebufferPump.Source, AutoCloseable {
    companion object {
        private const val PACKAGE = "com.qubevm.main.lab"
        private const val SERVICE = "com.max2idea.android.qube.main.DriveBridgeFrameLabService"
        private const val PERMISSION = "com.drivebridge.lab.permission.READ_QGE"

        /** Fail closed before binding to any cross-process LAB endpoint. */
        fun verifiedBindIntent(context: Context): Intent {
            val pm = context.packageManager
            val component = ComponentName(PACKAGE, SERVICE)
            val info = pm.getServiceInfo(component, 0)
            val permission = pm.getPermissionInfo(PERMISSION, 0)
            check(context.packageName == "com.headswap.desk" &&
                context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0 &&
                info.packageName == PACKAGE && info.name == SERVICE &&
                info.enabled && info.exported && info.permission == PERMISSION &&
                info.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0 &&
                permission.packageName == PACKAGE &&
                permission.protection == PermissionInfo.PROTECTION_SIGNATURE &&
                pm.checkSignatures(context.packageName, PACKAGE) == PackageManager.SIGNATURE_MATCH &&
                context.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED) {
                "Unverified QGE LAB endpoint"
            }
            return Intent().setComponent(component)
        }
    }
    private val owner = Thread.currentThread()
    private var sequence = 0L
    private var generation = 0
    private var pending: SharedMemory? = null
    private var width = 0
    private var height = 0
    private var stride = 0
    private var closed = false
    private fun checkOwner() = check(Thread.currentThread() === owner)

    /**
     * Poll at most at the negotiated cadence. A resumed output may explicitly
     * request the current frame before its first pull, even on a static screen.
     */
    fun refresh(includeCurrent: Boolean = false): Boolean {
        checkOwner()
        check(!closed)
        pending?.close()
        pending = null
        val request=Parcel.obtain()
        val reply=Parcel.obtain()
        try {
            request.writeInterfaceToken("com.drivebridge.lab.IQgeFrame.v1")
            request.writeLong(if (includeCurrent) 0L else sequence)
            check(remote.transact(IBinder.FIRST_CALL_TRANSACTION,request,reply,0))
            reply.readException()
            if (!GuestFrameHeader.hasFrame(reply.readInt())) {
                reply.enforceNoDataAvail()
                return false
            }
            val next=reply.readLong()
            val w=reply.readInt()
            val h=reply.readInt()
            val row=reply.readInt()
            val memory=SharedMemory.CREATOR.createFromParcel(reply)
            try {
                GuestFrameHeader.validate(sequence,next,w,h,row,memory.size.toLong(),includeCurrent)
                reply.enforceNoDataAvail()
                if (next == sequence) {
                    check(w == width && h == height && row == stride) { "Current frame dimensions changed" }
                } else {
                    generation=if(generation==Int.MAX_VALUE)1 else generation+1
                }
                pending=memory
                width=w;height=h;stride=row;sequence=next
                return true
            } catch(failure: Throwable) {
                memory.close()
                throw failure
            }
        } finally {
            request.recycle()
            reply.recycle()
        }
    }

    override fun size(): GuestFramebufferPump.Size {
        checkOwner()
        return GuestFramebufferPump.Size(width,height)
    }
    override fun copyFrame(target: Bitmap): Int {
        checkOwner()
        val memory=pending ?: return 0
        require(target.width==width && target.height==height && target.rowBytes==stride &&
            target.config==Bitmap.Config.ARGB_8888)
        val mapped=memory.mapReadOnly()
        try { target.copyPixelsFromBuffer(mapped) }
        finally { SharedMemory.unmap(mapped); memory.close(); pending=null }
        return generation
    }
    override fun close() {
        checkOwner()
        closed=true
        pending?.close()
        pending=null
        width=0;height=0
    }
}
