package com.chikuwadon.hissidroidplus

import java.security.MessageDigest

/** Limit nesting before passing untrusted text to the platform JSON parser. */
internal object BackupIntegrity {
    const val MAX_BYTES = 32 * 1024 * 1024
    fun digest(payload: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        var start = 0
        while (start < payload.length) {
            var end = start + minOf(8192, payload.length - start)
            // Never split a UTF-16 surrogate pair between UTF-8 conversions.
            if (end < payload.length && Character.isHighSurrogate(payload[end - 1]) &&
                Character.isLowSurrogate(payload[end])) end--
            digest.update(payload.substring(start, end).toByteArray(Charsets.UTF_8))
            start = end
        }
        val bytes = digest.digest()
        val hex = "0123456789abcdef"
        return buildString(bytes.size * 2) {
            for (byte in bytes) {
                val value = byte.toInt() and 255
                append(hex[value ushr 4])
                append(hex[value and 15])
            }
        }
    }

    fun checkDepth(text: String) {
        var depth = 0
        var quoted = false
        var escaped = false
        for (c in text) {
            if (quoted) {
                if (escaped) escaped = false
                else if (c == '\\') escaped = true
                else if (c == '"') quoted = false
            } else when (c) {
                '"' -> quoted = true
                '{', '[' -> { depth++; require(depth <= 24) }
                '}', ']' -> { depth--; require(depth >= 0) }
            }
        }
        require(!quoted && depth == 0)
    }

    fun mergeRows(old: List<SearchHistory.Entry>, incoming: List<SearchHistory.Entry>): List<SearchHistory.Entry> {
        val merged = LinkedHashMap<String, SearchHistory.Entry>()
        for (rows in listOf(old, incoming)) for (row in rows) {
            val previous = merged[row.url]
            if (previous == null || row.viewedAt > previous.viewedAt) merged[row.url] = row
        }
        return merged.values.sortedWith(compareByDescending<SearchHistory.Entry> { it.viewedAt }.thenBy { it.url })
    }

    /** If application fails, restore every store, collecting failures independently. */
    fun applyWithRollback(apply: () -> Unit, rollback: List<() -> Unit>) {
        try {
            apply()
        } catch (failure: Exception) {
            var rollbackFailed = false
            for (restore in rollback) try {
                restore()
            } catch (error: Exception) {
                failure.addSuppressed(error)
                rollbackFailed = true
            }
            throw IllegalStateException(if (rollbackFailed) "復元失敗。一部のロールバックにも失敗しました"
                else "復元に失敗しました。変更前のデータに戻しました", failure)
        }
    }
}
