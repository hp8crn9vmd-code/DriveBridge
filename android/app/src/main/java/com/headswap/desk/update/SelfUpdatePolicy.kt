package com.headswap.desk.update

/**
 * DB-P12: fail-closed checks for DriveBridge's own update before Android's installer is shown.
 * The release's SHA256SUMS.txt names the APK's hash; the installed app's signer is the trust anchor.
 * Nothing installs silently: Android's installer still asks the user.
 */
internal object SelfUpdatePolicy {
    const val MAX_MANIFEST_CHARS = 16_384
    const val MAX_APK_BYTES = 96L * 1024 * 1024
    private val line = Regex("""([0-9a-fA-F]{64}) [ *]([A-Za-z0-9._-]{1,120})""")
    private val hash = Regex("[0-9a-f]{64}")

    /** The hash listed for [asset], or null if the manifest is malformed, too large, or lists a name twice. */
    fun expectedHash(manifest: String?, asset: String): String? {
        if (manifest == null || manifest.length > MAX_MANIFEST_CHARS || asset.isEmpty()) return null
        val names = HashSet<String>()
        var selected: String? = null
        for (raw in manifest.split('\n')) {
            val text = raw.removeSuffix("\r")
            if (text.isEmpty()) continue
            val m = line.matchEntire(text) ?: return null
            if (!names.add(m.groupValues[2])) return null
            if (m.groupValues[2] == asset) selected = m.groupValues[1].lowercase()
        }
        return selected
    }

    fun hashMatches(expected: String?, measured: String?): Boolean =
        expected != null && measured != null && hash.matches(expected) && hash.matches(measured) &&
            java.security.MessageDigest.isEqual(expected.toByteArray(), measured.toByteArray())

    /** Null when the archive is a valid upgrade of the installed app for [releaseVersion]; otherwise the reason. */
    fun checkArchive(
        installedPackage: String, installedCode: Long, installedSigners: Set<String>,
        apkPackage: String?, apkCode: Long, apkSigners: Set<String>, apkVersion: String?, releaseVersion: String,
    ): String? = when {
        apkPackage != installedPackage -> "The APK is for a different app."
        installedSigners.isEmpty() || apkSigners != installedSigners -> "The APK is not signed by the DriveBridge publisher."
        apkCode <= installedCode -> "This version is not newer than the installed one."
        apkVersion == null || UpdateLogic.parseVersion(apkVersion)?.take(3) != UpdateLogic.parseVersion(releaseVersion)?.take(3) ->
            "The APK version does not match the release."
        else -> null
    }
}
