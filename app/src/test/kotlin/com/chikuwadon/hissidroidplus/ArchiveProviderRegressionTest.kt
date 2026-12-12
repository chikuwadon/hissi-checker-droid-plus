package com.chikuwadon.hissidroidplus

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*
import java.nio.file.*
import java.nio.charset.*
import java.util.*

class ArchiveProviderRegressionTest {
    @Test fun savedNukoFormAndResults() {
        val html =  Files.readString(Paths.get("src/test/resources/nuko-all-board-regression.html"), StandardCharsets.UTF_8)
        for (charset in listOf(StandardCharsets.UTF_8, Charset.forName("windows-31j"))) {
            val decoded =  NukoResponseDecoder.decode(html.toByteArray(charset),
                if (charset == StandardCharsets.UTF_8) Charset.forName("windows-31j") else StandardCharsets.UTF_8)
            val page =  ArchiveProviderParser.nuko(decoded, 1)
            assertEquals(153269L, page.total)
            assertEquals(20, page.pageSize)
            assertEquals(2, page.items.size)
            assertEquals("なんでも実況G", page.items.get(1).board)
            assertEquals(2, page.items.get(1).replies)
            assertTrue(page.hasNext)
        }
        val wide =  ArchiveProviderParser.nuko(html.replace("(153269ｽﾚ､585板)", "（１５３２６９スレ、５８５板）"), 1)
        assertEquals(153269L, wide.total)
        assertEquals(1, ArchiveProviderParser.nuko(html, 1, "livegalileo").items.size)
    }
    @Test fun nukoBoardParameterAndPagination() {
        val q =  ArchiveQuery("安倍晋三", "", "", "", "", "", "new", "", false, false, "livegalileo", "なんでも実況G")
        val url =  ArchiveExternalSearch.url(ArchiveProvider.FIVECH_NUKO, q, 2)
        assertTrue(url.contains("&b=livegalileo"))
        assertTrue(url.contains("&kako=1"))
        assertTrue(url.contains("&p=1"))
        assertFalse(ArchiveExternalSearch.url(ArchiveProvider.FIVECH_NUKO, ArchiveQuery("x")).contains("&b="))
    }
    @Test fun kyodemoOriginalThreadUsesOfficialHostAndValidatesBoard() {
        val raw =  "https://www.kyodemo.net/sdemo/r/livegalileo/1795704174/"
        assertEquals("https://nova.5ch.io/test/read.cgi/livegalileo/1795704174/",
            ArchiveOriginalLink.kyodemo5ch(raw, "livegalileo", "https://nova.5ch.io/livegalileo/"))
        assertEquals(raw, ArchiveOriginalLink.kyodemo5ch(raw, "livegalileo", "https://evil.example/livegalileo/"))
        assertEquals(raw, ArchiveOriginalLink.kyodemo5ch(raw, "livegalileo", "https://nova.5ch.io/android/"))
        assertEquals(raw, ArchiveOriginalLink.kyodemo5ch(raw, "livegalileo", ""))
        val groups =  BoardMenu.parseHtml("<b>実況</b><a href='https://nova.5ch.io/livegalileo/'>なんでも実況G</a>")
        assertEquals("https://nova.5ch.io/livegalileo/", groups.get(0).boards.get(0).address)
    }
}
