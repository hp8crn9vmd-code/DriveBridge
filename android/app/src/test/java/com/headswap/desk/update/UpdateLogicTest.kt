package com.headswap.desk.update
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
class UpdateLogicTest {
    private val owner = "https://github.com/hp8crn9vmd-code/DriveBridge"
    private fun apk(v: String) = "DriveBridge-$v.apk"
    private fun release(v: String, vararg files: String, draft: Boolean = false, preview: Boolean = false, repo: String = owner) =
        JSONObject().put("tag_name", "v$v").put("draft", draft).put("prerelease", preview).put("assets",
            JSONArray().apply { files.forEach { name -> put(JSONObject().put("name", name).put("state", "uploaded").put("browser_download_url", "$repo/releases/download/v$v/$name")) } })
    private fun page(vararg items: JSONObject) = JSONArray(items.toList())
    @Test fun selectsProductionApkOnly() {
        assertEquals("https://api.github.com/repos/hp8crn9vmd-code/DriveBridge/releases", UpdateLogic.API_RELEASES)
        val rel = UpdateLogic.newestInPage(page(release("0.6.16", "DriveDeck-DriveBridge-0.6.9-code334.apk", "SHA256SUMS.txt", apk("0.6.16"))))!!
        assertEquals("0.6.16", rel.version)
        assertEquals("$owner/releases/download/v0.6.16/DriveBridge-0.6.16.apk", rel.apkUrl)
        assertEquals(rel.apkUrl, UpdateLogic.Release.fromTag(rel.tag, rel.apkName)?.apkUrl)
    }
    @Test fun rejectsArchivesAndPreviews() {
        assertNull(UpdateLogic.newestInPage(page(
            release("0.6.13", "HeadSwap-Desktop-0.6.13.apk"),
            release("0.6.14", "DriveBridge-0.6.14-English-preview.apk", preview = true),
            release("9.0.0", apk("9.0.0"), preview = true),
            release("9.0.1", apk("9.0.1"), draft = true),
            release("0.6.16", apk("0.6.15")),
            release("0.6.16", apk("0.6.16"), repo = "https://github.com/SadykovIV/headswap_desk"),
            release("0.6.16", "DriveDeck-DriveBridge-0.6.9-code334.apk"))))
        assertNull(UpdateLogic.Release.fromTag("v0.6.13"))
        assertNull(UpdateLogic.Release.fromTag("v0.6.13", "HeadSwap-Desktop-0.6.13.apk"))
        assertNull(UpdateLogic.Release.fromTag("v0.6.14", "DriveBridge-0.6.14-English-preview.apk"))
    }
    @Test fun checksTagStateAndUrl() {
        assertNull(UpdateLogic.Release.fromTag("v0.6.16/../../other"))
        assertNull(UpdateLogic.Release.fromTag("v0.6.16-beta3"))
        val incomplete = release("0.6.16", apk("0.6.16"))
        incomplete.getJSONArray("assets").getJSONObject(0).put("state", "starter")
        assertNull(UpdateLogic.newestInPage(page(incomplete)))
        val bad = release("0.6.16", apk("0.6.16"))
        bad.getJSONArray("assets").getJSONObject(0).put("browser_download_url", "$owner/releases/download/v0.6.15/DriveBridge-0.6.15.apk")
        assertNull(UpdateLogic.newestInPage(page(bad)))
    }
    @Test fun ordersNumericallyAcrossPages() {
        val first = UpdateLogic.newestInPage(page(release("0.6.9", apk("0.6.9")), release("0.7.0", apk("0.7.0"), preview = true)))
        val second = UpdateLogic.newestInPage(page(release("0.6.16", apk("0.6.16")), release("0.6.8", apk("0.6.8"))), first)
        assertEquals("0.6.16", second?.version)
        assertEquals("0.6.16", UpdateLogic.newestInPage(JSONArray(), second)?.version)
    }
    @Test fun comparesVersions() {
        assertFalse(UpdateLogic.isNewer("0.6.15", "0.6.15"))
        assertTrue(UpdateLogic.isNewer("0.6.16", "0.6.15"))
        assertFalse(UpdateLogic.isNewer("0.6.9", "0.6.15"))
        assertFalse(UpdateLogic.isNewer("latest", "0.6.15"))
        assertFalse(UpdateLogic.isNewer("0.6.16", "?"))
    }
    @Test fun optOutAndCheckIntervals() {
        val now = 100 * 3600_000L
        assertFalse(UpdateLogic.shouldCheck(false, 0, now))
        assertTrue(UpdateLogic.shouldCheck(true, 0, now))
        assertFalse(UpdateLogic.shouldCheck(true, now, now + UpdateLogic.CHECK_INTERVAL_MS - 1))
        assertTrue(UpdateLogic.shouldCheck(true, now, now + UpdateLogic.CHECK_INTERVAL_MS))
        assertTrue(UpdateLogic.shouldCheck(true, now, now - 1))
    }
}
