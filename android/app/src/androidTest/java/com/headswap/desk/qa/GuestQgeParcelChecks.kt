package com.headswap.desk.qa

import android.graphics.Bitmap
import android.graphics.Color
import android.os.Binder
import android.os.IBinder
import android.os.Parcel
import android.os.SharedMemory
import android.system.OsConstants
import com.headswap.desk.virtualguest.GuestQgeBinderSource

/**
 * Android runtime contract using real SharedMemory and local Binder parcels.
 * A controlled local peer is not evidence of cross-process QEMU operation.
 */
internal object GuestQgeParcelChecks {
    private class Peer : Binder(), AutoCloseable {
        val image = Bitmap.createBitmap(8, 4, Bitmap.Config.ARGB_8888)
        val memory = SharedMemory.create("db-qge-parcel-test", image.rowBytes * image.height)
        var status = 1
        var sequence = 1L
        var width = image.width
        var height = image.height
        var stride = image.rowBytes
        var trailing = false
        var lastSeen = -1L

        init {
            image.eraseColor(Color.CYAN)
            val mapped = memory.mapReadWrite()
            try { image.copyPixelsToBuffer(mapped) }
            finally { SharedMemory.unmap(mapped) }
            check(memory.setProtect(OsConstants.PROT_READ))
        }

        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            if (code != IBinder.FIRST_CALL_TRANSACTION || reply == null)
                return super.onTransact(code, data, reply, flags)
            data.enforceInterface("com.drivebridge.lab.IQgeFrame.v1")
            lastSeen = data.readLong()
            data.enforceNoDataAvail()
            reply.writeNoException()
            reply.writeInt(status)
            if (status == 1) {
                reply.writeLong(sequence)
                reply.writeInt(width)
                reply.writeInt(height)
                reply.writeInt(stride)
                memory.writeToParcel(reply, 0)
            }
            if (trailing) reply.writeInt(123)
            return true
        }

        override fun close() {
            memory.close()
            image.recycle()
        }
    }

    fun run(): String {
        var passed = 0
        fun pass() { passed++ }
        fun rejected(block: () -> Unit) {
            var failure = false
            try { block() } catch (_: Exception) { failure = true }
            check(failure) { "Malformed reply unexpectedly accepted" }
            pass()
        }
        Peer().use { peer ->
            // Prove the publisher's read-only seal is enforced by Android.
            val attempt = runCatching { peer.memory.mapReadWrite() }
            attempt.getOrNull()?.let { SharedMemory.unmap(it) }
            check(attempt.isFailure)
            pass()
            GuestQgeBinderSource(peer).use { source ->
                val bitmap = Bitmap.createBitmap(8, 4, Bitmap.Config.ARGB_8888)
                try {
                    check(source.refresh() && peer.lastSeen == 0L)
                    check(source.size().width == 8 && source.size().height == 4)
                    check(source.copyFrame(bitmap) == 1)
                    check((0 until 8).all { x -> (0 until 4).all { y -> bitmap.getPixel(x,y)==Color.CYAN } })
                    pass()
                    check(source.copyFrame(bitmap) == 0)
                    pass()
                    peer.status = 0
                    check(!source.refresh() && peer.lastSeen == 1L)
                    pass()
                    peer.status = 2
                    rejected { source.refresh() }
                    peer.status = 1
                    rejected { source.refresh() } // stale sequence
                    peer.sequence = 2L
                    peer.stride = 36
                    rejected { source.refresh() } // wrong stride
                    peer.stride = peer.image.rowBytes
                    peer.trailing = true
                    rejected { source.refresh() } // unexpected parcel bytes
                    peer.trailing = false
                    peer.sequence = 1L
                    bitmap.eraseColor(Color.BLACK)
                    check(source.refresh(includeCurrent = true) && peer.lastSeen == 0L)
                    check(source.copyFrame(bitmap) == 1 && bitmap.getPixel(0,0) == Color.CYAN)
                    pass()
                    peer.width = 4
                    peer.height = 8
                    peer.stride = 16
                    rejected { source.refresh(includeCurrent = true) } // same sequence, different layout
                    peer.width = peer.image.width
                    peer.height = peer.image.height
                    peer.stride = peer.image.rowBytes
                    peer.sequence = 2L
                    check(source.refresh() && peer.lastSeen == 1L && source.copyFrame(bitmap) == 2)
                    pass()
                    peer.sequence = 1L
                    rejected { source.refresh(includeCurrent = true) } // replay cannot rewind
                    peer.status = 0
                    check(!source.refresh(includeCurrent = true) && source.copyFrame(bitmap) == 0)
                    pass()
                } finally { bitmap.recycle() }
            }
        }
        check(passed == 13)
        return "PASS 13/13"
    }
}
