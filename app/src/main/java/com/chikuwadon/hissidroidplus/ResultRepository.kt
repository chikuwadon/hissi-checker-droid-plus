package com.chikuwadon.hissidroidplus

/** Native result retrieval and validation, independent of Android UI and lifecycle. */
class ResultRepository @JvmOverloads constructor(private val transport: Transport = NativeTransport) {
    data class ResolvedEdge(val query: CheckerQuery, val result: CheckerResult?, val revision: Int)

    interface Transport {
        fun resolveEdge(query: CheckerQuery): CheckerQuery?
        fun resolveEdgeWithResult(query: CheckerQuery): ResolvedEdge? =
            resolveEdge(query)?.let { ResolvedEdge(it, null, KyodemoCookieControl.revision()) }
        fun load(query: CheckerQuery): CheckerResult
        fun nextPage(url: String, page: Int): CheckerResult
        fun diagnostic(): String
    }

    private object NativeTransport : Transport {
        override fun resolveEdge(query: CheckerQuery) =
            EdgeInboundSearch.resolve(query.board, query.date, query.id)

        override fun resolveEdgeWithResult(query: CheckerQuery) =
            EdgeInboundSearch.resolveWithResult(query.board, query.date, query.id)

        override fun load(query: CheckerQuery) =
            if (query.site == CheckerQuery.Site.EDGE) EdgeAdapter().load(query)
            else HissiAdapter().load(query)

        override fun nextPage(url: String, page: Int) = HissiAdapter().nextPage(url, page)
        override fun diagnostic() = HttpTransport.lastDiagnostic()
    }

    sealed class Load {
        data class Ready(val query: CheckerQuery, val result: CheckerResult) : Load()
        data class WrongDay(val query: CheckerQuery) : Load()
        data class SearchError(val query: CheckerQuery, val message: String) : Load()
        object NotFound : Load()
        data class WebFallback(val query: CheckerQuery, val reason: String, val diagnostic: String?) : Load()
        data class Failed(val message: String?, val resolvingEdge: Boolean) : Load()
    }

    /** Call on a worker; the date-verification choice is captured before scheduling. */
    @JvmOverloads
    fun load(initial: CheckerQuery, verifyDate: Boolean, prefetched: ResolvedEdge? = null,
             sessionRevision: Int = KyodemoCookieControl.revision()): Load {
        val inbound = initial.site == CheckerQuery.Site.EDGE && initial.url.isEmpty()
        var target = initial
        fun checkSession() {
            if (initial.site == CheckerQuery.Site.EDGE) KyodemoCookieControl.requireCurrent(sessionRevision)
        }
        try {
            HttpResponseReader.checkInterrupted()
            checkSession()
            val resolved = if (inbound) transport.resolveEdgeWithResult(initial).also { checkSession() } ?: return Load.NotFound
                else prefetched?.takeIf { verifyDate && initial.site == CheckerQuery.Site.EDGE && it.query.url == initial.url }
            if (resolved != null) {
                target = resolved.query
                KyodemoCookieControl.requireCurrent(resolved.revision)
            }
            HttpResponseReader.checkInterrupted()
            val parsed = resolved?.result ?: transport.load(target)
            checkSession()
            HttpResponseReader.checkInterrupted()
            if (resolved != null) KyodemoCookieControl.requireCurrent(resolved.revision)
            // A confirmed site-side retry notice is not a parser or transport
            // failure: do not create another request or wait for WebView polling.
            if (target.site == CheckerQuery.Site.EDGE && parsed.posts.isEmpty()) {
                parsed.edgeRetryNotice?.let { return Load.SearchError(target, it) }
            }
            val verify = target.site == CheckerQuery.Site.EDGE && (KyodemoId.legacy(target.board) || target.board.startsWith("5_")) && (inbound || verifyDate) && target.date.isNotEmpty()
            val result = if (verify && parsed.posts.isNotEmpty()) {
                EdgeSearchValidation.matchingPosts(parsed, target.date, target.id)
            } else parsed
            checkSession()
            if (verify && parsed.posts.isNotEmpty() && result.posts.isEmpty()) return Load.WrongDay(target)
            if (target.site == CheckerQuery.Site.EDGE && result.posts.isEmpty()) {
                return Load.WebFallback(target, "通常通信では抽出できません: " + result.diagnostic, result.diagnostic)
            }
            return Load.Ready(target, result)
        } catch (error: Exception) {
            if (error is KyodemoSessionChangedException ||
                (initial.site == CheckerQuery.Site.EDGE && sessionRevision != KyodemoCookieControl.revision()))
                return Load.Failed(KyodemoSessionChangedException().message, inbound && target.url.isEmpty())
            if (Thread.currentThread().isInterrupted) return Load.Failed("通信を中断しました", inbound && target.url.isEmpty())
            if (inbound && target.url.isEmpty()) return Load.Failed(error.message, true)
            if (target.site == CheckerQuery.Site.EDGE) {
                return Load.WebFallback(target,
                    (error.message ?: "通信失敗") + " / " + transport.diagnostic(), null)
            }
            return Load.Failed(error.message, false)
        }
    }

    fun nextPage(url: String, page: Int): CheckerResult = transport.nextPage(url, page)

    /** Owner-thread pagination state; recreate whenever the result is replaced. */
    internal class PageAppender(private val current: CheckerResult) {
        private val seen = HashSet<Pair<String, String>>().apply {
            current.posts.forEach { add(it.link to it.meta) }
        }
        val size: Int get() = current.posts.size
        fun postsAfter(start: Int): List<CheckerResult.Post> =
            current.posts.subList(start, current.posts.size).toList()

        fun indexInput(names: List<String>, threads: Map<String, String>): CheckerResult {
            if (current.names !== names) {
                current.names.clear()
                current.names.addAll(names)
            }
            if (current.threads !== threads) {
                current.threads.clear()
                current.threads.putAll(threads)
            }
            return current
        }

        fun append(addition: CheckerResult): Boolean {
            var added = false
            for (post in addition.posts) {
                if (seen.add(post.link to post.meta)) {
                    current.posts.add(post)
                    added = true
                }
            }
            return added
        }
    }

    companion object {
        /** Run on the model owner thread; no partial or duplicate posts are inserted. */
        @JvmStatic
        fun appendPage(current: CheckerResult, addition: CheckerResult): Boolean {
            if (addition.posts.isEmpty()) return false
            val seen = HashSet<Pair<String, String>>()
            current.posts.forEach { seen.add(it.link to it.meta) }
            var added = false
            for (post in addition.posts) {
                if (seen.add(post.link to post.meta)) {
                    current.posts.add(post)
                    added = true
                }
            }
            return added
        }
    }
}
