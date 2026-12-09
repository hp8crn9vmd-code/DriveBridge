#!/usr/bin/env python3
"""Compile and exercise the actual archive-selection and verified-copy methods.

Only the Android-independent methods are extracted verbatim from the production
preset. Small local fixtures test integrity and failure cleanup, not the original
1.12 GB archive, Android storage permissions, registration, or guest boot.
"""
import pathlib
import subprocess
import tempfile

ROOT = pathlib.Path(__file__).resolve().parents[2]
SOURCE = ROOT / "tools/qube-lab/source/arm64/DriveBridgeLabPreset.java"

def method(source, signature):
    if source.count(signature) != 1:
        raise RuntimeError("Missing or ambiguous production method: " + signature)
    start = source.index(signature)
    opening = source.index("{", start)
    # These four pinned methods contain no braces inside strings or comments.
    depth = 0
    for i in range(opening, len(source)):
        if source[i] == "{":
            depth += 1
        elif source[i] == "}":
            depth -= 1
            if depth == 0:
                return source[start:i + 1]
    raise RuntimeError("Unclosed production method")

TEST = r'''
    static int passed;
    static void check(boolean ok, String name) {
        if (!ok) throw new AssertionError(name);
        passed++;
        System.out.println("PASS " + name);
    }
    interface Attempt { void run() throws Exception; }
    static void reject(String name, Attempt attempt) throws Exception {
        try { attempt.run(); }
        catch (IllegalStateException expected) {
            check(true, name);
            return;
        }
        throw new AssertionError("Unexpected acceptance: " + name);
    }
    static final byte[] DATA = "abc".getBytes(java.nio.charset.StandardCharsets.UTF_8);
    static final String SHA = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
    static void zip(Path file, String... names) throws Exception {
        try (ZipOutputStream z = new ZipOutputStream(Files.newOutputStream(file))) {
            for (String name : names) {
                z.putNextEntry(new ZipEntry(name));
                z.write(DATA);
                z.closeEntry();
            }
        }
    }
    public static void main(String[] args) throws Exception {
        Path root = Paths.get(args[0]);
        Path archive = root.resolve("fixture.zip");
        zip(archive, "Android.utm/Data/vda.qcow2", "Android.utm/Data/vdb.qcow2",
            "../../escape", "unrelated/vda.qcow2");
        try (ZipFile z = new ZipFile(archive.toFile())) {
            check(diskEntry(z,"vda.qcow2",3).getName().equals("Android.utm/Data/vda.qcow2"), "select exact disk A");
            check(diskEntry(z,"vdb.qcow2",3).getName().equals("Android.utm/Data/vdb.qcow2"), "select exact disk B");
            reject("reject missing disk", () -> diskEntry(z,"missing.qcow2",3));
            reject("reject wrong expanded size", () -> diskEntry(z,"vda.qcow2",4));
            File output = root.resolve("verified.qcow2").toFile();
            try (InputStream in = z.getInputStream(diskEntry(z,"vda.qcow2",3))) {
                copyVerified(in,output,3,SHA);
            }
            check(Arrays.equals(Files.readAllBytes(output.toPath()),DATA),"verified archive disk copied");
            check(!root.resolve("escape").toFile().exists(),"unrelated ZIP entries not extracted");
            reject("reject overwrite", () -> copyVerified(new ByteArrayInputStream(DATA),output,3,SHA));
            check(Arrays.equals(Files.readAllBytes(output.toPath()),DATA),"existing disk preserved");
        }
        Path duplicate = root.resolve("duplicate.zip");
        zip(duplicate,"One.utm/Data/vda.qcow2","Two.utm/Data/vda.qcow2");
        try (ZipFile z = new ZipFile(duplicate.toFile())) {
            reject("reject ambiguous disk entries", () -> diskEntry(z,"vda.qcow2",3));
        }
        File dest = root.resolve("bad.qcow2").toFile();
        reject("reject wrong digest", () -> copyVerified(new ByteArrayInputStream(DATA),dest,3,"0".repeat(64)));
        check(!dest.exists() && !new File(dest+".partial").exists(),"wrong digest cleans partial");
        reject("reject truncated stream", () -> copyVerified(new ByteArrayInputStream(DATA),dest,4,SHA));
        check(!dest.exists() && !new File(dest+".partial").exists(),"truncated stream cleans partial");
        reject("reject oversized stream", () -> copyVerified(new ByteArrayInputStream(DATA),dest,2,SHA));
        check(!dest.exists() && !new File(dest+".partial").exists(),"oversized stream cleans partial");
        File partial = new File(dest+".partial");
        Files.write(partial.toPath(),DATA);
        reject("reject existing partial", () -> copyVerified(new ByteArrayInputStream(DATA),dest,3,SHA));
        check(Arrays.equals(Files.readAllBytes(partial.toPath()),DATA),"existing partial preserved");
        Files.delete(partial.toPath());
        File input = root.resolve("input.qcow2").toFile();
        Files.write(input.toPath(),DATA);
        copyVerifiedFile(input,dest,3,SHA);
        check(Arrays.equals(Files.readAllBytes(dest.toPath()),DATA),"pre-extracted fallback verified");
        reject("reject wrong fallback size", () -> copyVerifiedFile(input,root.resolve("other").toFile(),4,SHA));
        reject("reject missing fallback file", () -> copyVerifiedFile(root.resolve("missing").toFile(),root.resolve("other").toFile(),3,SHA));
        if (passed != 20) throw new AssertionError("Expected 20 checks, got "+passed);
        System.out.println("ARM64_IMPORT_CONTRACTS "+passed+"/20");
    }
'''

def main():
    source = SOURCE.read_text()
    methods = [
        "private static String hex(",
        "private static ZipEntry diskEntry(",
        "private static void copyVerifiedFile(",
        "private static File copyVerified(",
    ]
    java = ("import java.io.*;\nimport java.nio.file.*;\nimport java.security.*;\n"
            "import java.util.*;\nimport java.util.zip.*;\npublic class ImportContracts {\n"
            + "\n".join(method(source, m) for m in methods) + "\n" + TEST + "\n}\n")
    with tempfile.TemporaryDirectory(prefix="db-import-test-") as td:
        root = pathlib.Path(td)
        (root / "ImportContracts.java").write_text(java)
        subprocess.run(["javac", "-d", str(root), str(root / "ImportContracts.java")], check=True, timeout=60)
        subprocess.run(["java", "-cp", str(root), "ImportContracts", str(root)], check=True, timeout=60)

if __name__ == "__main__":
    main()
