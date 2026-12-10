# DriveBridge Launcher ARM64 Android 17 phone lab

The debug APK installs under `com.drivebridge.launcher.guestvmlab` alongside the
production Launcher. This is a stationary, account-free test of the guest's first boot.

## Inputs
- `DriveBridge-Launcher-Android17-guest-LAB-arm64-v8a.apk` from [artifact 16323655023](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48379373173/artifacts/16323655023), with its `SHA256SUMS.txt` and APK signature report.
- APK SHA-256: `a6def89575ab26d35dfd609f5656452d0cf9b5efffea512ed389fa638002c1b7`. This package targets API 37 and declares Android 13 as its minimum host version. The minimum host version is an installation setting.
- The separate 4 GiB/four-vCPU build is in [artifact 16326722232](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48385485433/artifacts/16326722232), APK SHA-256 `ced3ad300af0aebd13f4c0174aead2f4a5e05a502de7308ae1d6a4d4d5777276`. Use a clean lab install for this build because its debug signing certificate differs. Both configurations displayed the startup animation in disposable SDK-host tests. Full guest startup still requires verification.
- Guest archive: [pinned LineageOS ARM64 UTM bundle](https://github.com/jqssun/android-lineage-qemu/releases/download/v2026.11.29/UTM-VM-lineage-24.0-20261129-jqssun-virtio_arm64only.zip).
- Place the pinned ZIP in Downloads under its original filename. The Android file picker grants read access to the selected archive. Launcher verifies the archive and writes the two checked disk images in its private storage.
- Original archive SHA-256: `a3f70a6fb2b354fe15a18daeaaeae55617d0436c5e4a1e40b710adf51fcc2480`.

## Optional USB diagnostics
Enable USB debugging temporarily and authorize only your own trusted computer.
Run `python3 phone-preflight.py --out phone-preflight.json`. The command
only reads ABI, API, SELinux mode, memory totals, data space, host page size when available and the exact lab
package presence. It refuses non-USB, emulator, multiple or unauthorized
devices. It never changes permissions, installs packages or records serials.
The RAM and storage thresholds are conservative LAB admission criteria,
not proof that Android 17 runs within 2 GiB.

## Manual preparation
1. Verify the APK against the build artifact SHA256SUMS.txt and signature.
2. Install the lab APK using Android's normal package installer.
3. Copy the verified guest ZIP into Downloads.
4. Open the lab, choose **Prepare Android 17 ARM64 LAB**, select that ZIP, and
   wait for **Android 17 ready**.
5. Select **DriveBridge Android 17 ARM64 LAB** and press **Start**.
6. Record elapsed time, the exact visible screen, and whether the guest responds
   to touch. Stop if the phone becomes hot, unresponsive or low on storage.

A successful import or changing framebuffer is not a boot pass. Require stable
guest Home, responsive input, measured guest identity and app foreground checks
before any integration claim. The physical-phone trial is not yet performed.
