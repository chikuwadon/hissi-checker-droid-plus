package com.chikuwadon.hissidroidplus;
import org.junit.Test;
import static org.junit.Assert.*;
public class ArchiveHistoryTest {
    @Test public void threadOnlyAndNoShareOrSearchUrls() {
        String original = "https://bbs.punipuni.eu/test/read.cgi/vaporeon/1795102868/";
        assertEquals(original, ArchiveHistory.threadUrl(original));
        assertEquals("", ArchiveHistory.threadUrl("https://www.kyodemo.net/sdemo/c/s?s=synthetic_private_token"));
        assertEquals("", ArchiveHistory.threadUrl("https://www.kyodemo.net/sdemo/b/e_p_vaporeon/?k=word"));
        assertEquals("", ArchiveHistory.threadUrl("javascript:alert(1)"));
        assertEquals("https://n2ch.net/r/-/android/1795102868/?guid=ON",
            ArchiveHistory.threadUrl("https://n2ch.net/r/-/android/1795102868/?guid=ON&rc=10"));
        SearchHistory.Entry e = ArchiveHistory.fromThread(ArchiveProvider.OTHER_KYODEMO,
            new ArchiveThread("原神のスレ", original, 42, "2026/11/28 12:00", "ぷにぷに"), "", original);
        assertNotNull(e);
        assertTrue(e.isArchive());
        assertEquals("原神のスレ",e.title());
        assertTrue(e.detail().contains("レス: 42"));
        assertTrue(new HistoryFilter("ぷにぷに","原神","20261128","20261128",true).matches(e));
        assertFalse(new HistoryFilter("","別のタイトル","","",false).matches(e));
        assertEquals("20261128",ArchiveHistory.dateKey("2026/11/28 12:00"));
        assertEquals("",ArchiveHistory.dateKey("2026/02/30"));
    }
    @Test public void independentCollectionsAndRetentionAndSwitch() throws Exception {
        java.nio.file.Path p = java.nio.file.Paths.get("src/main/java/com/chikuwadon/hissidroidplus");
        String a = java.nio.file.Files.readString(p.resolve("ArchiveHistory.kt"));
        String id = java.nio.file.Files.readString(p.resolve("SearchHistory.kt"));
        String ui = java.nio.file.Files.readString(p.resolve("HistoryActivity.kt"));
        String settings = java.nio.file.Files.readString(p.resolve("SettingsActivity.kt"));
        assertTrue(a.contains("archive_history.db"));
        assertTrue(a.contains("archive_history_limit"));
        assertTrue(id.contains("search_history.db"));
        assertTrue(ui.contains("AppBar.Icon.SWITCH"));
        assertTrue(ui.contains("entry.displayId()"));
        assertTrue(ui.indexOf("toolbar.addView(switchButton") < ui.indexOf("toolbar.addView(searchButton"));
        assertTrue(settings.contains("retentionControls(false)"));
        assertTrue(settings.contains("retentionControls(true)"));
        assertFalse(a.contains("SearchHistory.clearRecents"));
        assertFalse(a.contains("SearchHistory.clearFavorites"));
    }
}
