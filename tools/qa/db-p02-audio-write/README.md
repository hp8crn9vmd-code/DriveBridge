# DB-P02 completed outbound audio DATA writes

Session-scoped observation at the existing successful transport write callback (after write/flush in StreamTransport or MultiSocketTransport). Exact channel/type pairs checked against Ch and CarlifeAudio: MEDIA 3/0x00030006, TTS 4/0x00040003, VR 5/0x00050003. Channel is protocol classification, not proof of app identity, navigation content or active route. Control/init/stop, inbound microphone type, other channels excluded. Empty messages counted separately. Declared length must exactly equal inner bytes after the 12-byte header; negative/truncated/trailing lengths not counted as valid payload. Short headers unparseable by existing Wire.parseData do not reach the collector. No content inspected or logged. Successful local write/flush does not mean remote receipt, non-silent audio or audible playback. Cumulative rate per session elapsed time (not time since audio started); first callback offset from session creation, not capture-to-wire latency. Clock regression retains count/bytes but suppresses rates for that channel. Initial intervals under one second unavailable, no valid writes after one second measured zero. Close takes one terminal snapshot and excludes later callbacks; it does not wait for the writer or claim to count every final transport byte. Logs at existing five-second interval, three fixed channel records and one terminal set; overhead not measured. No transport or audio policy changes.

## Verified locally

Kotlin compiler 1.9.0, OpenJDK 21.0.12.1, JDK17 API target. 21 assertions passed, including 8000 concurrent synthetic callbacks across four threads (not 8000 independent test cases). Exact tested collector and harness Git blobs ae75a5775d6be51d77cf805aac09e77ae71edad7 and ad9a7421721e99d6d06a84f042528501d1aa5549. Session adapter not Android-compiled here. No vehicle, playback, or throughput improvement claim.

```sh
SRC=android/app/src/main/java/com/headswap/desk/diag
QA=tools/qa/db-p02-audio-write
TMP=$(mktemp -d)
kotlinc "$SRC/AudioWriteObservation.kt" "$QA/Check.kt" -Xjdk-release=17 -include-runtime -d "$TMP/check.jar"
java -jar "$TMP/check.jar"
```
