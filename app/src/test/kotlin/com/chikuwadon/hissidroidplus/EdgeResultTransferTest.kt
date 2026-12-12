package com.chikuwadon.hissidroidplus

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*

class EdgeResultTransferTest {
    private val q = CheckerQuery.parseUrl("https://www.kyodemo.net/sdemo/b/e_e_liveedge/?hi=ABC&key=1792726415&date=20261023")
    private val other = CheckerQuery.parseUrl("https://www.kyodemo.net/sdemo/b/e_e_liveedge/?hi=DEF&key=1792726415&date=20261023")
    private val value = ResultRepository.ResolvedEdge(q, CheckerResult(), 0)
    @Test fun exactTokenAndUrlAreRequiredAndConsumptionIsSingleUse() {
        val transfer = EdgeResultTransfer { 0L }
        val token = transfer.offer(value)
        assertNull(transfer.take("wrong", q))
        assertNull(transfer.take(token, other))
        assertSame(value, transfer.take(token, q))
        assertNull(transfer.take(token, q))
    }
    @Test fun expirationAndReplacementReleaseOnlyTheirOwnEntry() {
        var now = 0L
        val transfer = EdgeResultTransfer { now }
        val old = requireNotNull(transfer.offer(value))
        val fresh = requireNotNull(transfer.offer(value))
        transfer.expire(old)
        assertNull(transfer.take(old, q))
        now = 10_000_000_000L
        assertNull(transfer.take(fresh, q))
    }
    @Test fun unverifiedCandidateIsNotRetained() {
        val transfer = EdgeResultTransfer { 0L }
        val token = transfer.offer(value)
        assertNull(transfer.offer(value.copy(result = null)))
        assertNull(transfer.take(token, q))
    }
}
