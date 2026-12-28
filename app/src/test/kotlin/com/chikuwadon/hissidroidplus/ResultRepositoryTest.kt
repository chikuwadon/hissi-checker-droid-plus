package com.chikuwadon.hissidroidplus

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*

class ResultRepositoryTest {
    private val HISSI = CheckerQuery.hissi("news4vip", "20261126", "example")
    private val INBOUND = CheckerQuery.edgeSearch("liveedge", "20261126", "example")
    private val EDGE = CheckerQuery.parseUrl(
        "https://www.kyodemo.net/sdemo/b/e_e_liveedge/?hi=example&key=1792726415&date=20261126")
    private fun post(day: String, id: String, link: String): CheckerResult.Post {
        return CheckerResult.Post("title", "author", "1 2026/11/" + day + " 12:00:00 ID:" + id, "text", link)
    }
    private fun result(vararg posts: CheckerResult.Post): CheckerResult {
        val r =  CheckerResult()
        r.posts.addAll(posts)
        return r
    }
    private inner class Fake : ResultRepository.Transport {
        var resolved: CheckerQuery? = EDGE
        var resolvedData: CheckerResult? = null
        var loaded: CheckerQuery? = null
        var data = result()
        var resolutionError: RuntimeException? = null
        var loadError: Exception? = null
        var pageUrl: String? = null
        var pageNumber = 0
        override fun resolveEdge(query: CheckerQuery): CheckerQuery? {
            resolutionError?.let { throw it }
            return resolved
        }
        override fun resolveEdgeWithResult(query: CheckerQuery): ResultRepository.ResolvedEdge? =
            resolveEdge(query)?.let { ResultRepository.ResolvedEdge(it, resolvedData, KyodemoCookieControl.revision()) }
        override fun load(query: CheckerQuery): CheckerResult {
            loaded = query
            loadError?.let { throw it }
            return data
        }
        override fun nextPage(url: String, page: Int): CheckerResult {
            pageUrl = url
            pageNumber = page
            return data
        }
        override fun diagnostic(): String { return "network detail" }
    }
    @Test fun hissiDoesNotApplyEdgeDateFilter() {
        val f =  Fake()
        f.data = result(post("25", "other", "link"))
        val ready = ResultRepository(f).load(HISSI, true) as ResultRepository.Load.Ready
        assertSame(HISSI, f.loaded)
        assertSame(f.data, ready.result)
    }
    @Test fun inboundEdgeResolvesAndFiltersDateAndId() {
        val f =  Fake()
        val correct =  post("26", "example", "link1")
        f.data = result(correct, post("25", "example", "link2"), post("26", "other", "link3"))
        val ready = ResultRepository(f).load(INBOUND, false) as ResultRepository.Load.Ready
        assertSame(EDGE, f.loaded)
        assertSame(EDGE, ready.query)
        assertEquals(1, ready.result.posts.size)
        assertSame(correct, ready.result.posts.get(0))
    }
    @Test fun wrongDayDoesNotFallBackToUnfilteredPosts() {
        val f =  Fake()
        f.data = result(post("25", "example", "link"))
        assertTrue(ResultRepository(f).load(EDGE, true) is ResultRepository.Load.WrongDay)
        assertTrue(ResultRepository(f).load(EDGE, false) is ResultRepository.Load.Ready)
    }
    @Test fun datedFiveChKyodemoFiltersDateAndIdOnlyWhenRequested() {
        val query = KyodemoId.search("5_news4vip", "example", "20261126")
        val f = Fake()
        val correct = post("26", "example", "link1")
        f.data = result(correct, post("25", "example", "link2"), post("26", "other", "link3"))
        val verified = ResultRepository(f).load(query, true) as ResultRepository.Load.Ready
        assertEquals(listOf(correct), verified.result.posts)
        val direct = ResultRepository(f).load(query, false) as ResultRepository.Load.Ready
        assertSame(f.data, direct.result)
        f.data = result(post("25", "example", "link2"))
        assertTrue(ResultRepository(f).load(query, true) is ResultRepository.Load.WrongDay)
    }
    @Test fun undatedFiveChKyodemoDoesNotApplyDateFilter() {
        val query = KyodemoId.search("5_news4vip", "example", null)
        val f = Fake()
        f.data = result(post("25", "example", "link1"))
        val ready = ResultRepository(f).load(query, true) as ResultRepository.Load.Ready
        assertSame(f.data, ready.result)
    }
    @Test fun unresolvedEdgeDoesNotFetchOrFallback() {
        val f =  Fake()
        f.resolved = null
        assertTrue(ResultRepository(f).load(INBOUND, true) is ResultRepository.Load.NotFound)
        assertNull(f.loaded)
        f.resolutionError = IllegalStateException("resolve failure")
        val failure = ResultRepository(f).load(INBOUND, true) as ResultRepository.Load.Failed
        assertTrue(failure.resolvingEdge)
        assertEquals("resolve failure", failure.message)
    }
    @Test fun emptyEdgeAndNetworkFailureUseValidatedFallback() {
        val f =  Fake()
        f.data.diagnostic = "empty parser"
        val empty = ResultRepository(f).load(EDGE, false) as ResultRepository.Load.WebFallback
        assertSame(EDGE, empty.query)
        assertEquals("empty parser", empty.diagnostic)
        f.loadError = IllegalStateException("network failure")
        val fallback = ResultRepository(f).load(INBOUND, true) as ResultRepository.Load.WebFallback
        assertSame(EDGE, fallback.query)
        assertTrue(fallback.reason.contains("network detail"))
        val failed = ResultRepository(f).load(HISSI, false) as ResultRepository.Load.Failed
        assertFalse(failed.resolvingEdge)
    }
    @Test fun paginationKeepsOrderAndAvoidsConcatenationCollisions() {
        val first =  CheckerResult.Post("", "", "bc", "", "a")
        val collision =  CheckerResult.Post("", "", "c", "", "ab")
        val current =  result(first)
        val f =  Fake()
        f.data = result(first, collision, collision)
        val repository =  ResultRepository(f)
        assertTrue(ResultRepository.appendPage(current, repository.nextPage("source", 2)))
        assertEquals("source", f.pageUrl)
        assertEquals(2, f.pageNumber)
        assertEquals(java.util.Arrays.asList(first, collision), current.posts)
        assertFalse(ResultRepository.appendPage(current, f.data))
        assertFalse(ResultRepository.appendPage(current, result()))
    }
    @Test fun kyodemoRetryPageStopsWithoutWebViewFallback() {
        val f = Fake()
        f.data = EdgeAdapter.parse("<article><a href='/sdemo/r/e_e_liveedge/1792726415/'>最近のスレ</a>" +
            "<blockquote>ID検索エラー<br>しばらくしてからアクセスし直してください</blockquote></article>", EDGE)
        for (verify in listOf(false, true)) {
            val failure = ResultRepository(f).load(EDGE, verify) as ResultRepository.Load.SearchError
            assertSame(EDGE, failure.query)
            assertTrue(failure.message.contains("ID検索エラー"))
        }
    }

    @Test fun resolvedInboundRetryNoticeKeepsCheckerUrlAndDoesNotFallBack() {
        val f = Fake()
        f.data = EdgeAdapter.parse("<p>ID検索エラー</p><p>しばらくしてからアクセスし直してください</p>", EDGE)
        val failure = ResultRepository(f).load(INBOUND, true) as ResultRepository.Load.SearchError
        assertSame(EDGE, failure.query)
        assertSame(EDGE, f.loaded)
        assertTrue(failure.message.contains("ID検索エラー"))
    }

    @Test fun fiveChNoMatchingIdIsDistinctFromUnknownMarkupAndRetry() {
        val query = KyodemoId.search("5_news4vip", "example", "20261126")
        assertTrue(EdgeAdapter.parse("<p>IDが見つかりませんでした</p>", query).noMatchingId)
        assertFalse(EdgeAdapter.parse("<p>取得中…</p>", query).noMatchingId)
        assertFalse(EdgeAdapter.parse("<title>ビュアデモ</title>", query).noMatchingId)
        assertFalse(EdgeAdapter.parse("<p>ID検索エラー</p><p>しばらくしてからアクセスし直してください</p>", query).noMatchingId)
    }

    @Test fun ordinaryEmptyOrDiagnosticTextAloneStillUsesWebFallback() {
        val f = Fake()
        f.data.diagnostic = "KyodemoのID検索エラー: しばらくしてからアクセスし直してください"
        assertTrue(ResultRepository(f).load(EDGE, false) is ResultRepository.Load.WebFallback)
        f.data = EdgeAdapter.parse("<p>取得中…</p>", EDGE)
        assertTrue(ResultRepository(f).load(EDGE, false) is ResultRepository.Load.WebFallback)
    }

    @Test fun interruptedEdgeWorkerDoesNotReturnWebFallback() {
        val f = Fake()
        f.loadError = IllegalStateException("cancelled")
        Thread.currentThread().interrupt()
        try {
            val failure = ResultRepository(f).load(EDGE, false) as ResultRepository.Load.Failed
            assertEquals("通信を中断しました", failure.message)
            assertTrue(Thread.currentThread().isInterrupted)
        } finally {
            Thread.interrupted()
        }
    }

    @Test fun changedSessionIsNotRetriedThroughWebView() {
        val f = Fake()
        f.loadError = KyodemoSessionChangedException()
        val failure = ResultRepository(f).load(EDGE, false) as ResultRepository.Load.Failed
        assertTrue(failure.message.orEmpty().contains("連携状態"))
    }

    @Test fun verifiedInboundReusesFetchedModelWithoutSecondRequest() {
        val f = Fake()
        f.resolvedData = result(post("26", "example", "link1"), post("25", "example", "link2"))
        val ready = ResultRepository(f).load(INBOUND, false) as ResultRepository.Load.Ready
        assertNull(f.loaded)
        assertEquals(1, ready.result.posts.size)
    }
    @Test fun prefetchedManualResultStillVerifiesDateAndIdAndRejectsStaleSession() {
        val f = Fake()
        val model = result(post("26", "example", "link1"), post("26", "other", "link2"))
        val current = KyodemoCookieControl.revision()
        val transfer = ResultRepository.ResolvedEdge(EDGE, model, current)
        val ready = ResultRepository(f).load(EDGE, true, transfer) as ResultRepository.Load.Ready
        assertNull(f.loaded)
        assertEquals(1, ready.result.posts.size)
        assertTrue(ResultRepository(f).load(EDGE, true, transfer.copy(revision = current - 1)) is ResultRepository.Load.Failed)
        assertNull(f.loaded)
    }
    @Test fun explicitRetryNoticeFromCandidateDoesNotFetchAgain() {
        val f = Fake()
        f.resolvedData = CheckerResult().apply { edgeRetryNotice = "retry" }
        val failed = ResultRepository(f).load(INBOUND, true) as ResultRepository.Load.SearchError
        assertEquals("retry", failed.message)
        assertNull(f.loaded)
    }

    @Test fun staleScheduledEdgeRequestDoesNotStartNativeTransport() {
        val f = Fake()
        val revision = KyodemoCookieControl.revision() - 1
        for (query in listOf(EDGE, INBOUND)) {
            val failed = ResultRepository(f).load(query, false, sessionRevision = revision) as ResultRepository.Load.Failed
            assertTrue(failed.message.orEmpty().contains("連携状態"))
            assertNull(f.loaded)
        }
        assertTrue(ResultRepository(f).load(HISSI, false, sessionRevision = revision) is ResultRepository.Load.Ready)
    }

}
