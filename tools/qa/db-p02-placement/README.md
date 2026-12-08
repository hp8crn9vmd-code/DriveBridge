# DB-P02 dashboard task placement observations

Instrument the existing dashboard-specific placement decision only, without adding a framework task query or changing launch/timeout/consent/retry policy. The existing package-scoped lease query returns state 2 for foreground; the collector differentiates existing foreground, confirmation following a successful launch submission, and timeout. States 0/1/2 are recorded as absent/present/foreground, other or unavailable values as unknown. The timestamp begins after the launch submission returns, not when the user touches an icon; polling and query scheduling delay is included, UI dispatch delay is not. Existing foreground has no submission latency. Current output identity, request serial and positive lease handle must still match at logging. No task/package IDs or application data are emitted. This is a local observed placement, not same task identity across reconnect, restored internal app state, or first usable rendered frame. No new query, storage, permissions or recovery behavior.

## Actual standalone verification

Local Kotlin compiler with JDK17 API target, OpenJDK 21.0.12.1. PASS 21 assertions, including 1000 synthetic identity sequences (one aggregate assertion); exact tested blobs 78e7daf9eea5d335c910bcf0b87b2bfd019fd5d7 and 1e5c6719740b1611e31d58f0aab83846f0b0b71b. DesktopAppPane adapter statically changed, not compiled or tested in Android. No recovery performance or app-state restoration claim.

```sh
TMP=$(mktemp -d)
kotlinc android/app/src/main/java/com/headswap/desk/desktop/DashboardPlacementObservation.kt tools/qa/db-p02-placement/Check.kt -Xjdk-release=17 -include-runtime -d "$TMP/check.jar"
java -jar "$TMP/check.jar"
```
