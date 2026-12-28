package com.chikuwadon.hissidroidplus
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*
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
        assertTrue(s.indexOf("if (!synchronized(lock) { isCurrent(app, name, generation) }) return@submit") in 0 until encode)
        assertTrue(s.indexOf("if (!isCurrent(app, name, generation)) return@synchronized", encode) > encode)
        val read = s.indexOf("private fun read(")
        val unlock = s.indexOf("} ?: return null", read)
        val decode = s.indexOf("val json = String(bytes, Charsets.UTF_8)", unlock)
        val guard = s.indexOf("BackupIntegrity.checkDepth(json)", decode)
        val parse = s.indexOf("JSONObject(json)", guard)
        assertTrue(unlock > read && decode > unlock && guard > decode && parse > guard)
        val archive = source("ArchiveActivity.kt")
        assertTrue(archive.contains("displayPage(saved.query, ArchivePageCache.Cached(saved.page), persist = false)"))
        assertTrue(archive.contains("if (persist) SavedSearchResults.saveArchive"))
    }

    @Test fun bothRestorationPathsRejectReadInvalidatedBeforeUiPublication() {
        val store = source("SavedSearchResults.kt")
        assertTrue(store.contains("fun readRevision(archive: Boolean): Long = synchronized(lock)"))
        assertTrue(store.contains("if (archive) archiveGeneration else idGeneration"))
        assertTrue(store.contains("synchronized(lock) { isCurrent(context, if (archive) ARCHIVE else ID, revision) }"))
        val result = source("ResultActivity.kt")
        val idRead = result.indexOf("SavedSearchResults.readId(this)")
        assertTrue(result.indexOf("SavedSearchResults.readRevision(archive = false)") in 0 until idRead)
        assertTrue(result.indexOf("SavedSearchResults.canPublishRead(this, archive = false, revision = readRevision)", idRead) > idRead)
        val archive = source("ArchiveActivity.kt")
        val archiveRead = archive.indexOf("SavedSearchResults.readArchive(host)")
        assertTrue(archive.indexOf("SavedSearchResults.readRevision(archive = true)") in 0 until archiveRead)
        assertTrue(archive.indexOf("SavedSearchResults.canPublishRead(host, archive = true, revision = readRevision)", archiveRead) > archiveRead)
    }

    @Test fun failedAtomicWritePreservesCommittedSnapshot() {
        val s = source("SavedSearchResults.kt")
        val write = s.substring(s.indexOf("private fun write("), s.indexOf("private fun read("))
        val failure = write.substring(write.indexOf("catch (_: Exception)"))
        assertTrue(failure.contains("target.failWrite(stream)"))
        assertFalse(failure.contains("target.delete()"))
    }

    @Test fun pendingSnapshotsAreCoalescedAndClearedByKind() {
        val s = source("SavedSearchResults.kt")
        assertTrue(s.contains("LatestTaskQueue<String>(Executors.newSingleThreadExecutor())"))
        assertTrue(s.contains("worker.submit(name)"))
        assertTrue(s.contains("worker.remove(ID)"))
        assertTrue(s.contains("worker.remove(ARCHIVE)"))
        val write = s.substring(s.indexOf("private fun write("), s.indexOf("private fun read("))
        assertTrue(write.indexOf("if (!isCurrent(app, name, generation)) return") in 0 until write.indexOf("worker.submit(name)"))
    }

}
