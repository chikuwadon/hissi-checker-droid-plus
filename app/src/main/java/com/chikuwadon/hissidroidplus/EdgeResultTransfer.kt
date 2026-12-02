package com.chikuwadon.hissidroidplus

import java.util.UUID

/** Process-local, single-use transfer, not an ongoing search cache. */
internal class EdgeResultTransfer(private val clock: () -> Long = System::nanoTime) {
    private data class Entry(val token: String, val value: ResultRepository.ResolvedEdge, val created: Long)
    private var entry: Entry? = null

    @Synchronized fun offer(value: ResultRepository.ResolvedEdge): String? {
        entry = null
        if (value.result == null) return null
        val token = UUID.randomUUID().toString()
        entry = Entry(token, value, clock())
        return token
    }

    @Synchronized fun take(token: String?, query: CheckerQuery): ResultRepository.ResolvedEdge? {
        val current = entry ?: return null
        if (clock() - current.created >= TTL_NANOS) {
            entry = null
            return null
        }
        if (current.token != token || current.value.query.url != query.url) return null
        entry = null
        return current.value
    }

    @Synchronized fun expire(token: String) {
        if (entry?.token == token) entry = null
    }

    companion object {
        const val TTL_MILLIS = 10_000L
        private const val TTL_NANOS = TTL_MILLIS * 1_000_000L
        val shared = EdgeResultTransfer()
    }
}
