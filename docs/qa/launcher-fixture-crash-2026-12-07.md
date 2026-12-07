# Verified cause of second-window termination

Cycle 11: https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47867505471
Artifact: 16081078399, crash.txt and split-stages.txt.

The host allocated display 6, submitted the second application launch, and confirmed task placement. At 16:38:16.247 UTC the fixture logged onCreate. At 16:38:16.267 the fixture process (com.headswap.desk.test) crashed with:

`java.lang.NoClassDefFoundError: Failed resolution of: Lkotlin/jvm/internal/Ref$BooleanRef;`

The stack trace points to LauncherSplitFixture.kt:20. The instrumentation APK did not contain the required Kotlin class when launched as an independent application process. The next task observation at 16:38:16.338 reported the fixture missing.

The replacement is an optional standalone Java-only APK, with independent application identity checks. It preserves rendering and touch assertions and requires sustained placement and a refreshed resume record before reconnect. These changes address the confirmed fixture failure, but runtime verification is still required. No physical CarLife or complete product certification follows from this evidence.
