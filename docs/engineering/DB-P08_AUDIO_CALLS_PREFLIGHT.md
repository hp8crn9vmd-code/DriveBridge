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

   **Owner decision (2026-12-12, EV-233).** The owner asked for the best and strongest option. Decided:
   - The Baidu reference governs. The plan's "VOICE_MIC=0" names the no-voice case, which is `2` on the wire.
   - `0` (and an absent key) keeps the head unit microphone, the default.
   - `1` (phone microphone): auto mode opens the phone microphone at once instead of waiting 2 s for head unit audio. Car mode keeps the user's explicit head unit choice.
   - `2`: unchanged from EV-207.

   Why this is the strongest choice:
   - Reading `0` as "no microphone" would turn off the head unit microphone on every receiver that uses the default value.
   - Honoring `1` removes a 2 s delay on receivers that ask for the phone microphone.
   - Auto mode still falls back to the phone microphone when head unit audio does not arrive.

   Evidence: `AaMicTest` (31 tests, 2 new); host unit tests 1,539/0. No receiver that advertises `1` or `2` has been observed.
3a. **Desktop navigation voice separation (EV-209).** An opt-in setting, off by default, captures navigation guidance in its own 16 kHz mono loopback and sends it on the receiver's TTS channel through the existing speech path. Media and assistant stay on MEDIA.
   - A speech gate sends only prompt bursts: it starts on sound and stops after 800 ms of silence. The receiver is therefore not held in guidance (and music is not ducked) while nothing is spoken.
   - The setting stays off until receivers are validated.
3b. **Call controls, part 1 (EV-210).**
   - **Defect fixed:** `READ_PHONE_STATE` was requested but never declared, so Android denied it without a prompt. With minSdk 33, telephony call state had never been available.
   - Opt-in call controls (accept, reject, end) through Telecom with `ANSWER_PHONE_CALLS`. Offered only for the matching call state and with both permissions.
   - The car-screen overlay that exposes them is part 2.
3c. **Call controls, part 2 (EV-211).**
   - **Second defect:** `BridgeService` always passed `CallStateSource.NONE` to the session, so telephony call state was never monitored at all, permission or not.
   - The session now monitors calls when "Report calls to head unit" or "Call controls" is on. Call state reaches the bridge and the head unit only with "Report calls to head unit".
   - A minimal, non-focusable overlay on the owned CarLife display offers Accept/Decline while ringing and End call while active. It shows no caller detail and needs overlay consent.
3d. **Focus and ducking (EV-212).**
   - **Analysis:** Android arbitrates audio focus between phone apps and, since API 26, ducks media players itself when a navigation app takes transient "may duck" focus. The desktop loopback captures player output after that ducking. DriveBridge therefore adds no focus logic of its own, which would compete with the apps' own focus handling.
   - **Measurement:** with separated guidance (EV-209), each prompt over audible music records the captured music's attenuation while guidance is audible (`AUDIO_GUIDANCE_DUCKING`, centibels).
   - With guidance mixed into music, the two cannot be told apart and nothing is measured.
   - Receiver-side ducking of the TTS channel is not observable from the phone.
4. **Non-silent media and navigation scenarios (B08, B09)** in the release-candidate batch.
5. **Acceptance review** against issue #10.

## Interim acceptance review (2026-12-11, EV-208)

This is not a completion claim. The phase stays IN_PROGRESS. No audio value has been measured in this phase, and no emulator or receiver run was made, per the owner decision.

| Issue #10 criterion | Status | Evidence | Open |
| --- | --- | --- | --- |
| Reviewed against the canonical plan | Partial | Scope section above; plan items are mapped below | Owner review |
| Non-silent audio | Instrumented, not measured | Non-silent share per captured buffer (EV-205). Isolated route playback on API34, 20/20 (EV-112), was an earlier build | B08/B09 non-silent scenarios in the release-candidate batch; receiver playback needs a head unit |
| A/V sync | Instrumented, not measured | PCM held to the video timeline: age at hand-off and stale share (EV-205); receiver trim (`ReceiverAudioCalibration`) | Values from runs; lip sync at the receiver needs a head unit |
| Interruptions and recovery | Instrumented, not measured | Outage count and recovery time (EV-206). Delphi call pause and resume are unit-tested (`AaBridgeTest`) | Values from runs; call interruption on other receivers |
| Permissions and unsupported paths | Partial | Capture needs every opt-in and the delegated permissions (`DesktopAudioPolicyTest`). A Bluetooth audio request stops USB audio. A receiver with `VOICE_MIC=2` is not asked to record (EV-207). Call state needs READ_PHONE_STATE | `VOICE_MIC` semantics decided (EV-233); receiver evidence open |
| OEM audio and safety priority | Partial | Delphi call handling; the Bluetooth route request is honoured | No other receiver's call or priority behaviour is verified |
| Commits, runs, results and limitations recorded | Met so far | EV-205 to EV-208 | Launcher tracker at the next sync |

Plan items for the audio and call engines (section 07):

| Plan item | State |
| --- | --- |
| Measured routing | Route isolation on an emulator (EV-112, earlier build). Routing is not measured on this build |
| Media and navigation separation where supported | Android Auto path: separate MEDIA and TTS channels. **Desktop path: media, navigation and assistant are captured into one MEDIA channel**, so they are not separated there |
| Audio focus and ducking | No desktop-path focus or ducking logic. Android's own focus applies between phone apps. Not covered |
| A/V sync, interruptions, recovery | Instrumented (EV-205, EV-206); no values |
| Microphone capability | Gated on `VOICE_MIC=2` (EV-207); the desktop path has no microphone |
| Authorized call state and supported accept/reject controls | Telephony call state with permission. On Delphi, steering-wheel seek during a call answers or hangs up (`AaBridgeTest.seekKeysAnswerCall`). There are no on-screen accept/reject controls |
| Minimal call overlay without loss of workspace | Not implemented |
| Respect dialer, telecom and notification roles | The app takes no dialer or telecom role and reads no phone numbers |

Not measured anywhere yet: audio age, stale share, non-silent share, outage recovery time and receiver playback for this build.

Open items, in order:
1. ~~Owner decision on `VOICE_MIC=0`~~ decided (EV-233).
2. Desktop media and navigation separation, if the receiver's TTS channel is to be used.
3. Call overlay and controls.
4. Focus and ducking.
5. B08 and B09 runs in the release-candidate batch.

## Interim review update (2026-12-12, EV-213)

This review updates EV-208 and does not replace it. It is not a completion claim: DB-P08 stays IN_PROGRESS. No value has been measured, and no emulator, device or receiver run has been made for EV-209 to EV-212.

| Issue #10 criterion | Change since EV-208 | Open |
| --- | --- | --- |
| Non-silent audio | None | B08/B09 in the release-candidate batch |
| A/V sync | None | Values from runs |
| Interruptions and recovery | **Call state is now actually monitored.** Two defects are fixed (EV-210, EV-211): the permission was undeclared, and the call source was always `NONE`. The Delphi call pause and resume can now run in the app | Device run of call interruptions |
| Permissions and unsupported paths | Call permissions are declared and opt-in, with a manifest guard test (EV-210). The call overlay needs overlay consent (EV-211) | `VOICE_MIC` decided (EV-233) |
| OEM audio and safety priority | "Report calls to head unit" now really reports calls, which was never exercised before (EV-211) | Receiver behaviour on Delphi and others |
| Records | EV-209 to EV-213 | Launcher tracker at the next sync |

Plan items (section 07), updated:

| Plan item | State now |
| --- | --- |
| Media and navigation separation | Desktop: an opt-in, off-by-default TTS channel for guidance with a speech gate (EV-209). Not validated on a receiver |
| Audio focus and ducking | Android's own focus and ducking apply, and DriveBridge adds none, by design (EV-212). With separated guidance, captured music attenuation per prompt is measured (EV-212) |
| Accept/reject controls | Opt-in Telecom accept, reject and end, with both permissions (EV-210) |
| Minimal call overlay without loss of workspace | A non-focusable bar on the owned CarLife display, with no caller detail (EV-211) |
| Others | As in EV-208 |

Not run anywhere yet:
- the navigation voice route;
- two concurrent loopbacks;
- the call overlay window;
- Telecom accept and end;
- every audio metric for this build.

Open items, in order:
1. ~~Owner decision on `VOICE_MIC=0`~~ decided (EV-233).
2. Release-candidate emulator batch: B08 and B09, separated guidance, the call overlay and Telecom actions, and audio telemetry values.
3. Receiver validation before the separation is turned on by default.
