# DB-P08 Audio & Calls — preflight

Status: IN_PROGRESS (2026-12-11). Tracking: [DriveBridge #10](https://github.com/hp8crn9vmd-code/DriveBridge/issues/10). Source of scope: [MASTER_PLAN](MASTER_PLAN.md) revision 1.0, section 07 (audio engine, call engine) and benchmarks B08 and B09.

## Scope

- Measured audio routes.
- Focus and ducking.
- Media and navigation separation.
- Real, permitted call controls and overlays.
- Verified microphone capability.

The plan asks to validate with non-silent content, not merely PCM traffic. It also says not to imply voice microphone transport when the receiver advertises VOICE_MIC=0.

Acceptance (issue #10):
- Non-silent audio, A/V sync, interruptions and recovery.
- Permissions and unsupported paths.
- OEM audio and safety priority.
- Exact commits, runs, results and limitations recorded.

Emulator runs are deferred to the release-candidate batch (owner decision, 2026-12-11). Receiver playback needs a real head unit.

## Existing pieces (inventory, not completion)

| Area | Code | Evidence today |
| --- | --- | --- |
| Desktop audio capture | `dex/DesktopAudioCapture.kt`, `DesktopAudioPolicy`, `DesktopAudioClock` | Playback capture of media, navigation and assistant at 48 kHz stereo; non-silent buffers logged every 10 s |
| A/V sync | `link/DesktopAvTimeline.kt`, `link/ReceiverAudioCalibration.kt` | PCM held to the video timeline, with a receiver trim; stale PCM dropped |
| Transport audio deadlines | `link/AudioQueueAdmission.kt` | Timed audio packets expire or overflow by count |
| Route isolation | QA audio route probe | EV-112: API34 emulator, 20/20 isolated trials; media, navigation and assistant tones each detected alone, alarm excluded |
| Android Auto audio and microphone | `aa/AaAudio.kt`, `aa/AaMic.kt` | Android Auto path |
| Call state | `PhoneCalls.kt`, `aa/CallStateSource.kt` | Telephony call state when enabled and permitted |
| Telemetry | `diag/telemetry` | No audio metric before EV-205 |

## Steps

1. **Audio measurements in telemetry (EV-205).** Desktop PCM:
   - capture to hand-off age;
   - stale share;
   - non-silent share.

   This is the in-app source for "non-silent" and for audio held to the video timeline.
2. **Interruptions and recovery (EV-206).** Desktop audio outages and their recovery time are now in telemetry.
   - What is an outage: a running capture is released for a receiver-side reason (no completed write within the output lease, the receiver asking for Bluetooth audio), or the capture fails.
   - What is not an outage: user, access and session changes.
   - Calls today:
     - Call audio is never captured; the playback mix covers media, navigation and assistant only.
     - On a VW CNS2 Delphi receiver, a telephony ringing or active state pauses media and drops its queued tail. Media resumes when the call ends and the player is playing (`AaBridgeTest`).
     - Other receivers are left unchanged, and the call state is not reported to them.
     - Call controls beyond this, and call overlays, remain open.
3. **Microphone capability (EV-207).** On the Android Auto path, a receiver that advertises `VOICE_MIC=2` (no voice support) is never asked to record. Car mode rejects the microphone, and auto mode opens the phone microphone at once. The desktop path carries no microphone.

   **Open question for the owner.** The plan's sentence names `VOICE_MIC=0`. The repository's Baidu reference (`Handshake.baiduMicStart`, FeatureConfigManager micStatus) reads the values as:
   - `0`: head unit microphone, the default;
   - `1`: phone microphone;
   - `2`: no voice support.

   So `0` is not treated as "no microphone" without the owner's decision and receiver evidence.
4. **Non-silent media and navigation scenarios (B08, B09)** in the release-candidate batch.
5. **Acceptance review** against issue #10.
