package com.chikuwadon.hissidroidplus

import java.io.IOException

/** Shared bounded candidate selection for manual and external ID searches. */
internal object EdgeCandidateSelection {
    fun select(matches: List<EdgeSearchResults.Item>, date: String, id: String,
               load: (CheckerQuery) -> CheckerResult = { EdgeAdapter().loadForVerification(it) }): CheckerQuery? {
        var unverified: CheckerQuery? = null
        for (item in matches.take(6)) {
            HttpResponseReader.checkInterrupted()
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
            // Do not keep probing the site after an explicit retry notice.
            // ResultActivity will present the established error flow.
            if (page.edgeRetryNotice != null && page.posts.isEmpty()) return candidate
            if (page.posts.isEmpty()) {
                if (unverified == null) unverified = candidate
            } else if (page.posts.any { EdgeSearchValidation.matches(it, date, id) }) {
                return candidate
            }
        }
        return unverified
    }
}
