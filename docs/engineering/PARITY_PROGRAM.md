# Protocol and Competitive Parity Program (PX-01–PX-10)

**Status:** APPROVED by the owner on 2026-12-11 as master plan revision 1.6. PX-01 IN_PROGRESS ([audit](PX-01_PROVENANCE_AUDIT.md), [clean-room procedure](CLEAN_ROOM.md), [legal matrix](PROTOCOL_LEGAL_MATRIX.md)).
**Owner goal (2026-12-11):** DriveBridge must exceed HSD on every measured criterion and contain every projection protocol HSD supports, integrated in this repository and working correctly; DriveBridge Launcher must exceed DriveDeck.

This program does not replace DB-P01–DB-P14. Each PX phase maps onto existing phase issues, reuses the B01–B18 benchmark suite and provisional targets in [MASTER_PLAN.md](MASTER_PLAN.md) §12–13, and follows [GOVERNANCE.md](GOVERNANCE.md). On approval, §01 of the master plan changes from "initial target is USB CarLife" to the protocol scope below.

## 1. Competitor baseline (static evidence only)

Source: owner-supplied APKs and offline analysis, 2026-12-11. HSD 0.8.5 (238) SHA-256 `ee7aa724…d17e68`, package `com.hsd.universal`, min/target SDK 30/37. DriveDeck 0.7.5 (392) SHA-256 `4b33a7cc…95ef8`, package `ru.drivedeck.headswap`, min/target SDK 26/35. Static DEX indexes, not runtime measurements.

| Family | HSD 0.8.5 routes | HSD projection class | DriveBridge today |
|---|---|---|---|
| Android Auto | USB, wireless (Bluetooth + Wi-Fi), LAN phone-server, LAN head-unit-server | `AutoProjection` | Not built ([PR 24](https://github.com/hp8crn9vmd-code/DriveBridge/pull/24) does not compile) |
| CarPlay | Wireless, USB | `CarPlayProjection` | Not built (PR 24, wireless only) |
| HiCar | Wireless, USB | `HiCarProjection` + native `libhsd_hicar_auth` | None |
| CarLife | USB, Wi-Fi | `CarLifeSession` | **Shipping** (USB + wireless) |
| Carbit / Car-Link | USB, Wi-Fi | `CarbitProjection` | None |
| WeLink | USB | `WeLinkProjection` | None |
| Erya | USB, Wi-Fi | `EryaProjection` | None |
| ICCOA | USB, access point, direct | `IccoaProjection` | None |

18 HSD routes; DriveBridge ships 2. HSD 0.8.5 release notes also list experimental Car-Link (CarAuto Global) USB/Wi-Fi; PX-06 must confirm whether that is a separate family or a Carbit variant.

DriveDeck 0.7.5 settings schema: 165 `drive_deck` keys, 61 `drivedeck_obd` keys, 1 weather key. Feature areas: dock/home/windows/split, themes, music widgets, quick settings, OBD-II (ELM/STN over Bluetooth, Wi-Fi, USB), speed warning, TEYES readings, voice assistant, weather, update channels, language packs. It depends on Yandex cloud services for weather, speed limits and updates.

## 2. Non-negotiable rules for this program

1. **Clean-room implementation.** HSD 0.8.x source is not published and carries no license file. Disassembly and RE indexes may be used only to write behavior specifications (messages, states, timings, observable behavior). Code is written independently from those specifications, open specifications, public open-source projects and our own captures. No code, native libraries, resources or strings derived from HSD or DriveDeck binaries enter this repository.
2. **Open-source reuse only under compatible licenses**, with notices kept: AARE (GPL-3.0, Android Auto), CarDeck (MIT, CarPlay/AirPlay/iAP2), aasdk protocol definitions (GPL-3.0), Bouncy Castle (MIT-style).
3. **No extracted secrets.** No private keys, vendor certificates with private material, or authentication libraries lifted from other apps. A protocol that cannot operate without such material is marked BLOCKED, not shipped.
   *Provisional exception (owner decision 2026-12-11, pending counsel review):* the shipping CarLife engine, inherited from HeadSwap Desktop, contains authentication material that its source comments attribute to Baidu CarLife 8.6.7. CarLife stays in production unchanged under rule 5 while counsel reviews it. No new material of this kind may be added, and the exception does not extend to other protocols.
4. **Evidence before claims.** A protocol counts as supported only after it passes its acceptance gate on a software receiver *and* on at least one physical head unit. Emulator success is not vehicle proof.
5. **CarLife is never regressed.** Every phase runs the existing CarLife regression suites; `PHONE_PROJECTION` (or its successor) stays default-off until PX-10 acceptance.

## 3. Definition of "exceeds"

For each family and each applicable B01–B18 scenario, on the same phone, receiver, cable/network, negotiated resolution, FPS, codec and bitrate, with ≥10 runs per side:

- **Primary metrics** (first usable video, active FPS and frame pacing, frame age, touch-to-wire p95, reconnect success, crash-free session time): DriveBridge strictly better on p50 and p95.
- **Secondary metrics** (PSS/RSS, CPU, energy, temperature, setup steps, time to first connection): no worse than HSD beyond the stated measurement tolerance.
- **Coverage:** every HSD route either passes in DriveBridge or carries an owner-approved BLOCKED record with its legal or technical reason.
- **Launcher vs DriveDeck:** every DriveDeck feature area has an equal or better DriveBridge Launcher equivalent, or a documented, owner-approved exclusion; DB-P11 UX tasks show fewer errors and interactions at equal or better completion.

Nothing is declared superior until PX-10 publishes the paired results, including any metric where HSD or DriveDeck remains ahead.

## 4. Phases

Each phase records its scope, exact commits, CI runs, test environment, results and limitations in [EVIDENCE.md](EVIDENCE.md) and its DB-P issue.

### PX-01 — Legal, provenance and clean-room foundation (DB-P01)
- Audit PR 24 file by file: origin, license and copyright holder. Keep AARE/CarDeck/aasdk files with notices; remove or rewrite any file whose provenance cannot be shown to be compatible. Review the two Android Auto `.der` certificates under rule 3.
- Request the HSD 0.8.x corresponding source from its author. HSD ships GPL-3.0 AARE, so the source is the lawful path to reuse; until it arrives, rule 1 applies.
- Publish a protocol legal matrix (trademarks, interoperability, authentication requirements) for all 8 families; HiCar and CarPlay need explicit owner sign-off.
- Write a clean-room procedure: specification authors versus implementers, specification template, and review checklist.
- **Exit:** PR 24 provenance resolved; legal matrix approved; no unlicensed third-party code on any branch intended for `main`.

### PX-02 — Measurement harness and paired competitor baseline (DB-P02, DB-P13)
- Implement the master plan's diagnostics schema across all routes: requested, supported, applied, observed and measured values per session.
- Build or adopt a software receiver per family for CI and repeatable comparison (extend the existing CarLife head-unit emulator; add Android Auto and CarPlay receivers first).
- Record HSD 0.8.5 and DriveDeck 0.7.5 baselines for B01–B18 on a pinned phone and receiver.
- **Exit:** reproducible HSD baseline with ≥10 runs per scenario; DriveBridge CarLife measured the same way.

### PX-03 — Unified projection core (DB-P05, DB-P06)
- Finish the `ProjectionEndpoint` architecture: one session owner, route selection, a single desktop output and final encode shared by all protocols, and route switching without restarting the service.
- Make PR 24's tree compile (114 known errors, see [PROTOCOL_INTEGRATION_RECONCILIATION.md](https://github.com/hp8crn9vmd-code/DriveBridge/blob/feat/protocol-integration-aa-carplay/docs/engineering/PROTOCOL_INTEGRATION_RECONCILIATION.md)) using only material cleared in PX-01, adding protocol-neutral interfaces to the core instead of forking CarLife classes.
- **Exit:** `assembleDebug` and `testDebugUnitTest` pass; CarLife regression suites unchanged; a stub endpoint passes lifecycle tests.

### PX-04 — Android Auto, all four routes (DB-P05)
- Starts with a feasibility gate: the ported phone-identity acquisition was removed under rule 3 (PX-01 audit finding 1). Android Auto stays BLOCKED until a lawful phone identity path is demonstrated.
- USB AOA, wireless (Bluetooth RFCOMM bootstrap + Wi-Fi), LAN phone-server, LAN head-unit-server, on AARE.
- Video configuration negotiation, touch, media and navigation audio, microphone, and the cluster where offered.
- **Exit per route:** software receiver plus ≥1 physical head unit; B01, B06, B07, B08 and B12 measured and compared with HSD.

### PX-05 — CarPlay, wireless and USB (DB-P05)
- iAP2 over Bluetooth and Wi-Fi, AirPlay pairing and verification, H.264 video, audio and touch, on CarDeck (MIT). Add the USB route.
- Gated by PX-01 owner sign-off on the legal matrix.
- **Exit:** as PX-04, on ≥1 wireless and ≥1 USB CarPlay head unit.

### PX-06 — CarLife plus the Chinese ecosystem (DB-P05)
- Bring CarLife Wi-Fi to parity with USB.
- Clean-room Carbit/Car-Link, WeLink, Erya and ICCOA from published specifications and our own lawful captures of our own receivers.
- HiCar: feasibility gate. Ship only if authentication works without extracted proprietary material (rule 3); otherwise record BLOCKED with evidence.
- **Exit:** each route passes on a software receiver and ≥1 physical head unit, or carries an owner-approved BLOCKED record.

### PX-07 — Performance beyond HSD (DB-P04, DB-P06, DB-P07, DB-P08)
- Per protocol: frame pacing, adaptive bitrate, IDR/SPS handling, receiver-specific limits learned from negotiation and diagnostics (not hard-coded guesses), thermal governor, bounded queues.
- Automatic A/V sync calibration (measured test tone plus a frame marker) instead of HSD's manual per-car offset; touch pacing; memory and resource budgets.
- **Exit:** master plan §12 targets met; primary metrics strictly better than the PX-02 HSD baseline for every shipped route.

### PX-08 — Setup, reliability and recovery (DB-P03, DB-P12)
- Computer-free activation (in-app Wireless Debugging pairing, as in HSD), Shizuku, and the existing local activation in one guided flow with self-diagnosis and a stated fix for each failure.
- Automatic receiver geometry with detection of letterboxed versus full-screen output, including the Honda e:NS1 investigation.
- Reconnect, process death, phone lock and reboot recovery for every route.
- **Exit:** B11, B12 (50 cycles), B13 and B14 pass on every shipped route; fewer setup steps than HSD in a timed task.

### PX-09 — DriveBridge Launcher beyond DriveDeck (DB-P09, DB-P10, DB-P11; Launcher repository)
- Build a feature matrix against the 165 + 61 DriveDeck settings, grouped by area; each row is implemented, exceeded, or excluded with a reason.
- Areas: dock and home (all edges, auto-hide, transparency), windows, split and fullscreen without relaunch, themes (vehicle lights, sunset, schedule), music widgets, notifications and calls, instrument cluster, phone curtain, quick settings, OBD-II (ELM/STN over Bluetooth, Wi-Fi and USB; fuel, trip, battery), speed warnings, head-unit readings where an open interface exists, voice entry, weather.
- Privacy-preserving providers only: no location leaves the phone without explicit consent, and no Yandex dependency.
- Localization: English remains the default. Adding Arabic (RTL) and other UI languages needs an owner amendment to the English-only rule.
- **Exit:** matrix complete; B05, B15 and B17 better than DriveDeck; DB-P11 UX study results recorded.

### PX-10 — Comparative verdict and stable release (DB-P13, DB-P14)
- Run the full paired comparison (§3) on the phone and vehicle matrix, at minimum Honda e:NS1 plus one head unit per shipped family.
- Publish every result, including losses.
- Signed release with upgrade continuity, rollback and CarLife regression evidence. New protocols become default only where they won their comparison.
- **Exit:** owner acceptance of the published comparison; release gates pass.

## 5. Order and dependencies

PX-01 → PX-02 → PX-03 are sequential and block everything else. PX-04, PX-05 and PX-06 may run in parallel after PX-03. PX-07 and PX-08 start per route as each protocol passes its gate. PX-09 runs in parallel in the Launcher repository against the pinned SDK. PX-10 runs last.

## 6. Hardware the program cannot proceed without

Physical head units (or vendor test benches) for each family, a pinned reference phone, and the owner's vehicle(s) for stationary validation. Phases that require hardware stay IN_PROGRESS until it is available; software-receiver results alone never close a protocol phase.

## 7. Owner decisions required

1. Approve this program as master plan revision 1.6.
2. Approve the PX-01 clean-room rule for PR 24 content and the HSD source request.
3. Sign off on the legal matrix for CarPlay and HiCar.
4. Decide whether to amend the English-only UI rule (Arabic RTL first or second).
5. Provide or approve procurement of the head units and vehicles listed in §6.
