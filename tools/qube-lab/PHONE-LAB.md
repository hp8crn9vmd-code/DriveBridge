# ARM64 Android 17 physical-phone LAB

This is an opt-in, debug-only feasibility test, not a production DriveBridge release.
Keep the normal DriveBridge installation unchanged. Never test while driving.
The lab uses package `com.qubevm.main.lab`; it does not replace the phone OS.

## Inputs
- Direct-import phone-host LAB APK from [run 48313062730](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48313062730), [artifact 16288817952](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48313062730/artifacts/16288817952), exact commit `d090da04971493a54f5d0e1eb7b09247c5954a59`.
- Artifact ZIP SHA-256: `a99d13a045d87fdb2caeb815066e1bede51249a62b79dfea91eb0c28b8979327`; 54,429,247 bytes.
- APK `QubeVM-DriveBridge-ARM64-LAB.apk`: 158,584,016 bytes; SHA-256 `78781110b6c1933ea34ebf09b1a408afff6230a27b21c49da10ad5995003f72a`. Independently re-read all 13 manifest hashes and both ZIP CRCs: all match. 13 ARM64 native libraries; both 64 MiB firmware images match their pinned digests. Build report confirms v2 debug signature and target SDK 37; not a production signature.
- Preserve the complete artifact (source, overlay and GPL notice); do not distribute the combined native engine separately as a stable production release.
- Guest archive: [pinned LineageOS ARM64 UTM bundle](https://github.com/jqssun/android-lineage-qemu/releases/download/v2026.11.29/UTM-VM-lineage-24.0-20261129-jqssun-virtio_arm64only.zip).
- Prefer direct import of the unchanged ZIP from Downloads. The previous extracted-disk path remains an optional fallback using `prepare-arm64-guest.py` (Python 3 and qemu-img). Do not import UTM executable configuration.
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
3. Copy the exact original UTM ZIP into Downloads, without renaming or extracting it. Alternatively, copy both verified disks into Download/DriveBridge-Android17-ARM64.
4. Open the lab, explicitly grant file access if you accept the requested scope,
   choose Prepare Android 17 ARM64 LAB, and wait for verified disk import.
5. Select the new LAB machine and press Start. Do not change the original
   DriveBridge app, enable root, or attach a vehicle.
6. Record elapsed time, the exact visible screen, and whether the guest responds
   to touch. Stop if the phone becomes hot, unresponsive or low on storage.

A successful import or changing framebuffer is not a boot pass. Require stable
guest Home, responsive input, measured guest identity and app foreground checks
before any integration claim. The physical-phone trial is not yet performed.

## Separation from the unified APK

This artifact is the separate QubeVM-based phone LAB, not `com.headswap.desk` with the embedded engine. The unified build recovery is tracked in [run 48333461533](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48333461533). No physical phone runtime, persistent app data, Google account support, or CarLife behavior is certified here. Do not replace the normal DriveBridge installation or use the LAB while driving.
