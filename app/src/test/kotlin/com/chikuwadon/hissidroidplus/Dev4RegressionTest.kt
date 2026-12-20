package com.chikuwadon.hissidroidplus

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.nio.file.Files
import java.nio.file.Paths

class Dev4RegressionTest {
    @Test fun shitarabaBoardNumberIsNotPartOfId() {
        for (code in listOf("game/12345", "game_12345", "game%2F12345")) {
            for (id in listOf("Ab/Cd+Ef", "Ab%2FCd%2BEf")) {
                val q = HissiScheme.parse("hissi:jbbs.shitaraba.net/$code/$id?date=20261220")
                assertEquals("s_game_12345", q.board)
                assertEquals("Ab/Cd+Ef", q.id)
                assertEquals("20261220", q.date)
                assertEquals(CheckerQuery.Site.EDGE, q.site)
                assertTrue(KyodemoId.search(q.board, q.id, q.date).url.contains("/b/s_game_12345/"))
            }
        }
        assertEquals("123/abc", HissiScheme.parse("hissi:jbbs.shitaraba.net/game/987/123/abc").id)
    }
    @Test fun rejectsMalformedShitaraba() {
        for (uri in listOf("hissi:jbbs.shitaraba.net/game/no/id", "hissi:jbbs.shitaraba.net/game/123/",
            "hissi:jbbs.shitaraba.net/game/123/id?date=20260230", "hissi:jbbs.shitaraba.net.evil.net/game/123/id")) {
            assertThrows(IllegalArgumentException::class.java) { HissiScheme.parse(uri) }
        }
    }
    @Test fun otherReadersPreserveIdSlashes() {
        val expected = mapOf("machi.to/tokyo" to "m_tokyo", "bbs.eddibb.cc/liveedge" to "liveedge",
            "bbs.punipuni.eu/vaporeon" to "e_p_vaporeon", "bbs.jpnkn.com/hololiveneet" to "e_j_hololiveneet",
            "kenmo.org/poverty" to "e_o_poverty", "hayabusa.open2ch.net/livejupiter" to "o_livejupiter",
            "ex14.vip2ch.com/part4vip" to "v_part4vip", "yaruozatsudan.com/yaruo100" to "e_y_yaruo100",
            "egg.5ch.net/android" to "android")
        expected.forEach { (path, board) ->
            val q = HissiScheme.parse("hissi:$path/ab/c+")
            assertEquals(board, q.board)
            assertEquals("ab/c+", q.id)
        }
    }
    @Test fun backupDigestAndNesting() {
        val json = """{"a":"[{}]","b":[1,2]}"""
        BackupIntegrity.checkDepth(json)
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", BackupIntegrity.digest("abc"))
        // A malicious document cannot overflow the platform JSON parser stack.
        assertThrows(IllegalArgumentException::class.java) {
            BackupIntegrity.checkDepth("[".repeat(10000) + "]".repeat(10000))
        }
        assertThrows(IllegalArgumentException::class.java) { BackupIntegrity.checkDepth("{[") }
    }
    @Test fun mergeUsesNewestHistorySeparatelyPerCollection() {
        fun row(url: String, time: Long) = SearchHistory.Entry(url, "5ch", "android", "", "", time, 1)
        val old = listOf(row("a", 1), row("b", 4))
        val incoming = listOf(row("a", 3), row("b", 2), row("c", 5))
        val merged = BackupIntegrity.mergeRows(old, incoming)
        assertEquals(listOf("c", "b", "a"), merged.map { it.url })
        assertEquals(listOf(5L, 4L, 3L), merged.map { it.viewedAt })
    }
    @Test fun rollbackAttemptsAllStoresEvenIfOneFails() {
        val stores = mutableListOf(1, 2, 3)
        assertThrows(IllegalStateException::class.java) {
            BackupIntegrity.applyWithRollback({
                stores[0] = 9; stores[2] = 9
                throw java.io.IOException()
            }, listOf({ stores[0] = 1 }, { throw java.io.IOException() }, { stores[2] = 3 }))
        }
        assertEquals(listOf(1, 2, 3), stores)
    }
    private fun source(name: String) = Files.readString(Paths.get("src/main/" + name))
    @Test fun permanentUrlInputAndBackupBoundary() {
        val layout = source("res/layout/activity_home.xml")
        assertTrue(layout.contains("@+id/edge_url"))
        assertFalse(layout.contains("toggle_url"))
        assertFalse(layout.contains("url_panel"))
        val code = source("java/com/chikuwadon/hissidroidplus/AppBackup.kt")
        assertTrue(code.contains("SavedSearchResults.validateSnapshots(snapshots)"))
        assertTrue(code.contains("BackupIntegrity.applyWithRollback"))
        assertFalse(code.contains("kyodemo_cookie_scopes"))
        assertFalse(code.contains("kyodemo_linked"))
        val manifest = source("AndroidManifest.xml")
        assertTrue(manifest.contains("android:name=\".BackupActivity\" android:exported=\"false\""))
        assertFalse(manifest.contains("MANAGE_EXTERNAL_STORAGE"))
    }
}
