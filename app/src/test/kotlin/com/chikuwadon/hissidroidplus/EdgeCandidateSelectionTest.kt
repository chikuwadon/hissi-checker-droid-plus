package com.chikuwadon.hissidroidplus

import java.io.IOException
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*

class EdgeCandidateSelectionTest {
    private val day = "20261023"
    private val id = "AbC123"
    private fun items(n: Int) = (0 until n).map {
        EdgeSearchResults.Item("thread", "https://www.kyodemo.net/sdemo/b/e_e_liveedge/?hi=$id&key=${1792726415 + it}&date=$day")
    }
    private fun match() = CheckerResult().apply {
        posts.add(CheckerResult.Post("thread", "name", "1 2026/10/23 12:00:00 ID:AbC123", "body", "link"))
    }

    @Test fun prefersLaterVerifiedCandidateOverEmptyAndNetworkFailure() {
        val candidates = items(3)
        var calls = 0
        val selected = EdgeCandidateSelection.select(candidates, day, id) {
            when (++calls) { 1 -> CheckerResult(); 2 -> throw IOException("network"); else -> match() }
        }
        assertEquals(3, calls)
        assertEquals(CheckerQuery.parseUrl(candidates.last().checkerUrl).key, selected?.key)
    }
    @Test fun wrongDayNeverBecomesFallbackAndFirstUnverifiedWins() {
        val candidates = items(4)
        var calls = 0
        val wrong = CheckerResult().apply {
            posts.add(CheckerResult.Post("thread", "name", "1 2026/10/22 12:00:00 ID:AbC123", "body", "link"))
        }
        val result = EdgeCandidateSelection.select(candidates, day, id) {
            when (++calls) { 1, 3 -> wrong; 2 -> CheckerResult(); else -> throw IOException("network") }
        }
        assertEquals(CheckerQuery.parseUrl(candidates[1].checkerUrl).key, result?.key)
        assertNull(EdgeCandidateSelection.select(candidates, day, id) { wrong })
    }
    @Test fun maximumSixCandidatesAndNoInventedMatch() {
        var calls = 0
        val candidates = items(10)
        val selected = EdgeCandidateSelection.select(candidates, day, id) { calls++; CheckerResult() }
        assertEquals(6, calls)
        assertEquals(CheckerQuery.parseUrl(candidates.first().checkerUrl).key, selected?.key)
        assertNull(EdgeCandidateSelection.select(emptyList(), day, id) { error("unexpected") })
    }
    @Test fun explicitRetryNoticeStopsFurtherProbes() {
        var calls = 0
        val candidates = items(3)
        val selected = EdgeCandidateSelection.select(candidates, day, id) {
            calls++
            CheckerResult().apply { edgeRetryNotice = "retry" }
        }
        assertEquals(1, calls)
        assertEquals(CheckerQuery.parseUrl(candidates.first().checkerUrl).key, selected?.key)
    }
    @Test fun interruptionDuringCandidateLoadDoesNotSelectFallback() {
        var calls = 0
        try {
            assertThrows(java.io.InterruptedIOException::class.java) {
                EdgeCandidateSelection.select(items(3), day, id) {
                    calls++
                    Thread.currentThread().interrupt()
                    throw IOException("cancel")
                }
            }
            assertEquals(1, calls)
        } finally {
            Thread.interrupted()
        }
    }
    @Test fun sessionChangeStopsCandidateSelectionInsteadOfUsingAnotherSession() {
        var calls = 0
        assertThrows(KyodemoSessionChangedException::class.java) {
            EdgeCandidateSelection.select(items(3), day, id) {
                calls++
                throw KyodemoSessionChangedException()
            }
        }
        assertEquals(1, calls)
    }

    @Test fun selectionCarriesOnlyVerifiedOrExplicitErrorResult() {
        val model = match()
        val found = EdgeCandidateSelection.selectWithResult(items(2), day, id) { model }
        assertSame(model, found?.result)
        val empty = EdgeCandidateSelection.selectWithResult(items(2), day, id) { CheckerResult() }
        assertNotNull(empty)
        assertNull(empty?.result)
    }

}
