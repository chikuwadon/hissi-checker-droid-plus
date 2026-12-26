package com.chikuwadon.hissidroidplus

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*
import java.util.*
import java.nio.file.*
import java.nio.charset.StandardCharsets

class ResultDisplayIndexTest {
    private fun post(title: String, name: String, url: String): CheckerResult.Post {
        return CheckerResult.Post(title, name, "2026/11/26 12:34:56", "本文", url)
    }

    @Test fun displayIndexMatchesExistingIndependentAggregation() {
        val result =  CheckerResult()
        result.names.add("既存の名前")
        result.names.add("名無し [sage]")
        result.posts.add(post("第一", "名無し [sage]", "http://egg.5ch.io/test/read.cgi/android/1792500780/1"))
        result.posts.add(post("第一", "名無し", "https://egg.5ch.net/test/read.cgi/android/1792500780/2"))
        result.posts.add(post("", "別名", "https://bbs.eddibb.cc/test/read.cgi/liveedge/1792500781/3"))
        result.posts.add(post("", "別名", ""))
        result.threads.put("https://bbs.eddibb.cc/test/read.cgi/liveedge/1792500782/", "一覧のみ")
        val index =  PostIndex.displayIndex(result)
        assertEquals(2, result.names.size); // building the snapshot does not mutate the source
        PostIndex.collectNames(result)
        assertEquals(result.names, index.names)
        assertEquals(PostIndex.namePostCounts(result), index.nameCounts)
        val expected =  PostIndex.uniqueThreads(result)
        assertEquals(expected.size, index.threads.size)
        val counts =  PostIndex.threadPostCounts(result)
        var i = 0
        for (e in expected.entries) {
            val row =  index.threads.get(i++)
            assertEquals(e.key, row.key)
            assertEquals(e.value, row.value)
            assertEquals(counts.getOrDefault(PostIndex.threadKey(e.key),0), row.count)
        }
        assertEquals(result.posts.size, index.postKeys.size)
        assertEquals(index.postKeys.get(0), index.postKeys.get(1))
        for (i in result.posts.indices)
            assertEquals(PostIndex.threadKey(result.posts.get(i).link), index.postKeys.get(i))
    }

    @Test fun newPageRebuildsKeysAndCountsWithoutChangingPreviousSnapshot() {
        val result =  CheckerResult()
        val url =  "https://bbs.eddibb.cc/test/read.cgi/liveedge/1792500781/"
        result.posts.add(post("スレ", "名前", url+"1"))
        val before =  PostIndex.displayIndex(result)
        result.posts.add(post("スレ", "名前", url+"2"))
        val after =  PostIndex.displayIndex(result)
        assertEquals(1, before.postKeys.size)
        assertEquals(1, before.threads.get(0).count)
        assertEquals(2, after.postKeys.size)
        assertEquals(2, after.threads.get(0).count)
        assertEquals(2 as Int?, after.nameCounts.get("名前"))
        assertEquals(after.postKeys.get(0), after.postKeys.get(1))
    }

    @Test fun emptyResultAndHeaderCacheContracts() {
        val empty =  PostIndex.displayIndex(CheckerResult())
        assertTrue(empty.names.isEmpty())
        assertTrue(empty.postKeys.isEmpty())
        assertTrue(empty.threads.isEmpty())
        assertTrue(empty.nameCounts.isEmpty())
        val activity =  Files.readString(Paths.get("src/main/java/com/chikuwadon/hissidroidplus/ResultActivity.kt"), StandardCharsets.UTF_8)
        assertTrue(activity.contains("applyDisplayIndex(incrementalIndex.snapshot(result))"))
        assertTrue(activity.contains("postKeys[index] == postKeys[index - 1]"))
        assertTrue(activity.contains("val count = entry.count"))
        assertTrue(activity.contains("LruCache<CheckerResult.Post, String>(128)"))
        assertTrue(activity.contains("if (it.length <= 4096) headerCache.put(post, it)"))
        assertTrue(activity.contains("headerCache.evictAll()"))
    }
}
