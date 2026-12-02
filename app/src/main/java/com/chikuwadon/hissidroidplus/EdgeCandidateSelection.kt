package com.chikuwadon.hissidroidplus

import java.io.IOException

/** Shared bounded candidate selection for manual and external ID searches. */
internal object EdgeCandidateSelection {
    fun select(matches: List<EdgeSearchResults.Item>, date: String, id: String,
               load: (CheckerQuery) -> CheckerResult = { EdgeAdapter().loadForVerification(it) }): CheckerQuery? =
        selectWithResult(matches, date, id, load = load)?.query

    fun selectWithResult(matches: List<EdgeSearchResults.Item>, date: String, id: String,
                         revision: Int = KyodemoCookieControl.revision(),
                         load: (CheckerQuery) -> CheckerResult = { EdgeAdapter().loadForVerification(it) }): ResultRepository.ResolvedEdge? {
        var unverified: CheckerQuery? = null
        for (item in matches.take(6)) {
            HttpResponseReader.checkInterrupted()
            KyodemoCookieControl.requireCurrent(revision)
            val candidate = try {
                CheckerQuery.parseUrl(item.checkerUrl)
            } catch (_: IllegalArgumentException) {
                continue
            }
            val page = try {
                load(candidate)
            } catch (error: IOException) {
                if (error is KyodemoSessionChangedException) throw error
                HttpResponseReader.checkInterrupted()
                if (unverified == null) unverified = candidate
                continue
            }
            HttpResponseReader.checkInterrupted()
            KyodemoCookieControl.requireCurrent(revision)
            // Do not keep probing the site after an explicit retry notice.
            // ResultActivity will present the established error flow.
            if (page.edgeRetryNotice != null && page.posts.isEmpty())
                return ResultRepository.ResolvedEdge(candidate, page, revision)
            if (page.posts.isEmpty()) {
                if (unverified == null) unverified = candidate
            } else if (page.posts.any { EdgeSearchValidation.matches(it, date, id) }) {
                return ResultRepository.ResolvedEdge(candidate, page, revision)
            }
        }
        KyodemoCookieControl.requireCurrent(revision)
        return unverified?.let { ResultRepository.ResolvedEdge(it, null, revision) }
    }
}
