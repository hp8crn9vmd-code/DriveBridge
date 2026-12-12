package com.headswap.desk.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SelfUpdatePolicyTest {
    private val a = "83719a8cfbf40c98528e595669ca2ea560d4bbf1ad1e5e44340782c8a2152d5b"
    private val b = "0d7d23afae4a290775cdb66c81182cf06e9a48ae2d6448dd726642dea319246a"

    @Test fun readsThePublishedManifestFormat() {
        val manifest = "$b  ACTIVATION-BUILD-POLICY.txt\n${a.uppercase()}  DriveBridge-0.6.22.apk\n$b *INSTALL.md\n"
        assertEquals(a, SelfUpdatePolicy.expectedHash(manifest, "DriveBridge-0.6.22.apk"))
        assertEquals(b, SelfUpdatePolicy.expectedHash(manifest.replace("\n", "\r\n"), "INSTALL.md"))
        assertNull(SelfUpdatePolicy.expectedHash(manifest, "DriveBridge-0.6.23.apk"))
    }

    @Test fun malformedDuplicateOrOversizedManifestsAreRejected() {
        assertNull(SelfUpdatePolicy.expectedHash("$a  X.apk\n$b  X.apk", "X.apk"))
        assertNull(SelfUpdatePolicy.expectedHash("$a  X.apk\nnot a line", "X.apk"))
        assertNull(SelfUpdatePolicy.expectedHash("${a.dropLast(1)}  X.apk", "X.apk"))
        assertNull(SelfUpdatePolicy.expectedHash("$a  ../X.apk", "../X.apk"))
        assertNull(SelfUpdatePolicy.expectedHash("$a  X.apk\n" + "#".repeat(SelfUpdatePolicy.MAX_MANIFEST_CHARS), "X.apk"))
        assertNull(SelfUpdatePolicy.expectedHash(null, "X.apk"))
    }

    @Test fun hashComparisonIsExactAndLowercase() {
        assertTrue(SelfUpdatePolicy.hashMatches(a, a))
        assertFalse(SelfUpdatePolicy.hashMatches(a, b))
        assertFalse(SelfUpdatePolicy.hashMatches(null, a))
        assertFalse(SelfUpdatePolicy.hashMatches(a.uppercase(), a.uppercase()))
    }

    @Test fun onlyANewerSamePackageSameSignerMatchingVersionPasses() {
        val pkg = "com.headswap.desk"
        val signer = setOf("s1")
        fun check(apkPkg: String? = pkg, code: Long = 101, signers: Set<String> = signer, version: String? = "0.6.23", installedSigners: Set<String> = signer) =
            SelfUpdatePolicy.checkArchive(pkg, 100, installedSigners, apkPkg, code, signers, version, "0.6.23")
        assertNull(check())
        assertNull(check(version = "0.6.23-desktop-experimental"))
        assertEquals("The APK is for a different app.", check(apkPkg = "com.other"))
        assertEquals("The APK is not signed by the DriveBridge publisher.", check(signers = setOf("s2")))
        assertEquals("The APK is not signed by the DriveBridge publisher.", check(signers = emptySet(), installedSigners = emptySet()))
        assertEquals("This version is not newer than the installed one.", check(code = 100))
        assertEquals("The APK version does not match the release.", check(version = "0.6.24"))
        assertEquals("The APK version does not match the release.", check(version = null))
    }
}
