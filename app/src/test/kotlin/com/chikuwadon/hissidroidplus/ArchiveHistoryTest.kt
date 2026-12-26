package com.chikuwadon.hissidroidplus
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*
class ArchiveHistoryTest {
    @Test fun threadOnlyAndNoShareOrSearchUrls() {
        val original =  "https://bbs.punipuni.eu/test/read.cgi/vaporeon/1795102868/"
        assertEquals(original, ArchiveHistory.threadUrl(original))
        assertEquals("", ArchiveHistory.threadUrl("https://www.kyodemo.net/sdemo/c/s?s=synthetic_private_token"))
        assertEquals("", ArchiveHistory.threadUrl("https://www.kyodemo.net/sdemo/b/e_p_vaporeon/?k=word"))
        assertEquals("", ArchiveHistory.threadUrl("javascript:alert(1)"))
        assertEquals("https://n2ch.net/r/-/android/1795102868/?guid=ON",
            ArchiveHistory.threadUrl("https://n2ch.net/r/-/android/1795102868/?guid=ON&rc=10"))
        val e =  ArchiveHistory.fromThread(ArchiveProvider.OTHER_KYODEMO,
            ArchiveThread("原神のスレ", original, 42, "2026/11/28 12:00", "ぷにぷに"), "", original)
        assertNotNull(e)
        val entry = requireNotNull(e)
        assertTrue(entry.isArchive)
        assertEquals("原神のスレ",entry.title())
        assertTrue(entry.detail().contains("レス: 42"))
        assertTrue(HistoryFilter("ぷにぷに","原神","20261128","20261128",true).matches(entry))
        assertFalse(HistoryFilter("","別のタイトル","","",false).matches(entry))
        assertEquals("20261128",ArchiveHistory.dateKey("2026/11/28 12:00"))
        assertEquals("",ArchiveHistory.dateKey("2026/02/30"))
    }
    @Test fun independentCollectionsAndRetentionAndSwitch() {
        val p =  java.nio.file.Paths.get("src/main/java/com/chikuwadon/hissidroidplus")
        val a =  java.nio.file.Files.readString(p.resolve("ArchiveHistory.kt"))
        val id =  java.nio.file.Files.readString(p.resolve("SearchHistory.kt"))
        val ui =  java.nio.file.Files.readString(p.resolve("HistoryActivity.kt"))
        val settings =  java.nio.file.Files.readString(p.resolve("SettingsActivity.kt"))
        assertTrue(a.contains("archive_history.db"))
        assertTrue(a.contains("archive_history_limit"))
        assertTrue(id.contains("search_history.db"))
        assertTrue(ui.contains("AppBar.Icon.SWITCH"))
        assertTrue(ui.contains("entry.displayId()"))
        assertTrue(ui.indexOf("toolbar.addView(switchButton") < ui.indexOf("toolbar.addView(searchButton"))
        assertTrue(settings.contains("retentionControls(false)"))
        assertTrue(settings.contains("retentionControls(true)"))
        assertFalse(a.contains("SearchHistory.clearRecents"))
        assertFalse(a.contains("SearchHistory.clearFavorites"))
    }

    @Test fun historyAndFavoritesRememberIndependentCollectionModes() {
        assertEquals("history_archive_mode", AppSettings.historyArchiveModeKey(false))
        assertEquals("favorites_archive_mode", AppSettings.historyArchiveModeKey(true))
        assertNotEquals(AppSettings.historyArchiveModeKey(false), AppSettings.historyArchiveModeKey(true))
        val p = java.nio.file.Paths.get("src/main/java/com/chikuwadon/hissidroidplus")
        val settings = java.nio.file.Files.readString(p.resolve("AppSettings.kt"))
        val ui = java.nio.file.Files.readString(p.resolve("HistoryActivity.kt"))
        assertTrue(settings.contains("getBoolean(historyArchiveModeKey(favoritesScreen), false)"))
        assertTrue(settings.contains("prefs(context).edit { putBoolean(historyArchiveModeKey(favoritesScreen), archive) }"))
        assertTrue(ui.contains("AppSettings.historyArchiveMode(host, favoritesScreen)"))
        assertTrue(ui.contains("state?.getBoolean(\"archive_mode\", persistedMode) ?: persistedMode"))
        assertTrue(ui.contains("AppSettings.setHistoryArchiveMode(host, favoritesScreen, screenState.archive)"))
    }

    @Test fun archiveMetadataUsesBoardNetworkAndDateFirst() {
        val old =  SearchHistory.Entry(
            "https://bbs.eddibb.cc/test/read.cgi/liveedge/1795102868/",
            "EDGE_ARCHIVE", "エッヂの過去ログ（3代目）", "2026/11/28 23:28:56", "", 3, 1, "thread")
        assertEquals("2026/11/28 23:28:56  レス: 1  エッヂ / liveedge", old.detail())
        assertTrue(HistoryFilter("liveedge","","","",false).matches(old))
        assertEquals("5ch / Android", ArchiveHistory.boardLabel("FIVECH_NUKO","Android","https://n2ch.net/r/-/android/1795102868/?guid=ON"))
        assertEquals("オルグ / 嫌儲.org", ArchiveHistory.boardLabel("OTHER_KYODEMO","", "https://kenmo.org/test/read.cgi/poverty/1795102868/"))
        assertEquals("JPNKN / にじさんじなかよし", ArchiveHistory.boardLabel("OTHER_KYODEMO","にじさんじなかよし","https://www.kyodemo.net/sdemo/r/e_j_nijifunbbs/1795102868/"))
        assertEquals("ぷにぷに / ぷにぷに", ArchiveHistory.boardLabel("OTHER_KYODEMO","ぷにぷに","https://bbs.punipuni.eu/test/read.cgi/vaporeon/1795102868/"))
        assertEquals("したらば / ゲーム", ArchiveHistory.boardLabel("OTHER_KYODEMO","したらば / ゲーム","https://jbbs.shitaraba.net/bbs/read.cgi/game/123/1795102868/"))
    }
    @Test fun replyCountSortsAreStableAndPreserveLegacyModeIds() {
        val a =  SearchHistory.Entry("a","EDGE_ARCHIVE","", "", "", 1, 12, "a")
        val b =  SearchHistory.Entry("b","EDGE_ARCHIVE","", "", "", 2, 5, "b")
        val c =  SearchHistory.Entry("c","EDGE_ARCHIVE","", "", "", 3, 12, "c")
        val rows =  java.util.Arrays.asList(a,b,c)
        assertEquals(java.util.Arrays.asList(c,a,b), ArchiveHistory.sorted(rows,4))
        assertEquals(java.util.Arrays.asList(b,c,a), ArchiveHistory.sorted(rows,5))
        assertEquals(java.util.Arrays.asList(a,b,c), ArchiveHistory.sorted(rows,1))
        assertArrayEquals(intArrayOf(0,1,4,5,2,3), ArchiveHistory.sortModes())
        assertArrayEquals(arrayOf("新しい順","古い順","レス数が多い順","レス数が少ない順","板名順","スレ作成日順"), ArchiveHistory.sortLabels())
    }
    @Test fun favoritesSnapshotReusesLoadedKeysInsteadOfQueryingTableTwice() {
        val code = java.nio.file.Files.readString(java.nio.file.Paths.get("src/main/java/com/chikuwadon/hissidroidplus/ArchiveHistory.kt"))
        assertTrue(code.contains("val keys = if (favorites && range == null) source.mapTo(HashSet()) { it.url } else SearchHistory.favoriteKeys(database)"))
    }

}
