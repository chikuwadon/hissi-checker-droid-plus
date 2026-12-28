package com.chikuwadon.hissidroidplus

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*

class PageAppenderTest {
    @Test fun matchesReferenceWithDuplicatesAndEmptyPages() {
        fun post(link: String, meta: String) = CheckerResult.Post("T", "A", meta, "B", link)
        fun page(vararg posts: CheckerResult.Post) = CheckerResult().apply { this.posts.addAll(posts) }
        val seed = post("a", "1")
        val reference = page(seed)
        val actual = page(seed)
        val appender = ResultRepository.PageAppender(actual)
        for (addition in listOf(page(), page(seed, post("a", "2"), post("a", "2")),
            page(post("b", "1"), post("", ""), post("", "")), page(seed))) {
            assertEquals(ResultRepository.appendPage(reference, addition), appender.append(addition))
            assertEquals(reference.posts, actual.posts)
        }
    }
}
