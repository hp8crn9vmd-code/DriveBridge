package com.headswap.desk.virtualguest;

import android.content.Context;
import android.net.Uri;
import java.io.*;
import java.nio.channels.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.*;

/** Explicit, debug-only SAF import of the pinned Android 17 ARM64 image. */
final class GuestArm64Import {
    private static final long ARCHIVE_SIZE=1122574226L;
    private static final String ARCHIVE_SHA="a3f70a6fb2b354fe15a18daeaaeae55617d0436c5e4a1e40b710adf51fcc2480";
    private static final long RESERVE=5L*1024*1024*1024;
    private static final String ROOT="arm64-first-boot";
    private static final Set<String> STAGING_FILES=Set.of("source.zip","vda.qcow2","vdb.qcow2","uefi-code.fd","uefi-vars.fd");
    interface Progress { void update(String phase, long done, long total); }
    private GuestArm64Import() {}

    private static void require(boolean value,String message) throws IOException {
        if(!value)throw new IOException(message);
    }
    private static void active(AtomicBoolean cancelled) throws IOException {
        require(!cancelled.get(),"Import cancelled");
    }
    private static void copy(InputStream source,Path destination,long size,String expected,
                             AtomicBoolean cancelled,Progress progress,String phase) throws Exception {
        MessageDigest sha=MessageDigest.getInstance("SHA-256");
        long count=0,last=0;
        try(InputStream input=source;
            FileChannel out=FileChannel.open(destination,StandardOpenOption.CREATE_NEW,
                    StandardOpenOption.WRITE,LinkOption.NOFOLLOW_LINKS)) {
            active(cancelled);
            byte[] buffer=new byte[1024*1024];
            for(int n;(n=input.read(buffer))!=-1;) {
                active(cancelled);
                count+=n;
                require(count<=size,"Input exceeds pinned size: "+phase);
                sha.update(buffer,0,n);
                java.nio.ByteBuffer bytes=java.nio.ByteBuffer.wrap(buffer,0,n);
                while(bytes.hasRemaining())out.write(bytes);
                if(count-last>=16L*1024*1024){progress.update(phase,count,size);last=count;}
            }
            active(cancelled);
            require(count==size,"Incomplete input: "+phase);
            StringBuilder digest=new StringBuilder(64);
            for(byte b:sha.digest())digest.append(String.format(Locale.ROOT,"%02x",b&255));
            require(expected.contentEquals(digest),"Digest mismatch: "+phase);
            out.force(true);
        }
        progress.update(phase,size,size);
    }
    private static ZipEntry uniqueDisk(ZipFile archive,String name) throws IOException {
        ZipEntry found=null;
        Enumeration<? extends ZipEntry> all=archive.entries();
        while(all.hasMoreElements()) {
            ZipEntry e=all.nextElement();
            String path=e.getName();
            if(!e.isDirectory() && path.endsWith("/Data/"+name) && path.contains(".utm/")) {
                require(found==null,"Duplicate guest disk: "+name);
                found=e;
            }
        }
        require(found!=null,"Missing guest disk: "+name);
        return found;
    }
    private static void disk(ZipFile archive,Path stage,String name,long size,String digest,
                             AtomicBoolean cancelled,Progress progress) throws Exception {
        ZipEntry entry=uniqueDisk(archive,name);
        require(entry.getSize()==size,"Invalid expanded disk size");
        copy(archive.getInputStream(entry),stage.resolve(name),size,digest,cancelled,progress,name);
        GuestArm64StorageLease.checkQcowHeader(stage.resolve(name));
    }
    private static void firmware(Context context,Path stage,String asset,String name,String digest,
                                 AtomicBoolean cancelled,Progress progress) throws Exception {
        copy(context.getAssets().open("db-guest-firmware/"+asset),stage.resolve(name),
                67108864L,digest,cancelled,progress,name);
    }
    // Called only under the import mutex, after confirming that no committed
    // guest exists. Never follow symlinks, recurse into directories, or remove
    // unknown names. An interrupted import has no user/VM data, only pinned
    // source files and firmware; reject an unexpected layout instead of guessing.
    static void reclaimInterruptedImports(Path parent,AtomicBoolean cancelled) throws IOException {
        List<Path> abandoned=new ArrayList<>();
        try(DirectoryStream<Path> dirs=Files.newDirectoryStream(parent,".arm64-import-*")){
            for(Path dir:dirs){
                active(cancelled);
                require(dir.getFileName().toString().matches("\\.arm64-import-[0-9]+") &&
                        Files.isDirectory(dir,LinkOption.NOFOLLOW_LINKS),
                        "Unexpected interrupted import directory; nothing removed");
                try(DirectoryStream<Path> children=Files.newDirectoryStream(dir)){
                    for(Path child:children)require(STAGING_FILES.contains(child.getFileName().toString()) &&
                            Files.isRegularFile(child,LinkOption.NOFOLLOW_LINKS),
                            "Unexpected interrupted import contents; nothing removed");
                }
                abandoned.add(dir);
            }
        }
        // Prevalidate every candidate before deleting any. The lock excludes
        // other cooperative imports, including an older Activity's worker.
        for(Path dir:abandoned){
            active(cancelled);
            for(String name:STAGING_FILES)Files.deleteIfExists(dir.resolve(name));
            Files.delete(dir);
        }
    }

    static void install(Context context,Uri uri,AtomicBoolean cancelled,Progress progress) throws Exception {
        require("content".equals(uri.getScheme()),"Use Android's document picker");
        Path parent=context.getFilesDir().getCanonicalFile().toPath();
        require(Files.isDirectory(parent,LinkOption.NOFOLLOW_LINKS),"Invalid private storage");
        Path target=parent.resolve(ROOT);
        Path mutex=parent.resolve("arm64-import.lock");
        try(FileChannel lockChannel=FileChannel.open(mutex,StandardOpenOption.CREATE,
                StandardOpenOption.WRITE,LinkOption.NOFOLLOW_LINKS)) {
            try(FileLock lock=lockChannel.tryLock()) {
                require(lock!=null,"Another guest import is active");
                require(!Files.exists(target,LinkOption.NOFOLLOW_LINKS),"Existing guest; import cannot overwrite");
                active(cancelled);
                progress.update("Recovering interrupted import",0,1);
                reclaimInterruptedImports(parent,cancelled);
                require(parent.toFile().getUsableSpace()>=RESERVE,"At least 5 GiB free private storage required");
                Path stage=Files.createTempDirectory(parent,".arm64-import-");
                Path archive=stage.resolve("source.zip");
                boolean committed=false;
                try {
                    InputStream selected=context.getContentResolver().openInputStream(uri);
                    require(selected!=null,"Cannot open selected document");
                    copy(selected,archive,ARCHIVE_SIZE,ARCHIVE_SHA,cancelled,progress,"Verify Android archive");
                    active(cancelled);
                    try(ZipFile zip=new ZipFile(archive.toFile())) {
                        disk(zip,stage,"vda.qcow2",2230714368L,
                                "f65e2a3b878b211d6dacec4a18398cc791d8a411c9a82446c9a61f6f9c3627ef",cancelled,progress);
                        disk(zip,stage,"vdb.qcow2",196864L,
                                "de001102cbc8ff7aa8eb6c69d750cf22b94104935a0de6277ec5f24509927745",cancelled,progress);
                    }
                    Files.delete(archive);
                    firmware(context,stage,"QUBE_ARM_EFI.fd","uefi-code.fd",
                            "87881a90c57a8526e87415d33ccdb5babef9161f7fdad1bbc277e8c7fbf54482",cancelled,progress);
                    firmware(context,stage,"QUBE_ARM_VARS.fd","uefi-vars.fd",
                            "b3b855c5a80310168051164986855692d1bdb06e67619856177965cd87c6774f",cancelled,progress);
                    active(cancelled);
                    require(!Files.exists(target,LinkOption.NOFOLLOW_LINKS),"Guest already exists");
                    // The final directory is visible to the native worker only after all four
                    // files pass independent size and SHA-256 verification.
                    Files.move(stage,target,StandardCopyOption.ATOMIC_MOVE);
                    committed=true;
                    // The native worker independently verifies all four files on first boot.
                } finally {
                    if(!committed) {
                        // Only fixed children of this import's fresh private staging directory.
                        for(String name:STAGING_FILES)
                            Files.deleteIfExists(stage.resolve(name));
                        Files.deleteIfExists(stage);
                    }
                }
            }
        }
    }
}
