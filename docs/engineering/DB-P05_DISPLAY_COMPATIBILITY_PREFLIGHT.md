# DB-P05 Display & Compatibility — preflight

Status: IN_PROGRESS (2026-12-11). Tracking: [DriveBridge #7](https://github.com/hp8crn9vmd-code/DriveBridge/issues/7). Source of scope: [MASTER_PLAN](MASTER_PLAN.md) revision 1.0, sections 03 and 04 (display engine).

## Scope

- Native negotiated resolution, adaptive DPI, and capability and screen profiles.
- Portrait, landscape, square, split and ultrawide viewports.
- Safe OEM priority and an authenticated CarLife connection.
- Separate advertised, verified and unsupported capabilities.
- Distinguish the owned projection from the physical display and the vehicle allocation.
- Investigate the Honda allocation independently.

Acceptance (issue #7):
- A geometry and input mapping matrix.
- Receiver evidence for the actual area.
- Explicit unsupported and fallback states.
- No false fullscreen claims.
- Exact commits, test runs, measured results and limitations are recorded.

Emulator runs are deferred to the release-candidate batch (owner decision, 2026-12-11). Receiver and vehicle evidence needs a real head unit.

## Existing pieces (inventory, not completion)

| Area | Code | Observed today |
| --- | --- | --- |
| Desktop picture size | `aa/DesktopVideoSelection.kt` (`DesktopGeometryPolicy`, `NativeDesktopGeometry`) | Any orientation (EV-195): long side 640–1920, short side 480–1080, even sizes; Auto takes the receiver's first request, otherwise 1280 × 720 |
| Desktop density | `DesktopGeometryPolicy.density` | 160 DPI at 900 px height, scaled with height, 120–640 |
| Android Auto geometry | `aa/VideoMode.kt` | Preset and custom modes with margins, cropping and `mapTouch` scaling |
| DeX source | `dex/DexVideoGeometry.kt` | 1280 × 720 required, verified from the SPS |
| Split and dashboard viewports | `desktop/SplitViewport.kt`, `DashboardViewport.kt`, SDK `WorkspaceBounds` | Pure host-side bounds, minimum pane size |
| Thermal and memory caps | `aa/ThermalThrottle.kt` | Frame-rate and bitrate ceilings (DB-P04) |

## Steps

1. **Explicit fit and geometry matrix (EV-192).**
   - Gap found: with Auto, a receiver request outside the supported range silently fell back to 1280 × 720, with no reason recorded. This covered portrait requests and anything over 1920 × 1080.
   - `aa/DisplayFit` now states the fit: `NATIVE` (exactly the requested size), `USER_SIZE` (a fixed size chosen by the user) or `FALLBACK`. Any size that was not used gets a reason: `NOT_REPORTED`, `PORTRAIT`, `TOO_SMALL`, `TOO_LARGE` or `ODD_DIMENSION`.
   - The session logs every fit that does not match the request and keeps it in `CarLifeState.displayFit`.
   - A matrix test covers 17 receiver requests across the shapes above, with 1:1 touch mapping at the corners and centre of every native shape.
   - The Android Auto path (EV-193): every preset and 10 custom sizes keep their aspect ratio and have centred crops. Touch covers the interface region monotonically, and passthrough substitutes are known presets.
   - The fit is shown to the user (EV-194): the home video stage names a fixed user size or a fallback size, and the shared log carries the fit line.
2. **Portrait support.** The owner decided on 2026-12-11 that all orientations are supported.
   - Desktop path (EV-195): `DesktopGeometryPolicy` bounds the long and short side, so portrait and square requests are used natively. The automatic scale follows the short side. The `PORTRAIT` fit reason is removed. A 720 × 1280 portrait preset is added, and the custom size dialog accepts portrait.
   - Android Auto path (EV-196): portrait presets P720 and P1080 on AA portrait frames (protocol codes 6 and 7). Custom sizes in any orientation use portrait frames for portrait. The passthrough fallback keeps the orientation (P720).
   - Not verified on a device: portrait decoding and display on a head unit, encoder support beyond `areSizeAndRateSupported`, and whether the phone's Android Auto honours a portrait frame request.
3. **Receiver area evidence.** Compare the request with the head unit's actual visible area on real units. Needs a device.
4. **Acceptance review** against issue #7.
