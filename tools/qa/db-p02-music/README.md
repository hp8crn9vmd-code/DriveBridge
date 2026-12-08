# DB-P02 music resume observations

Observe only the existing opt-in, identity-checked resume policy. A known-item pending pause starts a diagnostic attempt; PAUSE acknowledgement is the existing policy observation, not audible silence. Authorization remains distinct from PLAY call return or exception. The policy consumes the attempt before PLAY as before; no extra commands, retry, task queries, media listeners or permissions. No media tokens, track names, positions, URIs or content in new logs. Bounded process-local attempt sequence, monotonic offsets, unavailable values for invalid timestamps, stale/duplicate call result excluded. A same-call acknowledgement/authorization retains the acknowledgement latency even if the policy immediately consumes its pending state. Changed snapshots can coalesce intermediate stages. PLAY_RETURNED does not prove resumed playback, same position or sound output; no post-PLAY acknowledgement is observed in this patch. No automatic start (non-recovery) instrumentation. 

## Actual local verification

Kotlin 1.9.0, OpenJDK 21, JDK17 API target. 24 assertions plus 100 seeded sequences x500 operations (50,000 original/candidate policy operations), exact decisions, rejection reasons, pending/ack status and deadline outputs match. Original policy blob 2ec2f236efd631322ee6870e6374a3f7a2379cd6. Compiled candidate observer, policy and test blobs 0a7a0143671f22834c4f31b2327ee65ab6e7c953, 83334a7800da327fbaf64bb83627615146a2ee70, bea775a7fbb214b2b92f1cd5cf91c47360b839e2. Android playback adapter not compiled here.

```sh
SRC=android/app/src/main/java/com/headswap/desk/dex
QA=tools/qa/db-p02-music
TMP=$(mktemp -d)
git show 8074e0ef92ded3699e94850a7799bc64ffc5b096:$SRC/DesktopMusicResumePolicy.kt | sed 's/DesktopMusicResumePolicy/OriginalPolicy/g' > "$TMP/OriginalPolicy.kt"
kotlinc "$SRC/MusicResumeObservation.kt" "$SRC/DesktopMusicResumePolicy.kt" "$TMP/OriginalPolicy.kt" "$QA/Check.kt" -Xjdk-release=17 -include-runtime -d "$TMP/check.jar"
java -jar "$TMP/check.jar"
```
