package com.chikuwadon.hissidroidplus
import org.junit.jupiter.api.Test
import java.util.*
import org.junit.jupiter.api.Assertions.*

class ArchiveBoardSearchTest {
    @Test fun fivechBoardUsesArchiveScopeAndOffset() {
        val q =  ArchiveQuery("安倍晋三", "", "", "", "", "", "new", "", false, false, "livegalileo", "なんでも実況G")
        val url =  ArchiveExternalSearch.url(ArchiveProvider.FIVECH_KYODEMO,q)
        val prefix =  "https://www.kyodemo.net/sdemo/b/livegalileo/?bs=&kt=k_&fr=&to=&k="
        assertTrue(url.startsWith(prefix))
        // Match the captured browser form, including literal ASCII-valued trail bytes.
        assertEquals(prefix + "%88%C0%94%7B%90W%8EO", url)
        assertEquals("安倍晋三", ArchiveExternalSearch.decodeKyodemoField(url.substring(prefix.length)))
        // Decode escapes to bytes before interpreting the multibyte character set,
        // since a browser may leave a Shift_JIS trail byte as literal ASCII.
        val saved =  java.net.URLDecoder.decode("%88%C0%94%7B%90W%8EO", "ISO-8859-1")
            .toByteArray(java.nio.charset.StandardCharsets.ISO_8859_1)
        val generated =  java.net.URLDecoder.decode(url.substring(prefix.length), "ISO-8859-1")
            .toByteArray(java.nio.charset.StandardCharsets.ISO_8859_1)
        assertArrayEquals(saved, generated)
        assertTrue(ArchiveExternalSearch.url(ArchiveProvider.FIVECH_KYODEMO,q,3).contains("/101?"))
        assertThrows(IllegalArgumentException::class.java) { ArchiveExternalSearch.url(ArchiveProvider.FIVECH_KYODEMO,ArchiveQuery("x")) }
        assertThrows(IllegalArgumentException::class.java) { ArchiveQuery("x","","","","","","new","",false,false,"../x","").validate() }
    }
    @Test fun cappedResultsAreRecognizedAndBoardNamesRetained() {
        val html =  "<p>5000+スレ(3/100)</p><article class='panel-block'><a href='/sdemo/r/livegalileo/1793863900/'><h2 class='cltitle'>101:Sample</h2><small class='right_i'><b>13</b></small><small class='left_i'><span>11/05 16:31</span></small></a></article>"
        val page =  ArchiveProviderParser.kyodemoBoard(html,3,"livegalileo","なんでも実況G")
        assertTrue(page.totalCapped)
        assertEquals(5000L,page.total)
        assertEquals(100,page.totalPages)
        assertEquals(101L,page.firstIndex)
        assertEquals(150L,page.lastIndex)
        assertEquals("なんでも実況G",page.items.get(0).board)
    }
    @Test fun keywordHistoryMovesDuplicateToFrontAndBoundsSize() {
        val initial =  Arrays.asList("abc","def","ghi")
        assertEquals(Arrays.asList("def","abc","ghi"),ArchiveKeywordHistory.recent(initial," def "))
        assertEquals(initial,ArchiveKeywordHistory.recent(initial," "))
        var many: List<String> = emptyList()
        for (i in 0 until 150) many=ArchiveKeywordHistory.recent(many,"word"+i)
        assertEquals(100,many.size); assertEquals("word149",many.get(0)); assertFalse(many.contains("word0"))
    }
}
