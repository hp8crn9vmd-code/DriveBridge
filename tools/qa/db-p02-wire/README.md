# DB-P02 timestamped desktop write observations

DesktopAvTimeline's existing VideoWrite token is completed only by the StreamTransport or MultiSocketTransport writer after the last fragment write. New observation counts completed tokens within the active timeline epoch; duplicate callbacks, rejected tokens and prior-epoch callbacks are not counted. Late already-completed stale writes are explicitly counted separately. No transport protocol, queue admission, pacing, audio, or stale-frame policy is changed. The observer records monotonic presentation-to-write time in microseconds (not receiver decoding, presentation, touch-to-photon or actual displayed FPS); valid samples only, count/mean/max, no invented p95. Rate is cumulative per active epoch, unavailable below one second or after observed clock regression. Zero and unavailable are distinct. The session logs one additional aggregate per existing five-second diagnostic interval for timestamped desktop mode only. Non-timestamped payloads and codec configuration may differ; no claim that a token is a displayed frame.

Standalone local test on Kotlin 1.9.0 / JRE21 with `-Xjdk-release=17`: 27 assertions passed, 200 seeded sequences x 200 operations = 40,000 original vs instrumented operation-state/output comparisons passed (not 40,000 independent test cases). ReceiverAudioCalibration is a test-only stub for the verified MAX_MS constant; Android adapter and CarLifeSession integration not built here. Initial compile without JDK release flag failed on original and candidate ArrayDeque.addLast; JDK17 API targeting resolved it. No Android build, device performance, receiver FPS or latency improvement claim.

Reproduce from repository root (bash):

```sh
SRC=android/app/src/main/java/com/headswap/desk/link
QA=tools/qa/db-p02-wire
TMP=$(mktemp -d)
git show 8e224cf7ef5a8f74b39f5445a8f6bede9fcae482:$SRC/DesktopAvTimeline.kt | sed -e 's/DesktopAvTimeline/OriginalTimeline/g' -e 's/VideoWrite/OriginalVideoWrite/g' > "$TMP/OriginalTimeline.kt"
kotlinc "$SRC/DesktopWireObservation.kt" "$SRC/DesktopAvTimeline.kt" "$QA/CalibrationStub.kt" "$QA/Check.kt" -Xjdk-release=17 -include-runtime -d "$TMP/check.jar"
java -jar "$TMP/check.jar"
kotlinc "$SRC/DesktopWireObservation.kt" "$SRC/DesktopAvTimeline.kt" "$QA/CalibrationStub.kt" "$TMP/OriginalTimeline.kt" "$QA/Equivalence.kt" -Xjdk-release=17 -include-runtime -d "$TMP/equivalence.jar"
java -jar "$TMP/equivalence.jar"
```
