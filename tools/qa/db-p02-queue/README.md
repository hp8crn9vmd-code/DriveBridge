# DB-P02 queue drain observations

A separate immutable diagnostic rate/time sample is published only when the existing DrainMeter actually updates its EWMA. The policy's original rate field, window, overflow and bitrate behavior are unchanged. A retained rate from a low-traffic or empty window is not marked newly measured. At the existing five-second diagnostic interval, log pending inner-message bytes and video-channel packets (including in-flight writes and potentially heartbeat/control messages). These are independently sampled counters, not atomic queue snapshots or frame counts. An inconsistent zero/nonzero pair or invalid counter suppresses the backlog estimate. A sampled empty queue reports zero; a nonempty queue without a valid recent rate reports unavailable. Freshness limit 5000 ms inclusive is a diagnostic convention, not a policy threshold. A stale historical rate remains labeled stale. Estimate = pending inner bytes * 1000 / last smoothed bytes per busy second; not observed queue residence time or receiver display latency. Shared-stream busy time includes nonvideo writes; separate-socket busy time is video-channel only. Neither is physical link capacity. No wire/protocol/pacing change. One immutable object per accepted EWMA update and one snapshot/log per diagnostic interval; overhead not measured.

## Actual local verification

Kotlin 1.9.0, OpenJDK 21.0.12.1, JDK17 API target. Original VideoPacing blob 0bd64caaee5cff57bf13dc0da6a3acb7dce79c6c matched. 25 assertions passed. 100 deterministic seeds x 1000 operations = 100000 paired operation comparisons, four outputs each (exact rate bits, backlog, overflow, pressure policy). This is not 400000 independent test cases. Android transport/session integration not compiled or runtime-tested here.

Reproduce from repository root:

```sh
SRC=android/app/src/main/java/com/headswap/desk/aa
QA=tools/qa/db-p02-queue
TMP=$(mktemp -d)
git show 49d8804d0e67734a86b25743bad425dc49a512ee:$SRC/VideoPacing.kt | sed -e 's/class DrainMeter/class OriginalDrainMeter/' -e 's/class LinkVideoStats/class OriginalLinkVideoStats/' -e 's/object VideoQueueLimit/object OriginalVideoQueueLimit/' -e 's/class IdrThrottle/class OriginalIdrThrottle/' > "$TMP/OriginalDrain.kt"
kotlinc "$SRC/VideoPacing.kt" "$SRC/VideoQueueObservation.kt" "$TMP/OriginalDrain.kt" "$QA/Check.kt" -Xjdk-release=17 -include-runtime -d "$TMP/check.jar"
java -jar "$TMP/check.jar"
```
