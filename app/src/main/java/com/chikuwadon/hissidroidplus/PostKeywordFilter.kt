package com.chikuwadon.hissidroidplus

/** Local literal search; offsets always refer to original UTF-16 text. */
internal object PostKeywordFilter {
    enum class Mode { EXACT, ALL, ANY }
    enum class Field { ALL, BODY, TITLE, AUTHOR }
    data class Criteria(
        val text: String = "",
        val mode: Mode = Mode.EXACT,
        val ignoreCase: Boolean = false,
        val exclude: String = "",
        val field: Field = Field.ALL,
        val hour: Int? = null,
        val quarter: Int? = null,
        val thread: String? = null,
        val linksOnly: Boolean = false,
        val anchorsOnly: Boolean = false,
        val analysisWord: String? = null,
        val analysisUrls: Set<String> = emptySet(),
        val priorWords: Set<String> = emptySet()
    ) {
        val active: Boolean get() = text.isNotBlank() || exclude.isNotBlank() ||
            hour != null || quarter != null || thread != null || linksOnly || anchorsOnly || analysisWord != null ||
            analysisUrls.isNotEmpty() || priorWords.isNotEmpty()
        fun atHour(value: Int) = copy(hour = value)
        fun withUrl(url: String) = copy(linksOnly = true, analysisUrls = analysisUrls + url)
        fun withWord(word: String) = copy(analysisWord = word,
            priorWords = if (analysisWord == null) priorWords else priorWords + analysisWord)
        fun terms(): List<String> = if (mode == Mode.EXACT)
            listOf(text).filter { it.isNotBlank() } else split(text)
        fun excluded(): List<String> = split(exclude)
        private fun split(value: String) = value.trim().split(Regex("[\\s　]+")).filter { it.isNotBlank() }.distinct()
    }

    data class Match(val start: Int, val endExclusive: Int)
    data class Hit(val sourceIndex: Int, val title: List<Match>, val author: List<Match>,
                   val meta: List<Match>, val body: List<Match>) {
        val count: Int get() = title.size + author.size + meta.size + body.size
    }

    /** The logical cursor must not depend on ListView's first visible row. */
    fun nextHitIndex(current: Int, delta: Int, size: Int): Int? =
        if (size <= 0) null else Math.floorMod(current.toLong() + delta, size.toLong()).toInt()

    fun ranges(text: String, keyword: String, ignoreCase: Boolean = false): List<Match> {
        if (keyword.isBlank()) return emptyList()
        val matches = ArrayList<Match>()
        var from = 0
        while (from <= text.length - keyword.length) {
            HttpResponseReader.checkInterrupted()
            val start = text.indexOf(keyword, from, ignoreCase)
            if (start < 0) break
            from = start + keyword.length
            matches.add(Match(start, from))
        }
        return matches
    }

    fun highlight(text: String, criteria: Criteria): List<Match> =
        merge(criteria.terms().flatMap { ranges(text, it, criteria.ignoreCase) })

    private fun urlMatches(body: String, required: Set<String>): List<Match>? {
        if (required.isEmpty()) return emptyList()
        val remaining = required.toMutableSet()
        val matches = ArrayList<Match>()
        for (match in PostAnalysis.urlsIn(body)) {
            HttpResponseReader.checkInterrupted()
            if (match.value in required) {
                remaining.remove(match.value)
                matches.add(Match(match.range.first, match.range.last + 1))
            }
        }
        return matches.takeIf { remaining.isEmpty() }
    }

    private fun merge(matches: List<Match>): List<Match> {
        val merged = ArrayList<Match>()
        for (match in matches.sortedBy { it.start }) {
            val last = merged.lastOrNull()
            if (last != null && match.start < last.endExclusive) {
                merged[merged.lastIndex] = Match(last.start, maxOf(last.endExclusive, match.endExclusive))
            } else merged.add(match)
        }
        return merged
    }

    fun search(posts: List<CheckerResult.Post>, keyword: String): List<Hit> =
        search(posts, Criteria(text = keyword))

    /** Caller supplies a stable snapshot and discards stale generations. */
    fun search(posts: List<CheckerResult.Post>, criteria: Criteria): List<Hit> {
        if (!criteria.active) return emptyList()
        val terms = criteria.terms()
        val excluded = criteria.excluded()
        val hits = ArrayList<Hit>()
        val words = criteria.priorWords + listOfNotNull(criteria.analysisWord)
        val wordBoundaries = if (words.isEmpty()) null else android.icu.text.BreakIterator.getWordInstance(java.util.Locale.JAPANESE)
        for ((index, post) in posts.withIndex()) {
            HttpResponseReader.checkInterrupted()
            if (criteria.thread != null && PostIndex.threadKey(post.link) != criteria.thread) continue
            if (criteria.hour != null || criteria.quarter != null) {
                val time = PostAnalysis.parseTime(post.meta) ?: continue
                if (criteria.hour != null && time.hour != criteria.hour) continue
                if (criteria.quarter != null && time.hour * 4 + time.minute / 15 != criteria.quarter) continue
            }
            val urlRanges = urlMatches(post.body, criteria.analysisUrls) ?: continue
            if (criteria.linksOnly && urlRanges.isEmpty() && !PostAnalysis.hasLink(post.body)) continue
            if (criteria.anchorsOnly && !PostAnalysis.hasAnchor(post.body)) continue
            if (wordBoundaries != null) {
                val remaining = words.toMutableSet()
                for (token in PostAnalysis.tokens(post.body, wordBoundaries)) {
                    if (token != null && remaining.remove(token) && remaining.isEmpty()) break
                }
                if (remaining.isNotEmpty()) continue
            }
            val fields = when (criteria.field) {
                Field.ALL -> listOf(post.title, post.author, post.meta, post.body)
                Field.BODY -> listOf(post.body)
                Field.TITLE -> listOf(post.title)
                Field.AUTHOR -> listOf(post.author)
            }
            fun contains(term: String) = fields.any { it.contains(term, criteria.ignoreCase) }
            if (excluded.any(::contains)) continue
            if (terms.isNotEmpty() && (if (criteria.mode == Mode.ANY) !terms.any(::contains) else !terms.all(::contains))) continue
            fun matches(text: String, field: Field) =
                if (criteria.field == Field.ALL || criteria.field == field)
                    merge(terms.flatMap { ranges(text, it, criteria.ignoreCase) }) else emptyList()
            hits.add(Hit(index, matches(post.title, Field.TITLE), matches(post.author, Field.AUTHOR),
                if (criteria.field == Field.ALL) matches(post.meta, Field.ALL) else emptyList(),
                matches(post.body, Field.BODY).let { if (urlRanges.isEmpty()) it else merge(it + urlRanges) }))
        }
        return hits
    }
}
