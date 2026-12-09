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
        runArm64(files,runtime,nativeDir,false,false);
    }
    /** Explicit cold relaunch of a checkpointed private disk set. */
    public static void runArm64Resume(String files,String runtime,String nativeDir) throws Exception {
        runArm64(files,runtime,nativeDir,true,false);
    }
    public static void runArm64Diagnostic(String files,String runtime,String nativeDir) throws Exception {
        runArm64(files,runtime,nativeDir,false,true);
    }
    private static void runArm64(String files,String runtime,String nativeDir,boolean resume,boolean diagnostic) throws Exception {
        try(com.headswap.desk.virtualguest.GuestArm64StorageLease lease=
                com.headswap.desk.virtualguest.GuestArm64StorageLease.begin(
                        java.nio.file.Paths.get(files),java.nio.file.Paths.get(runtime),resume,diagnostic)) {
            runArm64WithLease(files,runtime,nativeDir,lease);
        }
    }
    private static void runArm64WithLease(String files,String runtime,String nativeDir,
            com.headswap.desk.virtualguest.GuestArm64StorageLease lease) throws Exception {
        String[] args=lease.arguments();
        File folder=new File(runtime);
        String lib=args[0];
        File nativeLibrary=new File(nativeDir,lib);
        if(!"libqemu-system-aarch64.so".equals(lib))
            throw new IllegalStateException("Unexpected ARM64 library name");
        // Android can load uncompressed native libraries directly from the APK.
        // nativeLibraryDir is then only a possible fallback, not proof of absence.
        // The upstream JNI loader first uses dlopen(lib_filename), then the path.
        System.loadLibrary("qube");
        try {
            System.loadLibrary("qemu-system-aarch64");
        } catch(UnsatisfiedLinkError failure) {
            throw new IllegalStateException("Packaged ARM64 QEMU could not be loaded",failure);
        }
        Log.i("GuestProcessLab","ARM64_NATIVE_LIBRARY_LOADED_BY_NAME extracted="+nativeLibrary.isFile());
        File log=new File(folder,"native-stdio.log");
        if(!log.createNewFile())throw new IllegalStateException("Existing native log");
        try(FileOutputStream nativeLog=new FileOutputStream(log)) {
            Os.dup2(nativeLog.getFD(),1);
            Os.dup2(nativeLog.getFD(),2);
            Log.i("GuestProcessLab","ARM64_VERIFIED_NATIVE_START_ENTER");
            String result=new VMExecutor().start(files+"/",runtime+"/",lib,nativeLibrary.getAbsolutePath(),args);
            Log.i("GuestProcessLab","ARM64_NATIVE_START_RETURN: "+result);
            if(!"VM shutdown".equals(result))throw new IllegalStateException("QEMU returned "+result);
            // Only the real native return can authorize a storage checkpoint.
            // QEMU quit is NOT equivalent to an orderly guest Android shutdown.
            lease.recordNativeReturn();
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
