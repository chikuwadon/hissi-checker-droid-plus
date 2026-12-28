package com.chikuwadon.hissidroidplus

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*

class DetachedPaginationTest {
    @Test fun detachedPagesPreservePublishedSnapshots() {
        val owner = CheckerResult()
        val detached = CheckerResult()
        val appender = ResultRepository.PageAppender(detached)
        val index = PostIndex.IncrementalDisplayIndex()
        var previous = index.snapshot(owner)
        repeat(20) { page ->
            val addition = CheckerResult().apply {
                repeat(10) { offset ->
                    val n = page * 9 + offset
                    posts.add(CheckerResult.Post("T", "A sage", "$n", "B",
                        "https://egg.5ch.net/test/read.cgi/android/1792500780/$n"))
                }
            }
            val before = appender.size
            val oldKeys = previous.postKeys.toList()
            assertTrue(appender.append(addition))
            val display = index.snapshot(appender.indexInput(owner.names, owner.threads))
            assertEquals(before, owner.posts.size)
            assertEquals(oldKeys, previous.postKeys)
            owner.posts.addAll(appender.postsAfter(before))
            assertEquals(PostIndex.displayIndex(owner), display)
            owner.names.clear()
            owner.names.addAll(display.names)
            previous = display
        }
        assertEquals(181, owner.posts.size)
    }
}
