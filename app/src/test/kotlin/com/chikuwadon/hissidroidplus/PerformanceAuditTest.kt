package com.chikuwadon.hissidroidplus

import java.nio.file.Files
import java.nio.file.Paths
import java.nio.charset.StandardCharsets
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*

class PerformanceAuditTest {
    private fun source(name: String): String {
        return Files.readString(Paths.get("src/main/java/com/chikuwadon/hissidroidplus/" + name), StandardCharsets.UTF_8)
    }

    @Test fun edgeDiagnosticsReuseParsedDocumentAndAnchorList() {
        val s =  source("EdgeAdapter.kt")
        assertTrue(s.contains("result.diagnostic = describeDocument(doc, html.length)"))
        assertTrue(s.contains("if (it.diagnostic.isEmpty()) it.diagnostic = describePage(html)"))
        assertTrue(s.contains("val anchors = doc.select(\"a[href]\")"))
        assertTrue(s.contains("var thread = anchors.count"))
        assertTrue(s.contains("thread = anchors.count"))
        val diag =  EdgeAdapter.describePage("<html><body><a href='https://bbs.eddibb.cc/test/read.cgi/liveedge/1792500781/'>thread</a><p>captcha</p></body></html>")
        assertTrue(diag.contains("リンク=1"))
        assertTrue(diag.contains("スレリンク=1"))
        assertTrue(diag.contains("アクセス制限の疑い"))
        assertEquals("受信内容なし", EdgeAdapter.describePage(""))
    }

    @Test fun chartReusesSummaryUntilResultIndexChanges() {
        val s =  source("ResultActivity.kt")
        assertTrue(s.contains("val dated = chartDated ?: run"))
        assertTrue(s.contains("val counts = result.hourlyCounts"))
        assertTrue(s.contains("chart.setCounts(counts)"))
        assertTrue(s.contains("} else chart.setPosts(result.posts)"))
        assertTrue(s.contains("chartDated = computed"))
        val start =  s.indexOf("private fun applyDisplayIndex(")
        val end =  s.indexOf("private fun applySystemInsets()", start)
        assertTrue(start >= 0 && end > start)
        assertTrue(s.substring(start, end).contains("chartDated = null"))
    }

    @Test fun archiveAndTransportAvoidDuplicateTextScans() {
        val a =  source("ArchiveProviderParser.kt")
        assertTrue(a.contains("val plain = normalizedNukoText(doc.text())"))
        assertTrue(a.contains("nukoCount.find(plain)"))
        assertTrue(a.contains("nukoRange.find(plain)"))
        val t =  source("HttpTransport.kt")
        assertTrue(t.contains("val hasHeaderCharset = headerCharset?.find() == true"))
        assertTrue(t.contains("headerCharset!!.group(1)"))
        assertTrue(t.contains("data.size.coerceAtMost(3072)"))
        assertTrue(t.contains("HttpResponseReader.read(input, LIMIT, connection.contentLengthLong)"))
    }
    @Test fun nukoDecodesOnlyOnceAndInterruptedRequestsStopBeforeParsing() {
        val code = source("HttpTransport.kt")
        val start = code.indexOf("var decoded = if (target.host.equals")
        val end = code.indexOf("diagnostics.set(diagnostics.get()", start)
        assertTrue(start >= 0 && end > start)
        val decode = code.substring(start, end)
        assertTrue(decode.contains("NukoResponseDecoder.decode(data, chosen)"))
        assertTrue(decode.contains("} else {"))
        assertTrue(decode.contains("HissiHtmlDecoder.decode(data, chosen"))
        assertTrue(decode.contains("HttpResponseReader.checkInterrupted()"))
    }

    @Test fun workerOwnedCategoryCacheEvictsLeastRecentlyUsedEntry() {
        val cache = BoundedLruMap<String, Int>(2)
        cache["a"] = 1
        cache["b"] = 2
        assertEquals(1, cache["a"])
        cache["c"] = 3
        assertEquals(2, cache.size)
        assertFalse(cache.containsKey("b"))
        assertEquals(1, cache.getOrPut("a") { 99 })
        cache.clear()
        assertTrue(cache.isEmpty())
        assertThrows(IllegalArgumentException::class.java) { BoundedLruMap<String, Int>(0) }
    }

    @Test fun archiveRefreshOnlyRebindsRowsWhenPageChangesButFontStillRefreshes() {
        val a = source("ArchiveActivity.kt")
        assertTrue(a.contains("if (displayedPage !== page) {\n            displayedPage = page\n            adapter.notifyDataSetChanged()"))
        assertTrue(a.contains("private val metadataCache = BoundedLruMap<ArchiveThread, CharSequence>(64)"))
        assertTrue(a.contains("metadataCache.getOrPut(entry)"))
        val resize = a.substring(a.indexOf("private fun applyFontPercent("), a.indexOf("private fun applySearchPlacement("))
        assertTrue(resize.contains("adapter.notifyDataSetChanged()"))
        val h = source("HistoryActivity.kt")
        assertTrue(h.contains("private val detailCache = BoundedLruMap<SearchHistory.Entry, CharSequence>(128)"))
        assertTrue(h.contains("detailCache.getOrPut(entry)"))
    }

    @Test fun toolbarDoesNotReplaceIdenticalDrawable() {
        val a = source("AppBar.kt")
        assertTrue(a.contains("if (existing?.matches(icon, color, size) != true)"))
        assertTrue(a.contains("this.icon == icon && pen.color == color && this.size == size"))
        assertTrue(a.contains("view.isSelected = active"))
    }

    @Test fun kyodemoClonesDocumentOnlyForFallbackAndPrecompilesRowPatterns() {
        val a = source("ArchiveProviderParser.kt")
        assertTrue(a.contains("val summary by lazy(LazyThreadSafetyMode.NONE)"))
        assertTrue(a.contains("val summaryText by lazy(LazyThreadSafetyMode.NONE)"))
        assertTrue(a.contains("(if (other) otherThreadPath else kyodemoPath).matchEntire"))
        assertTrue(a.contains("otherReplyCount.find"))
    }

    @Test fun archiveAddressResolutionAvoidsRepeatedMenuFetches() {
        val a = source("ArchiveActivity.kt")
        val code = a.substring(a.indexOf("private fun resolveOriginalLinks("), a.indexOf("private fun refresh()"))
        assertTrue(code.contains("readBoardGroups(allowNetwork = false)"))
        assertTrue(code.contains("now - lastBoardAddressRefresh >= 60_000L"))
        assertEquals(1, Regex("BoardMenu\\.fetch\\(\\)").findAll(code).count())
        assertTrue(a.contains("if (allowNetwork) runCatching { BoardMenu.fetch() }"))
    }

    @Test fun resultLabelsAreBoundedAndInvalidatedOnIndexChange() {
        val s = source("ResultActivity.kt")
        assertTrue(s.contains("BoundedLruMap<Pair<String, Int>, CharSequence>(128)"))
        assertTrue(s.contains("countLabelCache.getOrPut(label to count)"))
        assertTrue(s.contains("countLabelCache.clear()"))
    }

}
