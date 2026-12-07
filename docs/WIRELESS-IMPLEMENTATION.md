# Wireless CarLife in HeadSwap Desktop 0.6.0

The base was checked against original HeadSwap revision `8ab72c8846e7777ac355ae6260ab1ce78cba0af4`, obtained November 9, 2026. Its CarLife transport is used, while HeadSwap Desktop remains the video source.

## Connection

- The head unit connects six separate CarLife TCP channels. Message format matches the original. All channels of an attempt are accepted from one address; foreign subnets and duplicate connections are rejected.
- Bluetooth RFCOMM `carlife` exchanges Wi-Fi Direct parameters. An alternative route uses a UDP beacon on the local network and a head unit or phone hotspot.
- Wi-Fi Direct and hotspot selection follow the head unit's protocol. Bluetooth support alone does not imply wireless CarLife support.
- Saving the Bluetooth head unit through CompanionDeviceManager enables waiting when it connects. HeadSwap checks the selected address, permissions and active desktop activation. Activation must still be restored after rebooting the phone.
- Bluetooth, nearby devices and local network permissions are requested when selecting Wi-Fi. Wi-Fi for ADB activation remains separate.

Settings are available on the home screen under USB / Wi-Fi / Automatic and on the CarLife over Wi-Fi page. Permissions, head unit selection and an optional saved head unit network are available there. SSID and password are not logged.

## Shared lifecycle

Wi-Fi uses the same virtual display, CarLife audio capture, music control, panel timer and HUD sources as USB. A stopped session does not resume from a delayed TCP connection completion. Cancellation closes both accepted sockets and the still-opening attempt. Reconnection retains the existing short desktop recovery period.

Automatic mode prefers a compatible USB accessory; without one, it selects the previously configured wireless head unit. If none is configured, ordinary USB waiting continues without requesting Wi-Fi permissions. Wi-Fi mode does not claim USB; the former Boolean setting migrates to USB or Wi-Fi without automatically enabling the new mode.

Connecting a cable during a Wi-Fi session requests normal USB permission. The old TCP6 session closes, and only its onClosed permits a single new USB session. After USB disconnection, AUTO can return to the configured head unit following debounce. Explicit stopping cancels continuations. This new branch requires physical wireless head unit testing; a TCP emulator alone does not prove USB/P2P handoff.

Loss of any Wi-Fi channel reports output loss before releasing the audio route. Explicit user stop is handled separately. Load counters for both transports now include a frame still being written to USB or TCP, not just queued frames. This is required for bitrate regulation during a long keyframe write.

PCM packets with a bounded waiting time are dropped on expiry both before writing and when adding new data. Each audio channel permits at most 64 KiB and 32 such pending packets; the oldest audio is dropped first. A write already started completes in full to avoid corrupting the stream. This policy does not remove INIT, STOP, other control messages or video frames. A stalled audio socket therefore cannot accumulate audio indefinitely even if the Wi-Fi video channel continues working.

## Verification

Transport unit tests use real local TCP sockets. They cover six channels without USB headers, damaged packets, duplicate connections, foreign addresses, incomplete connection, cancellation, loss of one channel and music-stop notification. Further checks cover frame accounting during a blocked write and after write failure, PCM expiry, queue bounds with blocked MEDIA and active VIDEO, and control-message ordering. The integrated check passed 27 transport tests and two audio queue-bound tests.

Integrated build and test results are recorded in the common 0.6.0 report. These checks do not replace Bluetooth, Wi-Fi Direct and reconnection testing on a real compatible head unit.

## Observations from supplied logs

All three logs use USB, not wireless transport. They contain USB I/O errors and system detach events. Those events alone are insufficient to identify the cable as the cause.

One log shows repeated short sessions of approximately 8–11 seconds. Large frames of around 600–800 KB are transmitted before disconnection. Most disconnects are not preceded by phone panel power-off. This supports investigating frame write time, transport load and encoder load rather than attributing all disconnects to the screen timer. The exact cause of physical detachments still requires head unit verification.
