package com.chikuwadon.hissidroidplus
import org.junit.Test
import org.junit.Assert.*
import java.nio.file.*
import java.nio.charset.StandardCharsets
class SavedSearchResultsContractTest {
    private fun source(f: String): String {
        return Files.readString(Paths.get("src/main/java/com/chikuwadon/hissidroidplus/" + f), StandardCharsets.UTF_8)
    }
    @Test fun snapshotsArePrivateBoundedAndDefaultOn() {
        val s =  source("SavedSearchResults.kt")
        assertTrue(s.contains("context.noBackupFilesDir"))
        assertTrue(s.contains("AtomicFile"))
        assertTrue(s.contains("8 * 1024 * 1024"))
        assertTrue(s.contains("idGeneration++"))
        assertTrue(s.contains("archiveGeneration++"))
        assertTrue(source("AppSettings.kt").contains("getBoolean(KEEP_SEARCH_RESULTS, true)"))
        assertTrue(source("AppSettings.kt").contains("if (!enabled) SavedSearchResults.clearAll(context)"))
        assertTrue(source("SettingsActivity.kt").contains("検索結果を保持"))
    }
    @Test fun navigationRestoresWithoutNewSearch() {
        assertTrue(source("ResultActivity.kt").contains("SavedSearchResults.readId(this)"))
        assertTrue(source("ResultActivity.kt").contains("SavedSearchResults.saveId(this"))
        assertTrue(source("MainNavigation.kt").contains("SavedSearchResults.hasId(a)"))
        assertTrue(source("MainNavigation.kt").contains("consumeRestoreToken"))
        assertTrue(source("ArchiveActivity.kt").contains("SavedSearchResults.readArchive(host)"))
        assertTrue(source("ArchiveActivity.kt").contains("SavedSearchResults.saveArchive(host"))
    }
    @Test fun obsoleteWritesAreSkippedAndRestorationDoesNotRewriteSnapshots() {
        val s = source("SavedSearchResults.kt")
        val encode = s.indexOf("val bytes = runCatching { encode()")
        assertTrue(s.indexOf("if (!synchronized(lock) { isCurrent(app, name, generation) }) return@execute") in 0 until encode)
        assertTrue(s.indexOf("if (!isCurrent(app, name, generation)) return@synchronized", encode) > encode)
        val read = s.indexOf("private fun read(")
        val unlock = s.indexOf("} ?: return null", read)
        assertTrue(unlock > read && s.indexOf("JSONObject(String(bytes, Charsets.UTF_8))", unlock) > unlock)
        val archive = source("ArchiveActivity.kt")
        assertTrue(archive.contains("displayPage(saved.query, ArchivePageCache.Cached(saved.page), persist = false)"))
        assertTrue(archive.contains("if (persist) SavedSearchResults.saveArchive"))
    }

}
