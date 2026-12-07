# DriveBridge 0.6.14 — English Edition (preview)

First independently built DriveBridge preview after English localization.

- English source comments, documentation, settings, diagnostic messages and test descriptions.
- Original Unicode protocol values, multilingual navigation recognition and legacy diagnostic fixtures retained where necessary.
- Repository-wide non-Latin-letter inventory must report zero before publication.
- APK assembly and app unit tests must pass before publication.

## Installation and limitations

This is a debug-signed preview APK, not a production-signed upgrade. Its application ID remains com.headswap.desk. Android may reject installation over an existing upstream or differently signed APK; export settings or other important data before considering an uninstall. The original signing identity has not been supplied. Debug signing may also differ from future preview builds.

Android 13 (API 33) or later is required. This release does not claim to resolve head-unit fullscreen limitations or add features beyond localization. Vehicle runtime compatibility, audio/video and reconnect behavior have not been revalidated on physical hardware. Test only while parked.

The preceding localization verification passed APK assembly and app unit tests at commit 02df33b96ae8a602293d4d02051c12221ae50b5c. This release independently rebuilds and verifies the versioned source. See the workflow run and checksums for release-specific evidence.
