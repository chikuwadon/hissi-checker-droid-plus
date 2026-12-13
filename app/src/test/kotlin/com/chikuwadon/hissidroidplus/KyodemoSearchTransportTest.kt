package com.chikuwadon.hissidroidplus

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*

class KyodemoSearchTransportTest {
    private val CAPTURED = "https://www.kyodemo.net/sdemo/b/e_p_vaporeon/?bs=&kt=k_&fr=&to=&k=%8C%B4%90_"
    @Test fun browserFormUsesSafeBytesWithinShiftJisCharacters() {
        val q =  ArchiveQuery("原神", "", "", "", "", "", "new", "", false, false, "e_p_vaporeon", "ぷにぷに")
        assertEquals(CAPTURED, ArchiveExternalSearch.url(ArchiveProvider.OTHER_KYODEMO, q, 1))
        assertEquals("%81%9A", ArchiveExternalSearch.encodeKyodemoField("★"))
        assertEquals("A+B%26C%2B", ArchiveExternalSearch.encodeKyodemoField("A B&C+"))
        assertEquals("原神", ArchiveExternalSearch.decodeKyodemoField("%8C%B4%90_"))
        assertEquals("原神", ArchiveExternalSearch.decodeKyodemoField("%8C%B4%90%5F"))
        assertEquals("A B&C+", ArchiveExternalSearch.decodeKyodemoField("A+B%26C%2B"))
        for (value in arrayOf("原神", "★", "Android スマホ -広告 -PR", "安倍晋三", "あいうえお", "a+b & c", "日本語")) {
            assertEquals(value, ArchiveExternalSearch.decodeKyodemoField(ArchiveExternalSearch.encodeKyodemoField(value)))
        }
    }
    @Test fun browserFallbackRejectsIndexWrongBoardAndLostSearchConditions() {
        val root =  "https://www.kyodemo.net/sdemo/b/e_p_vaporeon/"
        assertTrue(KyodemoArchiveBrowserFallback.allowed(root, CAPTURED))
        assertFalse(KyodemoArchiveBrowserFallback.matchesSearch(root, CAPTURED))
        assertTrue(KyodemoArchiveBrowserFallback.matchesSearch(CAPTURED, CAPTURED))
        assertTrue(KyodemoArchiveBrowserFallback.matchesSearch(root + "?kt=k_&k=%8C%B4%90%5F", CAPTURED))
        assertFalse(KyodemoArchiveBrowserFallback.matchesSearch(root + "?kt=k_&k=other", CAPTURED))
        assertFalse(KyodemoArchiveBrowserFallback.matchesSearch(root + "?kt=k_&k=%8C%B4%90A", CAPTURED))
        assertFalse(KyodemoArchiveBrowserFallback.matchesSearch(root + "?kt=k_&k=%8C%B4%90%ZZ", CAPTURED))
        assertFalse(KyodemoArchiveBrowserFallback.allowed("https://evil.example/sdemo/b/e_p_vaporeon/", CAPTURED))
        assertFalse(KyodemoArchiveBrowserFallback.allowed("https://www.kyodemo.net/sdemo/b/e_p_leafeon/", CAPTURED))
        assertFalse(KyodemoArchiveBrowserFallback.matchesSearch(root + "?kt=k_&k=%8C%B4%90_", CAPTURED + "&o1=1"))
        val page2 =  root + "51?kt=k_&k=%8C%B4%90_&j=1"
        assertFalse(KyodemoArchiveBrowserFallback.matchesSearch(CAPTURED, page2))
    }

    @Test fun pageLinkMatchesActualCapturedPagingLinksAndPreservesFilters() {
        val root =  "https://www.kyodemo.net/sdemo/b/e_p_vaporeon/"
        assertEquals(root + "?k=%8C%B4%90_&kt=k_&j=1", ArchiveExternalSearch.kyodemoPageLink(CAPTURED))
        assertEquals(root + "51?k=%8C%B4%90_&kt=k_&j=1", ArchiveExternalSearch.kyodemoPageLink(
            root + "51?bs=&kt=k_&fr=&to=&k=%8C%B4%90_&j=1"))
        val filtered =  CAPTURED + "&o1=1&j=a"
        val compact =  ArchiveExternalSearch.kyodemoPageLink(filtered)
        assertTrue(compact.endsWith("&o1=1&j=a"))
        assertTrue(KyodemoArchiveBrowserFallback.matchesSearch(compact, filtered))
        assertFalse(KyodemoArchiveBrowserFallback.matchesSearch(root, CAPTURED))
        assertTrue(KyodemoArchiveBrowserFallback.matchesSearch(root + "1?k=%8C%B4%90_&kt=k_&j=1", CAPTURED))
        assertTrue(KyodemoArchiveBrowserFallback.allowed(root.substring(0, root.length-1), CAPTURED))
        assertFalse(KyodemoArchiveBrowserFallback.matchesSearch(root + "51?k=%8C%B4%90_&kt=k_&j=1", CAPTURED))
    }
    @Test fun categoryFilterRetainsOriginalIndicesIncludingDuplicateLabels() {
        val keys =  java.util.Arrays.asList("人気 o_1", "運営 o_2", "ニュース o_5", "運営 o_8", "AA o_10")
        assertEquals(java.util.Arrays.asList(1,3), CategoryLabelSearch.indices(keys,"運営"))
        assertEquals(java.util.Arrays.asList(3), CategoryLabelSearch.indices(keys,"運営 o_8"))
        assertEquals(java.util.Arrays.asList(4), CategoryLabelSearch.indices(keys,"ａａ"))
        assertEquals(emptyList<Int>(), CategoryLabelSearch.indices(keys,"不存在"))
    }

    @Test fun capturedOrgSearchAndMenuRoutesAreDistinct() {
        val q =  ArchiveQuery("正月", "", "", "", "", "", "new", "", false, false, "e_o_poverty", "嫌儲.org")
        val url =  "https://www.kyodemo.net/sdemo/b/e_o_poverty/?bs=&kt=k_&fr=&to=&k=%90%B3%8C%8E"
        assertEquals(url, ArchiveExternalSearch.url(ArchiveProvider.OTHER_KYODEMO, q, 1))
        val menu =  "https://www.kyodemo.net/sdemo/k/e_"
        assertTrue(KyodemoArchiveBrowserFallback.isMenuRoute("https://www.kyodemo.net/sdemo/", menu))
        assertTrue(KyodemoArchiveBrowserFallback.isMenuRoute(menu, menu))
        assertFalse(KyodemoArchiveBrowserFallback.matchesSearch(menu, url))
        assertFalse(KyodemoArchiveBrowserFallback.isMenuRoute("https://evil.example/sdemo/", menu))
        assertFalse(KyodemoArchiveBrowserFallback.isMenuRoute("https://www.kyodemo.net/sdemo/k/o_", menu))
    }
    @Test fun descendantSearchIncludesBoardsAndPreservesCategoryParentPaths() {
        val service =  KyodemoOtherBoards.services.get(3)
        val root =  KyodemoOtherBoards.parse(service, "o_", "<a href='/sdemo/k/o_1'>人気</a>")
        val index =  KyodemoOtherBoards.index(service,"o_",emptyList<String>(),root,10,10000L,{ code ->
            if (code == "o_1") KyodemoOtherBoards.parse(service, code, "<a href='/sdemo/k/o_2'>ゲーム</a><a href='/sdemo/b/o_livejupiter/'>なんでも実況J</a>") else KyodemoOtherBoards.parse(service,code,"<a href='/sdemo/k/o_1'>人気</a><a href='/sdemo/b/o_game/'>ゲーム板</a>")
        })
        assertTrue(index.complete)
        assertEquals(4,index.entries.size)
        val board =  index.entries.first { it.code == "o_game" }
        assertFalse(board.category)
        assertEquals(java.util.Arrays.asList("o_", "o_1", "o_2"),board.parents)
    }
}
