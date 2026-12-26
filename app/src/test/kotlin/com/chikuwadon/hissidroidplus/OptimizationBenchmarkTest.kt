package com.chikuwadon.hissidroidplus

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertEquals

/** Opt-in JVM measurements. Synthetic data only; no timing assertions in CI. */
class OptimizationBenchmarkTest {
    private fun page(start: Int, count: Int) = CheckerResult().apply {
        repeat(count) { offset ->
            val i = start + offset
            posts.add(CheckerResult.Post("Thread ${i % 50}", "Author ${i % 20}", "$i",
                "Synthetic body $i", "https://egg.5ch.net/test/read.cgi/android/${1792500780 + i % 50}/${i + 1}"))
        }
    }

    private fun measure(label: String, setup: () -> (() -> Unit)) {
        if (System.getenv("HISSI_BENCHMARK") != "1") {
            setup().invoke()
            return
        }
        repeat(5) { setup().invoke() }
        val samples = LongArray(15) {
            val action = setup()
            val start = System.nanoTime()
            action()
            System.nanoTime() - start
        }.sorted()
        println("HISSI_BENCHMARK,$label,median_ns=${samples[7]},p95_ns=${samples[14]},samples=15")
    }

    @Test fun displayIndex() {
        for (size in listOf(100, 1000, 10000)) {
            measure("displayIndex/$size") {
                val result = page(0, size)
                val action: () -> Unit = {
                    val index = PostIndex.displayIndex(result)
                    assertEquals(size, index.postKeys.size)
                    assertEquals(size, index.nameCounts.values.sum())
                }
                action
            }
        }
    }

    @Test fun incrementalAppendPages() {
        measure("incrementalAppendPages/20x100") {
            val current = CheckerResult()
            val index = PostIndex.IncrementalDisplayIndex()
            val appender = ResultRepository.PageAppender(current)
            val pages = List(20) { page(it * 100, 100) }
            val action: () -> Unit = {
                for (addition in pages) {
                    appender.append(addition)
                    index.snapshot(current)
                }
                assertEquals(2000, current.posts.size)
            }
            action
        }
    }

    @Test fun appendPages() {
        measure("appendPages/20x100") {
            val current = CheckerResult()
            val pages = List(20) { page(it * 100, 100) }
            val action: () -> Unit = {
                for (addition in pages) {
                    ResultRepository.appendPage(current, addition)
                    PostIndex.displayIndex(current)
                }
                assertEquals(2000, current.posts.size)
            }
            action
        }
    }
}
