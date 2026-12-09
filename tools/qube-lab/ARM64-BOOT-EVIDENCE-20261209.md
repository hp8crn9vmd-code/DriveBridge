# ARM64 guest boot evidence: runs 5–7 (2026-12-09)

Independent review of downloaded original Actions archives: SHA-256 matches the published artifact digest, ZIP CRC check passed for each. This is runtime evidence, not a new boot or root-cause certification.

| Run | Artifact | Guest RAM/vCPU | Distinct frames | Confirmed Zygote restarts | Boot completed |
| --- | --- | --- | --- | --- | --- |
| [5](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48339894067) | 16306495435 | 2 GiB / 2 | 29 | 3 | no |
| [6](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48348149275) | 16309666477 | 4 GiB / 4 | 32 | 3 | no |
| [7](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48360890426) | 16313718239 | 4 GiB / 4 | 27 | 3 | no |

SHA-256:
- 5: `a1deeee10004dd9610b28f23b50ca1e2f43ec971990c0303a5e1afbd2e49a9cf`
- 6: `9f705940b0f68d968e73f1d0a8e0798bc275124a12b4ed130c9fb864f9432c93`
- 7: `03a281b83febbe50ad144a5c31f218eccd46873c01e6675e0495e848e738b811`

Run 7: runner and outer Android both expose four logical CPUs; the VM worker reports four processors and 6,228,582,400 available bytes before allocation (4,294,967,296 guest bytes + 536,870,912 reserve). Admission passed. The first framework process lifetime remains almost identical across all three runs: 143.711127, 143.167178 and 144.196151 guest seconds. All nine Zygote kills had a preceding watchdog kernel trace within 7.207 seconds. Delays, by run: 0.629975/0.409383/6.624950; 1.251763/2.438762/5.912017; 0.475911/0.429136/7.206926. These are time associations, not proof of which thread or service caused the failure.

Repeated `seriallogging` status-1 exits: at 124.258599, 77.567118 and 110.008558 guest seconds respectively. Run 7 boot arguments request `androidboot.console=hvc0 androidboot.seriallogging=hvc1`. The previous QEMU configuration provided a VirtIO serial controller without attached console devices. Run 8 (commit 04de2e203fe6d452a9295933bfc37d139f17e002) adds private VirtIO console backends. This fixes the configuration omission; whether guest logging starts or boot improves must be measured, not assumed.

AIDL lazy start failure counts (activity / sensor_privacy / graphics allocator): run 5 = 447 / 9 / 0; run 6 = 611 / 16 / 0; run 7 = 474 / 9 / 4. Counts are occurrences, not distinct failures or proven causal services. No matched boot-completed action. Do not increase RAM again solely on this evidence, disable Watchdog/SELinux, or certify the stable guest. Obtain the actual guest userspace log from run 8 first. A successful native observation or compilation remains separate from a successful guest boot and phone runtime.
