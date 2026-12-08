# DB-P02 desktop audio timeline observations

Cumulative, session-local counters under the existing DesktopAvTimeline monitor. Submission counts exclude calls after close. Rejections distinguish late first (original predicate precedence) and oversize. Admitted packets are conserved across byte/count budget eviction, expiry while pending, explicit/reset/trim-change clearing, attempted handoff and current queue. Bytes include inner protocol headers. An attempted handoff is recorded before emit, including a throwing callback; it is not a transport admission, successful write or receiver playback. No sample content, location, app identity or new audio permissions. Existing synchronization, scheduling, callback, legacy skippedAudio semantics and queue policy are preserved. One aggregate log per existing 5s interval in desktop mode. Not a measurement of audible output, A/V sync accuracy or quality.

## Actual local tests

Kotlin 1.9.0, OpenJDK 21, JDK17 API target. 28 explicit assertions passed, including conservation, expiry boundary, byte/count eviction, reset, trim, close, audio-only and throwing callback. Reused previous differential harness against exact prior DesktopAvTimeline (blob e497cb98d57799b01678efd850cc9dea8e6f8c28): 200 seeded sequences x200 operations = 40,000 matched operation-state/output comparisons (not independent test cases). No Android build or actual audio playback verification. CarLifeSession integration remains uncompiled here.

```sh
SRC=android/app/src/main/java/com/headswap/desk/link
QA=tools/qa/db-p02-audio
WIRE=tools/qa/db-p02-wire
TMP=$(mktemp -d)
git show f7a7d869e820970e197e795b46e77541366f7c1e:$SRC/DesktopAvTimeline.kt | sed -e 's/DesktopAvTimeline/OriginalTimeline/g' -e 's/VideoWrite/OriginalVideoWrite/g' > "$TMP/Original.kt"
kotlinc "$SRC/DesktopAvTimeline.kt" "$SRC/DesktopWireObservation.kt" "$WIRE/CalibrationStub.kt" "$QA/Check.kt" -Xjdk-release=17 -include-runtime -d "$TMP/check.jar"
java -jar "$TMP/check.jar"
kotlinc "$SRC/DesktopAvTimeline.kt" "$SRC/DesktopWireObservation.kt" "$WIRE/CalibrationStub.kt" "$TMP/Original.kt" "$WIRE/Equivalence.kt" -Xjdk-release=17 -include-runtime -d "$TMP/equivalence.jar"
java -jar "$TMP/equivalence.jar"
```
