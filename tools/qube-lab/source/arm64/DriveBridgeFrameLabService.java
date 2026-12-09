package com.max2idea.android.qube.main;

import android.app.Service;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;
import android.os.SharedMemory;
import android.os.SystemClock;
import android.system.OsConstants;

/**
 * Disposable cross-ABI CI bridge. Latest-only, bounded, immutable guest pixels.
 * No screen capture permission, filesystem export, network or input injection.
 * Main-thread publication is enabled only while an explicit authorized client polls.
 */
public final class DriveBridgeFrameLabService extends Service {
    private static final String DESCRIPTOR = "com.drivebridge.lab.IQgeFrame.v1";
    private static final int READ = IBinder.FIRST_CALL_TRANSACTION;
    private static final String CONSUMER = "com.headswap.desk";
    private static final String PERMISSION = "com.drivebridge.lab.permission.READ_QGE";
    private static final Object LOCK = new Object();
    private static long requestedAt = -1, publishedAt = -1, sequence;
    private static SharedMemory latest;
    private static int width, height, stride, nativeGeneration;
    private static Object owner;

    public static void publish(Object activity, Bitmap bitmap, int generation) {
        if (bitmap == null || bitmap.isRecycled() || bitmap.getConfig() != Bitmap.Config.ARGB_8888) return;
        synchronized (LOCK) {
            final long now = SystemClock.elapsedRealtime();
            if (requestedAt < 0 || now-requestedAt > 1500 || (publishedAt >= 0 && now-publishedAt < 250)) return;
            int w=bitmap.getWidth(), h=bitmap.getHeight(), row=bitmap.getRowBytes();
            if (latest!=null && owner==activity && generation==nativeGeneration && w==width && h==height) {
                publishedAt=now; return;
            }
            long bytes=(long)row*h;
            if (w<1 || h<1 || w>2048 || h>2048 || row<w*4 || bytes>16*1024*1024L) return;
            SharedMemory next=null;
            try {
                next=SharedMemory.create("db-qge-frame", (int)bytes);
                java.nio.ByteBuffer buffer=next.mapReadWrite();
                try { bitmap.copyPixelsToBuffer(buffer); }
                finally { SharedMemory.unmap(buffer); }
                if (!next.setProtect(OsConstants.PROT_READ)) throw new IllegalStateException("Cannot seal read-only frame");
                if (latest != null) latest.close();
                latest=next; next=null;
                width=w;height=h;stride=row;owner=activity;publishedAt=now;nativeGeneration=generation;
                sequence++;
            } catch (Exception e) {
                android.util.Log.w("DriveBridgeFrameLab","Frame publication failed",e);
            } finally { if(next!=null)next.close(); }
        }
    }

    public static void revoke(Object activity) {
        synchronized(LOCK) {
            if (owner!=activity) return;
            if(latest!=null) latest.close();
            latest=null; owner=null; publishedAt=-1; requestedAt=-1;
        }
    }

    private void authorize() {
        enforceCallingPermission(PERMISSION,"Signature permission required");
        int uid=Binder.getCallingUid();
        String[] names=getPackageManager().getPackagesForUid(uid);
        if (names==null || names.length!=1 || !CONSUMER.equals(names[0]) ||
            getPackageManager().checkSignatures(uid,android.os.Process.myUid())!=PackageManager.SIGNATURE_MATCH)
            throw new SecurityException("Unexpected LAB consumer");
        if (!"com.qubevm.main.lab".equals(getPackageName()) ||
            (getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE)==0)
            throw new SecurityException("Debug LAB only");
    }

    private final Binder endpoint=new Binder() {
        @Override protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) throws RemoteException {
            if(code==INTERFACE_TRANSACTION){reply.writeString(DESCRIPTOR);return true;}
            if(code!=READ)return super.onTransact(code,data,reply,flags);
            authorize();
            data.enforceInterface(DESCRIPTOR);
            long seen=data.readLong();
            data.enforceNoDataAvail();
            synchronized(LOCK) {
                long now=SystemClock.elapsedRealtime();
                requestedAt=now;
                reply.writeNoException();
                if(latest==null || seen==sequence || publishedAt<0 || now-publishedAt>1500){
                    reply.writeInt(0);return true;
                }
                reply.writeInt(1);
                reply.writeLong(sequence);
                reply.writeInt(width);reply.writeInt(height);reply.writeInt(stride);
                latest.writeToParcel(reply,0);
            }
            return true;
        }
    };
    @Override public IBinder onBind(Intent intent){return endpoint;}
    @Override public boolean onUnbind(Intent intent){
        synchronized(LOCK){if(latest!=null)latest.close();latest=null;owner=null;requestedAt=-1;publishedAt=-1;}
        return false;
    }
}
