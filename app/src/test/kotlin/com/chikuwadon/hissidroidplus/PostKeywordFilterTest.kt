package com.chikuwadon.hissidroidplus

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class PostKeywordFilterTest {
    private fun post(body: String) = CheckerResult.Post("thread", "author", "header", body, "")

    @Test fun literalMatchesKeepOriginalOffsetsAndIndexes() {
        val hits = PostKeywordFilter.search(listOf(post("none"), post("😀a.b a.b"), post("axb")), "a.b")
        assertEquals(listOf(1), hits.map { it.sourceIndex })
        assertEquals(listOf(PostKeywordFilter.Match(2, 5), PostKeywordFilter.Match(6, 9)), hits.single().body)
        assertEquals(2, hits.single().count)
    }

    @Test fun blankAndCaseSensitiveQueries() {
        assertTrue(PostKeywordFilter.search(listOf(post("ABC")), " ").isEmpty())
        assertTrue(PostKeywordFilter.search(listOf(post("ABC")), "abc").isEmpty())
        assertEquals(1, PostKeywordFilter.search(listOf(post("ABC")), "ABC").size)
    }

    @Test fun searchesAllDisplayedFields() {
        val p = CheckerResult.Post("x", "x", "x", "x x", "")
        assertEquals(5, PostKeywordFilter.search(listOf(p), "x").single().count)
    }

    @Test fun advancedCriteriaCombinesFieldsAndExclusions() {
        val posts = listOf(
            CheckerResult.Post("alpha", "name", "2026/12/27 12:10:00", "BETA https://example.org >>1", ""),
            CheckerResult.Post("alpha", "name", "2026/12/27 12:45:00", "beta forbidden", ""),
            CheckerResult.Post("alpha", "name", "2026/12/27 13:10:00", "beta https://example.org", ""))
        val filter = PostKeywordFilter.Criteria(text = "alpha beta", mode = PostKeywordFilter.Mode.ALL,
            ignoreCase = true, exclude = "forbidden", hour = 12, linksOnly = true, anchorsOnly = true)
        assertEquals(listOf(0), PostKeywordFilter.search(posts, filter).map { it.sourceIndex })
        assertTrue(PostKeywordFilter.search(posts, filter.copy(field = PostKeywordFilter.Field.BODY)).isEmpty())
        assertEquals(listOf(0), PostKeywordFilter.search(posts,
            PostKeywordFilter.Criteria(quarter = 48)).map { it.sourceIndex })
        assertEquals(listOf(0, 1, 2), PostKeywordFilter.search(posts,
            PostKeywordFilter.Criteria(text = "missing alpha", mode = PostKeywordFilter.Mode.ANY)).map { it.sourceIndex })
    }

    @Test fun nonTextFilterRetainsNoHighlightRangesAndMergesOverlaps() {
        val hits = PostKeywordFilter.search(listOf(post("https://example.org"), post("other")),
            PostKeywordFilter.Criteria(linksOnly = true))
        assertEquals(1, hits.size)
        assertEquals(0, hits.single().count)
        assertEquals(listOf(PostKeywordFilter.Match(2, 5)),
            PostKeywordFilter.highlight("😀ABC", PostKeywordFilter.Criteria(
                text = "ab bc", mode = PostKeywordFilter.Mode.ANY, ignoreCase = true)))
    }
    @Test fun hitNavigationWrapsEvenWhenTheListCannotScrollFurther() {
        assertNull(PostKeywordFilter.nextHitIndex(0, 1, 0))
        assertEquals(1, PostKeywordFilter.nextHitIndex(0, 1, 3))
        assertEquals(2, PostKeywordFilter.nextHitIndex(1, 1, 3))
        assertEquals(0, PostKeywordFilter.nextHitIndex(2, 1, 3))
        assertEquals(2, PostKeywordFilter.nextHitIndex(0, -1, 3))
        assertEquals(0, PostKeywordFilter.nextHitIndex(0, 1, 1))
    }
}


