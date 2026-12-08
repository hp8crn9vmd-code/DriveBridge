# DB-P02 local session milestone observation

Nine fixed event kinds, session creation elapsedRealtime origin. Clock sampled inside the observer lock; first observed offset and cumulative count, not a transport-level timestamp. Transport-start invocation is not successful connection. Protocol acceptance uses the existing ProtocolHandshake reply, with separate repeat and rejection. Authentication observation only distinguishes parsed/unparsed result, not success or failure; no result value, credential, address, device identity or message payload is recorded. VIDEO_START/PAUSE are commands, not rendering. First matching nonempty VIDEO_DATA with exact body length after successful local transport callback is counted once per session; not first usable picture, receiver acknowledgment, or first write after each reconnect. No protocol or recovery policy changes. Late callbacks after observer retirement ignored. Snapshot every existing 5s diagnostic interval and terminal close; endpointLost is the existing close argument, not proof of physical disconnect. Monotonic clock regression preserves occurrence count, suppresses invalid first offset, and does not fabricate an offset from later events. Zero distinct from unavailable. First video fast path after observation, bounded fixed-size state. No persisted identifier. Logging overhead not measured. A periodic snapshot already captured before close may be published later by existing scheduler.

## Actual local verification

Kotlin/JDK21 with JDK17 API target. 25 assertions passed, including 8000 concurrent event recordings, 8000 concurrent first-video attempts, and 100 two-thread close races (not independent test counts). Exact compiled collector and harness Git blobs aedbf661230d560b3aa5dc4344f68db5c70daeca and 325ab9640a8ca04e5d59dc222f61714e8bc50f8c. Android adapter and real connection/recovery not tested. This is preparation on an isolated branch, not phase acceptance.

```sh
TMP=$(mktemp -d)
kotlinc android/app/src/main/java/com/headswap/desk/diag/SessionMilestones.kt tools/qa/db-p02-session/Check.kt -Xjdk-release=17 -include-runtime -d "$TMP/check.jar"
java -jar "$TMP/check.jar"
```
