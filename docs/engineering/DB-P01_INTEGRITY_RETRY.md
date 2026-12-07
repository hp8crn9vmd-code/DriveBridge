# Integrity generation correction

Run 47896200209 verified both official wrapper JAR hashes and the inherited Guava Apache-2.0 parent license. The Gradle dry-run returned BUILD SUCCESSFUL, but the subsequent nonempty metadata assertion failed. No candidate file was accepted. Retry with actual build/test tasks, explicitly disable configuration cache and retain the nonempty assertion. These are unsigned CI audit builds, not a release. Generated hashes remain unreviewed until checked against independent provenance. No verification bypass or weakening of release gates.
