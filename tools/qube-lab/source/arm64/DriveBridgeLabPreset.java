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

/** ARM64 host lab only. Copies pinned guest media into private writable storage. */
public final class DriveBridgeLabPreset {
    public static final int MENU_ID = 0x445242;
    public static final String NAME = "DriveBridge Android 17 ARM64 LAB";
    private DriveBridgeLabPreset() {}

    public static boolean isAvailable(Context c) {
        return (c.getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0
                && "com.qubevm.main.lab".equals(c.getPackageName())
                && "arm64-v8a".equals(Build.SUPPORTED_ABIS[0]);
    }

    private static File copyVerified(File source, File destination, long size, String expected) throws Exception {
        if (!source.isFile() || source.length() != size)
            throw new IllegalStateException("Missing or wrong size: " + source.getName());
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        File partial = new File(destination.getPath() + ".partial");
        if (destination.exists() || !partial.createNewFile())
            throw new IllegalStateException("Existing VM disk or incomplete import");
        try {
            try (FileInputStream input = new FileInputStream(source);
                 FileOutputStream output = new FileOutputStream(partial)) {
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
            StringBuilder actual = new StringBuilder();
            for (byte value : digest.digest()) actual.append(String.format(java.util.Locale.ROOT, "%02x", value & 255));
            if (!expected.contentEquals(actual)) throw new IllegalStateException("Disk hash mismatch: " + source.getName());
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
        File input = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "DriveBridge-Android17-ARM64");
        File work = new File(c.getFilesDir(), "drivebridge-arm64-guest");
        if (work.exists() || !work.mkdir()) throw new IllegalStateException("Existing import; no overwrite");
        File diskA = new File(work, "vda.qcow2");
        File diskB = new File(work, "vdb.qcow2");
        File firmware = new File(work, "uefi-code.fd");
        File variables = new File(work, "uefi-vars.fd");
        boolean persisted = false;
        try {
            if (work.getUsableSpace() < 4500000000L) throw new IllegalStateException("Insufficient disk headroom");
            copyVerified(new File(input, "vda.qcow2"), diskA, 2230714368L, "f65e2a3b878b211d6dacec4a18398cc791d8a411c9a82446c9a61f6f9c3627ef");
            copyVerified(new File(input, "vdb.qcow2"), diskB, 196864L, "de001102cbc8ff7aa8eb6c69d750cf22b94104935a0de6277ec5f24509927745");
            copyFirmware(c, "QUBE_ARM_EFI.fd", firmware, "87881a90c57a8526e87415d33ccdb5babef9161f7fdad1bbc277e8c7fbf54482");
            copyFirmware(c, "QUBE_ARM_VARS.fd", variables, "b3b855c5a80310168051164986855692d1bdb06e67619856177965cd87c6774f");
            QubeApplication.arch = Config.Arch.aarch64;
            QubeApplication.applyArchQuirks();
            Machine machine = new Machine(NAME, true);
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
            MachineOpenHelper.getInstance().insertMachine(machine);
            persisted = true;
            controller.setStoredMachine(NAME);
            Machine saved = controller.getMachine();
            if (saved == null || !"aarch64".equals(saved.getArch()) || saved.getMemory() != 2048
                    || !"cortex-a76".equals(saved.getCpu()) || saved.getEnableKVM() != 0
                    || !firmware.getAbsolutePath().equals(saved.getBiosCode())
                    || !variables.getAbsolutePath().equals(saved.getBiosVars())
                    || !"UEFI".equals(saved.getBiosType()) || !"Hard Disk".equals(saved.getBootDevice())
                    || !"virtio".equals(saved.getHdaInterface()) || !"virtio".equals(saved.getHdbInterface())
                    || !"None".equals(saved.getNetwork())
                    || !diskA.getAbsolutePath().equals(saved.getHdaImagePath())
                    || !diskB.getAbsolutePath().equals(saved.getHdbImagePath()))
                throw new IllegalStateException("ARM64 preset persistence mismatch");
        } finally {
            if (!persisted) {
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
