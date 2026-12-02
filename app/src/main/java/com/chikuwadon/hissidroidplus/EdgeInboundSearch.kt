package com.chikuwadon.hissidroidplus

import java.io.IOException
import java.nio.charset.StandardCharsets

/**
 * Resolve a ChMate Edge board/date/ID to a genuine checker page.
 * Never invent the site's thread key or reroute an Edge ID to hissi.org.
 */
object EdgeInboundSearch {
    @JvmStatic
    @Throws(IOException::class)
    fun resolve(board: String, date: String, id: String): CheckerQuery? =
        resolveWithResult(board, date, id)?.query

    internal fun resolveWithResult(board: String, date: String, id: String): ResultRepository.ResolvedEdge? {
        val revision = KyodemoCookieControl.revision()
        val searchUrl = EdgeSearchLink.searchUrl(board, date, id)
        val html = HttpTransport.get(searchUrl, StandardCharsets.UTF_8)
        val matches = EdgeSearchResults.parse(html, searchUrl, board, date, id)
        return EdgeCandidateSelection.selectWithResult(matches, date, id, revision)
    }
}
