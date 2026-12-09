package com.max2idea.android.qube.jni;

import java.io.File;
import java.io.FileOutputStream;
import android.system.Os;
import android.util.Log;

/**
 * Minimal DriveBridge LAB adapter for the pinned upstream native VMExecutor ABI.
 * No storage access framework, external disk, network, guest image or UI.
 * Original native library remains unmodified. Run only in disposable worker.
 */
public final class VMExecutor {
    private native String start(String storageDir,String baseDir,String library,String path,Object[] args);
    public int get_fd(String path) { return -1; }
    public int close_fd(int fd) { return -1; }

    public static void runLab(String root,String nativeDir) throws Exception {
        System.loadLibrary("qube");
        File folder=new File(root);
        if(!folder.isDirectory() || root.length()>100 || root.contains(","))
            throw new IllegalArgumentException("Invalid private LAB directory");
        String base=root+"/";
        String lib="libqemu-system-aarch64.so";
        String[] args={lib,"-machine","none","-accel","tcg","-m","128","-nodefaults",
            "-display","none","-nic","none","-S","-qmp","unix:"+base+"qmp.sock,server=on,wait=off",
            "-monitor","none","-serial","none"};
        // These are private disposable CI files. Redirect only this dedicated worker's
        // standard streams, so errors before QMP initialization remain observable.
        try(FileOutputStream nativeLog=new FileOutputStream(new File(folder,"native-stdio.log"))) {
            Os.dup2(nativeLog.getFD(),1);
            Os.dup2(nativeLog.getFD(),2);
            Log.i("GuestProcessLab","NATIVE_START_ENTER");
            String result=new VMExecutor().start(base,base,lib,new File(nativeDir,lib).getAbsolutePath(),args);
            Log.i("GuestProcessLab","NATIVE_START_RETURN: "+result);
            if(!"VM shutdown".equals(result))throw new IllegalStateException("QEMU returned "+result);
            try(FileOutputStream done=new FileOutputStream(new File(folder,"native-clean-return.txt"))) {
                done.write("VM shutdown\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
                done.getFD().sync();
            }
        }
    }
}
