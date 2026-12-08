# DB-P02 input collector overhead — local JVM microbenchmark

2026-12-07. Baseline commit 85691bd2561162abb8bb7123cadcb982f8e5fce9, collector blob a7d3c5537f1594cebff40cabffa6e06dfecfaf95. Candidate commit 33d95c7b103ba6516efe3a1e649353e8414aac74, collector blob 0c3752f3d7328ca2f4cb201af9eca92aad8affc8. Both local original source blobs verified against GitHub. Baseline renamed only for co-compilation. Kotlin 1.9.0, JRE 21.0.12, Linux local JVM; not Android ART. Six warmup pairs, twelve measured pairs alternating order; 200000 synthetic events per implementation per pair, identical input timestamps, including report generation. 4.8 million measured events plus warmups. Each measured run emitted 399 reports; checksum is report character count, not cryptographic integrity. Results in overhead.csv.

Median baseline 10.5084 ns/event; candidate 78.8372 ns/event; median paired difference +67.3015 ns/event (range +49.9717 to +74.8843). Candidate is slower in all twelve pairs; it adds timestamp validation, synchronization, bounded exact percentiles and session lifecycle. This is a diagnostic overhead observation, not proof of end-to-end speed, acceptable Android cost, or product superiority. JIT/GC and scheduling are not controlled beyond warmup and order; no inference or fixed performance threshold. Timing includes formatting reports but excludes disk logging, Binder, UI, and device behavior. No claim of P95 touch latency. JUnit library unavailable locally; seven new JUnit methods remain unexecuted. Re-executed local standalone harness: 46 assertions passed.

## Reproduce
Run from checkout with both commit objects and kotlinc/JDK available:

```sh
set -eu
tmp=$(mktemp -d)
p=android/app/src/main/java/com/headswap/desk/dex/DesktopInputDiagnostics.kt
git show 85691bd2561162abb8bb7123cadcb982f8e5fce9:"$p" > "$tmp/Baseline.kt"
git show 33d95c7b103ba6516efe3a1e649353e8414aac74:"$p" > "$tmp/DesktopInputDiagnostics.kt"
test "$(git hash-object "$tmp/Baseline.kt")" = a7d3c5537f1594cebff40cabffa6e06dfecfaf95
test "$(git hash-object "$tmp/DesktopInputDiagnostics.kt")" = 0c3752f3d7328ca2f4cb201af9eca92aad8affc8
sed 's/internal class DesktopInputDiagnostics(/internal class BaselineDiagnostics(/' "$tmp/Baseline.kt" > "$tmp/BaselineRenamed.kt"
kotlinc "$tmp/BaselineRenamed.kt" "$tmp/DesktopInputDiagnostics.kt" tools/qa/db-p02-input/Overhead.kt -include-runtime -d "$tmp/overhead.jar"
java -Xms256m -Xmx256m -jar "$tmp/overhead.jar"
```

Next: Android unit tests, actual ART/device benchmark with real lifecycle and report logging; keep DB-P01 strict run intact.