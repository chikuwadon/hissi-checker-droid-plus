package com.chikuwadon.hissidroidplus

/** Access-ordered cache for data confined to a single worker or UI owner. */
internal class BoundedLruMap<K, V>(private val capacity: Int) : LinkedHashMap<K, V>(16, 0.75f, true) {
    init { require(capacity > 0) }
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, V>?): Boolean = size > capacity
}
