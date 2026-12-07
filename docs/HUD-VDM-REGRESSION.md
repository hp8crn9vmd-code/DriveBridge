# HUD after migration to the independent VDM display

Comparison with the working 0.5.1 (`e5c0bd6`) found no changes in NAVI serialization over USB CarLife. A regression was found before the transport: the foreground reader still required the application UID to own the display, but Android 17 VDM is created with an actual shell owner. The same reader incorrectly selected the Assist request package name from the display UID. In addition, the general physical-phone lock guard disabled reading even though the independent desktop continued navigation.

The fix separates two responsibilities. Authenticated VdmHostLink issues a process-local capability for the exact live display family; the ID, native Binder, group, current session and current visible pane lease are verified before the request and after the callback. Android receives the actual calling application's name rather than the native display owner's name. No blanket trust of UID 2000 displays was added. The old separate shell helper is not selected for VDM.

When the physical phone is locked, only the verified independent group of the current HeadSwap-owned display is allowed. Display 0, unrelated windows, hidden panes and replaced sessions are not read. The extracted data fields, Yandex Maps/Navigator whitelist, notification permissions and user HUD setting are preserved.

Verification: the pane close/reopen unit regression invalidates the previous capability before a delayed result can arrive; VdmRuntimeProbe adds five native ownership/retirement/PIN checks. Ownership checks were completed in the subsequent VDM matrix. Actual Yandex Assist on Samsung is confirmed below; output on a physical Honda remains a mandatory incomplete check.

## Samsung build 46: actual source and CarLife confirmed

`artifacts/0.6.0-local/samsung-vdm/hud46-logcat.txt`: with real PIN locking, the foreground reader switched to activation, produced a maneuver and transmitted NAVI_NEXT_TURN_INFO with action 1/2, nextTurn 3 and distance 2000. The receiver visibly showed "right, 2.0 km" (translated), matching the current Yandex Navigator guidance. Music metadata was also observed. This is a positive test of the actual application and USB CarLife on Samsung, not a synthetic navigation fixture.

Output on the physical Honda instrument cluster has not yet been verified. Distance changes while driving are likewise not claimed as results of a static route on a stationary phone.
