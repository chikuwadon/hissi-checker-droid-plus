package com.chikuwadon.hissidroidplus

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

class ArchiveExternalSearchTest {
    @Test fun kyodemoUsesObservedArchiveFormAndAndExclusionSyntax() {
        val query =  ArchiveQuery("Android スマホ", "広告 -PR", "", "2026-11-01", "2026-11-26", "", "new", "", false, false, "android", "Android")
        val url =  ArchiveExternalSearch.url(ArchiveProvider.FIVECH_KYODEMO, query)
        assertTrue(url.startsWith("https://www.kyodemo.net/sdemo/b/android/?bs=&kt=k_&fr=2026-11-01&to=2026-11-26&k="))
        assertEquals("Android スマホ -広告 -PR",
            ArchiveExternalSearch.decodeKyodemoField(url.substring(url.indexOf("&k=") + 3)))
        assertTrue(ArchiveExternalSearch.url(ArchiveProvider.FIVECH_KYODEMO, query).contains("kt=k_"))
    }

    @Test fun nukoUsesObservedPastLogAndSubmitOptions() {
        val basic =  ArchiveQuery("Android & 日本語")
        val normal =  ArchiveExternalSearch.url(ArchiveProvider.FIVECH_NUKO, basic)
        assertTrue(normal.startsWith("https://n2ch.net/q/-/?q=Android+%26+%93%FA%96%7B%8C%EA&kako=1&guid=ON"))
        assertFalse(normal.contains("qs="))
        assertFalse(normal.contains("ex="))
        val exact =  ArchiveQuery("Android", "", "", "", "", "", "new", "", true, true)
        val expanded =  ArchiveExternalSearch.url(ArchiveProvider.FIVECH_NUKO, exact)
        assertTrue(expanded.contains("qs=%8A%AE%91%53%88%EA%92%76"))
        assertTrue(expanded.contains("ex=1"))
    }

    @Test fun nativeEdgeRequestKeepsItsExistingParameters() {
        val query =  ArchiveQuery("Android", "広告", "10", "", "", "100", "old", "on")
        assertEquals(ArchiveRepository.url(query, 1), ArchiveExternalSearch.url(ArchiveProvider.EDGE_ARCHIVE, query))
    }

    @Test fun metadataSpacingMatchesArchiveHistory() {
        val url = "https://n2ch.net/r/-/android/1795102868/?guid=ON"
        val date = "2026/11/26 12:01:02"
        val board = "5ch / Android"
        val entry = SearchHistory.Entry(url, "FIVECH_NUKO", board, date, "", 1L, 128, "title")
        val thread = ArchiveThread("title", url, 128, date, board)
        assertEquals("2026/11/26 12:01:02  レス: 128  5ch / Android", ArchiveExternalSearch.metadata(thread))
        assertEquals(entry.detail(), ArchiveExternalSearch.metadata(thread))
        assertEquals("レス: 128  5ch / Android", ArchiveExternalSearch.metadata("", 128, board))
    }

    @Test fun threadMetadataShowsDateBeforeReplyCount() {
        assertEquals("2026/11/26 12:01:02  レス: 128",
            ArchiveExternalSearch.metadata(ArchiveThread("title", "url", 128, "2026/11/26 12:01:02")))
        assertEquals("レス: 128",
            ArchiveExternalSearch.metadata(ArchiveThread("title", "url", 128, "")))
    }
}
