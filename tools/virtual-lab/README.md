# Independent guest lab

This is a feasibility experiment, not DriveBridge production integration.
The first candidate uses the unchanged Wayondroid source at 99f64b19a62500f03ee3b82175fe06ebcf54299c, GPL-3.0. Source build: https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48115701372. Use the APK only after the job succeeds and verify its artifact checksum. No signed production APK is published.

On a PC with Python 3.9+ and at least 20 GiB free, run:

    python3 tools/virtual-lab/prepare-rom.py Wayondroid-VANILLA-LAB.vrom

The script downloads the two pinned official ARM64-only Waydroid 20.0 images from 2026-09-27, checks the official archive lengths and SHA-256 digests, extracts exact image entries, and writes the upstream VROM manifest format. It does not redistribute images or request Google credentials. Sources: https://github.com/waydroid/OTA/tree/master/system/lineage/waydroid_arm64_only and https://github.com/waydroid/OTA/tree/master/vendor/waydroid_arm64_only.

Use a disposable test environment and the rootless mode only. Import the VROM in the upstream app's ROMs tab, create an instance, and observe boot and rendering. No personal accounts or data; shared UID/storage and alpha GPU path are not proven secure isolation. Do not install on a daily-use phone until the source/security review is complete. Never enable root or relax Android security. VANILLA does not contain Gemini or Google services; this gate proves neither. Actual ROM download and boot are not yet verified. Future performance comparisons must use identical workload, resolution, frames, encoding path, hardware and metrics.
