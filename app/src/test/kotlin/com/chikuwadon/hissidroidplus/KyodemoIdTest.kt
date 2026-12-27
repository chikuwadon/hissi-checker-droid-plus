package com.chikuwadon.hissidroidplus

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class KyodemoIdTest {
    @Test fun preservesTerminalDotAndVipResponse() {
        assertEquals("abc.", KyodemoId.search("v_part4vip", "abc.", null).id)
        val original = ArchiveOriginalLink.kyodemoOther("https://www.kyodemo.net/sdemo/r/v_part4vip/1786174917/")
        assertEquals("https://ex14.vip2ch.com/test/read.cgi/part4vip/1786174917/", original)
        assertEquals(original + "5", ThreadOpener.validatedOtherThreadUrl(original + "5"))
    }
    @Test fun readerHostSelectsBoardNamespace() {
        for ((host, board) in mapOf("machi.to" to "m_", "bbs.punipuni.eu" to "e_p_",
            "bbs.jpnkn.com" to "e_j_", "kenmo.org" to "e_o_", "ex14.vip2ch.com" to "v_", "hayabusa.open2ch.net" to "o_")) {
            val request = HissiScheme.parse("hissi:$host/test/abc%2B?date=20261206")
            assertEquals(board + "test", request.board)
            assertEquals("abc+", request.id)
            assertEquals("20261206", request.date)
        }
        assertThrows(IllegalArgumentException::class.java) { HissiScheme.parse("hissi:machi.to.evil.net/test/id") }
    }
    @Test fun roundTripBoardFamiliesAndIdEscapes() {
        for (board in listOf("5_poverty", "m_tokyo", "o_livejupiter", "s_music_28254",
            "v_part4vip", "f_84", "i_5chpopular", "e_y_yaruo100", "e_d_demo", "e_j_hololiveneet",
            "e_p_vaporeon", "e_o_poverty", "liveedge", "edge")) {
            val q = KyodemoId.search(board, "A+/b", "20261206")
            assertEquals(board, q.board)
            assertEquals("20261206", q.date)
            assertEquals("A+/b", CheckerQuery.parseUrl(q.url).id)
            assertEquals(q.url, CheckerQuery.parseUrl(q.url).url)
        }
        assertTrue(KyodemoId.search("5_poverty", "test", null).url.contains("/b/poverty/?bs=hi&k=test"))
    }

    @Test fun hissiPasteRestoresHistoryFields() {
        val q = CheckerQuery.parseUrl(HissiAdapter.resultUrl("news4vip", "20261206", "A+/b"))
        assertEquals("A+/b", q.id)
        assertEquals("20261206", q.date)
        assertEquals("news4vip", q.board)
    }

    @Test fun groupsAndValidatesRealCheckerMarkup() {
        val q = KyodemoId.search("m_tokyo", "AbCd1234", "20261206")
        fun section(board: String, number: Int, id: String, day: String): String {
            val path = "/sdemo/r/$board/1796527931/"
            return """<div class="box content"><h2><a href="${path}?id=$id">Test</a></h2>
                <div class="post"><div class="r-head"><strong><a href="$path$number">$number</a></strong>:名無し
                2026/12/$day(日) 12:57:17 <strong>ID:$id</strong></div>本文</div></div>"""
        }
        val ok = section("m_tokyo", 2, q.id, "06")
        val r = EdgeAdapter.parse(ok + ok + section("m_tokyo", 3, q.id, "06") +
            section("m_tokyo", 4, "Wrong", "06") + section("m_tokyo", 5, q.id, "07") +
            section("o_livejupiter", 6, q.id, "06"), q)
        assertEquals(3, r.posts.size)
        assertEquals(-1, r.reportedPostCount)
        assertEquals(-1, r.reportedThreadCount)
        assertEquals(-1, r.referencedCount)
        assertEquals(1, r.threads.size)
        assertEquals("https://machi.to/bbs/read.cgi/tokyo/1796527931/",
            ArchiveOriginalLink.kyodemoOther(r.threads.keys.single()))
    }

    @Test fun rejectsConfusedLinksAndAmbiguousDates() {
        val url = "https://www.kyodemo.net/sdemo/b/m_tokyo/?bs=hi&k=test"
        for (suffix in listOf("&fr=2026-12-06", "&fr=&fr=", "&fr=2026-02-30&to=2026-02-30")) {
            assertThrows(IllegalArgumentException::class.java) { CheckerQuery.parseUrl(url + suffix) }
        }
        for (host in listOf("www.kyodemo.net.evil.test", "user@kyodemo.net", "kyodemo.net:444")) {
            assertNull(KyodemoId.target("https://$host/sdemo/r/m_tokyo/1796527931/2", "m_tokyo"))
        }
        assertNull(EdgeThreadLink.parse("https://www.kyodemo.net/sdemo/r/m_tokyo/1796527931/2"))
    }

    @Test fun missingPostsAndUnavailableBoardsAreDistinct() {
        val q = KyodemoId.search("m_tokyo", "abc", null)
        val empty = EdgeAdapter.parse("<span>IDが見つかりませんでした</span>", q)
        val blocked = EdgeAdapter.parse("<title>ビュアデモ</title>", q)
        assertTrue(empty.edgeRetryNotice.orEmpty().contains("見つかりません"))
        assertTrue(blocked.edgeRetryNotice.orEmpty().contains("連携"))
    }

    @Test fun shitarabaSlashIdAndExtraHeaderLinks() {
        val q = CheckerQuery.parseUrl("https://www.kyodemo.net/sdemo/b/s_computer_45040/?bs=hi&k=PN85g%2FCg00&fr=2026-12-22&to=2026-12-22")
        assertEquals("PN85g/Cg00", q.id)
        val path = "/sdemo/r/s_computer_45040/1793701433/"
        val html = """<div class="box content"><h2><a href="/sdemo/">menu</a><a href="$path">Test</a></h2>
            <div class="post"><div class="r-head"><a href="/sdemo/">menu</a><a href="${path}2">2</a>
            名無し 2026/12/22(火) 10:00:00 ID:PN85g/Cg00</div>本文</div></div>"""
        assertEquals(1, EdgeAdapter.parse(html, q).posts.size)
        val unsupported = EdgeAdapter.parse(html.replace("ID:PN85g/Cg00", "ID:Wrong"), q)
        assertTrue(unsupported.posts.isEmpty())
        assertNull(unsupported.edgeRetryNotice)
        assertTrue(unsupported.diagnostic.isNotEmpty())
    }
}
