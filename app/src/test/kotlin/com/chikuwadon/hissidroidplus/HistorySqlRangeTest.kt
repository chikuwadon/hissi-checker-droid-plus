package com.chikuwadon.hissidroidplus

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*
import java.time.Instant

class HistorySqlRangeTest {
    @Test fun tokyoDayUsesInclusiveStartAndExclusiveEnd() {
        val (sql, args) = HistoryFilter(from = "20261227", to = "20261227").viewedRange()!!
        assertEquals("viewed_at >= ? AND viewed_at < ?", sql)
        assertEquals(Instant.parse("2026-12-26T15:00:00Z").toEpochMilli(), args[0].toLong())
        assertEquals(Instant.parse("2026-12-27T15:00:00Z").toEpochMilli(), args[1].toLong())
    }
    @Test fun invalidAndPostDatesUseExistingFilter() {
        assertNull(HistoryFilter(from = "20260230").viewedRange())
        assertNull(HistoryFilter(from = "20261227", byPostDate = true).viewedRange())
        assertNull(HistoryFilter().viewedRange())
        assertEquals("viewed_at < ?", HistoryFilter(to = "20261227").viewedRange()!!.first)
    }
}
