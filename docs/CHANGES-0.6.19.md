# DriveBridge 0.6.19 - Activation-compatible signed release

The phone-only Wi-Fi and manual computer activation backends use Android run-as to verify the installation's private activation request, UID, token and live heartbeat. Android refuses run-as for non-debuggable APKs. This is an architectural mismatch introduced by the previous production build configuration; the exact cause on a particular handset still needs a log or a successful retest.

This official compatibility release is signed with the same private production certificate and uses the release build type, but explicitly sets android:debuggable=true. This is not an Android Debug signing-key APK. Authorized ADB shell users can inspect and modify app-private data; use only trusted debugging hosts, revoke unused debugging authorizations, and do not treat this build as a hardened production APK. Non-debuggable builds remain available from source without the explicit Gradle property; local run-as activation is unsupported in those builds. Shizuku is an alternate backend where supported.

No token, UID, endpoint, permission, signature, or ownership verification is removed. Activation failures now identify the correct stage and distinguish unsupported build configuration from failed installation proof. No core CarLife, video, audio, touch or recovery algorithms were changed.

Publication requires the normal unit suite, matching production signing certificate, companion checks, English inventory, and a fresh Android emulator test: demonstrate old 0.6.18 run-as denial, upgrade in place, match the new run-as UID, perform a synthetic private-file read/write/delete, and launch setup. These checks are not a complete wireless pairing or vehicle test.

Long-term hardened release work must replace all run-as-dependent activation and recovery exchanges with a narrowly scoped, authenticated, app-owned interface, with threat modeling and runtime verification. This is not claimed as implemented.
