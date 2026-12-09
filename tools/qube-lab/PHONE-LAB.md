# ARM64 Android 17 physical-phone LAB

This is an opt-in, debug-only feasibility test, not a production DriveBridge release.
Keep the normal DriveBridge installation unchanged. Never test while driving.
The lab uses package `com.qubevm.main.lab`; it does not replace the phone OS.

## Inputs
- Verified phone-host APK from [run 48248007553](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48248007553).
- Guest archive: [pinned LineageOS ARM64 UTM bundle](https://github.com/jqssun/android-lineage-qemu/releases/download/v2026.11.29/UTM-VM-lineage-24.0-20261129-jqssun-virtio_arm64only.zip).
- Extract the two pinned QCOW2 disks using `prepare-arm64-guest.py` (Python 3 and qemu-img). Do not import UTM executable configuration.
- Original archive SHA-256: `a3f70a6fb2b354fe15a18daeaaeae55617d0436c5e4a1e40b710adf51fcc2480`.

## USB-only preflight
Enable USB debugging temporarily and authorize only your own trusted computer.
Run `python3 phone-preflight.py --out phone-preflight.json`. The command
only reads ABI, API, SELinux mode, memory totals, data space and the exact lab
package presence. It refuses non-USB, emulator, multiple or unauthorized
devices. It never changes permissions, installs packages or records serials.
The RAM and storage thresholds are conservative LAB admission criteria,
not proof that Android 17 runs within 2 GiB.

## Manual preparation
1. Verify the APK against the build artifact SHA256SUMS.txt and signature.
2. Install the lab APK using Android's normal package installer.
3. Copy vda.qcow2 and vdb.qcow2 into Download/DriveBridge-Android17-ARM64.
4. Open the lab, explicitly grant file access if you accept the requested scope,
   choose Prepare Android 17 ARM64 LAB, and wait for verified disk import.
5. Select the new LAB machine and press Start. Do not change the original
   DriveBridge app, enable root, or attach a vehicle.
6. Record elapsed time, the exact visible screen, and whether the guest responds
   to touch. Stop if the phone becomes hot, unresponsive or low on storage.

A successful import or changing framebuffer is not a boot pass. Require stable
guest Home, responsive input, measured guest identity and app foreground checks
before any integration claim. The physical-phone trial is not yet performed.
