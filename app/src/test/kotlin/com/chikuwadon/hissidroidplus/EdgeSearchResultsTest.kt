package com.chikuwadon.hissidroidplus
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.util.List

class EdgeSearchResultsTest {
    @Test fun uniqueNativeSearchResultsFromSiteLinks(){
        val html = "<a href='/sdemo/r/e_e_liveedge/1792726415/3'>スレA</a>"+
            "<a href='/sdemo/r/e_e_liveedge/1792726415/8'>スレA (重複)</a>"+
            "<a href='/sdemo/r/e_e_liveedge/1792726499/15'>スレB</a>"+
            "<a href='https://example.com/sdemo/r/e_e_liveedge/1792726500'>外部</a>"
        val result = EdgeSearchResults.parse(
            html,"https://www.kyodemo.net/sdemo/b/e_e_liveedge/",
            "liveedge","20261023","TESTid")
        assertEquals(2,result.size)
        assertEquals("スレA",result.get(0).title)
        assertTrue(result.get(0).checkerUrl.contains("key=1792726415"))
        assertTrue(result.get(1).checkerUrl.contains("key=1792726499"))
    }
    @Test fun futureThreadIsNeverEvidenceOfPastDate(){
        val html = "<a href='/sdemo/r/e_e_liveedge/1792726415/2'>2026-10-23スレ</a>"+
            "<a href='/sdemo/r/e_e_liveedge/1792649855/12'>10月22日開始スレ</a>"
        val result = EdgeSearchResults.parse(html,
            "https://www.kyodemo.net/sdemo/b/e_e_liveedge/","liveedge","20261022","ABC")
        assertEquals(1,result.size)
        assertTrue(result.get(0).checkerUrl.contains("key=1792649855"))
        assertTrue(EdgeSearchResults.threadStartsAfterSelectedDay(
            "https://www.kyodemo.net/sdemo/b/e_e_liveedge/?hi=ABC&key=1792726415&date=20261022","20261022"))
        assertFalse(EdgeSearchResults.threadStartsAfterSelectedDay(
            "https://www.kyodemo.net/sdemo/b/e_e_liveedge/?hi=ABC&key=1792649855&date=20261023","20261023"))
    }
    @Test fun idSearchWithoutDateGetsDayFromThreadStart(){
        val html = "<a href='/sdemo/r/e_e_liveedge/1792726415/5'>投稿あり</a>"
        val hits = EdgeSearchResults.parse(html,
            "https://www.kyodemo.net/sdemo/b/e_e_liveedge/",
            "liveedge",null,"abc123")
        assertEquals(1,hits.size)
        assertTrue(hits.get(0).checkerUrl.contains("date=20261023"))
    }
    @Test fun searchResultRowDateOverridesThreadCreatedDay(){
        val html = "<li><time>2026/10/24 11:00</time>"+
            "<a href='/sdemo/r/e_e_liveedge/1792726415/3'>投稿あり</a></li>"
        val hits = EdgeSearchResults.parse(html,
            "https://www.kyodemo.net/sdemo/b/e_e_liveedge/",
            "liveedge",null,"abc123")
        assertEquals(1,hits.size)
        assertTrue(hits.get(0).checkerUrl.contains("date=20261024"))
    }
    @Test fun noSyntheticKeyWhenNoThreadFound(){
        assertTrue(EdgeSearchResults.parse("<p>検索なし</p>",
                "https://www.kyodemo.net/sdemo/b/e_e_liveedge/",
                "liveedge","20261023","ABC").isEmpty())
    }
    @Test fun retryPageDoesNotYieldCandidateFromRecentThreadLinks() {
        val html = "<article><a href='/sdemo/r/e_e_liveedge/1792726415/5'>最近のスレ</a>" +
            "<p>ID検索エラー</p><p>しばらくしてからアクセスし直してください</p></article>"
        val error = assertThrows(java.io.IOException::class.java) {
            EdgeSearchResults.parse(html, "https://www.kyodemo.net/sdemo/b/e_e_liveedge/", "liveedge", null, "abc123")
        }
        assertTrue(error.message.orEmpty().contains("ID検索エラー"))
    }

    @Test fun manualAndInboundDateSearchUseSharedCandidateSelection() {
        val root = java.nio.file.Paths.get("src/main/java/com/chikuwadon/hissidroidplus")
        val home = java.nio.file.Files.readString(root.resolve("HomeActivity.kt"))
        val inbound = java.nio.file.Files.readString(root.resolve("EdgeInboundSearch.kt"))
        assertTrue(home.contains("EdgeCandidateSelection.selectWithResult(matches, date, user, revision)"))
        assertTrue(inbound.contains("EdgeCandidateSelection.selectWithResult(matches, date, id, revision)"))
        assertTrue(home.contains("if (anyDate) matches.firstOrNull()?.checkerUrl"))
    }

}
