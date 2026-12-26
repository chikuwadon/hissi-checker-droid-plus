package com.chikuwadon.hissidroidplus

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertEquals

class IncrementalDisplayIndexTest {
    @Test fun matchesReferenceAcrossPages() {
        val result = CheckerResult()
        val index = PostIndex.IncrementalDisplayIndex()
        result.names.add("seed")
        result.threads["https://egg.5ch.io/test/read.cgi/android/1792500780/"] = "fallback"
        repeat(20) { page ->
            repeat(100) { offset ->
                val i = page * 100 + offset
                result.posts.add(CheckerResult.Post("T$i", "Author ${i % 7}", "$i", "body",
                    if (i % 11 == 0) "" else "https://egg.5ch.net/test/read.cgi/android/${1792500780 + i % 13}/${i + 1}"))
            }
            val expected = PostIndex.displayIndex(result)
            assertEquals(expected, index.snapshot(result))
            result.names.clear()
            result.names.addAll(expected.names)
        }
    }
}
