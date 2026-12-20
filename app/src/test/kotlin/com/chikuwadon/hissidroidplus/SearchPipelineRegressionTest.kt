package com.chikuwadon.hissidroidplus

import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InterruptedIOException
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class SearchPipelineRegressionTest {
    @Test fun lengthHintDoesNotTruncateOrPadResponseAcrossGrowthBoundaries() {
        for (size in listOf(0, 1, 8191, 8192, 8193, 65536, 65537, 132007)) {
            val body = ByteArray(size) { (it * 31).toByte() }
            for (hint in listOf(-1L, 0L, 1L, size.toLong(), 132008L)) {
                assertArrayEquals(body, HttpResponseReader.read(ByteArrayInputStream(body), 132008, hint))
            }
        }
    }

    @Test fun streamedOverflowStopsAfterOneProbeByteEvenWithShortLengthHeader() {
        val input = ByteArrayInputStream(ByteArray(100000))
        assertThrows(IOException::class.java) { HttpResponseReader.read(input, 8193, 1) }
        assertEquals(100000 - 8194, input.available())
    }

    @Test fun cancelledParsingPreservesInterruptAndSkipsAllArchiveProviders() {
        Thread.currentThread().interrupt()
        try {
            assertThrows(InterruptedIOException::class.java) { ArchiveRepository.parse("<html>", 1) }
            assertThrows(InterruptedIOException::class.java) { ArchiveProviderParser.kyodemoEdge("<html>", 1) }
            assertThrows(InterruptedIOException::class.java) { ArchiveProviderParser.nuko("<html>", 1) }
            assertThrows(InterruptedIOException::class.java) { HissiAdapter.parse("<html>", "https://hissi.org/") }
            assertTrue(Thread.currentThread().isInterrupted)
        } finally {
            Thread.interrupted()
        }
    }

    @Test fun sameScrollPositionTouchesLruWithoutReplacingCachedResult() {
        val cache = ArchivePageCache(2)
        val provider = ArchiveProvider.FIVECH_NUKO
        val query = ArchiveQuery("test")
        fun add(page: Int) = cache.put(provider, query, ArchivePage(emptyList(), 0, page, false))
        add(1)
        val before = requireNotNull(cache.get(provider, query, 1))
        add(2)
        cache.rememberPosition(provider, query, 1, -1, 0)
        add(3)
        assertSame(before, cache.get(provider, query, 1))
        assertNull(cache.get(provider, query, 2))
    }
}
