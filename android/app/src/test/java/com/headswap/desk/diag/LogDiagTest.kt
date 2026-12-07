package com.headswap.desk.diag

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Same cases as tools/test_logdiag.py (TestCases): Python and Android must produce identical results. */
class LogDiagTest {
    private val toolsDir: File = run {
        var d: File? = File(System.getProperty("user.dir")!!).absoluteFile
        while (d != null && !File(d, "tools/logdiag_cases/cases.json").isFile) d = d.parentFile
        File(requireNotNull(d) { "tools/logdiag_cases not found from ${System.getProperty("user.dir")}" }, "tools")
    }
    private val casesDir = File(toolsDir, "logdiag_cases")
    private val rules = LogDiag.parseRules(File(toolsDir, "logdiag_rules.json").readText(Charsets.UTF_8))

    private fun runCase(log: String, version: String, en: Boolean = false, legacy: Boolean = false): LogDiag.Result {
        val text = if (legacy) JSONObject(File(casesDir, "legacy_logs.json").readText(Charsets.UTF_8)).getString(log)
            else File(casesDir, log).readText(Charsets.UTF_8)
        return LogDiag.run(
            listOf("headswap-20261012-090000.log" to text),
            LogDiag.Env(version, "Google Pixel 8", "16", 36),
            rules,
            en,
        )
    }

    private fun strs(a: JSONArray?): List<String> = a?.let { (0 until it.length()).map { i -> it.getString(i) } } ?: emptyList()

    @Test
    fun cases() {
        val cases = JSONArray(File(casesDir, "cases.json").readText(Charsets.UTF_8))
        assertTrue(cases.length() > 0)
        val failures = ArrayList<String>()
        for (i in 0 until cases.length()) {
            val case = cases.getJSONObject(i)
            val name = "${case.getString("log")} @ ${case.getString("version")}"
            try {
                check(case)
                check(case, legacy = true)
            } catch (e: AssertionError) {
                failures.add("$name: ${e.message}")
            }
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    private fun check(case: JSONObject, legacy: Boolean = false) {
        val r = runCase(case.getString("log"), case.getString("version"), legacy = legacy)
        val causes = r.causes.filter { !it.isNote && it.score >= LogDiag.MIN_SCORE }.map { it.id }
        val notes = r.causes.filter { it.isNote }.map { it.id }
        if (case.has("top")) {
            val top = if (case.isNull("top")) null else case.getString("top")
            assertEquals(causes.toString(), top, causes.firstOrNull())
        }
        for (id in strs(case.optJSONArray("has"))) assertTrue("missing $id in $causes", id in causes)
        for (id in strs(case.optJSONArray("not"))) assertFalse("unexpected $id in $causes", id in causes)
        for (id in strs(case.optJSONArray("notes"))) assertTrue("missing note $id in $notes", id in notes)
        val facts = case.optJSONObject("facts")
        if (facts != null) {
            for (k in facts.keys()) {
                val want = facts.get(k).takeIf { it != JSONObject.NULL }
                val got = r.facts[k]
                if (want is Number && got is Number) {
                    assertEquals("fact $k", want.toDouble(), got.toDouble(), 0.0)
                } else {
                    assertEquals("fact $k", want, got)
                }
            }
        }
    }

    @Test
    fun rulesHaveEnglish() {
        assertTrue(rules.rules.isNotEmpty())
        for (r in rules.rules) {
            assertTrue("${r.id}: missing title_en", !r.titleEn.isNullOrEmpty())
            assertTrue("${r.id}: missing advice_en", !r.adviceEn.isNullOrEmpty())
        }
    }

    @Test
    fun fixedInStartsWithUpdateStep() {
        for (en in listOf(false, true)) {
            val r = runCase("vw_pause.log", "2.3.4", en = en)
            val c = LogDiag.top(r.causes).first { it.id == "vw_pause_eio" }
            assertEquals("update", c.steps.first().action)
            assertTrue(c.steps.first().text.contains("2.4.0"))
            assertTrue(c.steps.first().text.startsWith("Update"))
            assertTrue("advice must remain after the update step", c.steps.size >= 2)
        }
    }

    @Test
    fun independentReleaseDoesNotRecommendUpstreamVersionNumbers() {
        val log = File(casesDir, "vw_pause.log").readText(Charsets.UTF_8)
        for (version in listOf("0.6.17", "9.0.0")) {
            val result = LogDiag.run(listOf("drivebridge-20261012-090000.log" to log),
                LogDiag.Env(version, independentRelease = true), rules, en = true)
            assertFalse(result.causes.any { it.id == "old_version" })
            val cause = result.causes.first { it.id == "vw_pause_eio" }
            assertFalse(cause.steps.any { it.action == "update" })
            assertFalse(cause.advice.contains("2.4.0"))
            assertTrue(cause.steps.any { it.action == "share_log" })
        }
        val ordinary = LogDiag.run(emptyList(), LogDiag.Env("0.6.17", independentRelease = true), rules, en = true)
        assertFalse(ordinary.causes.any { it.id == "old_version" })
        // Historical upstream fixture behavior remains covered by fixedInStartsWithUpdateStep.
    }

    @Test
    fun englishTitle() {
        val legacy = runCase("aa_server_off.log", "2.4.4", en = false)
        val en = runCase("aa_server_off.log", "2.4.4", en = true)
        val legacyTop = LogDiag.top(legacy.causes).firstOrNull()
        val enTop = LogDiag.top(en.causes).firstOrNull()
        assertNotNull(legacyTop)
        assertNotNull(enTop)
        assertEquals("aa_server_off", enTop!!.id)
        assertEquals(rules.rules.first { it.id == "aa_server_off" }.titleEn, enTop.title)
        assertEquals(enTop.title, legacyTop!!.title)
        assertTrue("Title is not English: ${enTop.title}", enTop.title.none { Character.UnicodeScript.of(it.code) == Character.UnicodeScript.CYRILLIC })
    }
}
