package com.max2idea.android.qube.machine;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.os.Build;
import android.os.Environment;
import com.max2idea.android.qube.main.Config;
import com.max2idea.android.qube.main.QubeApplication;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.security.MessageDigest;
import java.io.InputStream;
import java.util.Enumeration;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** ARM64 host lab only. Copies pinned guest media into private writable storage. */
public final class DriveBridgeLabPreset {
    public static final int MENU_ID = 0x445242;
    public static final String NAME = "DriveBridge Android 17 ARM64 LAB";
    private static final String ARCHIVE = "UTM-VM-lineage-24.0-20261129-jqssun-virtio_arm64only.zip";
    private static final long ARCHIVE_BYTES = 1122574226L;
    private static final String ARCHIVE_SHA = "a3f70a6fb2b354fe15a18daeaaeae55617d0436c5e4a1e40b710adf51fcc2480";
    private static final long DISK_A_BYTES = 2230714368L;
    private static final long DISK_B_BYTES = 196864L;
    private static final String DISK_A_SHA = "f65e2a3b878b211d6dacec4a18398cc791d8a411c9a82446c9a61f6f9c3627ef";
    private static final String DISK_B_SHA = "de001102cbc8ff7aa8eb6c69d750cf22b94104935a0de6277ec5f24509927745";
    private DriveBridgeLabPreset() {}

    public static boolean isAvailable(Context c) {
        return (c.getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0
                && "com.qubevm.main.lab".equals(c.getPackageName())
                && "arm64-v8a".equals(Build.SUPPORTED_ABIS[0]);
    }

    private static String hex(byte[] bytes) {
        StringBuilder result = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) result.append(String.format(Locale.ROOT, "%02x", value & 255));
        return result.toString();
    }

    private static void verifyArchive(File archive) throws Exception {
        if (!archive.isFile() || archive.length() != ARCHIVE_BYTES)
            throw new IllegalStateException("Wrong Android 17 archive size");
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (InputStream input = new FileInputStream(archive)) {
            byte[] buffer = new byte[1024 * 1024];
            long total = 0;
            int n;
            while ((n = input.read(buffer)) != -1) {
                total += n;
                if (total > ARCHIVE_BYTES) throw new IllegalStateException("Archive changed");
                digest.update(buffer, 0, n);
            }
            if (total != ARCHIVE_BYTES || !ARCHIVE_SHA.equals(hex(digest.digest())))
                throw new IllegalStateException("Android 17 archive SHA-256 mismatch");
        }
    }

    private static ZipEntry diskEntry(ZipFile archive, String name, long size) {
        ZipEntry selected = null;
        Enumeration<? extends ZipEntry> entries = archive.entries();
        while (entries.hasMoreElements()) {
            ZipEntry entry = entries.nextElement();
            String path = entry.getName();
            if (!entry.isDirectory() && path.endsWith("/Data/" + name) && path.contains(".utm/")) {
                if (selected != null || entry.getSize() != size)
                    throw new IllegalStateException("Ambiguous or wrong-sized archive disk: " + name);
                selected = entry;
            }
        }
        if (selected == null) throw new IllegalStateException("Missing archive disk: " + name);
        return selected;
    }

    private static void importDisks(File downloads, File input, File diskA, File diskB) throws Exception {
        File archive = new File(downloads, ARCHIVE);
        if (archive.exists()) {
            verifyArchive(archive);
            try (ZipFile zip = new ZipFile(archive)) {
                ZipEntry a = diskEntry(zip, "vda.qcow2", DISK_A_BYTES);
                ZipEntry b = diskEntry(zip, "vdb.qcow2", DISK_B_BYTES);
                // Extract only the two fixed files into private storage, never
                // use archive paths as destination paths or execute UTM settings.
                try (InputStream stream = zip.getInputStream(a)) {
                    copyVerified(stream, diskA, DISK_A_BYTES, DISK_A_SHA);
                }
                try (InputStream stream = zip.getInputStream(b)) {
                    copyVerified(stream, diskB, DISK_B_BYTES, DISK_B_SHA);
                }
            }
            return;
        }
        // Retain compatibility with independently extracted, pinned disk files.
        copyVerifiedFile(new File(input, "vda.qcow2"), diskA, DISK_A_BYTES, DISK_A_SHA);
        copyVerifiedFile(new File(input, "vdb.qcow2"), diskB, DISK_B_BYTES, DISK_B_SHA);
    }

    private static void copyVerifiedFile(File source, File destination, long size, String expected) throws Exception {
        if (!source.isFile() || source.length() != size)
            throw new IllegalStateException("Missing or wrong size: " + source.getName());
        try (InputStream input = new FileInputStream(source)) {
            copyVerified(input, destination, size, expected);
        }
    }

    private static File copyVerified(InputStream input, File destination, long size, String expected) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        File partial = new File(destination.getPath() + ".partial");
        if (destination.exists() || !partial.createNewFile())
            throw new IllegalStateException("Existing VM disk or incomplete import");
        try {
            try (FileOutputStream output = new FileOutputStream(partial)) {
                byte[] buffer = new byte[1024 * 1024];
                long total = 0;
                int n;
                while ((n = input.read(buffer)) != -1) {
                    total += n;
                    if (total > size) throw new IllegalStateException("Input changed during import");
                    digest.update(buffer, 0, n);
                    output.write(buffer, 0, n);
                }
                output.getFD().sync();
                if (total != size) throw new IllegalStateException("Truncated disk");
            }
            if (!expected.equals(hex(digest.digest())))
                throw new IllegalStateException("Disk hash mismatch: " + destination.getName());
            if (!partial.renameTo(destination)) throw new IllegalStateException("Cannot commit verified disk");
            return destination;
        } finally {
            if (partial.exists()) partial.delete();
        }
    }

    public static synchronized void prepare(Context c) throws Exception {
        if (!isAvailable(c)) throw new IllegalStateException("ARM64 debug lab only");
        if (!Environment.isExternalStorageManager()) throw new IllegalStateException("Storage consent required");
        MachineController controller = MachineController.getInstance();
        if (controller.isRunning()) throw new IllegalStateException("Stop existing VM first");
        if (controller.getStoredMachines().contains(NAME))
            throw new IllegalStateException("Preset exists; select it instead");
        File downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
        File input = new File(downloads, "DriveBridge-Android17-ARM64");
        File work = new File(c.getFilesDir(), "drivebridge-arm64-guest");
        if (work.exists() || !work.mkdir()) throw new IllegalStateException("Existing import; no overwrite");
        File diskA = new File(work, "vda.qcow2");
        File diskB = new File(work, "vdb.qcow2");
        File firmware = new File(work, "uefi-code.fd");
        File variables = new File(work, "uefi-vars.fd");
        boolean registrationAttempted = false;
        try {
            if (work.getUsableSpace() < 4500000000L) throw new IllegalStateException("Insufficient disk headroom");
            importDisks(downloads, input, diskA, diskB);
            copyFirmware(c, "QUBE_ARM_EFI.fd", firmware, "87881a90c57a8526e87415d33ccdb5babef9161f7fdad1bbc277e8c7fbf54482");
            copyFirmware(c, "QUBE_ARM_VARS.fd", variables, "b3b855c5a80310168051164986855692d1bdb06e67619856177965cd87c6774f");
            QubeApplication.arch = Config.Arch.aarch64;
            QubeApplication.applyArchQuirks();
            Machine machine = new Machine(NAME, true);
            machine.setArch(Config.Arch.aarch64);
            machine.setMachineType("virt");
            machine.setCpu("cortex-a76");
            machine.setMemory(2048);
            machine.setCpuNum(2);
            machine.setEnableKVM(0);
            machine.setEnableMTTCG(1);
            machine.setRenderer(0);
            machine.setEnableVNC(0);
            machine.setNetwork("None");
            machine.setSharedFolderPath(null);
            machine.setEnableCDROM(false);
            machine.setHdaImagePath(diskA.getAbsolutePath());
            machine.setHdbImagePath(diskB.getAbsolutePath());
            machine.setHdaInterface("virtio");
            machine.setHdbInterface("virtio");
            machine.setBiosType("UEFI");
            machine.setBiosCode(firmware.getAbsolutePath());
            machine.setBiosVars(variables.getAbsolutePath());
            machine.setBootDevice("Hard Disk");
            machine.setVga("virtio-gpu-pci");
            machine.setMouse("usb-tablet");
            // Once registration begins, preserve private disks on any failure;
            // a database write may have succeeded before an exception was raised.
            registrationAttempted = true;
            MachineOpenHelper.getInstance().insertMachine(machine);
            controller.setStoredMachine(NAME);
            Machine saved = controller.getMachine();
            if (saved == null || !"aarch64".equals(saved.getArch()) || saved.getMemory() != 2048
                    || !"cortex-a76".equals(saved.getCpu()) || saved.getEnableKVM() != 0
                    || saved.getCpuNum() != 2 || saved.getEnableMTTCG() != 1
                    || saved.getRenderer() != 0 || saved.getEnableVNC() != 0
                    || !"virt".equals(saved.getMachineType()) || saved.isEnableCDROM()
                    || !"virtio-gpu-pci".equals(saved.getVga()) || !"usb-tablet".equals(saved.getMouse())
                    || (saved.getSharedFolderPath() != null && !saved.getSharedFolderPath().trim().isEmpty())
                    || !firmware.getAbsolutePath().equals(saved.getBiosCode())
                    || !variables.getAbsolutePath().equals(saved.getBiosVars())
                    || !"UEFI".equals(saved.getBiosType()) || !"Hard Disk".equals(saved.getBootDevice())
                    || !"virtio".equals(saved.getHdaInterface()) || !"virtio".equals(saved.getHdbInterface())
                    || !"None".equals(saved.getNetwork())
                    || !diskA.getAbsolutePath().equals(saved.getHdaImagePath())
                    || !diskB.getAbsolutePath().equals(saved.getHdbImagePath()))
                throw new IllegalStateException("ARM64 preset persistence mismatch");
        } finally {
            if (!registrationAttempted) {
                diskA.delete();
                diskB.delete();
                firmware.delete();
                variables.delete();
                work.delete();
            }
        }
    }

    private static void copyFirmware(Context c, String asset, File dest, String sha) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        if (!dest.createNewFile()) throw new IllegalStateException("Existing firmware");
        try (java.io.InputStream in = c.getAssets().open("roms/" + asset);
             FileOutputStream out = new FileOutputStream(dest)) {
            byte[] buffer = new byte[1024 * 1024];
            long size = 0;
            int n;
            while ((n = in.read(buffer)) != -1) {
                size += n;
                if (size > 67108864L) throw new IllegalStateException("Oversized firmware");
                digest.update(buffer, 0, n);
                out.write(buffer, 0, n);
            }
            out.getFD().sync();
            StringBuilder actual = new StringBuilder();
            for (byte v : digest.digest()) actual.append(String.format(java.util.Locale.ROOT, "%02x", v & 255));
            if (size != 67108864L || !sha.contentEquals(actual))
                throw new IllegalStateException("Invalid bundled ARM64 firmware: " + asset);
        }
    }
}
