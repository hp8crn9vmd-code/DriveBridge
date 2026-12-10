#!/usr/bin/env python3
"""Run JVM tests against the ARM64 preset's import methods with fixture pins.
This is a host-side unit test, not an Android runtime or boot certification.
"""
import pathlib
import subprocess
import tempfile

preset=pathlib.Path(__file__).resolve().parent/"source/arm64/DriveBridgeLabPreset.java"
source=preset.read_text()
start=source.index("    private static String hex(")
end=source.index("\n    public static synchronized void prepare",start)
method=source[start:end]
assert "MessageDigest.getInstance" in method and "partial.renameTo" in method

harness=r"""
import java.io.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Enumeration;
import java.util.Locale;
import java.util.zip.*;
public class DiskImportTest {
    private static final String ARCHIVE = "test-guest.zip";
    private static long ARCHIVE_BYTES, DISK_A_BYTES, DISK_B_BYTES;
    private static String ARCHIVE_SHA, DISK_A_SHA, DISK_B_SHA;
    static int passed=0;
    static void check(boolean b, String message) {
        if (!b) throw new AssertionError(message);
    }
    interface Action { void run() throws Exception; }
    static void rejects(Action action, String message) throws Exception {
        try { action.run(); }
        catch (IllegalStateException e) {
            check(e.getMessage().contains(message), "wrong rejection: "+e.getMessage());
            return;
        }
        throw new AssertionError("unexpected success");
    }
    static void clean(File dest) {
        check(!dest.exists() && !new File(dest.getPath()+".partial").exists(), "unexpected disk or partial");
    }
    static void pass(String name) { passed++; System.out.println("PASS "+name); }
    static String digest(byte[] data) throws Exception {
        return java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
    }
    static void zipEntry(ZipOutputStream output, String path, byte[] bytes) throws IOException {
        output.putNextEntry(new ZipEntry(path));
        output.write(bytes);
        output.closeEntry();
    }
    static void writeArchive(Path archive, byte[] first, byte[] second, boolean duplicate) throws Exception {
        try (ZipOutputStream output = new ZipOutputStream(Files.newOutputStream(archive))) {
            zipEntry(output, "guest.utm/Data/vda.qcow2", first);
            if (second != null) zipEntry(output, "guest.utm/Data/vdb.qcow2", second);
            if (duplicate) zipEntry(output, "another.utm/Data/vda.qcow2", first);
            zipEntry(output, "guest.utm/config.plist", new byte[]{42});
        }
        ARCHIVE_BYTES = Files.size(archive);
        ARCHIVE_SHA = digest(Files.readAllBytes(archive));
    }
    static void testArchive(Path root, byte[] first) throws Exception {
        byte[] second = {1, 2, 3, 4};
        DISK_A_BYTES = first.length;
        DISK_B_BYTES = second.length;
        DISK_A_SHA = digest(first);
        DISK_B_SHA = digest(second);
        Path downloads = Files.createDirectory(root.resolve("downloads"));
        Path extracted = Files.createDirectory(root.resolve("extracted"));
        Path archive = downloads.resolve(ARCHIVE);
        File diskA = root.resolve("vda.qcow2").toFile();
        File diskB = root.resolve("vdb.qcow2").toFile();

        writeArchive(archive, first, second, false);
        importDisks(downloads.toFile(), extracted.toFile(), diskA, diskB);
        check(Arrays.equals(first, Files.readAllBytes(diskA.toPath())), "archive disk A mismatch");
        check(Arrays.equals(second, Files.readAllBytes(diskB.toPath())), "archive disk B mismatch");
        try (var output = Files.list(root)) {
            check(output.noneMatch(path -> path.getFileName().toString().endsWith(".plist")),
                  "unexpected archive entry extracted");
        }
        pass("exact archive import copies both pinned disks");
        Files.delete(diskA.toPath());
        Files.delete(diskB.toPath());

        ARCHIVE_SHA = "0".repeat(64);
        rejects(() -> importDisks(downloads.toFile(), extracted.toFile(), diskA, diskB),
                "archive SHA-256 mismatch");
        clean(diskA);
        clean(diskB);
        pass("wrong archive digest rejected before writing disks");

        writeArchive(archive, first, null, false);
        rejects(() -> importDisks(downloads.toFile(), extracted.toFile(), diskA, diskB),
                "Missing archive disk: vdb.qcow2");
        clean(diskA);
        clean(diskB);
        pass("missing archive member rejected before writing disks");

        writeArchive(archive, first, second, true);
        rejects(() -> importDisks(downloads.toFile(), extracted.toFile(), diskA, diskB),
                "Ambiguous or wrong-sized archive disk: vda.qcow2");
        clean(diskA);
        clean(diskB);
        pass("ambiguous archive member rejected before writing disks");

        Files.delete(archive);
        Files.write(extracted.resolve("vda.qcow2"), first);
        Files.write(extracted.resolve("vdb.qcow2"), second);
        importDisks(downloads.toFile(), extracted.toFile(), diskA, diskB);
        check(Arrays.equals(first, Files.readAllBytes(diskA.toPath())), "extracted disk A mismatch");
        check(Arrays.equals(second, Files.readAllBytes(diskB.toPath())), "extracted disk B mismatch");
        pass("import still accepts already extracted pinned disks");
    }
    public static void main(String[] args) throws Exception {
        Path root=Files.createTempDirectory("verified-disk-test");
        try {
            byte[] data=new byte[2*1024*1024+7];
            new java.util.Random(42).nextBytes(data);
            File input=root.resolve("input.qcow2").toFile();
            Files.write(input.toPath(),data);
            String sha=digest(data);
            File dest=root.resolve("output.qcow2").toFile();
            try (InputStream stream = new FileInputStream(input)) {
                copyVerified(stream,dest,data.length,sha);
            }
            check(Arrays.equals(data,Files.readAllBytes(dest.toPath())), "copy mismatch");
            check(!new File(dest.getPath()+".partial").exists(), "partial remains");
            pass("multi-buffer exact copy");
            rejects(()->copyVerifiedFile(input,dest,data.length,sha),"Existing VM disk");
            check(Arrays.equals(data,Files.readAllBytes(dest.toPath())), "existing disk altered");
            pass("existing VM is not overwritten");
            Files.delete(dest.toPath());
            rejects(()->copyVerified(new ByteArrayInputStream(data),dest,data.length+1,sha),"Truncated disk");
            clean(dest); pass("truncated input rejected");
            rejects(()->copyVerified(new ByteArrayInputStream(data),dest,data.length-1,sha),"Input changed");
            clean(dest); pass("oversized input rejected");
            rejects(()->copyVerifiedFile(input,dest,data.length,"0".repeat(64)),"hash mismatch");
            clean(dest); pass("bad digest rejected and partial cleaned");
            rejects(()->copyVerifiedFile(root.resolve("absent").toFile(),dest,data.length,sha),"Missing");
            clean(dest); pass("missing input rejected");
            File partial=new File(dest.getPath()+".partial");
            Files.writeString(partial.toPath(),"previous import");
            rejects(()->copyVerifiedFile(input,dest,data.length,sha),"incomplete import");
            check(Files.readString(partial.toPath()).equals("previous import"),"old partial changed");
            check(!dest.exists(),"unexpected disk");
            pass("preexisting partial preserved");
            Files.delete(partial.toPath());
            check(Arrays.equals(data,Files.readAllBytes(input.toPath())),"original source changed");
            pass("source media remains immutable");
            testArchive(root, data);
            check(passed == 13, "incorrect test count");
            System.out.println("ARM64_DISK_IMPORT_TESTS "+passed+"/13");
        } finally {
            try (var files=Files.walk(root)) {
                for (Path p : files.sorted(java.util.Comparator.reverseOrder()).toList())
                    Files.deleteIfExists(p);
            }
        }
    }
"""
with tempfile.TemporaryDirectory() as tmp:
    work=pathlib.Path(tmp)
    (work/"DiskImportTest.java").write_text(harness+method+"\n}\n")
    subprocess.run(["javac","--release","17","DiskImportTest.java"],cwd=work,check=True)
    subprocess.run(["java","-cp",str(work),"DiskImportTest"],cwd=work,check=True)
