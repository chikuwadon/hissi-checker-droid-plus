package com.chikuwadon.hissidroidplus

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class CheckerQueryTest {
    @Test fun rejectsMixedIndexAndDatedCheckerArguments() {
        val root = "https://www.kyodemo.net/sdemo/b/e_e_liveedge/?"
        for (query in listOf("bs=hi&k=abc&hi=def", "bs=hi&k=abc&date=20261208",
            "bs=hi&k=abc&key=1796177503", "bs=other&hi=abc&key=1796177503&date=20261208")) {
            assertThrows(IllegalArgumentException::class.java) { CheckerQuery.parseUrl(root + query) }
        }
    }

    @Test fun acceptsDirectKyodemoIdIndex() {
        val url = "https://www.kyodemo.net/sdemo/b/e_e_liveedge/?bs=hi&k=77QJZsh.P"
        val q = CheckerQuery.fromExternalPayload(url,null,null,null,null)
        assertEquals("77QJZsh.P", q.id)
        assertEquals("", q.date)
        assertEquals("", q.key)
        assertEquals(url, q.url)
        assertEquals(CheckerQuery.Site.EDGE, q.site)
    }
    @Test fun directIndexRejectsInvalidIdsAndOtherModes() {
        val root = "https://www.kyodemo.net/sdemo/b/e_e_liveedge/?"
        for (query in listOf("bs=hi&k=", "bs=hi&k=a%20b", "bs=other&k=abc", "bs=hi&k=a&k=b")) {
            assertThrows(IllegalArgumentException::class.java) { CheckerQuery.parseUrl(root + query) }
        }
        assertEquals("Ab+/12", CheckerQuery.parseUrl(root + "bs=hi&k=Ab%2B%2F12").id)
    }

    @Test fun acceptsKyodemoIndexUrlFromChMate(){
        val url = "https://www.kyodemo.net/sdemo/b/e_e_liveedge/?bs=hi&k=id%3ATxxLmfrCk"
        val q = CheckerQuery.parseUrl(url)
        assertEquals(CheckerQuery.Site.EDGE,q.site)
        assertEquals("liveedge",q.board)
        assertEquals("TxxLmfrCk",q.id)
        assertEquals("",q.key)
        assertEquals("",q.date)
        assertEquals(url,q.url)
        assertEquals(q.url,CheckerQuery.fromExternalPayload(url,null,null,null,null).url)
    }
    @Test fun uppercaseIdCheckerLinkRemainsParseable(){
        val url = "https://www.kyodemo.net/sdemo/b/e_e_liveedge/?bs=hi&k=ID%3AOCZQHNs6O"
        val q = CheckerQuery.fromExternalPayload(url,null,null,null,null)
        assertEquals(CheckerQuery.Site.EDGE,q.site)
        assertEquals("liveedge",q.board)
        assertEquals("OCZQHNs6O",q.id)
        assertEquals("",q.date)
        assertEquals("",q.key)
        assertTrue(q.url.contains("id%3AOCZQHNs6O"))
    }
    @Test fun indexUrlSupportsEncodedIdCharacters(){
        val q = CheckerQuery.parseUrl(
            "https://kyodemo.net/sdemo/b/e_e_liveedge/?bs=hi&k=id%3AAb%2B%2F12")
        assertEquals("Ab+/12",q.id)
        assertTrue(q.url.contains("id%3AAb%2B%2F12"))
    }
    @Test fun indexUrlRejectsUnknownSearchMode() {
        assertThrows(IllegalArgumentException::class.java) {
            CheckerQuery.parseUrl("https://www.kyodemo.net/sdemo/b/e_e_liveedge/?bs=other&k=id%3ATxxLmfrCk")
        }
    }
    @Test fun indexUrlRejectsFakeHost() {
        assertThrows(IllegalArgumentException::class.java) {
            CheckerQuery.parseUrl("https://www.kyodemo.net.evil.example/sdemo/b/e_e_liveedge/?bs=hi&k=id%3ATxxLmfrCk")
        }
    }
    @Test fun rejectNonIdKyodemoSearch() {
        assertThrows(IllegalArgumentException::class.java) {
            CheckerQuery.parseUrl("https://www.kyodemo.net/sdemo/b/e_e_liveedge/?bs=&kt=k_&fr=&to=&k=keyword")
        }
    }
    @Test fun rejectKyodemoThreadLink() {
        assertThrows(IllegalArgumentException::class.java) {
            CheckerQuery.parseUrl("https://www.kyodemo.net/sdemo/r/e_e_liveedge/1792777155/")
        }
    }
    @Test fun parsesEdgeSample() {
        val q = CheckerQuery.parseUrl("https://www.kyodemo.net/sdemo/b/e_e_liveedge/?hi=Ar7vkh7JR&key=1792649855&date=20261022")
        assertEquals(CheckerQuery.Site.EDGE,q.site)
        assertEquals("Ar7vkh7JR",q.id)
        assertEquals("20261022",q.date)
    }
    @Test fun acceptsOptionalIdPrefix(){
        assertEquals("AbC123",CheckerQuery.hissi("news4vip","20261022"," ID: AbC123 ").id)
        assertEquals("AbC123",CheckerQuery.hissi("news4vip","20261022","ID：AbC123").id)
        assertEquals("AbC123",CheckerQuery.hissi("news4vip","20261022","AbC123").id)
    }
    @Test fun parsesHissiSiteUrl() {
        val q = CheckerQuery.parseUrl("http://hissi.org/read.php/news4vip/20261022/example.html")
        assertEquals(CheckerQuery.Site.HISSI,q.site)
    }
    @Test fun parsesSharedPost() {
        val q = CheckerQuery.fromSharedText("read.cgi/news4vip/1792649855/32\n2026/10/22(木) 15:00 ID:AbC123")
        assertEquals("AbC123",q.id)
        assertEquals("news4vip",q.board)
    }
    @Test fun parsesEdgePostSharedByChMateOrHaiagaru(){
        val shared = "https://bbs.eddibb.cc/test/read.cgi/liveedge/1761342000/1\n"+
                "1 (1) エッヂの名無しさん 2026/10/25(日) 06:11:31.090 ID:K/wziC9v9"
        val q = CheckerQuery.fromSharedText(shared)
        assertEquals(CheckerQuery.Site.EDGE,q.site)
        assertEquals("liveedge",q.board)
        assertEquals("20261025",q.date)
        assertEquals("K/wziC9v9",q.id)
        assertEquals("",q.url)
    }
    @Test fun routesLegacyChMateExtrasFromKnownEdgeBoard(){
        val q = CheckerQuery.edgeSearch("liveedge","20261025","ID: K/wziC9v9")
        assertEquals(CheckerQuery.Site.EDGE,q.site)
        assertEquals("K/wziC9v9",q.id)
        assertEquals("",q.url)
        assertTrue(CheckerQuery.isKnownEdgeBoard("liveedge"))
        assertFalse(CheckerQuery.isKnownEdgeBoard("news4vip"))
    }
    @Test fun domainlessEdgePostIsNotConvertedInto5chSearch(){
        val q = CheckerQuery.fromSharedText(
                "read.cgi/liveedge/1761342000/2\n2026/10/25(日) 06:12 ID:M9NT8Y9PE")
        assertEquals(CheckerQuery.Site.EDGE,q.site)
        assertEquals("M9NT8Y9PE",q.id)
    }
    @Test fun preservesOrdinary5chPostShare(){
        val q = CheckerQuery.fromSharedText(
                "https://example.5ch.net/test/read.cgi/news4vip/1761342000/1\n"+
                "2026/10/25(日) 06:11 ID:Example42")
        assertEquals(CheckerQuery.Site.HISSI,q.site)
        assertEquals("news4vip",q.board)
    }
    @Test fun usesRealSourceDomainRatherThanBoardName(){
        val edge = CheckerQuery.fromExternalPayload(
                "https://bbs.eddibb.cc/test/read.cgi/anotherboard/1761342000/5",
                null,"anotherboard","20261025","Example123")
        assertEquals(CheckerQuery.Site.EDGE,edge.site)
        assertEquals("anotherboard",edge.board)
        assertEquals("",edge.url)

        // Even a board called "liveedge" cannot override an actual 5ch URL.
        val five = CheckerQuery.fromExternalPayload(
                "https://example.5ch.net/test/read.cgi/liveedge/1761342000/5",
                null,"liveedge","20261025","Example123")
        assertEquals(CheckerQuery.Site.HISSI,five.site)
        assertEquals("liveedge",five.board)
    }
    @Test fun edgeDomainOverridesLegacyBoardHeuristicsInSharedText(){
        val post = "https://bbs.eddibb.cc/test/read.cgi/anotherboard/1761342000/1\n"+
                "2026/10/25(日) 06:11:31.090 ID:Example123"
        val q = CheckerQuery.fromExternalPayload(null,post,null,null,null)
        assertEquals(CheckerQuery.Site.EDGE,q.site)
        assertEquals("anotherboard",q.board)
        assertEquals("Example123",q.id)
    }
    @Test fun sourceDomainMustMatchExactly(){
        assertNull(CheckerQuery.sourceFromThreadUrl(
                "https://bbs.eddibb.cc.evil.example/test/read.cgi/liveedge/1761342000/1"))
        assertNull(CheckerQuery.sourceFromThreadUrl(
                "https://bbs.eddibb.cc:8443/test/read.cgi/liveedge/1761342000/1"))
        assertNull(CheckerQuery.sourceFromThreadUrl(
                "javascript:https://bbs.eddibb.cc/test/read.cgi/liveedge/1761342000/1"))
        assertEquals(CheckerQuery.Site.EDGE,CheckerQuery.sourceFromThreadUrl(
                "https://bbs.eddibb.cc/test/read.cgi/liveedge/1761342000/1"))
    }
    @Test fun known5chSourceOverridesLegacyBoardHeuristicInText(){
        val post = "https://example.5ch.net/test/read.cgi/liveedge/1761342000/1\n"+
                "2026/10/25(日) 06:11:31.090 ID:Example123"
        val q = CheckerQuery.fromSharedText(post)
        assertEquals(CheckerQuery.Site.HISSI,q.site)
    }
    @Test fun rejectsFakeDomain() {
        assertThrows(IllegalArgumentException::class.java) {
            CheckerQuery.parseUrl("https://kyodemo.net.invalid/sdemo/b/e_e_liveedge/?hi=x&key=1792649855&date=20261022")
        }
    }
    @Test fun rejectsInvalidDate() {
        assertThrows(IllegalArgumentException::class.java) {
            CheckerQuery.hissi("news4vip","20260230","xxx")
        }
    }
    @Test fun fivechIoSourceOverridesLegacyEdgeBoardHeuristic() {
        val url = "https://egg.5ch.io/test/read.cgi/liveedge/1761342000/5"
        assertEquals(CheckerQuery.Site.HISSI, CheckerQuery.sourceFromThreadUrl(url))
        assertEquals(CheckerQuery.Site.HISSI, CheckerQuery.fromExternalPayload(url, null, "liveedge", "20261025", "AbC").site)
        assertEquals(CheckerQuery.Site.HISSI, CheckerQuery.fromSharedText(url + "\n2026/10/25(日) ID:AbC").site)
        assertNull(CheckerQuery.sourceFromThreadUrl("https://egg.5ch.io.evil.example/test/read.cgi/liveedge/1761342000/5"))
    }

    @Test fun rejectsOversizedExternalDataAndControlCharactersInIds() {
        assertThrows(IllegalArgumentException::class.java) { CheckerQuery.fromSharedText("x".repeat(262145)) }
        assertThrows(IllegalArgumentException::class.java) { CheckerQuery.parseUrl("https://hissi.org/read.php/android/" + "x".repeat(8192) + ".html") }
        assertThrows(IllegalArgumentException::class.java) { CheckerQuery.hissi("android", "20261025", "\nAbC") }
        assertThrows(IllegalArgumentException::class.java) { CheckerQuery.edgeSearch("liveedge", "20261025", "AbC\r") }
        assertThrows(IllegalArgumentException::class.java) { CheckerQuery.parseUrl("https://hissi.org/read.php/" + "a".repeat(61) + "/x.html") }
        assertEquals("Ab+/12", CheckerQuery.hissi("android", "20261025", " ID: Ab+/12 ").id)
    }

    @Test fun rejectsAmbiguousCheckerArgumentsButAcceptsUnrelatedParameters() {
        val root = "https://www.kyodemo.net/sdemo/b/e_e_liveedge/"
        for (query in listOf("bs=hi&k=id%3AA&k=id%3AB", "bs=hi&k=id%3AA&%6b=id%3AB",
            "hi=abc&key=1792649855&date=20261022&date=20261023", "bs=hi&k=id%3AA&bs=other")) {
            assertThrows(IllegalArgumentException::class.java) { CheckerQuery.parseUrl(root + "?" + query) }
        }
        assertEquals("A", CheckerQuery.parseUrl(root + "?bs=hi&k=id%3AA&unused=1").id)
    }

}
