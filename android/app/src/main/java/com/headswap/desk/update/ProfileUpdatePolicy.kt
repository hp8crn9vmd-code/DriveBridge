package com.headswap.desk.update

import java.net.URI

internal object ProfileUpdatePolicy {
    fun publisherPage(value: Any?): String? {
        val url = (value as? String)?.takeIf { it.length in 1..2048 } ?: return null
        val uri = try { URI(url) } catch (_: Exception) { return null }
        return url.takeIf { uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrEmpty() &&
            uri.rawUserInfo == null && uri.port in listOf(-1, 443) }
    }

    /** An installer result is not proof that the exact verified package was installed. */
    fun confirmsInstallation(expectedCode: Long, expectedPins: Set<String>, expectedMode: String?,
        expectedDashboard: Boolean, expectedChrome: Boolean, actualCode: Long?, actualPins: Set<String>,
        actualMode: String?, actualDashboard: Boolean, actualChrome: Boolean): Boolean =
        expectedCode > 0 && actualCode == expectedCode && expectedPins.isNotEmpty() &&
            actualPins == expectedPins && actualMode == expectedMode &&
            actualDashboard == expectedDashboard && actualChrome == expectedChrome

    fun checkArchive(pkg: String, pins: Set<String>, currentCode: Long, archivePkg: String,
                     archivePins: Set<String>, archiveCode: Long, compatible: Boolean) {
        check(pkg == archivePkg) { "This APK belongs to a different application. Expected $pkg." }
        check(pins.isNotEmpty() && archivePins == pins) { "The APK signature differs from the installed component signature." }
        check(archiveCode > currentCode) { "Select an APK with a version code greater than $currentCode." }
        check(compatible) { "The APK does not contain a compatible entry point for the installed profile." }
    }
}
