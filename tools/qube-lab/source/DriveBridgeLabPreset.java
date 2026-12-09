package com.max2idea.android.qube.machine;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.os.Environment;
import android.os.Build;
import com.max2idea.android.qube.main.Config;
import com.max2idea.android.qube.main.QubeApplication;
import java.io.File;
import java.io.FileInputStream;
import java.security.MessageDigest;

/** Debug-only, fixed-media preset. Does not start the VM or change system permissions. */
public final class DriveBridgeLabPreset {
    public static final int MENU_ID = 0x445242;
    public static final String NAME = "DriveBridge Android 13 LAB";
    private static final String ISO = "Bliss-v16.9.7-x86_64-OFFICIAL-foss-20240911.iso";
    private static final String EXPECTED_SHA = "0f38520bd2bd43e1426a03ee5a8235bbddafb77ec9e6ff6b2670234e23360adc";
    private DriveBridgeLabPreset() {}

    public static boolean isAvailable(Context c) {
        return (c.getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0
                && "com.qubevm.main.lab".equals(c.getPackageName())
                && "x86_64".equals(Build.SUPPORTED_ABIS[0]);
    }

    public static synchronized void prepare(Context c) throws Exception {
        if (!isAvailable(c)) throw new IllegalStateException("Not the disposable x86 lab build");
        if (!Environment.isExternalStorageManager()) throw new IllegalStateException("Storage consent required");
        MachineController controller = MachineController.getInstance();
        if (controller.isRunning()) throw new IllegalStateException("Stop the existing VM first");
        File media = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), ISO);
        if (!media.isFile() || media.length() != 2310012928L)
            throw new IllegalStateException("Verified Android ISO is missing");
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (FileInputStream input = new FileInputStream(media)) {
            byte[] buffer = new byte[1024 * 1024];
            int n;
            while ((n = input.read(buffer)) != -1) digest.update(buffer, 0, n);
        }
        StringBuilder actual = new StringBuilder();
        for (byte b : digest.digest()) actual.append(String.format(java.util.Locale.ROOT, "%02x", b & 255));
        if (!EXPECTED_SHA.contentEquals(actual)) throw new IllegalStateException("Android ISO hash mismatch");
        if (controller.getStoredMachines().contains(NAME))
            throw new IllegalStateException("Preset already exists; select it instead of overwriting");
        QubeApplication.arch = Config.Arch.x86_64;
        QubeApplication.applyArchQuirks();
        Machine machine = new Machine(NAME, true);
        // Explicit TCG CPU feature baseline; avoid the legacy implicit default.
        machine.setCpu("max");
        machine.setMemory(3072);
        machine.setCpuNum(2);
        machine.setEnableKVM(0);
        machine.setEnableMTTCG(1);
        machine.setPrio(0);
        machine.setRenderer(0);
        machine.setEnableVNC(0);
        machine.setNetwork("None");
        machine.setSharedFolderPath(null);
        machine.setEnableCDROM(true);
        machine.setCdImagePath(media.getAbsolutePath());
        machine.setBootDevice("CDROM");
        machine.setMouse("usb-tablet");
        MachineOpenHelper.getInstance().insertMachine(machine);
        // Reload via the same persistence path as ordinary machine selection.
        controller.setStoredMachine(NAME);
        Machine saved = controller.getMachine();
        if (saved == null || saved.getMemory() != 3072 || !"max".equals(saved.getCpu()) || saved.getEnableKVM() != 0
                || !saved.isEnableCDROM() || !media.getAbsolutePath().equals(saved.getCdImagePath())
                || !"CDROM".equals(saved.getBootDevice()) || !"None".equals(saved.getNetwork()))
            throw new IllegalStateException("Preset persistence verification failed");
    }
}
