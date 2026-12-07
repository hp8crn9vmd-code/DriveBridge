# HeadSwap Desktop 0.6.0 media pipeline

## What the logs showed

All three supplied logs used USB AOA. They contain sequences of repeated connections after EIO/ENODEV read and write errors. These entries confirm channel loss but do not distinguish a faulty cable from the head unit closing the channel. Short recurring sessions contain frames of approximately 600–800 KB. Sending one such frame can delay subsequent data.

In the old transport, queue counters decreased before frame writing actually finished. Consequently the bitrate controller could not see a large frame stuck inside `write`. Audio packets were bounded by message count, allowing several seconds of stale audio to accumulate. PCM used buffer read time, and the original timestamp was then lost in the bridge.

## Changes

- USB and wireless transports account for a video frame until `write/flush` completes, including time spent on unfinished writes. The controller sees channel pressure even when no subsequent frames are queued.
- A per-frame budget was introduced for compatibility with the 600 KiB buffer in the reference native CarLife receiver. Oversized frames are not sent in arbitrary pieces. Bitrate decreases, the bridge requests a new keyframe, and dependent P frames are not sent until it arrives. This is a protective compatibility budget, not a claim about every head unit's buffer size.
- The user specifies the upper bitrate in Mbps. Frame rate decreases dynamically when the queue remains congested and recovers after a calm interval. Head unit and thermal limits remain in effect. The rate of frames fed to the encoder changes, rather than dropping arbitrary H.264 reference frames.
- PCM time is calculated from `AudioRecord` frame position and `AudioTimestamp` on a monotonic clock. A continuous sample counter is retained if a hardware timestamp is unavailable.
- Capture PTS from the native video buffer is preserved through GL and the FPS gate to the encoder and transport. Internal video and PCM measurements use a monotonic clock; CarLife field units remain different: VIDEO uses seconds, PCM DATA milliseconds. This was verified in mobile Baidu CarLife 8.8.2 rather than inferred from a third-party example. Static repeats get a new monotonic timestamp; a vendor clock with a different time base has explicit fallback diagnostics. AudioRecord ring-buffer overflow is accounted for so a long read pause does not leave all subsequent audio expired.
- Captured PCM retains capture time until CarLife. Data older than the 150 ms interactive budget is discarded before enqueueing and immediately before writing. INIT, PAUSE, STOP, commands and video frames are not subject to audio data expiry. This limits data age, not playback delay.
- On reconnection, the new capture receives a new counter. An old generation cannot send audio or STOP to a new session.
- Diagnostics expose the age of unfinished video writes, pending video bytes and expired PCM packet count. Audio content is not logged.

The virtual desktop stream still uses one encoder. Swapping embedded DriveDeck windows does not itself require decoding and re-encoding another application's finished video.

## Artwork and playback

`MEDIA_INFO` now carries artwork from the selected local player's media session. A bounded JPEG image is used within the CarLife limit. Unchanged artwork is cached. Track changes, player changes and artwork disappearance are handled. Display depends on the particular instrument cluster's capabilities; emulator receipt does not establish vehicle artwork support.

Automatic playback has a separate toggle. In HeadSwap Access mode, after video and audio channel readiness, the selected paused local media session that supports PLAY is resumed. Cold-launching a player without a session and automatic resumption in the separate Shizuku backend are not yet implemented. Another player that is already playing is not replaced. Pausing on loss of the activated HeadSwap channel remains enabled independently of automatic playback.

## Verification limits

The examined public CarLife SDKs did not provide a universal acknowledgment of actual frame presentation and PCM output through speakers. Removing queues and timestamp errors is therefore not evidence of perfect synchronization on every head unit. Head unit decoder delay, audio buffering, Bluetooth and internal player synchronization must be verified separately.

Field units were verified independently of original HeadSwap in the local APK `com.baidu.carlife` 8.8.2, code271, SHA-256 `04d5089ce4954aa6cd1d4cf6c67052ce1ce8c63c5bccd5bf40e16da4c37a8454`. APK signature verification succeeded; certificate DN is `CN=Baidu Carlife` and SHA-256 is `509e03e376b676b25adc41c3dbda6dfa5d0ff12dba1c8c0ca32ad110eea78667`. `Recorder.sendVideoData` divides milliseconds by 1000 before writing VIDEO, while `MusicAudioHelper.sendMusicPCMData` through `PCMPackageHead` writes milliseconds without division. This is observed behavior of a particular Baidu client, not a public normative specification for every head unit. Neither the APK nor its decompiled code is included in the repository or package.

In the archived [native Baidu receiver](https://github.com/milesking/apollo-DuerOS/blob/master/CarLife-Vehicle-Lib/LibSource/core/CTranRecvPackageProcess.cpp#L1465-L1498), the field is parsed but the video callback receives only data and length. The archived [Baidu Android FrameDecoder](https://github.com/fgrcwp/apollo-DuerOS/blob/fddb0be12a24b501bee435a56be3f564a158fd39/CarLife-Android-Vehicle-V2.0/carlife-sdk/src/main/java/com/baidu/carlife/sdk/receiver/display/FrameDecoder.kt) assigns decode time from its own clock. Changing header units alone cannot ensure precise synchronization. The 600 KiB frame limit comes from the reference native receiver buffer; the format is also described in [original HeadSwap research](https://github.com/YegorkaPomidorka/headswap/blob/8ab72c8846e7777ac355ae6260ab1ce78cba0af4/docs/carlife-protocol.md#51-%D1%84%D0%BE%D1%80%D0%BC%D0%B0%D1%82-%D0%BA%D0%B0%D0%B4%D1%80%D0%B0-%D0%BA).

In particular, internal desynchronization in one application after its window is recreated cannot be fixed by changing transport settings for all other applications. Manual verification requires a video with a visible and audible synchronization pulse, swapping windows, pause/resume, changing tracks and reconnection. Compare CarLife and Bluetooth audio separately.
