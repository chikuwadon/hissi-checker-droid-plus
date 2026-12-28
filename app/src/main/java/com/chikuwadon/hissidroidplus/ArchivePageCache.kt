package com.chikuwadon.hissidroidplus

/** Session-scoped, access-ordered cache. All access stays on the UI owner thread. */
class ArchivePageCache @JvmOverloads constructor(private val capacity: Int = 24) {
    init { require(capacity > 0) }
    private data class Key(val provider: ArchiveProvider, val query: ArchiveQuery, val page: Int)
    data class Position(val index: Int, val offset: Int)
    data class Cached(val result: ArchivePage, val position: Position = Position(0, 0))
    private val pages = LinkedHashMap<Key, Cached>(16, 0.75f, true)

    fun get(provider: ArchiveProvider, query: ArchiveQuery, page: Int): Cached? =
        pages[Key(provider, query, page)]

    fun put(provider: ArchiveProvider, query: ArchiveQuery, result: ArchivePage) {
        pages[Key(provider, query, result.page)] = Cached(result)
        while (pages.size > capacity) pages.remove(pages.keys.first())
    }

    fun rememberPosition(provider: ArchiveProvider, query: ArchiveQuery, page: Int, index: Int, offset: Int) {
        val key = Key(provider, query, page)
        val cached = pages[key] ?: return
        val row = index.coerceAtLeast(0)
        if (cached.position.index == row && cached.position.offset == offset) return
        pages[key] = cached.copy(position = Position(row, offset))
    }

    /** Evict least recently used entries under memory pressure. */
    fun trimToRecent(keep: Int) {
        require(keep >= 0)
        while (pages.size > keep) pages.remove(pages.keys.first())
    }

    fun clear() = pages.clear()
    fun clearKyodemo() {
        pages.keys.removeAll {
            when (it.provider) {
                ArchiveProvider.FIVECH_KYODEMO, ArchiveProvider.EDGE_KYODEMO, ArchiveProvider.OTHER_KYODEMO -> true
                ArchiveProvider.EDGE_ARCHIVE, ArchiveProvider.FIVECH_NUKO -> false
            }
        }
    }
    fun size(): Int = pages.size
}
