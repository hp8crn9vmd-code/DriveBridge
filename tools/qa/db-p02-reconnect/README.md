# DB-P02 service session continuity observation

Main-thread-owned diagnostic state tracks only the currently assigned CarLifeSession identity and one preceding eligible close, with a bounded transport enum and in-memory service-local ordinal. The measured gap is from the active-session close callback accepted by BridgeService to assignment of the next CarLifeSession, using elapsedRealtime. It is not USB physical disconnect duration, handshake latency, same vehicle identity, receiver first picture, or recovery success. An explicit Stop or service destruction clears correlation; stale/duplicate closes and replacement while active cannot manufacture a gap. No history persisted, no device identity or raw reason logged. A successful existing host reservation is labeled hostReservationReused; this does not prove that the source subsequently attached, apps/tasks were restored, navigation continued or media resumed. No policy, grace duration, transport or recovery behavior changed. Long gaps remain observed, not classified as successful reconnects.

## Actual local tests

25 assertions passed under Kotlin 1.9.0 / OpenJDK 21, JDK17 API target, including 1000 deterministic lifecycle sequences as one aggregate assertion. Exact locally compiled observer and test blobs b7328a565c5f933b07f54fa4927b2bb752cd2372 and 939a51088ada531a0b32f721adaa1d465b059fd7. BridgeService integration statically inspected but not Android-built or exercised. No reconnect or app restoration performance claim.

```sh
TMP=$(mktemp -d)
kotlinc android/app/src/main/java/com/headswap/desk/diag/SessionContinuityObservation.kt tools/qa/db-p02-reconnect/Check.kt -Xjdk-release=17 -include-runtime -d "$TMP/check.jar"
java -jar "$TMP/check.jar"
```
