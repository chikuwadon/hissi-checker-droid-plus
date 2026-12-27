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
}
