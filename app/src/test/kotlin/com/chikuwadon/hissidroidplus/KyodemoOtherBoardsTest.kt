package com.chikuwadon.hissidroidplus
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*

class KyodemoOtherBoardsTest {
    @Test fun menuAcceptsOnlyExpectedServiceAndTrustedLinks() {
        val m =  KyodemoOtherBoards.services.get(0)
        val menu =  KyodemoOtherBoards.parse(m, "m_",
            "<a href='/sdemo/b/m_tokyo/'>東京</a><a href='/sdemo/b/m_tokyo/'>重複</a>" +
            "<a href='https://evil.example/sdemo/b/m_tama/'>偽</a><a href='/sdemo/b/f_b/'>別サービス</a>")
        assertEquals(1, menu.boards.size)
        assertEquals("m_tokyo", menu.boards.get(0).code)
        val s =  KyodemoOtherBoards.services.get(2)
        assertEquals("s_music", KyodemoOtherBoards.parse(s, "s_", "<a href='/sdemo/k/s_music'>音楽</a>").categories.get(0).code)
        assertFalse(KyodemoOtherBoards.validBoard("e_e_liveedge"))
        assertFalse(KyodemoOtherBoards.validBoard("../bad"))
    }
    @Test fun otherBoardSearchUsesScopedPath() {
        val q =  ArchiveQuery("Android", "", "", "", "", "", "new", "", false, false, "m_tokyo", "東京")
        assertTrue(ArchiveExternalSearch.url(ArchiveProvider.OTHER_KYODEMO, q, 2).startsWith("https://www.kyodemo.net/sdemo/b/m_tokyo/51?"))
    }

    @Test fun observedRootMenuLinksCoverAllServices() {
        val roots = arrayOf("m_", "f_", "s_", "o_", "i_", "e_y_", "e_j_", "e_p_", "e_o_", "e_", "v_")
        val paths = arrayOf("b/m_hokkaidou/", "b/f_84/", "k/s_music", "k/o_1", "k/i_1", "b/e_y_yaruzatsu01/", "b/e_j_hololiveneet/", "b/e_p_vaporeon/", "b/e_o_poverty/", "b/e_e_edge/", "b/v_part4vip/")
        val labels = arrayOf("北海道地区", "ホロライブ", "音楽/芸能/芸術/ファッション", "人気", "人気", "やる夫系雑談", "ホロライブニート", "ぷにぷに板", "嫌儲.org", "なんでも実況(エッジ2)", "ニュー速VIP避難所（パート）")
        assertEquals(roots.size, KyodemoOtherBoards.services.size)
        for (i in roots.indices) {
            val service =  KyodemoOtherBoards.services.get(i)
            assertEquals(roots[i], service.root)
            val menu =  KyodemoOtherBoards.parse(service, roots[i],
                "<a href='https://www.kyodemo.net/sdemo/" + paths[i] + "'>" + labels[i] + "</a>")
            assertEquals(1, menu.boards.size + menu.categories.size)
        }
    }

    @Test fun sharedOtherMenuIsSplitWithoutChangingRealUrls() {
        val html =  "<a href='/sdemo/b/e_y_yaruo100/'>やる夫板100</a>" +
             "<a href='/sdemo/b/e_j_hololiveneet/'>ホロライブニート</a>" +
             "<a href='/sdemo/b/e_p_vaporeon/'>ぷにぷに板</a>" +
             "<a href='/sdemo/b/e_o_poverty/'>嫌儲.org</a>" +
             "<a href='/sdemo/b/e_e_liveedge/'>エッヂ</a>" +
             "<a href='/sdemo/b/e_e_edge/'>なんでも実況(エッジ2)</a>" +
             "<a href='/sdemo/b/e_n_dartkakuni/'>[PD]半角二次元</a>" +
             "<a href='/sdemo/b/e_d_demo/'>[デモ]運用情報</a>"
        for (i in 5 until 10) {
            val service =  KyodemoOtherBoards.services.get(i)
            assertEquals("e_", KyodemoOtherBoards.menuRoot(service))
            val menu =  KyodemoOtherBoards.parse(service, service.root, html)
            assertEquals(if (i == 9) 3 else 1, menu.boards.size)
            for (board in menu.boards)
                assertEquals(service, KyodemoOtherBoards.serviceFor(board.code))
        }
        assertFalse(KyodemoOtherBoards.validBoard("e_e_liveedge"))
    }

    @Test fun missingRemoteGroupsAreRestoredFromVerifiedSnapshot() {
        val counts = intArrayOf(4, 6, 3, 13, 3)
        for (i in 5 until 10) {
            val service =  KyodemoOtherBoards.services.get(i)
            val empty =  KyodemoOtherBoards.parse(service, service.root, "<html></html>")
            val merged =  KyodemoOtherBoards.mergeKnown(service, service.root, empty)
            assertEquals(counts[i-5], merged.boards.size)
            for (board in merged.boards)
                assertEquals(service, KyodemoOtherBoards.serviceFor(board.code))
        }
        val favorite =  KyodemoOtherBoards.Item("e_j_hololiveneet", "ホロライブニート")
        assertEquals("JPNKN / ホロライブニート", OtherBoardSelection.displayLabel(favorite))
    }
    @Test fun sharedChildAndCyclesDoNotRepeatRequestsOrChangeFirstPath() {
        val service = KyodemoOtherBoards.services.first()
        fun category(code: String) = KyodemoOtherBoards.Item(code, code)
        fun menu(vararg codes: String) = KyodemoOtherBoards.Menu(codes.map(::category), emptyList())
        val visited = mutableListOf<String>()
        val result = KyodemoOtherBoards.index(service, "m_", emptyList(), menu("m_a", "m_b"), 4, 10000L) { code ->
            visited.add(code)
            when (code) {
                "m_a", "m_b" -> menu("m_c", "m_")
                "m_c" -> menu("m_a", "m_b")
                else -> error("unexpected " + code)
            }
        }
        assertEquals(listOf("m_a", "m_b", "m_c"), visited)
        assertTrue(result.complete)
        assertEquals(listOf("m_", "m_a"), result.entries.single { it.code == "m_c" }.parents)
    }

}
