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

    @Test fun analysisHtml() {
        for (size in listOf(10, 100, 500)) {
            measure("analysisHtml/$size") {
                val html = buildString {
                    append("<div id='toggle-w-tawindow'><div class='box d-box'>")
                    repeat(size) { i ->
                        append("<h3>Section $i</h3><div><span>Score:<b>B</b></span>")
                        append("<details><summary>Help</summary><div class='details-c'><b class='bx-label'>Score</b>Explanation</div></details></div>")
                    }
                    append("</div></div>")
                }
                val action: () -> Unit = {
                    val parsed = EdgeAnalysis.parse(html)
                    assertEquals(size, parsed.sections.size)
                    assertEquals("Section 0", parsed.sections.first().title)
                    assertEquals("Explanation", parsed.sections.last().explanations["Score"])
                }
                action
            }
        }
    }

    @Test fun utf8Decode() {
        for (size in listOf(1024, 65536, 1048576)) {
            measure("utf8Decode/$size") {
                val value = "日本語abc".repeat(size / 12)
                val bytes = value.toByteArray(Charsets.UTF_8)
                val action: () -> Unit = {
                    assertEquals(value, HissiHtmlDecoder.decode(bytes, Charsets.UTF_8, true))
                }
                action
            }
        }
    }

    @Test fun backupDigest() {
        for (size in listOf(65536, 1048576, 8388608)) {
            measure("backupDigest/$size") {
                val value = "日本語abc".repeat(size / 12)
                val expected = java.security.MessageDigest.getInstance("SHA-256")
                    .digest(value.toByteArray(Charsets.UTF_8))
                    .joinToString("") { "%02x".format(it.toInt() and 255) }
                val action: () -> Unit = { assertEquals(expected, BackupIntegrity.digest(value)) }
                action
            }
        }
    }

    @Test fun historyMerge() {
        for (size in listOf(100, 1000, 10000)) {
            measure("historyMerge/$size") {
                fun rows(offset: Int) = List(size) { i ->
                    SearchHistory.Entry("https://example.org/$i", "5ch", "android", "20261227", "abc", (i + offset).toLong(), 1)
                }
                val old = rows(0)
                val incoming = rows(size)
                val action: () -> Unit = {
                    val merged = BackupIntegrity.mergeRows(old, incoming)
                    assertEquals(size, merged.size)
                    assertEquals(2L * size - 1, merged.first().viewedAt)
                }
                action
            }
        }
    }
}
