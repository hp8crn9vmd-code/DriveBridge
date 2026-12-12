package com.headswap.desk.update

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import java.io.File
import java.io.InputStream
import java.net.URL
import java.security.MessageDigest

/** DB-P12: download DriveBridge's own release APK, verify it, and stage it for Android's installer. */
internal object SelfUpdate {
    private val hosts = setOf("github.com", "release-assets.githubusercontent.com", "objects.githubusercontent.com")

    private fun dir(ctx: Context) = File(ctx.cacheDir, "verified-components").apply { mkdirs() }

    private fun <T> open(start: URL, read: (InputStream) -> T): T {
        var url = start
        for (hop in 0..4) {
            require(url.protocol == "https" && url.userInfo == null && url.port in listOf(-1, 443) && url.host in hosts) {
                "Unknown release file address."
            }
            val conn = ReleaseFeed.connection(url)
            try {
                when (val status = conn.responseCode) {
                    200 -> return conn.inputStream.use(read)
                    301, 302, 303, 307, 308 -> url = URL(url, checkNotNull(conn.getHeaderField("Location")))
                    else -> error("GitHub HTTP $status")
                }
            } finally { conn.disconnect() }
        }
        error("Too many GitHub redirects.")
    }

    private fun asset(rel: UpdateLogic.Release, name: String) =
        URL("https://github.com/${UpdateLogic.REPO}/releases/download/${rel.tag}/$name")

    private fun PackageInfo.signerDigests(): Set<String> {
        val sha = MessageDigest.getInstance("SHA-256")
        return signingInfo?.apkContentsSigners.orEmpty().map { s -> sha.digest(s.toByteArray()).joinToString("") { "%02x".format(it) } }.toSet()
    }

    /** Blocking; call off the main thread. Returns the verified APK or throws with a user-readable reason. */
    fun prepare(ctx: Context, rel: UpdateLogic.Release): PreparedComponent {
        val manifest = open(asset(rel, "SHA256SUMS.txt")) { input ->
            val bytes = input.readNBytes(SelfUpdatePolicy.MAX_MANIFEST_CHARS + 1)
            check(bytes.size <= SelfUpdatePolicy.MAX_MANIFEST_CHARS) { "The release checksum list is too large." }
            String(bytes, Charsets.US_ASCII)
        }
        val expected = checkNotNull(SelfUpdatePolicy.expectedHash(manifest, rel.apkName)) { "The release has no valid checksum for the APK." }
        val temp = File.createTempFile("self-update-", ".apk", ctx.cacheDir)
        try {
            val measured = open(asset(rel, rel.apkName)) { input ->
                val digest = MessageDigest.getInstance("SHA-256")
                var count = 0L
                temp.outputStream().use { out ->
                    val buffer = ByteArray(32768)
                    while (true) {
                        check(!Thread.currentThread().isInterrupted) { "Verification interrupted." }
                        val n = input.read(buffer)
                        if (n < 0) break
                        count += n
                        check(count <= SelfUpdatePolicy.MAX_APK_BYTES) { "The APK is larger than allowed." }
                        out.write(buffer, 0, n)
                        digest.update(buffer, 0, n)
                    }
                }
                digest.digest().joinToString("") { "%02x".format(it) }
            }
            check(SelfUpdatePolicy.hashMatches(expected, measured)) { "The APK checksum does not match the release." }
            val pm = ctx.packageManager
            val flags = PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())
            val apk = pm.getPackageArchiveInfo(temp.absolutePath, flags) ?: error("The file is not a signed APK.")
            val installed = pm.getPackageInfo(ctx.packageName, flags)
            SelfUpdatePolicy.checkArchive(installed.packageName, installed.longVersionCode, installed.signerDigests(),
                apk.packageName, apk.longVersionCode, apk.signerDigests(), apk.versionName, rel.version)?.let { error(it) }
            val final = File(dir(ctx), "$measured.apk")
            check(temp.renameTo(final)) { "Could not save the verified APK." }
            return PreparedComponent(checkNotNull(apk.versionName), apk.longVersionCode, final)
        } finally { temp.delete() }
    }
}
