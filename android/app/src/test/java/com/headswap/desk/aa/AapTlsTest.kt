package com.headswap.desk.aa

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Test
import java.io.File
import java.io.FileInputStream
import java.io.InputStream

/**
 * Default: original local certificate fixtures, which may be unavailable in public clones.
 * Explicit DB_TEST_TLS_FIXTURES mode: isolated synthetic credentials only, never packaged assets.
 * Tests in this mode exercise local protocol mechanics, not vendor credential interoperability.
 */
object TestAssets {
    private val syntheticRoot = System.getenv("DB_TEST_TLS_FIXTURES")?.let { File(it).canonicalFile }
    private val allowed = setOf("aa/jvc/cert.pem", "aa/jvc/key.pem", "aa/hur/cert.pem", "aa/hur/key.pem")

    val opener: (String) -> InputStream = { path ->
        if (syntheticRoot != null) {
            require(path in allowed) { "Unexpected synthetic fixture path" }
            val f = File(syntheticRoot, path).canonicalFile
            check(f.toPath().startsWith(syntheticRoot.toPath()) && f.isFile) { "Missing synthetic TLS fixture" }
            FileInputStream(f)
        } else {
            val f = listOf(File("src/main/assets/$path"), File("app/src/main/assets/$path")).firstOrNull { it.isFile }
            Assume.assumeTrue("AA certs missing, see README", f != null)
            FileInputStream(f!!)
        }
    }
}

class AapTlsTest {
    @Test
    fun certificatesLoad() {
        for (set in AapCerts.SETS) {
            val c = AapCerts.load(TestAssets.opener, set)
            assertEquals(set, c.certSet)
            assertEquals("RSA", c.key.algorithm)
            println("[$set] subject=${c.chain[0].subjectX500Principal} notBefore=${c.chain[0].notBefore} notAfter=${c.chain[0].notAfter}")
        }
    }

    @Test
    fun jvcLoadsWithoutFallback() {
        // unusual notBefore (UTCTime with -0700): this test detects whether the JVM parser rejects it
        val l = AapCerts.loadWithFallback(TestAssets.opener, "jvc")
        assertEquals("fallback to hur: ${l.error}", "jvc", l.creds.certSet)
        assertEquals(null, l.error)
    }

    @Test
    fun pkcs1KeyIsWrappedToPkcs8() {
        val key = AapCerts.parsePrivateKey(String(TestAssets.opener("aa/jvc/key.pem").readBytes()))
        assertEquals("PKCS#8", key.format)
    }

    private fun check(set: String, tls12: Boolean) {
        // AapTlsSelfTest.run catches all Throwable instances (including test skips), so check availability beforehand
        TestAssets.opener("aa/$set/cert.pem").close()
        val r = AapTlsSelfTest.run(TestAssets.opener, set, tls12)
        println("TLS selftest set=$set tls12=$tls12 -> ${r.ok} ${r.detail}")
        assertTrue("set=$set tls12=$tls12: ${r.detail}", r.ok)
        if (tls12) assertTrue(r.detail, r.detail.startsWith("TLSv1.2"))
    }

    @Test fun handshakeJvcAuto() = check("jvc", false)
    @Test fun handshakeHurAuto() = check("hur", false)
    @Test fun handshakeJvcTls12() = check("jvc", true)
    @Test fun handshakeHurTls12() = check("hur", true)

    @Test
    fun clientCertificateReachesServer() {
        // jvc client, hur server: server requires a client certificate; handshake succeeds only if accepted
        val client = AapTls(AapCerts.load(TestAssets.opener, "jvc"))
        val server = AapTls(AapCerts.load(TestAssets.opener, "hur"), serverMode = true)
        var toServer = client.handshakeStep()
        repeat(6) {
            val toClient = server.handshakeStep(toServer)
            toServer = client.handshakeStep(toClient)
        }
        assertTrue(client.handshakeDone && server.handshakeDone)
        val big = ByteArray(16384) { it.toByte() }
        val rec = client.encrypt(big)
        assertTrue(rec.size > big.size)
        assertEquals(big.toList(), server.decrypt(rec).plaintext.toList())
    }
}
