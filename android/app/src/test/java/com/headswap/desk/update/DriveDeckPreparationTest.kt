package com.headswap.desk.update

import org.json.JSONObject
import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Test
import java.security.MessageDigest

class DriveDeckPreparationTest {
    private fun sha(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }
    private val source = "abcdef".toByteArray()
    private val output = "bcdXY".toByteArray()
    private fun patch(start: Int = 1, count: Int = 3, data: String = "WFk="): ByteArray =
        JSONObject().put("schema", 1).put("source_sha256", sha(source)).put("output_sha256", sha(output))
            .put("source_size", source.size).put("output_size", output.size)
            .put("output_name", "DriveDeck-DriveBridge-0.6.9-code334.apk")
            .put("ops", JSONArray().put(JSONObject().put("copy", JSONArray().put(start).put(count)))
                .put(JSONObject().put("data", data))).toString().toByteArray()
    private fun reconstruct(p: ByteArray) = DriveDeckPreparation.reconstruct(source, p, sha(source), sha(p), sha(output))

    @Test fun exactReconstruction() { assertArrayEquals(output, reconstruct(patch())) }
    @Test fun badSourceAndPatchHashesRejected() {
        val p = patch()
        assertTrue(runCatching { DriveDeckPreparation.reconstruct("xxxxxx".toByteArray(), p, sha(source), sha(p), sha(output)) }.isFailure)
        assertTrue(runCatching { DriveDeckPreparation.reconstruct(source, p, sha(source), "wrong", sha(output)) }.isFailure)
    }
    @Test fun badRangesAndOutputRejected() {
        for (p in listOf(patch(-1), patch(5), patch(1, Int.MAX_VALUE), patch(data = "Wlo="), patch(data = "WFla"))) {
            assertTrue(runCatching { reconstruct(p) }.isFailure)
        }
    }
}
