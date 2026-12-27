package com.chikuwadon.hissidroidplus

import java.util.regex.Pattern

/**
 * Verify date and ID in real post headers, not the query or site page title.
 * Existing externally opened checker links retain their previous behavior.
 */
object EdgeSearchValidation {
    private val DATE = Pattern.compile("(?<!\\d)(20\\d{2})[/-](\\d{1,2})[/-](\\d{1,2})(?!\\d)")
    private val ID = Pattern.compile(
        "(?i)(?:^|[^A-Za-z0-9+./_-])ID\\s*[:：]\\s*([A-Za-z0-9+./_-]{1,64})(?=$|[^A-Za-z0-9+./_-])"
    )

    @JvmStatic
    fun matches(post: CheckerResult.Post?, date: String?, id: String?): Boolean {
        if (post == null || date == null || id == null || date.length != 8) return false
        val expected = date.toIntOrNull() ?: return false
        val meta = post.meta ?: return false
        val matchedId = ID.matcher(meta)
        var verifiedId = false
        while (matchedId.find()) {
            if (id == matchedId.group(1)) {
                verifiedId = true
                break
            }
        }
        if (!verifiedId) return false
        val days = DATE.matcher(meta)
        while (days.find()) {
            val actual = days.group(1).toInt() * 10000 +
                days.group(2).toInt() * 100 + days.group(3).toInt()
            if (expected == actual) return true
        }
        return false
    }

    /** A successful DOM result must still belong to the requested checker page. */
    internal fun sameCheckerPage(request: CheckerQuery, raw: String?): Boolean {
        if (!ExternalUrlPolicy.isCheckerWebOrigin(raw)) return false
        val actual = runCatching { CheckerQuery.parseUrl(raw) }.getOrNull() ?: return false
        return request.site == CheckerQuery.Site.EDGE && actual.site == request.site &&
            actual.board == request.board && actual.id == request.id &&
            actual.key == request.key && actual.date == request.date
    }

    @JvmStatic
    fun matchingPosts(source: CheckerResult, date: String, id: String): CheckerResult {
        CheckerQuery.validateDate(date)
        val verified = CheckerResult()
        verified.rank = source.rank
        verified.sourceUrl = source.sourceUrl
        verified.diagnostic = source.diagnostic
        verified.hourlyCounts = null
        for (post in source.posts) {
            if (!matches(post, date, id)) continue
            verified.posts.add(post)
            val link = post.link
            if (!link.isNullOrEmpty()) {
                verified.threads.putIfAbsent(
                    PostIndex.openableThreadUrl(link),
                    if (post.title.isEmpty()) "スレッド" else post.title
                )
            }
        }
        // Site aggregates are valid only when no acquired post was rejected.
        if (verified.posts.size == source.posts.size) {
            verified.reportedPostCount = source.reportedPostCount
            verified.reportedThreadCount = source.reportedThreadCount
            verified.referencedCount = source.referencedCount
            verified.hourlyCounts = source.hourlyCounts?.clone()
            verified.sourceThreadSummary = source.sourceThreadSummary
        } else {
            verified.reportedPostCount = -1
            verified.reportedThreadCount = -1
            verified.referencedCount = -1
        }
        PostIndex.collectNames(verified)
        return verified
    }
}
