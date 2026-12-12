package com.headswap.desk.aa

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.util.Locale

/** Diagnostic text must keep ASCII digits on phones set to Arabic or other non-Latin locales. */
class DiagnosticNumberLocaleTest {
    private lateinit var saved: Locale

    @Before fun setUp() { saved = Locale.getDefault(); Locale.setDefault(Locale.forLanguageTag("ar-EG")) }
    @After fun tearDown() { Locale.setDefault(saved) }

    @Test fun defaultFormatWouldLocalizeDigits() {
        // Guards the premise: without Locale.ROOT this locale writes non-ASCII digits.
        assert("%d".format(12345) != "12345")
    }

    @Test fun thermalReasonUsesAsciiDigits() {
        val policy = BitratePolicy(8_000_000)
        policy.setThermalCap(2_500_000)
        assertEquals("thermal ceiling 2500 kbps", policy.lastReason)
    }
}
