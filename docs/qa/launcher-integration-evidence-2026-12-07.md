# Independent Launcher integration evidence — 2026-12-07

Scope: disposable Android 16 (API 36) emulator. This is not a physical vehicle or USB CarLife certification. The production release remains unchanged.

| Cycle | Verified progress | Remaining failure |
| --- | --- | --- |
| [4](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47853783711) | Host and Launcher built; seed readback passed | Framework owner getters unavailable |
| [5](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47855356728) | Independent ownership diagnostic executed | Both reflection paths unavailable; diagnostic text fallback did not establish ownership |
| [6](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47856757030) | Authenticated display helper and negative controls passed; parent creation returned | Test fixture could not read hidden display group |
| [7](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47858201883) | Parent ownership verified, Launcher on display 4 | Neither target task observed; resume timestamp cleared |
| [8](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47860148206) | Prior resume record retained | Neither target task observed; layout request rejected |
| [9](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47863642596) | Layout accepted on second attempt; first task on display 5 | Second launch accepted but no second task observed; no refreshed resume record |
| [10](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47865809414) | SDK comparison and SDK setup passed at time of writing | Build and runtime result pending |

## Cycle 9 primary evidence

[Job log](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47863642596/job/146784057882), artifact 16078644583, files split-stages.txt, initial-activity-failure.txt, initial-display-failure.txt and initial-failure.png.

| Event (UTC) | Observed |
| --- | --- |
| 16:19:38.925 | Restore record valid; both catalog entries available |
| 16:19:38.929 | Host layout reservation rejected |
| 16:19:38.946 | Attempt 0 rejected |
| 16:19:40.248 | Attempt 1 accepted |
| 16:19:41.103 | Layout observed |
| 16:19:41.125 | First launch accepted |
| 16:19:42.115 | First placement observed |
| 16:19:42.179 | Second launch accepted |
| 16:20:02.349 | Split failed; restoration context true |

Final placement: parent 3, Launcher 4, Settings 5, fixture absent. The saved failure screenshot shows the actual Launcher home with the split rejection message. The pre-teardown activity dump confirms the three allocated displays/tasks. These observations do not prove why the second launch failed: Binder acceptance is not execution. The cycle 10 changes trace dispatch, authorization, surface availability, creation and placement while retaining ownership checks.

## Release gates

- Actual independent Launcher and two distinct application tasks on three registered, authenticated child displays.
- Fixture pixels in the composed projection; production parent touch changes the fixture and retains the first pane.
- Fresh observed resume record and verified reconnect without re-seeding.
- Keep separate group isolation and physical projection evidence distinct; this split test does not certify either.
- Do not publish a stable release solely on build or unit-test success.
