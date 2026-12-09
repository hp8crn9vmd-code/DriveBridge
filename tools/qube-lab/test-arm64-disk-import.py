#!/usr/bin/env python3
"""Run JVM tests against the exact disk copy method in the ARM64 preset.
This is a host-side unit test, not an Android runtime or boot certification.
"""
import pathlib
import subprocess
import tempfile
import textwrap

preset=pathlib.Path(__file__).resolve().parent/"source/arm64/DriveBridgeLabPreset.java"
source=preset.read_text()
start=source.index("    private static File copyVerified(")
end=source.index("\n    public static synchronized void prepare",start)
method=source[start:end]
assert "MessageDigest.getInstance" in method and "partial.renameTo" in method

harness=r"""
import java.io.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.Arrays;
public class DiskImportTest {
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
    public static void main(String[] args) throws Exception {
        Path root=Files.createTempDirectory("verified-disk-test");
        try {
            byte[] data=new byte[2*1024*1024+7];
            new java.util.Random(42).nextBytes(data);
            File input=root.resolve("input.qcow2").toFile();
            Files.write(input.toPath(),data);
            String sha=java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
            File dest=root.resolve("output.qcow2").toFile();
            copyVerified(input,dest,data.length,sha);
            check(Arrays.equals(data,Files.readAllBytes(dest.toPath())), "copy mismatch");
            check(!new File(dest.getPath()+".partial").exists(), "partial remains");
            pass("multi-buffer exact copy");
            rejects(()->copyVerified(input,dest,data.length,sha),"Existing VM disk");
            check(Arrays.equals(data,Files.readAllBytes(dest.toPath())), "existing disk altered");
            pass("existing VM is not overwritten");
            Files.delete(dest.toPath());
            rejects(()->copyVerified(input,dest,data.length+1,sha),"wrong size");
            clean(dest); pass("truncated input rejected");
            rejects(()->copyVerified(input,dest,data.length-1,sha),"wrong size");
            clean(dest); pass("oversized input rejected");
            rejects(()->copyVerified(input,dest,data.length,"0".repeat(64)),"hash mismatch");
            clean(dest); pass("bad digest rejected and partial cleaned");
            rejects(()->copyVerified(root.resolve("absent").toFile(),dest,data.length,sha),"Missing");
            clean(dest); pass("missing input rejected");
            File partial=new File(dest.getPath()+".partial");
            Files.writeString(partial.toPath(),"previous import");
            rejects(()->copyVerified(input,dest,data.length,sha),"incomplete import");
            check(Files.readString(partial.toPath()).equals("previous import"),"old partial changed");
            check(!dest.exists(),"unexpected disk");
            pass("preexisting partial preserved");
            Files.delete(partial.toPath());
            check(Arrays.equals(data,Files.readAllBytes(input.toPath())),"original source changed");
            pass("source media remains immutable");
            System.out.println("ARM64_DISK_IMPORT_TESTS "+passed+"/8");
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
