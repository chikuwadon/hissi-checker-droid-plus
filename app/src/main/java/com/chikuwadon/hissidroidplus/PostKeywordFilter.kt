package com.chikuwadon.hissidroidplus

/** Local literal search. Offsets refer to the original UTF-16 text for Android spans. */
internal object PostKeywordFilter {
    data class Match(val start: Int, val endExclusive: Int)
    data class Hit(val sourceIndex: Int, val title: List<Match>, val author: List<Match>,
                   val meta: List<Match>, val body: List<Match>) {
        val count: Int get() = title.size + author.size + meta.size + body.size
    }

    fun ranges(text: String, keyword: String): List<Match> {
        if (keyword.isBlank()) return emptyList()
        val matches = ArrayList<Match>()
        var from = 0
        while (from <= text.length - keyword.length) {
            HttpResponseReader.checkInterrupted()
            val start = text.indexOf(keyword, from, ignoreCase = false)
            if (start < 0) break
            from = start + keyword.length
            matches.add(Match(start, from))
        }
        return matches
    }

    /** Caller supplies a stable snapshot and discards stale generations. */
    fun search(posts: List<CheckerResult.Post>, keyword: String): List<Hit> {
        if (keyword.isBlank()) return emptyList()
        val hits = ArrayList<Hit>()
        for ((index, post) in posts.withIndex()) {
            HttpResponseReader.checkInterrupted()
            val hit = Hit(index, ranges(post.title, keyword), ranges(post.author, keyword),
                ranges(post.meta, keyword), ranges(post.body, keyword))
            if (hit.count > 0) hits.add(hit)
        }
        return hits
    }
}
