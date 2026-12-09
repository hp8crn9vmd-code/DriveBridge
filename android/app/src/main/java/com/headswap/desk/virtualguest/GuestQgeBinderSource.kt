package com.headswap.desk.virtualguest

import android.graphics.Bitmap
import android.os.IBinder
import android.os.Parcel
import android.os.SharedMemory

/**
 * Experimental consumer of the signature-restricted QGE LAB binder.
 * Caller owns connection/death monitoring and must discard this instance on disconnect.
 * Uses a single bounded reusable bitmap and never maps writable memory.
 */
internal class GuestQgeBinderSource(private val remote: IBinder) : GuestFramebufferPump.Source, AutoCloseable {
    private val owner = Thread.currentThread()
    private var sequence = 0L
    private var generation = 0
    private var pending: SharedMemory? = null
    private var width = 0
    private var height = 0
    private var stride = 0
    private var closed = false
    private fun checkOwner() = check(Thread.currentThread() === owner)

    /** Poll at most at the negotiated cadence. Returns false if no new guest content. */
    fun refresh(): Boolean {
        checkOwner()
        check(!closed)
        pending?.close()
        pending = null
        val request=Parcel.obtain()
        val reply=Parcel.obtain()
        try {
            request.writeInterfaceToken("com.drivebridge.lab.IQgeFrame.v1")
            request.writeLong(sequence)
            check(remote.transact(IBinder.FIRST_CALL_TRANSACTION,request,reply,0))
            reply.readException()
            if(reply.readInt()==0) return false
            val next=reply.readLong()
            val w=reply.readInt()
            val h=reply.readInt()
            val row=reply.readInt()
            val memory=SharedMemory.CREATOR.createFromParcel(reply)
            try {
                require(next>sequence && w in 1..2048 && h in 1..2048 &&
                    row==w*4 && memory.size.toLong()==row.toLong()*h &&
                    memory.size<=16*1024*1024)
                pending=memory
                width=w;height=h;stride=row;sequence=next
                generation=if(generation==Int.MAX_VALUE)1 else generation+1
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
