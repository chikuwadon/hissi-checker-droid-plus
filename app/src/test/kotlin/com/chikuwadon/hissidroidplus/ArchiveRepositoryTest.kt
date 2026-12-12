package com.chikuwadon.hissidroidplus

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*
import java.io.IOException

class ArchiveRepositoryTest {
    @Test fun queryEncodesInputsAndKeepsPageAndSort() {
        val q =  ArchiveQuery("Android & 日本語", "除外+", "10", "2026-11-01", "2026-11-26")
        val url =  ArchiveRepository.url(q, 2)
        assertTrue(url.startsWith("https://eddiarchive3rd.boy.jp/?"))
        assertTrue(url.contains("keyword=Android+%26+%E6%97%A5%E6%9C%AC%E8%AA%9E"))
        assertTrue(url.contains("keyword_exclude=%E9%99%A4%E5%A4%96%2B"))
        assertTrue(url.contains("NoR=10"))
        assertTrue(url.contains("start_date=2026-11-01"))
        assertTrue(url.contains("end_date=2026-11-26"))
        assertTrue(url.contains("sort=new"))
        assertTrue(url.contains("page=2"))
    }
    @Test fun validatesDateRangeAndMinimum() {
        assertThrows(IllegalArgumentException::class.java) { ArchiveQuery("x", "", "-1", "", "").validate() }
        assertThrows(IllegalArgumentException::class.java) { ArchiveQuery("x", "", "", "2026-11-26", "2026-11-01").validate() }
        assertThrows(IllegalArgumentException::class.java) { ArchiveQuery(" ", "", "", "", "").validate() }
    }
    @Test fun parsesAndDeduplicatesTrustedThreadRows() {
        val html =  "<p>検索結果：1,234件（0.1秒）</p>" +
             "<div><a href='https://bbs.eddibb.cc/test/read.cgi/liveedge/1795681839/'>Android (12)</a> 2026/11/26 12:01:02</div>" +
             "<div><a href='https://bbs.eddibb.cc/test/read.cgi/liveedge/1795681839/'>duplicate (12)</a></div>" +
             "<a href='https://evil.example/test/read.cgi/liveedge/1795681839/'>evil (9)</a>" +
             "<a href='https://bbs.eddibb.cc/other'>other (9)</a>" +
             "<a href='?page=2&amp;sort=new'>2</a>"
        val p =  ArchiveRepository.parse(html, 1)
        assertEquals(1234L, p.total)
        assertTrue(p.hasNext)
        assertEquals(1, p.items.size)
        val t =  p.items.get(0)
        assertEquals("Android", t.title)
        assertEquals(12, t.replies)
        assertEquals("2026/11/26 12:01:02", t.date)
        assertEquals("https://bbs.eddibb.cc/test/read.cgi/liveedge/1795681839/", t.url)
        assertEquals(t.url, t.originalUrl)
    }
    @Test fun zeroResultsAreNotAnErrorButUnknownMarkupIs() {
        assertEquals(0, ArchiveRepository.parse("<p>検索結果：0件</p>", 1).items.size)
        assertThrows(IOException::class.java) { ArchiveRepository.parse("<p>Access denied</p>", 1) }
        assertThrows(IOException::class.java) { ArchiveRepository.parse("<p>検索結果：10件</p>", 1) }
    }
    @Test fun allFourProviderChoicesHaveNativeRequestRoutes() {
        assertEquals(5, ArchiveProvider.entries.size)
        val q =  ArchiveQuery("Android", "", "", "", "", "", "new", "", false, false, "android", "Android")
        assertTrue(ArchiveExternalSearch.url(ArchiveProvider.EDGE_ARCHIVE, q).startsWith("https://eddiarchive3rd.boy.jp/?"))
        assertTrue(ArchiveExternalSearch.url(ArchiveProvider.EDGE_KYODEMO, q).startsWith("https://www.kyodemo.net/sdemo/b/e_e_liveedge/"))
        assertTrue(ArchiveExternalSearch.url(ArchiveProvider.FIVECH_KYODEMO, q).startsWith("https://www.kyodemo.net/sdemo/b/android/"))
        assertTrue(ArchiveExternalSearch.url(ArchiveProvider.FIVECH_NUKO, q).startsWith("https://n2ch.net/q/-/"))
    }
    @Test fun unfilteredPagesAreReusedWithoutCopyingRows() {
        val page =  ArchivePage(listOf(ArchiveThread("a", "a", 12, "")), 50, 1, false)
        assertSame(page, ArchiveRepository.filterRange(page, ArchiveQuery("x")))
        assertEquals(0, ArchiveRepository.filterRange(page, ArchiveQuery("x", "", "13")).items.size)
    }
    @Test fun providerFormSuppliesExactSortAndFuzzyValues() {
        val form =  ArchiveRepository.parseForm("<form><select name='sort'>" +
             "<option value='new'>新しい順</option><option value='old'>古い順</option>" +
             "<option value='reply-desc'>レス数順</option><option disabled value='disabled'>無効</option>" +
             "</select><input type='hidden' name='fuzzy' value=''>" +
             "<input type='checkbox' name='fuzzy' value='enabled'></form>")
        assertNotNull(form)
        requireNotNull(form)
        assertEquals(3, form.sorts.size)
        assertEquals("reply-desc", form.sorts.get(2).value)
        assertEquals("enabled", form.fuzzyValue)
        val url =  ArchiveRepository.url(ArchiveQuery("x", "", "10", "", "", "100", "reply-desc", "enabled"), 2)
        assertTrue(url.contains("NoR=10"))
        assertTrue(url.contains("sort=reply-desc"))
        assertTrue(url.contains("fuzzy=enabled"))
        assertTrue(url.contains("page=2"))
        assertFalse(url.contains("maximum="))
        assertFalse(url.contains("NoR=100"))
    }
    @Test fun checkboxWithoutValueUsesStandardHtmlDefault() {
        val f =  ArchiveRepository.parseForm("<select name='sort'><option value='new'>新しい順</option></select>" +
             "<input type='checkbox' name='fuzzy'>")
        assertEquals("on", requireNotNull(f).fuzzyValue)
        assertNull(ArchiveRepository.parseForm("<p>blocked</p>"))
    }
    @Test fun replyRangeIsInclusiveAndKeepsServerPagination() {
        val rows =  java.util.Arrays.asList(
            ArchiveThread("a", "a", 9, ""), ArchiveThread("b", "b", 10, ""),
            ArchiveThread("c", "c", 100, ""), ArchiveThread("d", "d", 101, ""))
        val page =  ArchivePage(rows, 1234, 2, true)
        val filtered =  ArchiveRepository.filterRange(page, ArchiveQuery("x", "", "10", "", "", "100"))
        assertEquals(2, filtered.items.size)
        assertEquals(10, filtered.items.get(0).replies)
        assertEquals(100, filtered.items.get(1).replies)
        assertEquals(1234L, filtered.total)
        assertTrue(filtered.hasNext)
        val empty =  ArchiveRepository.filterRange(page, ArchiveQuery("x", "", "200", "", "", "300"))
        assertTrue(empty.items.isEmpty())
        assertTrue(empty.hasNext)
        assertThrows(IllegalArgumentException::class.java) { ArchiveQuery("x", "", "101", "", "", "100").validate() }
        assertThrows(IllegalArgumentException::class.java) { ArchiveQuery("x", "", "", "", "", "-1").validate() }
    }
}
