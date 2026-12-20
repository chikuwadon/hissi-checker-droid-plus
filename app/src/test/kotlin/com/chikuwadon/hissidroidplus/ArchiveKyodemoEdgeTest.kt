package com.chikuwadon.hissidroidplus

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*
import java.io.IOException

class ArchiveKyodemoEdgeTest {
    @Test fun boardSearchUsesOffsetPathAndObservedDefaultSort() {
        val q =  ArchiveQuery("Morphe")
        assertEquals("https://www.kyodemo.net/sdemo/b/e_e_liveedge/?bs=&kt=k_&fr=&to=&k=Morphe",
            ArchiveExternalSearch.url(ArchiveProvider.EDGE_KYODEMO, q, 1))
        assertEquals("https://www.kyodemo.net/sdemo/b/e_e_liveedge/51?bs=&kt=k_&fr=&to=&k=Morphe&j=1",
            ArchiveExternalSearch.url(ArchiveProvider.EDGE_KYODEMO, q, 2))
        assertTrue(ArchiveExternalSearch.url(ArchiveProvider.EDGE_KYODEMO, q, 7).contains("/301?"))
        assertTrue(ArchiveExternalSearch.url(ArchiveProvider.EDGE_KYODEMO, q, 2).endsWith("&j=1"))
    }

    @Test fun observedSortAndReplyFiltersAreSentToServer() {
        val old =  ArchiveQuery("Morphe", "", "300", "", "", "", "old")
        val url =  ArchiveExternalSearch.url(ArchiveProvider.EDGE_KYODEMO, old, 2)
        assertTrue(url.contains("/51?"))
        assertTrue(url.contains("&j=a"))
        assertTrue(url.contains("&o2=1"))
        val replies =  ArchiveQuery("Morphe", "", "900", "", "", "", "replies")
        val second =  ArchiveExternalSearch.url(ArchiveProvider.EDGE_KYODEMO, replies, 1)
        assertTrue(second.contains("&r=1"))
        assertTrue(second.contains("&o3=1"))
    }

    @Test fun edgeBoardResultsUseBoardNameNotDateSpan() {
        val html =  "<p>322スレ(2/7)</p>" +
             "<article class='panel-block'><a href='https://www.kyodemo.net/sdemo/r/e_e_liveedge/1793128924/'>" +
             "<h2 class='cltitle'>51:Sample <span class='cllight'>Morphe</span></h2>" +
             "<small class='right_i'><b>3</b><span>0/h</span></small>" +
             "<small class='left_i'><span>10/28 04:22</span></small></a></article>" +
             "<article class='panel-block'><a href='/sdemo/r/android/1793128924/'><h2 class='cltitle'>Other board</h2><small class='right_i'><b>5</b></small></a></article>"
        val page =  ArchiveProviderParser.kyodemoEdge(html, 2)
        assertEquals(322L, page.total)
        assertEquals(7, page.totalPages)
        assertEquals(51L, page.firstIndex)
        assertEquals(100L, page.lastIndex)
        assertEquals(1, page.items.size)
        val row =  page.items.get(0)
        assertEquals("エッヂ", row.board)
        assertEquals("Sample Morphe", row.title)
        assertEquals(3, row.replies)
        assertEquals("https://bbs.eddibb.cc/test/read.cgi/liveedge/1793128924/", ThreadOpener.validatedThreadUrl(row.url))
        assertThrows(IOException::class.java) { ArchiveProviderParser.kyodemoEdge(html, 1) }
    }
}
