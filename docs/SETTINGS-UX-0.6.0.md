# Grouped settings — 0.6.0

The user's latest decision on November 9 replaces the previously chosen nested sections. Settings appear on one scrolling screen. Keys and saved values remain unchanged; the availability exception is the temporarily disabled head unit notification shade.

| Group | Contents |
|---|---|
| Video settings | Resolution and custom size, DPI and custom DPI, bitrate and custom bitrate, application DPI correction; phone display control, blanking method and timer |
| Audio | CarLife audio transmission, automatic music resumption, access status |
| Head unit notifications | Disabled toggle and temporary-disable message |
| Instrument cluster and HUD | Guidance, navigation notification settings, HeadSwap access link, music explanations |
| Application permissions | Button opening the only nested permissions page and overall status |
| HeadSwap Desktop components | Install and update components; DriveDeck and CarBridge appear consecutively, without a component selector |
| Maintenance | Repeat initial setup and send log |

On the permissions page, a green check means granted access, a red cross means missing access. Icons are supplemented by text and accessible state descriptions. Selecting a row opens the actual system request or activation; the icon itself does not toggle permissions. Status refreshes on return. Overlay permission remains listed but is unnecessary for the disabled shade.

After initial setup, Grant application permissions opens only activation: Wi-Fi with code entry in the app or notification, computer commands, or the method supported by the selected profile. Initial setup and component installation buttons no longer appear here. A separate settings button repeats the wizard.

Blanking method and timer remain visible with saved values even when display control is disabled. Connection, profile and connection type remain on the home screen. Back from permissions restores the previous group position, and the next Back returns home. Activity recreation preserves page and scroll position.

The shade is disabled at model, overlay, gateway and component capability levels; a previously saved `true` cannot open it. Phone activation notifications, HUD guidance listener and music data continue working. DriveDeck333 receives no shade capability and does not intercept the shade tap.

Verification of the updated behavior is recorded in [TESTING-0.6.0.md](TESTING-0.6.0.md) with the actual build. The earlier section matrix remains historical, not verification of the new screen.
