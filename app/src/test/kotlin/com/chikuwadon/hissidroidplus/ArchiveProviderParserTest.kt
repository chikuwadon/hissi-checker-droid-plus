package com.chikuwadon.hissidroidplus
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*
import java.io.IOException

class ArchiveProviderParserTest {
    @Test fun kyodemoPageTwoPreservesHighlightedTitleAndBoard() {
        val html =  "<p>460スレ(2/10)</p><article class='panel-block'><a href='/sdemo/r/android/1793641629/'>" +
             "<h2 class='cltitle'>51:Sample<span class='cllight'>Android</span> test</h2>" +
             "<small class='right_i'><b>11</b><span>0/h</span></small><small class='left_i'><span>Android</span>11/03 02:47</small>" +
             "</a></article>" +
             "<article class='panel-block'><a href='/sdemo/r/livegalileo/1793641629/'><h2 class='cltitle'>Unrelated</h2><small class='right_i'><b>8</b></small></a></article>"
        val page =  ArchiveProviderParser.kyodemoBoard(html, 2, "android", "Android")
        assertEquals(460L, page.total); assertEquals(10, page.totalPages)
        assertEquals(51L, page.firstIndex); assertEquals(100L, page.lastIndex)
        assertTrue(page.hasNext); assertEquals("SampleAndroid test", page.items.get(0).title)
        assertEquals(1, page.items.size)
        assertEquals("Android", page.items.get(0).board)
        assertEquals(11, page.items.get(0).replies)
        assertThrows(IOException::class.java) { ArchiveProviderParser.kyodemoBoard(html, 1, "android", "Android") }
    }
    @Test fun nukoPageTwoUsesTwentyRowsAndArchiveLink() {
        val html =  "<p>「sample」の検索結果(129ｽﾚ､21板)</p>[前|21-40件目|次]<hr>" +
             "21:<a href='/r/-/android/1793629388/?guid=ON&amp;rc=14'>Sample (14)</a> [Android]<br>" +
             "<a href='https://evil.example/r/-/android/1793629388/'>Bad (3)</a>"
        val page =  ArchiveProviderParser.nuko(html, 2)
        assertEquals(129L, page.total); assertEquals(7, page.totalPages)
        assertEquals(21L, page.firstIndex); assertEquals(40L, page.lastIndex)
        assertEquals(1, page.items.size); assertEquals("Android", page.items.get(0).board)
        assertEquals("https://n2ch.net/r/-/android/1793629388/?guid=ON&rc=14", page.items.get(0).url)
        assertThrows(IOException::class.java) { ArchiveProviderParser.nuko(html, 1) }
    }
    @Test fun providerPageParametersAreDifferent() {
        val q =  ArchiveQuery("sample")
        assertTrue(ArchiveExternalSearch.url(ArchiveProvider.EDGE_KYODEMO, q, 2).contains("/51?"))
        assertTrue(ArchiveExternalSearch.url(ArchiveProvider.FIVECH_NUKO, q, 2).contains("&p=1"))
        assertFalse(ArchiveExternalSearch.url(ArchiveProvider.FIVECH_NUKO, q, 1).contains("&p="))
    }
    @Test fun invalidResponsesAreNotReportedAsEmptyResults() {
        assertThrows(IOException::class.java) { ArchiveProviderParser.kyodemoBoard("Access denied", 1, "android", "Android") }
        assertThrows(IOException::class.java) { ArchiveProviderParser.nuko("Access denied", 1) }
    }

    @Test fun otherBoardSearchAcceptsVerifiedCountVariantsAndExplicitZero() {
        val row =  "<article class='panel-block'><a href='/sdemo/r/m_hokkaidou/1784728920/'><h2 class='cltitle'>1:北見市</h2>" +
             "<small class='right_i'><b>25</b></small></a></article>"
        val full =  ArchiveProviderParser.kyodemoOther("<title>北海道地区 全ログ検索結果</title><p>1件（1／1）</p>" + row, 1, "m_hokkaidou", "北海道地区")
        assertEquals(1L, full.total)
        assertEquals(25, full.items.get(0).replies)
        val implicit =  ArchiveProviderParser.kyodemoOther("<title>北海道地区 全ログ検索結果</title>" + row, 1, "m_hokkaidou", "北海道地区")
        assertEquals(1, implicit.items.size)
        assertEquals(0, ArchiveProviderParser.kyodemoOther("<title>検索結果</title><p>該当するスレッドがありません</p>", 1, "m_hokkaidou", "北海道地区").items.size)
        assertThrows(IOException::class.java) { ArchiveProviderParser.kyodemoOther("<title>北海道地区</title>" + row, 1, "m_hokkaidou", "北海道地区") }
        assertThrows(IOException::class.java) { ArchiveProviderParser.kyodemoOther("<title>Forbidden</title>", 1, "m_hokkaidou", "北海道地区") }
        assertThrows(IOException::class.java) { ArchiveProviderParser.kyodemoOther("<title>検索結果</title>" + row, 2, "m_hokkaidou", "北海道地区") }
    }
    @Test fun primaryCountHeaderTakesPriorityOverFallbackText() {
        val html = "<small class='d-scnt'>51スレ(2/2)</small><p>999スレ(1/20)</p>" +
            "<article class='panel-block'><a href='/sdemo/r/android/1793641629/'><h2 class='cltitle'>51:Sample</h2><small class='right_i'><b>3</b></small></a></article>"
        val page = ArchiveProviderParser.kyodemoBoard(html, 2, "android", "Android")
        assertEquals(51L, page.total)
        assertEquals(51L, page.firstIndex)
        assertEquals("Sample", page.items.single().title)
        assertFalse(page.hasNext)
    }

}
