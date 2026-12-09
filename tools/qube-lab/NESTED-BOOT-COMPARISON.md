# Nested ARM64 boot comparison — 2026-12-09

These two completed runs record observations, not boot certification. Both used an x86_64 Android SDK host, an ARM64 Android guest, TCG and 2D graphics. Neither establishes performance on a physical ARM64 phone.

| Metric | 2048 MiB / 2 vCPU | 4096 MiB / 4 vCPU |
|---|---:|---:|
| Run | [48264099994](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48264099994) | [48269065825](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48269065825) |
| Evidence artifact | 16266941696 | 16268827797 |
| Native QGE captures | 8 | 8 |
| Distinct outer screenshot file hashes | 40 | 41 |
| Final host app PSS (KiB) | 2,689,868 | 3,076,778 |
| Unique observed init Zygote SIGKILL lines | 5 | 4 |
| Observed boot_completed in UART samples | No | No |
| Stable guest HOME verified | No | No |

PSS increased by 386,910 KiB (~14.4%). The 4 GiB run still shows boot animation at the last capture. The UART files are overlapping, bounded samples; event counts are deduplicated observations, not exhaustive event counts. No matching out-of-memory or I/O-error text was observed in these samples; absence is not proof.

Increasing both RAM and vCPU count did not establish a stable boot. This comparison cannot isolate the effects of RAM versus CPU count. Do not increase the phone default or disable watchdog, SELinux, or Android security features based on this result. Preserve the original phone 2 GiB baseline. Native Linux VirGL and nested Android 2D results are different environments; neither predicts physical phone performance.

Next experimental gate: verify real foreground QGE Binder/SharedMemory frames and decoded H.264 independently. That gate is separate from stable guest boot and does not establish background operation. Existing runtime runs should finish before allocating another long boot run. 
