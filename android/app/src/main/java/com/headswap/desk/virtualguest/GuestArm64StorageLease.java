package com.headswap.desk.virtualguest;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;

/**
 * Disposable LAB only. One native VM owns the disk set at a time.
 * A native QEMU return is a host storage checkpoint, NOT proof of an orderly
 * Android shutdown, persisted application data, or completed guest setup.
 * An interrupted launch remains blocked; recovery never silently resets data.
 */
public final class GuestArm64StorageLease implements AutoCloseable {
    private static final String[] MUTABLE = {"vda.qcow2","vdb.qcow2","uefi-vars.fd"};
    private static final long MAX_DISK = 64L * 1024 * 1024 * 1024;
    private static final String VERSION = "DRIVEBRIDGE_ARM64_STORAGE_V1";
    private final Path files;
    private final Path journal;
    private final FileChannel channel;
    private final FileLock lock;
    private final String[] arguments;
    private final String profileVersion;
    private boolean checkpointed;
    private boolean closed;

    private GuestArm64StorageLease(Path files,Path journal,FileChannel channel,FileLock lock,
                                   String[] arguments,String profileVersion) {
        this.files=files;
        this.journal=journal;
        this.channel=channel;
        this.lock=lock;
        this.arguments=arguments;
        this.profileVersion=profileVersion;
    }
    private static boolean exists(Path p) {
        return Files.exists(p,LinkOption.NOFOLLOW_LINKS);
    }
    private static void require(boolean valid,String message) throws IOException {
        if(!valid)throw new IOException(message);
    }
    private static Path regular(Path root,String name) throws IOException {
        Path path=root.resolve(name);
        require(path.getParent().equals(root) &&
                Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS),
                "Missing or unsafe VM file: "+name);
        return path;
    }

    // The original images are pinned at import. On resume, also reject
    // backing files, external data, encryption and dirty/corrupt qcow headers.
    // This is a restrictive header gate, not a substitute for qemu-img check.
    static void checkQcowHeader(Path path) throws IOException {
        long physical=Files.size(path);
        require(physical>=104 && physical<=MAX_DISK,"Invalid QCOW2 physical size");
        try(DataInputStream in=new DataInputStream(Files.newInputStream(path,LinkOption.NOFOLLOW_LINKS))) {
            require(in.readInt()==0x514649fb,"Invalid QCOW2 magic");
            int version=in.readInt();
            require(version==2 || version==3,"Unsupported QCOW2 version");
            long backingOffset=in.readLong();
            int backingSize=in.readInt();
            int clusterBits=in.readInt();
            long virtualSize=in.readLong();
            int encryption=in.readInt();
            require(backingOffset==0 && backingSize==0,"QCOW2 backing file forbidden");
            require(clusterBits>=9 && clusterBits<=21 && virtualSize>0 &&
                    virtualSize<=MAX_DISK && encryption==0,"Invalid QCOW2 geometry");
            if(version==3) {
                in.skipNBytes(36);
                long incompatible=in.readLong();
                require((incompatible & ~0x18L)==0,"Dirty, corrupt or unsupported QCOW2 features");
            }
        }
    }
    private static String digest(Path file) throws Exception {
        long size=Files.size(file);
        require(size>0 && size<=MAX_DISK,"Invalid checkpoint size");
        MessageDigest sha=MessageDigest.getInstance("SHA-256");
        long count=0;
        try(InputStream input=Files.newInputStream(file,LinkOption.NOFOLLOW_LINKS)) {
            byte[] buffer=new byte[1024*1024];
            for(int n;(n=input.read(buffer))!=-1;) {
                count+=n;
                require(count<=size,"VM file changed during checkpoint");
                sha.update(buffer,0,n);
            }
        }
        require(count==size && Files.size(file)==size,"VM file size changed");
        StringBuilder hex=new StringBuilder(64);
        for(byte b:sha.digest())hex.append(String.format(java.util.Locale.ROOT,"%02x",b&255));
        return size+" "+hex;
    }
    private static String stoppedRecord(Path files,String profileVersion) throws Exception {
        GuestArm64FirstBoot.verifyImmutableFirmware(files);
        StringBuilder record=new StringBuilder(profileVersion+"\nNATIVE_RETURN\n");
        for(String name:MUTABLE) {
            Path path=regular(files,name);
            if(name.endsWith(".qcow2"))checkQcowHeader(path);
            else require(Files.size(path)==67108864L,"Invalid UEFI variable store size");
            record.append(name).append(' ').append(digest(path)).append('\n');
        }
        return record.toString();
    }
    private static void writeRecord(Path journal,String text,boolean replace) throws IOException {
        if(exists(journal))require(Files.isRegularFile(journal,LinkOption.NOFOLLOW_LINKS),
                "Unsafe storage journal");
        Path tmp=Files.createTempFile(journal.getParent(),"vm-journal-",".partial");
        try {
            try(FileChannel out=FileChannel.open(tmp,StandardOpenOption.WRITE)) {
                ByteBuffer data=ByteBuffer.wrap(text.getBytes(StandardCharsets.UTF_8));
                while(data.hasRemaining())out.write(data);
                out.force(true);
            }
            if(replace)Files.move(tmp,journal,StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING);
            else {
                require(!exists(journal),"Existing VM lifecycle journal");
                Files.move(tmp,journal,StandardCopyOption.ATOMIC_MOVE);
            }
            // Keep the record on disk as well as its contents. If the platform
            // cannot sync this directory, stop rather than start an unsafe VM.
            try(FileChannel directory=FileChannel.open(journal.getParent(),StandardOpenOption.READ)) {
                directory.force(true);
            }
        } finally {Files.deleteIfExists(tmp);}
    }

    public static GuestArm64StorageLease begin(Path privateFiles,Path privateCache,
                                              boolean resume) throws Exception {
        return begin(privateFiles,privateCache,resume,false);
    }
    public static GuestArm64StorageLease begin(Path privateFiles,Path privateCache,
                                              boolean resume,boolean diagnostic) throws Exception {
        require(!resume || !diagnostic,"Diagnostic profile is a fresh disposable boot only");
        // Keep diagnostic disk checkpoints distinct from the phone baseline.
        String profileVersion=diagnostic?VERSION+"_DIAGNOSTIC_4096_4":VERSION;
        Path files=GuestArm64FirstBoot.directory(privateFiles);
        Path cache=GuestArm64FirstBoot.directory(privateCache);
        require(!files.equals(cache) && !files.startsWith(cache) && !cache.startsWith(files),
                "Separate data and runtime directories required");
        Path lockPath=files.resolve("vm-storage.lock");
        if(exists(lockPath))require(Files.isRegularFile(lockPath,LinkOption.NOFOLLOW_LINKS),
                "Unsafe VM lock file");
        FileChannel channel=FileChannel.open(lockPath,StandardOpenOption.CREATE,
                StandardOpenOption.WRITE,LinkOption.NOFOLLOW_LINKS);
        FileLock lock=null;
        try {
            try {lock=channel.tryLock();}
            catch(OverlappingFileLockException busy){throw new IOException("VM storage is in use",busy);}
            require(lock!=null,"VM storage is in use");
            Path journal=files.resolve("vm-lifecycle.txt");
            String[] args;
            if(resume) {
                Path record=regular(files,"vm-lifecycle.txt");
                require(Files.size(record)<=1024,"Invalid VM lifecycle record");
                String prior=new String(Files.readAllBytes(record),StandardCharsets.UTF_8);
                require(prior.startsWith(profileVersion+"\nNATIVE_RETURN\n"),
                        "VM was interrupted or never checkpointed; recovery required");
                require(prior.equals(stoppedRecord(files,profileVersion)),"VM storage checkpoint mismatch");
                args=GuestArm64FirstBoot.resumeArguments(files,cache);
            } else {
                require(!exists(journal),"Existing VM lifecycle; use explicit resume");
                args=GuestArm64FirstBoot.verifiedArguments(files,cache,diagnostic);
            }
            // Commit ACTIVE before entering JNI. A failure or process death leaves
            // this state intact, and cannot be mistaken for a completed checkpoint.
            writeRecord(journal,profileVersion+"\nACTIVE\n",resume);
            return new GuestArm64StorageLease(files,journal,channel,lock,args,profileVersion);
        } catch(Exception failure) {
            try {if(lock!=null)lock.release();}finally {channel.close();}
            throw failure;
        }
    }
    public String[] arguments() {
        if(closed || checkpointed)throw new IllegalStateException("VM storage lease inactive");
        return arguments.clone();
    }
    /** Call only after the real JNI QEMU cleanup returned successfully. */
    public void recordNativeReturn() throws Exception {
        require(!closed && !checkpointed && lock.isValid(),"VM storage lease inactive");
        require(Files.isRegularFile(journal,LinkOption.NOFOLLOW_LINKS) &&
                Files.size(journal)==(profileVersion+"\nACTIVE\n").length() &&
                new String(Files.readAllBytes(journal),StandardCharsets.UTF_8)
                        .equals(profileVersion+"\nACTIVE\n"),"VM lifecycle changed");
        writeRecord(journal,stoppedRecord(files,profileVersion),true);
        checkpointed=true;
    }
    @Override public void close() throws IOException {
        if(closed)return;
        closed=true;
        try {lock.release();}finally {channel.close();}
    }
}
