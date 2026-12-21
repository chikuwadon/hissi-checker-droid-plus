package com.chikuwadon.hissidroidplus

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.json.JSONObject
import org.json.JSONArray

class AppBackupTest {
    private fun document(): JSONObject {
        val preferences = JSONObject()
            .put("checker_settings", JSONObject().put("theme", "dark").put("history_limit", 100))
            .put("HomeActivity", JSONObject().put("favorite_boards", JSONArray(listOf("android"))))
            .put("archive_selection", JSONObject())
            .put("other_archive_boards", JSONObject())
        val rows = JSONObject()
        for (name in listOf("idRecent", "idFavorites", "archiveRecent", "archiveFavorites")) rows.put(name, JSONArray())
        val url = "https://www.kyodemo.net/sdemo/b/s_game_12345/?bs=hi&k=abc"
        val entry = JSONArray(listOf(url, "edge", "s_game_12345", "", "abc", 12345L, 1, ""))
        rows.getJSONArray("idRecent").put(entry).put(entry)
        val snapshot = JSONObject().put("version", 1).put("site", "EDGE").put("board", "s_game_12345")
            .put("id", "abc").put("date", "").put("url", url).put("nextPage", 1).put("noMore", true)
            .put("edgeDiagnostic", "").put("meta", JSONArray(listOf("", url, "", "")))
            .put("counts", JSONArray(listOf(0, 0, 0))).put("hours", JSONObject.NULL)
            .put("posts", JSONArray()).put("threads", JSONObject()).put("names", JSONArray())
        return JSONObject().put("preferences", preferences).put("history", rows)
            .put("results", JSONObject().put("last_id_result.json", snapshot))
    }
    private fun envelope(body: String) = JSONObject().put("format", "hissi-checker-droid-plus")
        .put("version", 1).put("sha256", BackupIntegrity.digest(body)).put("payload", body)
    private fun read(data: JSONObject) = AppBackup.read(envelope(data.toString()).toString().byteInputStream())
    @Test fun validJsonDecodesAndDeduplicates() {
        val result = read(document())
        assertEquals("dark", result.prefs.getValue("checker_settings").getString("theme"))
        assertEquals(1, result.rows.getValue("idRecent").size)
        assertTrue(result.results.containsKey("last_id_result.json"))
    }
    @Test fun amoledThemeIsAcceptedForBackupImport() {
        val data = document()
        data.getJSONObject("preferences").getJSONObject("checker_settings").put("theme", "amoled")
        val result = read(data)
        assertEquals("amoled", result.prefs.getValue("checker_settings").getString("theme"))
    }
    @Test fun modifiedPayloadAndFutureVersionRejected() {
        val input = envelope(document().toString()).put("payload", "{}")
        assertThrows(Exception::class.java) { AppBackup.read(input.toString().byteInputStream()) }
        val future = envelope(document().toString()).put("version", 2)
        assertThrows(Exception::class.java) { AppBackup.read(future.toString().byteInputStream()) }
    }
    @Test fun forbiddenCookieKeyAndMalformedPrefRejected() {
        for ((key, value) in listOf("kyodemo_linked" to true, "history_limit" to "100", "theme" to "bad")) {
            val data = document()
            data.getJSONObject("preferences").getJSONObject("checker_settings").put(key, value)
            assertThrows(Exception::class.java) { read(data) }
        }
    }
    @Test fun rejectsNestedEncodedJsonAndUnknownResultFiles() {
        val data = document()
        data.getJSONObject("preferences").getJSONObject("other_archive_boards")
            .put("favorites", "[".repeat(99) + "]".repeat(99))
        assertThrows(Exception::class.java) { read(data) }
        val bad = document()
        bad.getJSONObject("results").put("../secret", JSONObject())
        assertThrows(Exception::class.java) { read(bad) }
    }
}
