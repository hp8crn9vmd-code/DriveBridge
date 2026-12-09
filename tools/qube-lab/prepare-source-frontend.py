#!/usr/bin/env python3
"""Prepare source-built Java lab frontend using exact release native libraries."""
import hashlib
import pathlib
import shutil
import sys
import zipfile

source, apk, preset = map(pathlib.Path, sys.argv[1:4])
abi = sys.argv[4] if len(sys.argv) > 4 else "x86_64"
donors = {
    "x86_64": "0cfe9a68c00b4a73fdf7da106d40d4a4c8f90cdf90e814f3856687d19a65a628",
    "arm64-v8a": "37c633b161182e7c600f8401f74429ef6914abb6bef293ab67fb9d72916cb727",
}
guest_preset = sys.argv[5] if len(sys.argv) > 5 else ("arm64" if abi == "arm64-v8a" else "android13")
assert guest_preset in ("arm64", "android13")
assert abi == "x86_64" or guest_preset == "arm64"
resource_profile = sys.argv[6] if len(sys.argv) > 6 else "baseline"
assert resource_profile in ("baseline", "nested-diagnostic")
assert resource_profile == "baseline" or (abi == "x86_64" and guest_preset == "arm64")
guest_ram = 4096 if resource_profile == "nested-diagnostic" else 2048
guest_cpus = 4 if resource_profile == "nested-diagnostic" else 2
EXPECTED = donors[abi]
with apk.open("rb") as stream:
    assert hashlib.file_digest(stream, "sha256").hexdigest() == EXPECTED
lib = source / "qube-android-lib"
app = source / "qube-android-app"
java = lib / "src/main/java/com/max2idea/android/qube"
if guest_preset == "arm64":
    # The Java namespace differs from the installed package in the lab and
    # when embedded in Launcher. Resolve version metadata for the installed app.
    application = java / "main/QubeApplication.java"
    code = application.read_text()
    class_package_lookup = """            Package packageObject = context.getClass().getPackage();
            String packageName = packageObject != null && packageObject.getName() != null
                    ? packageObject.getName() : context.getPackageName();"""
    assert code.count(class_package_lookup) == 2
    application.write_text(code.replace(class_package_lookup, "            String packageName = context.getPackageName();"))

    # Match Launcher's existing backup policy before creating private VM disks.
    library_manifest = lib / "src/main/AndroidManifest.xml"
    manifest_text = library_manifest.read_text()
    assert manifest_text.count('android:allowBackup="true"') == 1
    library_manifest.write_text(manifest_text.replace('android:allowBackup="true"', 'android:allowBackup="false"'))

preset_dest = java / "machine/DriveBridgeLabPreset.java"
shutil.copyfile(preset, preset_dest)
if abi == "x86_64" and guest_preset == "arm64":
    s = preset_dest.read_text()
    old = '"arm64-v8a".equals(Build.SUPPORTED_ABIS[0])'
    assert s.count(old) == 1
    s = s.replace(old, '"x86_64".equals(Build.SUPPORTED_ABIS[0])')
    if resource_profile == "nested-diagnostic":
        for old, new in (
            ("machine.setMemory(2048);", "machine.setMemory(4096);"),
            ("machine.setCpuNum(2);", "machine.setCpuNum(4);"),
            ("saved.getMemory() != 2048", "saved.getMemory() != 4096"),
            ("saved.getCpuNum() != 2", "saved.getCpuNum() != 4"),
        ):
            assert s.count(old) == 1
            s = s.replace(old, new, 1)
    preset_dest.write_text(s)
    print("NESTED_LAB_RESOURCE_PROFILE", resource_profile, guest_ram, guest_cpus, flush=True)

activity = java / "main/QubeActivity.java"
s = activity.read_text()
a = "        menu.clear();\n        menu.add(0, HELP, 0, R.string.help)"
b = """        menu.clear();
        if (com.max2idea.android.qube.machine.DriveBridgeLabPreset.isAvailable(this)
                && !MachineController.getInstance().isRunning()) {
            menu.add(0, com.max2idea.android.qube.machine.DriveBridgeLabPreset.MENU_ID, 0,
                    "Prepare Android 13 LAB");
        }
        menu.add(0, HELP, 0, R.string.help)"""
assert s.count(a) == 1
s = s.replace(a, b, 1)
a = """    public boolean onOptionsItemSelected(final MenuItem item) {

        super.onOptionsItemSelected(item);"""
b = """    public boolean onOptionsItemSelected(final MenuItem item) {
        if (item.getItemId() == com.max2idea.android.qube.machine.DriveBridgeLabPreset.MENU_ID
                && com.max2idea.android.qube.machine.DriveBridgeLabPreset.isAvailable(this)) {
            new MaterialAlertDialogBuilder(this)
                    .setTitle("Prepare complete Android 13")
                    .setMessage("Verify the fixed FOSS ISO and create a 3072 MB offline research VM with an explicit max TCG CPU. No existing VM will be overwritten.")
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                        new Thread(() -> {
                            try {
                                com.max2idea.android.qube.machine.DriveBridgeLabPreset.prepare(this);
                                runOnUiThread(() -> {
                                    populateMachines(com.max2idea.android.qube.machine.DriveBridgeLabPreset.NAME);
                                    new MaterialAlertDialogBuilder(this)
                                            .setTitle("Android LAB ready")
                                            .setMessage("Verified ISO and saved VM settings. Select the LAB machine and press Start.")
                                            .setPositiveButton(android.R.string.ok, null).show();
                                });
                            } catch (Exception e) {
                                runOnUiThread(() -> new MaterialAlertDialogBuilder(this)
                                        .setTitle("Android LAB preparation failed")
                                        .setMessage(e.getMessage())
                                        .setPositiveButton(android.R.string.ok, null).show());
                            }
                        }, "drivebridge-lab-preset").start();
                    }).show();
            return true;
        }

        super.onOptionsItemSelected(item);"""
assert s.count(a) == 1
if guest_preset == "arm64":
    s = s.replace("Prepare Android 13 LAB", "Prepare Android 17 ARM64 LAB")
    b = b.replace("Prepare complete Android 13", "Prepare Android 17 ARM64")
    b = b.replace("Verify the fixed FOSS ISO and create a 3072 MB offline research VM with an explicit max TCG CPU.", "Import the pinned Android 17 UTM ZIP from Downloads, or the two verified disk files in Download/DriveBridge-Android17-ARM64. Create a 2048 MB offline research VM in private storage.")
    b = b.replace("2048 MB offline research VM", f"{guest_ram} MB offline research VM ({guest_cpus} CPUs)")
    b = b.replace("Verified ISO and saved VM settings.", "Verified ARM64 disks, private storage and saved VM settings.")
activity.write_text(s.replace(a, b, 1))
# ARM64 lab-specific launch arguments, leaving other VMs and x86 unchanged.
if guest_preset == "arm64":
    executor = java / "jni/VMExecutor.java"
    s = executor.read_text()
    a = "    private String[] prepareParams(Context context) throws Exception {"
    b = """    private boolean isDriveBridgeArm64Lab() {
        return QubeApplication.arch == Config.Arch.aarch64
                && "DriveBridge Android 17 ARM64 LAB".equals(getMachine().getName());
    }

    private String[] prepareParams(Context context) throws Exception {"""
    assert s.count(a) == 1
    s = s.replace(a, b, 1)
    a = '            paramsList.add(machineOpt.toString());'
    b = '            paramsList.add(machineOpt.toString() + (isDriveBridgeArm64Lab() ? ",gic-version=3,highmem=" + (getMachine().getMemory() > 3072 ? "on" : "off") : ""));'
    assert s.count(a) == 1
    s = s.replace(a, b, 1)
    a = '            String cache = QubeSettingsManager.getDiskCache(QubeApplication.getInstance());'
    b = """            if (isDriveBridgeArm64Lab() && (index == 0 || index == 1) && "virtio".equals(hdInterface)) {
                String id = "dbdisk" + index;
                paramsList.add("-drive");
                paramsList.add("if=none,format=qcow2,id=" + id + ",file=" + qemuOpt(imagePath));
                paramsList.add("-device");
                paramsList.add("virtio-blk-pci,drive=" + id + ",bootindex=" + index);
                return;
            }
            String cache = QubeSettingsManager.getDiskCache(QubeApplication.getInstance());"""
    assert s.count(a) == 1
    s = s.replace(a, b, 1)
    a = '        addAccelerationOptions(paramsList);'
    b = """        if (isDriveBridgeArm64Lab()) {
            paramsList.add("-device");
            paramsList.add("virtio-rng-pci");
            paramsList.add("-device");
            paramsList.add("virtio-serial");
            // Per-run guest UART, private to this LAB. No external listener.
            // Never add it to the user's ordinary VM profiles.
            java.io.File disk = new java.io.File(getDriveFilePath(getMachine().getHdaImagePath()));
            java.io.File serial = new java.io.File(disk.getParentFile(),
                    "guest-uart-" + System.nanoTime() + ".log");
            if (serial.exists()) throw new IllegalStateException("Guest UART path collision");
            paramsList.add("-serial");
            paramsList.add("file:" + serial.getAbsolutePath());
        }
        addAccelerationOptions(paramsList);"""
    assert s.count(a) == 1
    executor.write_text(s.replace(a, b, 1))

# CI-only direct framebuffer evidence, never enabled in the physical phone LAB.
# No IPC, network listener, screen capture permission or external storage export.
if abi == "x86_64" and guest_preset == "arm64":
    activity = java / "main/QubeQGEActivity.java"
    text = activity.read_text()
    a = "    private int lastGfxGeneration = -1;"
    assert text.count(a) == 1
    text = text.replace(a, a + """
    private int dbEvidenceCount;
    private long dbEvidenceAt;
    private final java.util.concurrent.atomic.AtomicBoolean dbEvidenceBusy =
            new java.util.concurrent.atomic.AtomicBoolean(false);

    private void captureDbGuestEvidence(int generation) {
        if (!"com.qubevm.main.lab".equals(getPackageName()) ||
            (getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) == 0 ||
            !"DriveBridge Android 17 ARM64 LAB".equals(MachineController.getInstance().getMachineName()) ||
            !new File(getFilesDir(), "enable-ci-guest-frame-evidence").isFile() ||
            frameBitmap == null || frameBitmap.isRecycled() ||
            frameBitmap.getWidth() > 2048 || frameBitmap.getHeight() > 2048 ||
            dbEvidenceCount >= 8) return;
        long now = android.os.SystemClock.elapsedRealtime();
        if (dbEvidenceCount > 0 && now - dbEvidenceAt < 60000L) return;
        if (!dbEvidenceBusy.compareAndSet(false, true)) return;
        Bitmap copy = null;
        try {
            copy = frameBitmap.copy(Bitmap.Config.ARGB_8888, false);
            if (copy == null) { dbEvidenceBusy.set(false); return; }
            final Bitmap snapshot = copy;
            final int index = dbEvidenceCount++;
            dbEvidenceAt = now;
            screenshotExecutor.execute(() -> {
                File partial = null;
                try {
                    File dir = new File(getFilesDir(), "ci-guest-frame-evidence");
                    if (!dir.isDirectory() && !dir.mkdir()) return;
                    String base = "frame-" + index + "-gen-" + generation + ".png";
                    File target = new File(dir, base);
                    partial = new File(dir, base + ".partial");
                    if (target.exists() || !partial.createNewFile()) return;
                    try (FileOutputStream out = new FileOutputStream(partial)) {
                        if (!snapshot.compress(Bitmap.CompressFormat.PNG, 100, out))
                            throw new IOException("Guest framebuffer PNG failed");
                        out.getFD().sync();
                    }
                    if (!partial.renameTo(target)) throw new IOException("Guest evidence commit failed");
                    Log.i(TAG, "DB_NATIVE_FRAME_SAVED " + base);
                } catch (IOException failure) {
                    Log.w(TAG, "LAB native framebuffer evidence failed", failure);
                } finally {
                    if (partial != null && partial.exists()) partial.delete();
                    snapshot.recycle();
                    dbEvidenceBusy.set(false);
                }
            });
        } catch (RuntimeException failure) {
            if (copy != null) copy.recycle();
            dbEvidenceBusy.set(false);
            Log.w(TAG, "LAB framebuffer snapshot failed", failure);
        }
    }
""", 1)
    # Signature-restricted live-frame endpoint, compiled only in cross-ABI debug CI.
    # The physical ARM64 phone build and normal Qube APK do not expose it.
    bridge = pathlib.Path(__file__).with_name("source") / "arm64" / "DriveBridgeFrameLabService.java"
    shutil.copyfile(bridge, java / "main/DriveBridgeFrameLabService.java")
    manifest = app / "src/main/AndroidManifest.xml"
    m = manifest.read_text()
    anchor = '    <application android:label="@string/app_name">'
    assert m.count(anchor) == 1
    m = m.replace(anchor, '''    <permission android:name="com.drivebridge.lab.permission.READ_QGE" android:protectionLevel="signature"/>
    <queries><package android:name="com.headswap.desk"/></queries>
    <application android:label="@string/app_name">
        <service android:name="com.max2idea.android.qube.main.DriveBridgeFrameLabService"
            android:exported="true" android:permission="com.drivebridge.lab.permission.READ_QGE"/>''', 1)
    manifest.write_text(m)
    pause = "    protected void onPause() {"
    assert text.count(pause) == 1
    text = text.replace(pause, pause + "\n        DriveBridgeFrameLabService.revoke(this);", 1)
    # Poll even when the framebuffer generation is unchanged so the client can
    # request the current frame after binding. No publication without a recent poll.
    old = "        int generation = QubeGfx.nativeCopyFrame(frameBitmap);"
    assert text.count(old) == 1
    text = text.replace(old, old + """
        if (generation != 0 && "com.qubevm.main.lab".equals(getPackageName())
                && "DriveBridge Android 17 ARM64 LAB".equals(MachineController.getInstance().getMachineName())) {
            DriveBridgeFrameLabService.publish(this, frameBitmap, generation);
        }""", 1)
    a = "        lastGfxGeneration = generation;\n        mSurface.postInvalidate();"
    assert text.count(a) == 1
    activity.write_text(text.replace(a, "        lastGfxGeneration = generation;\n        captureDbGuestEvidence(generation);\n        mSurface.postInvalidate();", 1))

gradle = app / "build.gradle"
s = gradle.read_text()
a = '        debug {\n            jniDebuggable = true'
assert s.count(a) == 1
gradle.write_text(s.replace(a, '        debug {\n            applicationIdSuffix ".lab"\n            jniDebuggable = true', 1))

# Native build remains the exact verified release; do not call this a
# reproducible QEMU source build. Copy native libraries and generated assets
# missing in the pinned source. Keep a per-file hash inventory.
inventory = []
with zipfile.ZipFile(apk) as archive:
    for item in archive.infolist():
        p = pathlib.PurePosixPath(item.filename)
        if item.is_dir() or p.is_absolute() or ".." in p.parts:
            continue
        if len(p.parts) == 3 and p.parts[:2] == ("lib",abi) and p.suffix == ".so":
            dest = app / "src/main/jniLibs" / abi / p.name
        elif p.parts[0] == "assets":
            relative = pathlib.Path(*p.parts[1:])
            if (app / "src/main/assets" / relative).exists() or (lib / "src/main/assets" / relative).exists():
                continue
            dest = app / "src/main/assets" / relative
        else:
            continue
        data = archive.read(item)
        dest.parent.mkdir(parents=True, exist_ok=True)
        if dest.exists():
            assert dest.read_bytes() == data, "Native/asset collision: " + str(dest)
        else:
            dest.write_bytes(data)
        inventory.append(hashlib.sha256(data).hexdigest()+"  "+str(dest.relative_to(source)))
guest_lib = "libqemu-system-aarch64.so" if guest_preset == "arm64" else "libqemu-system-x86_64.so"
assert any(guest_lib in x for x in inventory)
assert any("libqube.so" in x for x in inventory)
(source / "REUSED-BINARY-INVENTORY.txt").write_text("\n".join(sorted(inventory)) + "\n")
print("SOURCE_LAB_FRONTEND_PREPARED", abi, flush=True)
