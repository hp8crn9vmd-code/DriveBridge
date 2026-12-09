package com.headswap.desk.virtualguest;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Comparator;

/** Host-side contract cases only; no synthetic guest boot or persistence claim. */
public final class GuestArm64StorageLeaseTest {
    private static int passed;
    private interface Action { void run() throws Exception; }
    private static void pass(String name) { passed++; System.out.println("PASS "+name); }
    private static void reject(String name,Action action) throws Exception {
        try {action.run();}
        catch(IOException expected){pass(name);return;}
        throw new AssertionError("Accepted "+name);
    }
    private static byte[] header() {
        ByteBuffer b=ByteBuffer.allocate(512);
        b.putInt(0x514649fb).putInt(3).putLong(0).putInt(0).putInt(16)
                .putLong(1024L*1024*1024).putInt(0);
        return b.array();
    }
    public static void main(String[] args) throws Exception {
        Path root=Files.createTempDirectory("db-storage").toRealPath();
        try {
            Path files=Files.createDirectory(root.resolve("files"));
            Path runtime=Files.createDirectory(root.resolve("runtime"));
            Path disk=files.resolve("fixture.qcow2");
            byte[] valid=header();
            Files.write(disk,valid);
            GuestArm64StorageLease.checkQcowHeader(disk);
            pass("bounded QCOW2 header accepted");
            for(long bits:new long[]{1,2,4,32}) {
                byte[] bad=valid.clone();
                ByteBuffer.wrap(bad).putLong(72,bits);
                Files.write(disk,bad);
                reject("incompatible flags "+bits,()->GuestArm64StorageLease.checkQcowHeader(disk));
            }
            byte[] backing=valid.clone();
            ByteBuffer.wrap(backing).putLong(8,104).putInt(16,12);
            Files.write(disk,backing);
            reject("external backing file",()->GuestArm64StorageLease.checkQcowHeader(disk));
            byte[] encrypted=valid.clone();
            ByteBuffer.wrap(encrypted).putInt(32,1);
            Files.write(disk,encrypted);
            reject("encrypted disk",()->GuestArm64StorageLease.checkQcowHeader(disk));
            Files.write(disk,new byte[16]);
            reject("truncated disk",()->GuestArm64StorageLease.checkQcowHeader(disk));
            reject("resume without checkpoint",()->GuestArm64StorageLease.begin(files,runtime,true));
            Path journal=files.resolve("vm-lifecycle.txt");
            Files.write(journal,"DRIVEBRIDGE_ARM64_STORAGE_V1\nACTIVE\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            reject("interrupted VM resume",()->GuestArm64StorageLease.begin(files,runtime,true));
            reject("first boot cannot replace existing journal",()->GuestArm64StorageLease.begin(files,runtime,false));
            Files.write(files.resolve("guest-uart.log"),new byte[]{1});
            String[] resume=GuestArm64FirstBoot.resumeArguments(files,runtime);
            if(!Arrays.asList(resume).contains("file:"+runtime.resolve("guest-uart.log")))
                throw new AssertionError("Resume did not receive a new serial endpoint");
            pass("new runtime serial preserves previous evidence");
            if(passed!=12)throw new AssertionError(passed);
            System.out.println("ARM64_STORAGE_LEASE_CONTRACTS "+passed+"/12");
        } finally {
            try(var paths=Files.walk(root)){
                for(Path p:paths.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(p);
            }
        }
    }
}
