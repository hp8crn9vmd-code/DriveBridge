# VDM integration contract for 0.6.0

Work continues after local checkpoint `a3438e6`. No release has been published. The positive API 37 experiment using a real PIN is confirmed; integration into the operational session is still underway.

## Selected architecture

The VirtualDevice and all its VirtualDisplays belong to a separate UID 2000 host. The application uses a narrow Binder interface rather than transferring control of shell-owned displays through undocumented cross-UID use of callback tokens. The experimental preallocated pool is not used: it complicates task cleanup and confirmation of Surface release and conflicts with the same-UID API contract.

One host serves at most one active producer/session. A new session receives a separate Binder capability. The parent and all child displays belong to one VirtualDevice and one verified nonzero group. Ordinary displays must not be silently mixed in when VDM fails.

## Interface separation

- `IVdmDesktopHost`: protocol version; open a session with producer lifetime Binder; verify display ID ownership; stop the host. The host accepts only our application's UID or shell for the verified internal backend.
- `IVdmDesktopSession`: create/resize/release displays, verify group, close. The session Binder serves as native producer lifetime and resides in the host. Repeated close/release is idempotent; a stale capability cannot control a new session.
- `VdmHostProvider` / `VdmHostLink`: deliver the host only from UID 2000 with a one-time nonce from the current live activated application; a new host does not replace a live one without explicit closure. The nonce is not logged.
- `OwnedDesktopDisplay`: common local and VDM display interface — display/id/resize/release and native producer lifetime. Window business logic and input protocol 17 are preserved.

## Ownership and termination

Successful release/close is acknowledged after native VirtualDisplay.release. On producer death, the host closes its entire session and exits: death of the local `:delegated` process alone is not treated as native owner death. The connector and registry monitor native lifetime to avoid releasing a Surface before producer acknowledgment.

Input/IME validation permits a shell-owned display only with confirmed ownership by the current authenticated host and producer generation. Arbitrary shell or original HeadSwap displays are not accepted.

## Activation and recovery

VDM bootstrap uses standard CDM `associate` with verification of actual package/profile/MAC/ID. The actual command syntax is verified; synthetic restore is not used. HeadSwap Desktop has a separate association identifier. Only its own records are removed; unrelated associations and roles are not reset.

The working on-phone activation and RemoteInput path is preserved. VDM is prepared after the activated process is ready. Host recovery must be time-bounded and tied to a live session; user cancellation stops retries. Dependencies on USB debugging, mDNS and ADB TCP are checked separately. A persistent adbd mode change must not be disguised as ordinary process recovery.

## Checks

1. Actual main APK: parent and two child windows in a nonzero VDM group, fresh frames and touch after PIN locking the phone.
2. Ordinary Back, keyboard, two windows, Home and DPI after moving to VDM.
3. Child/session closure, producer death and host death: no false acknowledgment, task or Surface leak, or stale capability use.
4. Reconnection, host recovery and cancellation of waiting. Physical Samsung USB remains a separate manual check.
5. Android 13–16 regressions using the previous local backend.
