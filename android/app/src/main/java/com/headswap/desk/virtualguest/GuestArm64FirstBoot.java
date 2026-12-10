package com.headswap.desk.virtualguest;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.LinkOption;
import java.io.InputStream;
import java.io.IOException;
import java.security.MessageDigest;

/** First-boot ARM64 LAB inputs only. Mutable guest disks must use a separate resume gate. */
public final class GuestArm64FirstBoot {
    private GuestArm64FirstBoot() {}
    private static final String LIB = "libqemu-system-aarch64.so";
    private static final String[] NAMES={"vda.qcow2","vdb.qcow2","uefi-code.fd","uefi-vars.fd"};
    private static final long[] LENGTHS={2230714368L,196864L,67108864L,67108864L};
    private static final String[] DIGESTS={
        "f65e2a3b878b211d6dacec4a18398cc791d8a411c9a82446c9a61f6f9c3627ef",
        "de001102cbc8ff7aa8eb6c69d750cf22b94104935a0de6277ec5f24509927745",
        "87881a90c57a8526e87415d33ccdb5babef9161f7fdad1bbc277e8c7fbf54482",
        "b3b855c5a80310168051164986855692d1bdb06e67619856177965cd87c6774f"};

    static Path directory(Path root) throws IOException {
        if(!root.isAbsolute() || !root.normalize().equals(root) ||
                !root.toRealPath().equals(root) ||
                !Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS))
            throw new IOException("Expected canonical private LAB directory");
        if(root.toString().length()>95 || root.toString().contains(",") ||
                root.toString().contains("\n") || root.toString().contains("\r"))
            throw new IOException("Unsafe native argument path");
        return root;
    }
    static void verify(Path root,String name,long length,String expected) throws Exception {
        Path file=root.resolve(name);
        if(!file.getParent().equals(root) ||
                !Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS) || Files.size(file)!=length)
            throw new IOException("Invalid first-boot input: "+name);
        MessageDigest sha=MessageDigest.getInstance("SHA-256");
        try(InputStream stream=Files.newInputStream(file,LinkOption.NOFOLLOW_LINKS)){
            byte[] buffer=new byte[1024*1024]; long read=0;
            for(int n;(n=stream.read(buffer))!=-1;){
                read+=n;
                if(read>length)throw new IOException("Input grew during verification");
                sha.update(buffer,0,n);
            }
            if(read!=length)throw new IOException("Truncated input");
        }
        // Avoid java.util.HexFormat: Android API support differs from desktop Java.
        StringBuilder actual=new StringBuilder(64);
        for(byte b:sha.digest())actual.append(String.format(java.util.Locale.ROOT,"%02x",b&255));
        if(!actual.toString().equals(expected))throw new IOException("Digest mismatch: "+name);
    }
    /** Run only before the first launch, on a private directory owned exclusively by the VM worker. */
    public static String[] verifiedArguments(Path privateFiles,Path privateCache) throws Exception {
        return verifiedArguments(privateFiles,privateCache,false);
    }
    static String[] verifiedArguments(Path privateFiles,Path privateCache,boolean diagnostic) throws Exception {
        Path files=directory(privateFiles);
        Path cache=directory(privateCache);
        if(files.equals(cache) || files.startsWith(cache) || cache.startsWith(files))
            throw new IOException("Separate data and runtime directories required");
        for(int i=0;i<NAMES.length;i++)verify(files,NAMES[i],LENGTHS[i],DIGESTS[i]);
        return arguments(files,cache,files.resolve("guest-uart.log"),diagnostic);
    }
    // Only the immutable firmware is compared to its original digest on resume.
    static void verifyImmutableFirmware(Path files) throws Exception {
        verify(files,NAMES[2],LENGTHS[2],DIGESTS[2]);
    }
    static String[] resumeArguments(Path files,Path cache) throws IOException {
        return arguments(files,cache,cache.resolve("guest-uart.log"),false);
    }
    // Kept package-private: tests exercise argument construction without faking pinned input hashes.
    static String[] arguments(Path files,Path cache) throws IOException {
        return arguments(files,cache,files.resolve("guest-uart.log"),false);
    }
    static String[] diagnosticArguments(Path files,Path cache) throws IOException {
        return arguments(files,cache,files.resolve("guest-uart.log"),true);
    }
    private static String[] arguments(Path files,Path cache,Path serial,boolean diagnostic) throws IOException {
        directory(files);directory(cache);
        if(files.equals(cache) || files.startsWith(cache) || cache.startsWith(files))
            throw new IOException("Separate data and runtime directories required");
        Path socket=cache.resolve("qmp.sock");
        Path androidLog=cache.resolve("guest-android-logcat.log");
        if(socket.toString().length()>=104 || Files.exists(socket,LinkOption.NOFOLLOW_LINKS)
                || Files.exists(serial,LinkOption.NOFOLLOW_LINKS)
                || Files.exists(androidLog,LinkOption.NOFOLLOW_LINKS))
            throw new IOException("Stale or invalid runtime endpoint");
        return new String[]{LIB,"-machine",diagnostic?"virt,gic-version=3,highmem=on":"virt,gic-version=3,highmem=off",
            // Controlled diagnostic change only; the physical-phone baseline is unchanged.
            "-accel",diagnostic?"tcg,thread=multi,tb-size=512":"tcg,thread=multi","-cpu","cortex-a76","-smp",diagnostic?"4":"2","-m",diagnostic?"4096":"2048",
            "-nodefaults","-display","qube-qge","-device","virtio-gpu-pci",
            "-device","qemu-xhci","-device","usb-kbd","-device","usb-tablet",
            "-device","virtio-rng-pci","-device","virtio-serial-pci,id=dbserial",
            // Run 7's original boot config specifies console=hvc0 and
            // seriallogging=hvc1. The console device had no attached ports.
            // Provide hvc0 with a null backend (no host shell or input path)
            // and hvc1 with a private output-only logcat file.
            "-chardev","null,id=dbguestconsole",
            "-device","virtconsole,bus=dbserial.0,nr=0,chardev=dbguestconsole",
            "-chardev","file,id=dbguestlog,path="+androidLog,
            "-device","virtconsole,bus=dbserial.0,nr=1,chardev=dbguestlog",
            "-drive","if=none,format=qcow2,id=dbdisk0,file="+files.resolve(NAMES[0]),
            "-device","virtio-blk-pci,drive=dbdisk0,bootindex=0",
            "-drive","if=none,format=qcow2,id=dbdisk1,file="+files.resolve(NAMES[1]),
            "-device","virtio-blk-pci,drive=dbdisk1,bootindex=1",
            "-drive","if=pflash,unit=0,format=raw,readonly=on,file="+files.resolve(NAMES[2]),
            "-drive","if=pflash,unit=1,format=raw,file="+files.resolve(NAMES[3]),
            "-L",cache+"/","-nic","none","-audiodev","none,id=dbnone",
            // Hold vCPUs until the private QMP control channel is verified.
            "-S","-qmp","unix:"+socket+",server=on,wait=off","-monitor","none",
            "-serial","file:"+serial,"-no-reboot"};
    }
}
