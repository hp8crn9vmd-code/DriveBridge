package com.headswap.desk.update

import android.content.Context
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.URL
import java.security.MessageDigest
import java.util.Base64

/** Pinned, local reconstruction of the official adapted companion. No signing key or APK payload is bundled. */
internal object DriveDeckPreparation {
    const val CODE = 334L
    private const val SOURCE_URL = "https://github.com/SadykovIV/headswap_desk/releases/download/v0.6.13/DriveDeck-HeadSwap-0.6.9-code334.apk"
    private const val PATCH_URL = "https://github.com/hp8crn9vmd-code/DriveBridge/releases/download/component-drivedeck-334/signature-patch.json"
    private const val SOURCE_SHA = "7cde71424f2d70b505033ee2e246101bc31c66f8de67493e533d5593817aa356"
    private const val PATCH_SHA = "da9b55c18e7b035af5a239a752697a739e6bb91a95abd0bc7da6c8e2a6dc8cf1"
    private const val OUTPUT_SHA = "7dd473a02eba308c9ba6476b51a0af31206f8bcf08adb8034d309d0af545aba7"
    private const val SOURCE_SIZE = 875854
    private const val PATCH_SIZE = 89976

    fun prepare(ctx: Context): PreparedComponent {
        val source = download(SOURCE_URL, SOURCE_SIZE)
        val patch = download(PATCH_URL, PATCH_SIZE)
        val output = reconstruct(source, patch, SOURCE_SHA, PATCH_SHA, OUTPUT_SHA)
        // Existing archive validation checks package, same signer, minimum version and installed version.
        return output.inputStream().use { ComponentPackages.stage(ctx, DesktopComponent.DRIVEDECK, it) }
    }

    private fun sha(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes)
        .joinToString("") { "%02x".format(it) }

    internal fun reconstruct(source: ByteArray, patch: ByteArray, sourceSha: String, patchSha: String, outputSha: String): ByteArray {
        check(sha(source) == sourceSha && sha(patch) == patchSha) { "Companion source or signature patch checksum mismatch." }
        val json = JSONObject(patch.toString(Charsets.UTF_8))
        check(json.getInt("schema") == 1 && json.getString("source_sha256") == sourceSha &&
            json.getString("output_sha256") == outputSha && json.getInt("source_size") == source.size &&
            json.getString("output_name") == "DriveDeck-DriveBridge-0.6.9-code334.apk") { "Unexpected companion patch metadata." }
        val size = json.getInt("output_size")
        check(size in 1..2_000_000) { "Invalid reconstructed APK size." }
        val ops = json.getJSONArray("ops")
        check(ops.length() in 1..4096) { "Invalid companion patch operation count." }
        val output = ByteArray(size)
        var cursor = 0
        var literals = 0
        for (i in 0 until ops.length()) {
            check(!Thread.currentThread().isInterrupted) { "Preparation interrupted." }
            val op = ops.getJSONObject(i)
            check(op.length() == 1) { "Invalid patch operation." }
            if (op.has("copy")) {
                val range = op.getJSONArray("copy")
                check(range.length() == 2)
                val start = range.getInt(0)
                val length = range.getInt(1)
                check(start in 0..source.size && length in 0..(source.size - start) && length <= size - cursor) { "Invalid source copy range." }
                source.copyInto(output, cursor, start, start + length)
                cursor += length
            } else {
                check(op.has("data")) { "Unknown patch operation." }
                val bytes = Base64.getDecoder().decode(op.getString("data"))
                check(bytes.size <= size - cursor && bytes.size <= 65535 - literals) { "Invalid literal patch length." }
                bytes.copyInto(output, cursor)
                cursor += bytes.size
                literals += bytes.size
            }
        }
        check(cursor == size && sha(output) == outputSha) { "Reconstructed companion checksum mismatch." }
        return output
    }

    private fun download(address: String, size: Int): ByteArray {
        var url = URL(address)
        repeat(6) {
            check(url.protocol == "https" && url.userInfo == null && url.port in listOf(-1, 443) &&
                url.host in setOf("github.com", "release-assets.githubusercontent.com", "objects.githubusercontent.com")) { "Untrusted companion download address." }
            val conn = ReleaseFeed.connection(url)
            try {
                when (val status = conn.responseCode) {
                    200 -> return conn.inputStream.use { input ->
                        val out = ByteArrayOutputStream(size)
                        val buffer = ByteArray(16384)
                        while (true) {
                            check(!Thread.currentThread().isInterrupted) { "Preparation interrupted." }
                            val n = input.read(buffer)
                            if (n < 0) break
                            check(n <= size - out.size()) { "Companion download exceeds expected size." }
                            out.write(buffer, 0, n)
                        }
                        check(out.size() == size) { "Incomplete companion download." }
                        out.toByteArray()
                    }
                    301, 302, 303, 307, 308 -> url = URL(url, checkNotNull(conn.getHeaderField("Location")))
                    else -> error("Companion download HTTP $status")
                }
            } finally { conn.disconnect() }
        }
        error("Too many companion download redirects.")
    }
}
