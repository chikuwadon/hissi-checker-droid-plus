package com.chikuwadon.hissidroidplus

import java.util.Collections
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*

class ArchivePageCacheTest {
    private val query = ArchiveQuery("Android")
    private val provider = ArchiveProvider.EDGE_ARCHIVE

    private fun page(number: Int): ArchivePage {
        return ArchivePage(emptyList(), 1234L, number, number < 25)
    }

    @Test fun rangeAndPageCountHandleFirstMiddleLastAndEmpty() {
        assertEquals(25, page(1).totalPages)
        assertEquals(1L, page(1).firstIndex)
        assertEquals(50L, page(1).lastIndex)
        assertEquals(101L, page(3).firstIndex)
        assertEquals(150L, page(3).lastIndex)
        assertEquals(1201L, page(25).firstIndex)
        assertEquals(1234L, page(25).lastIndex)
        val zero =  ArchivePage(emptyList(), 0, 1, false)
        assertEquals(0, zero.totalPages)
        assertEquals(0L, zero.firstIndex)
        assertEquals(0L, zero.lastIndex)
        val exact =  ArchivePage(emptyList(), 100L, 2, false)
        assertEquals(2, exact.totalPages)
        assertEquals(100L, exact.lastIndex)
    }

    @Test fun cacheKeepsPageAndScrollPositionWithoutReload() {
        val cache =  ArchivePageCache()
        val a =  page(1)
        cache.put(provider, query, a)
        cache.rememberPosition(provider, query, 1, 23, -12)
        cache.put(provider, query, page(2))
        val cached =  requireNotNull(cache.get(provider, query, 1))
        assertSame(a, cached.result)
        assertEquals(23, cached.position.index)
        assertEquals(-12, cached.position.offset)
    }

    @Test fun cacheIsolatesProvidersAndAllSearchParameters() {
        val cache =  ArchivePageCache()
        cache.put(provider, query, page(1))
        assertNull(cache.get(ArchiveProvider.EDGE_KYODEMO, query, 1))
        assertNull(cache.get(provider, ArchiveQuery("other"), 1))
        assertNull(cache.get(provider, ArchiveQuery("Android", "", "", "", "", "100"), 1))
        assertNull(cache.get(provider, ArchiveQuery("Android", "", "", "", "", "", "old"), 1))
        assertNull(cache.get(provider, ArchiveQuery("Android", "", "", "", "", "", "new", "on"), 1))
        assertNull(cache.get(provider, query, 2))
        cache.clear()
        assertEquals(0, cache.size())
    }

    @Test fun leastRecentlyUsedPageIsEvictedAtCapacity() {
        val cache =  ArchivePageCache(2)
        cache.put(provider, query, page(1))
        cache.put(provider, query, page(2))
        assertNotNull(cache.get(provider, query, 1))
        cache.put(provider, query, page(3))
        assertEquals(2, cache.size())
        assertNull(cache.get(provider, query, 2))
        assertNotNull(cache.get(provider, query, 1))
        assertNotNull(cache.get(provider, query, 3))
    }

    @Test fun defaultCacheIsBoundedAndFilteringDoesNotChangeServerRange() {
        val cache =  ArchivePageCache()
        for (i in 1..24) cache.put(provider, query, page(i))
        assertEquals(24, cache.size())
        assertNotNull(cache.get(provider, query, 1))
        cache.put(provider, query, page(25))
        assertEquals(24, cache.size())
        assertNull(cache.get(provider, query, 2))
        assertNotNull(cache.get(provider, query, 1))
        assertNotNull(cache.get(provider, query, 25))
        val filtered =  ArchiveRepository.filterRange(page(3),
            ArchiveQuery("Android", "", "100", "", "", "200"))
        assertEquals(101L, filtered.firstIndex)
        assertEquals(150L, filtered.lastIndex)
        assertEquals(25, filtered.totalPages)
        assertTrue(filtered.hasNext)
    }
    @Test fun memoryTrimRetainsRecentPageAndPosition() {
        val cache = ArchivePageCache()
        for (i in 1..24) cache.put(provider, query, page(i))
        cache.rememberPosition(provider, query, 1, 12, -8)
        cache.trimToRecent(8)
        assertEquals(8, cache.size())
        assertNull(cache.get(provider, query, 2))
        assertEquals(ArchivePageCache.Position(12, -8), cache.get(provider, query, 1)?.position)
        cache.put(provider, query, page(25))
        assertEquals(9, cache.size())
        cache.trimToRecent(0)
        assertEquals(0, cache.size())
    }
}
