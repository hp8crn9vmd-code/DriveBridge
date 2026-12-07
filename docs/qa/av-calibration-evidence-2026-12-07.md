# Emulator A/V calibration evidence — 2026-12-07

Source: [English localization verification run 77](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47845144172), six markers per arm. Values below are absolute median offsets in milliseconds unless specified.

| API | Unpaced wire | Paced wire | Unpaced decoded | Paced decoded | Receiver trim | Calibrated decoded | Calibration gate |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | --- |
| 33 | 203 | 44 | 346 | 179 | 179 | 60 | FAIL |
| 34 | 160 | 23 | 514 | 283 | 283 | 148 | FAIL |
| 35 | 114 | 32 | 200 | 121 | 121 | 47 | FAIL |
| 36 | 129 | 41 | 252 | 41 | 41 | See source job | PASS |
| 37 | — | — | — | — | — | — | Image unavailable |

Job logs: [API 33](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47845144172/job/146722694418), [API 34](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47845144172/job/146722694463), [API 35](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47845144172/job/146722694431), [API 36](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47845144172/job/146722694407).

Sender pacing improved the median transport and decoded offsets in these four particular runs. The independent receiver calibration check remained above 45 ms on API 33–35. The sample set is small and neither transport delivery nor CPU-readable decoder output is physical speaker or screen playout. Do not infer a real vehicle calibration or apply emulator trim values automatically.

The new diagnostic records the exact software decoder and the elapsed time from packet arrival to decoded flash for each matched marker, independently of audio delivery. It also reports the change in median decoder delay between paced and calibrated runs. Existing acceptance conditions remain unchanged. No new runtime result is claimed by this change.

Next verification: run the updated probe on API 33–36; inspect transport versus decoder variability before changing production timing policy. API 37 needs an available compatible image. Keep physical vehicle tests outside the current scope.
