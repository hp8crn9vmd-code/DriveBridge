package com.max2idea.android.qube.jni;

import java.io.File;

/**
 * Minimal DriveBridge LAB adapter for the pinned upstream native VMExecutor ABI.
 * No storage access framework, external disk, network, guest image or UI.
 * Original native library remains unmodified. Run only in disposable worker.
 */
public final class VMExecutor {
    private native String start(String storageDir,String baseDir,String library,String path,Object[] args);
    public int get_fd(String path) { return -1; }
    public int close_fd(int fd) { return -1; }

    public static void runLab(String root,String nativeDir) {
        System.loadLibrary("qube");
        File folder=new File(root);
        if(!folder.isDirectory() || root.length()>100 || root.contains(","))
            throw new IllegalArgumentException("Invalid private LAB directory");
        String base=root+"/";
        String lib="libqemu-system-aarch64.so";
        String[] args={lib,"-machine","none","-accel","tcg","-m","128","-nodefaults",
            "-display","none","-nic","none","-S","-qmp","unix:"+base+"qmp.sock,server=on,wait=off",
            "-monitor","none","-serial","none"};
        String result=new VMExecutor().start(base,base,lib,new File(nativeDir,lib).getAbsolutePath(),args);
        if(!"VM shutdown".equals(result))throw new IllegalStateException("QEMU returned "+result);
    }
}
