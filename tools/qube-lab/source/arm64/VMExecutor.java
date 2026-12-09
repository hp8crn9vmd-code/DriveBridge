package com.max2idea.android.qube.jni;

import java.io.File;
import java.io.FileOutputStream;
import android.system.Os;
import android.util.Log;

/**
 * Minimal DriveBridge LAB adapter for the pinned upstream native VMExecutor ABI.
 * Empty-machine probe and verified first-boot entry; private inputs only.
 * Original native library remains unmodified. Run only in disposable worker.
 */
public final class VMExecutor {
    private native String start(String storageDir,String baseDir,String library,String path,Object[] args);
    public int get_fd(String path) { return -1; }
    public int close_fd(int fd) { return -1; }

    /**
     * Full-system first boot, distinct from the empty native-loop probe.
     * Only the fixed, hash-verified ARM64 inputs are accepted, never caller arguments.
     * The service must own both directories for the lifetime of this process.
     */
    public static void runArm64FirstBoot(String files,String runtime,String nativeDir) throws Exception {
        String[] args=com.headswap.desk.virtualguest.GuestArm64FirstBoot.verifiedArguments(
                java.nio.file.Paths.get(files),java.nio.file.Paths.get(runtime));
        File folder=new File(runtime);
        String lib=args[0];
        File nativeLibrary=new File(nativeDir,lib);
        if(!"libqemu-system-aarch64.so".equals(lib) || !nativeLibrary.isFile())
            throw new IllegalStateException("Pinned ARM64 library missing");
        System.loadLibrary("qube");
        File log=new File(folder,"native-stdio.log");
        if(!log.createNewFile())throw new IllegalStateException("Existing native log");
        try(FileOutputStream nativeLog=new FileOutputStream(log)) {
            Os.dup2(nativeLog.getFD(),1);
            Os.dup2(nativeLog.getFD(),2);
            Log.i("GuestProcessLab","ARM64_VERIFIED_NATIVE_START_ENTER");
            String result=new VMExecutor().start(files+"/",runtime+"/",lib,nativeLibrary.getAbsolutePath(),args);
            Log.i("GuestProcessLab","ARM64_NATIVE_START_RETURN: "+result);
            if(!"VM shutdown".equals(result))throw new IllegalStateException("QEMU returned "+result);
            File done=new File(folder,"native-clean-return.txt");
            if(!done.createNewFile())throw new IllegalStateException("Existing exit record");
            try(FileOutputStream out=new FileOutputStream(done)) {
                out.write("VM shutdown\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
                out.getFD().sync();
            }
        }
    }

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
