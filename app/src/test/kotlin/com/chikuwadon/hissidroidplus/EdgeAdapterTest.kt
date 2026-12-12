package com.chikuwadon.hissidroidplus

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*

class EdgeAdapterTest {
    @Test fun extractsStructuredRow() {
        val q = CheckerQuery.parseUrl("https://www.kyodemo.net/sdemo/b/e_e_liveedge/?hi=abCD123&key=1707378532&date=20240208")
        val html = "<html><body><table><tr><td class='name'>名無しさん</td>" +
                "<td><a href='https://www.kyodemo.net/sdemo/r/e_e_liveedge/1707378532/3'>レス3</a>" +
                "<blockquote>テスト&amp;文章</blockquote></td></tr></table></body></html>"
        val result = EdgeAdapter.parse(html,q)
        assertEquals(1,result.posts.size)
        assertEquals("テスト&文章",result.posts.get(0).body)
    }
    @Test fun doesNotTreatNavigationAsPost() {
        val q = CheckerQuery.parseUrl("https://www.kyodemo.net/sdemo/b/e_e_liveedge/?hi=abCD123&key=1707378532&date=20240208")
        val result = EdgeAdapter.parse("<a href='https://www.kyodemo.net/sdemo/r/e_e_liveedge/1707378532/'>次へ</a>",q)
        assertEquals(0,result.posts.size)
    }
    @Test fun parsesGeneralResponseClass() {
        val q = CheckerQuery.parseUrl("https://www.kyodemo.net/sdemo/b/e_e_liveedge/?hi=abCD123&key=1707378532&date=20240208")
        val html = "<div class='response'><a href='https://www.kyodemo.net/sdemo/r/e_e_liveedge/1707378532/8'>8</a>" +
                "<span class='username'>名無し</span><div class='res-text'>本文テスト</div></div>"
        val out = EdgeAdapter.parse(html,q)
        assertEquals(1,out.posts.size)
        assertEquals("本文テスト",out.posts.get(0).body)
        assertEquals("名無し",out.names.get(0))
    }
    @Test fun structuralDiagnosticDoesNotLeakMessageBodyOrIds() {
        val html = "<html><body><div class='post'>ID:secret123<blockquote>非公開テキスト</blockquote>" +
                "<a href='https://www.kyodemo.net/sdemo/r/e_e_liveedge/1707378532/8'>8</a>" +
                "</div></body></html>"
        val report = EdgeAdapter.describePage(html)
        assertTrue(report.contains("スレリンク="))
        assertFalse(report.contains("secret123"))
        assertFalse(report.contains("非公開テキスト"))
    }
    @Test fun identifiesDeniedPageWithoutInventingPosts() {
        val q = CheckerQuery.parseUrl("https://www.kyodemo.net/sdemo/b/e_e_liveedge/?hi=abCD123&key=1707378532&date=20240208")
        val html = "<html><title>403 Forbidden</title><body>Access Denied</body></html>"
        assertEquals(0,EdgeAdapter.parse(html,q).posts.size)
        assertTrue(EdgeAdapter.explainEmptyPage(html).contains("アクセス"))
    }
    @Test fun recognizesAlternatePostClasses() {
        val q = CheckerQuery.parseUrl("https://www.kyodemo.net/sdemo/b/e_e_liveedge/?hi=abCD123&key=1707378532&date=20240208")
        val html = "<article class='res-item'><span class='res-name'>エッヂの名無し</span>"+
                "<div class='res-text'>投稿内容</div>"+
                "<a href='/sdemo/r/e_e_liveedge/1707378532/7'>7</a></article>"
        val result = EdgeAdapter.parse(html,q)
        assertEquals(1,result.posts.size)
        assertEquals("投稿内容",result.posts.get(0).body)
        assertEquals("エッヂの名無し",result.posts.get(0).author)
    }
    @Test fun linkedKyodemoErrorPageIsNotAResponse() {
        val q = CheckerQuery.parseUrl("https://www.kyodemo.net/sdemo/b/e_e_liveedge/?hi=abCD123&key=1707378532&date=20240208")
        // Synthetic fixture matching the reported screen, with a recent-thread
        // link in the same broad container as the error notice.
        val html = "<article><h2>マイページ 最近見た板 最近の検索</h2>" +
            "<a href='/sdemo/r/e_e_liveedge/1707378532/'>最近のスレ</a>" +
            "<div class='body'>ID検索エラー<br>しばらくしてからアクセスし直してください</div></article>"
        val r = EdgeAdapter.parse(html, q)
        assertTrue(r.posts.isEmpty())
        assertTrue(r.threads.isEmpty())
        assertTrue(r.names.isEmpty())
        assertTrue(r.diagnostic.contains("ID検索エラー"))
        assertEquals(r.diagnostic, r.edgeRetryNotice)
        assertTrue(EdgeAdapter.explainEmptyPage(html).contains("しばらくしてから"))
    }

    @Test fun realPostMayQuoteRetryNoticeWithoutBeingDiscarded() {
        val q = CheckerQuery.parseUrl("https://www.kyodemo.net/sdemo/b/e_e_liveedge/?hi=abCD123&key=1707378532&date=20240208")
        val html = "<div class='response'><a href='/sdemo/r/e_e_liveedge/1707378532/8'>8</a>" +
            "<span class='username'>名無し</span><div class='res-text'>ID検索エラー<br>しばらくしてからアクセスし直してください</div></div>"
        val r = EdgeAdapter.parse(html, q)
        assertEquals(1, r.posts.size)
        assertEquals("名無し", r.posts.single().author)
        assertFalse(EdgeAdapter.isSavedSearchError(r.posts.single()))
    }

    @Test fun persistedErrorRowIsRecognizedWithoutMatchingRealPostHeader() {
        val notice = "ID検索エラー\nしばらくしてからアクセスし直してください"
        val link = "https://www.kyodemo.net/sdemo/r/e_e_liveedge/1707378532/"
        assertTrue(EdgeAdapter.isSavedSearchError(CheckerResult.Post("マイページ 最近見た板 最近の検索", "", "", notice, link)))
        assertFalse(EdgeAdapter.isSavedSearchError(CheckerResult.Post("スレ", "名無し", "3 2024/02/08 ID:abCD123", notice, link + "3")))
    }

    @Test fun externalLookalikeLinkCannotBecomePost() {
        val q = CheckerQuery.parseUrl("https://www.kyodemo.net/sdemo/b/e_e_liveedge/?hi=abCD123&key=1707378532&date=20240208")
        val html = "<article><a href='https://evil.example/sdemo/r/e_e_liveedge/1707378532/3'>3</a><blockquote>本文</blockquote></article>"
        assertTrue(EdgeAdapter.parse(html, q).posts.isEmpty())
    }

    @Test fun structuredGroupRejectsMismatchedPostLinkAndKeepsValidResponse() {
        val q = CheckerQuery.parseUrl("https://www.kyodemo.net/sdemo/b/e_e_liveedge/?hi=abCD123&key=1707378532&date=20240208")
        val html = "<div class='box content'><h2><a href='/sdemo/r/e_e_liveedge/1707378532/'>スレ</a></h2>" +
            "<div class='post'><div class='r-head'><a href='/sdemo/r/e_e_liveedge/1707378533/1'>1</a> 名無し</div>別スレ</div>" +
            "<div class='post'><div class='r-head'><a href='/sdemo/r/e_e_liveedge/1707378532/2'>2</a> 名無し</div>本文</div></div>"
        val r = EdgeAdapter.parse(html, q)
        assertEquals(1, r.posts.size)
        assertEquals("本文", r.posts.single().body)
    }

}
