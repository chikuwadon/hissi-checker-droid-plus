package com.chikuwadon.hissidroidplus

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Independent optional filters; ID comparison is case-sensitive. */
data class HistoryFilter(
    val board: String = "",
    val id: String = "",
    val from: String = "",
    val to: String = "",
    val byPostDate: Boolean = false
) {
    private companion object {
        val ID_PREFIX = Regex("(?i)^ID\\s*[:：]\\s*")
        val DAY = Regex("\\d{8}")
        val TOKYO = ZoneId.of("Asia/Tokyo")
    }
    private val needle = id.replace(ID_PREFIX, "")

    /** SQL prefilter only for valid Tokyo calendar dates; Kotlin remains authoritative. */
    internal fun viewedRange(): Pair<String, Array<String>>? {
        if (byPostDate || (from.isEmpty() && to.isEmpty())) return null
        return runCatching {
            val clauses = ArrayList<String>()
            val args = ArrayList<String>()
            if (from.isNotEmpty()) {
                require(from.matches(DAY))
                val day = java.time.LocalDate.parse(from, DateTimeFormatter.BASIC_ISO_DATE)
                clauses.add("viewed_at >= ?")
                args.add(day.atStartOfDay(TOKYO).toInstant().toEpochMilli().toString())
            }
            if (to.isNotEmpty()) {
                require(to.matches(DAY))
                val day = java.time.LocalDate.parse(to, DateTimeFormatter.BASIC_ISO_DATE)
                clauses.add("viewed_at < ?")
                args.add(day.plusDays(1).atStartOfDay(TOKYO).toInstant().toEpochMilli().toString())
            }
            clauses.joinToString(" AND ") to args.toTypedArray()
        }.getOrNull()
    }

    fun active(): Boolean = board.isNotEmpty() || id.isNotEmpty() || from.isNotEmpty() || to.isNotEmpty()
    fun matches(entry: SearchHistory.Entry): Boolean {
        if (board.isNotEmpty()) {
            val boardLabel = if (entry.isArchive) ArchiveHistory.boardLabel(entry.site, entry.board, entry.url) else entry.board
            if (!boardLabel.contains(board, ignoreCase = true)) return false
        }
        if (entry.isArchive) {
            if (id.isNotEmpty() && !entry.archiveTitle.contains(id, ignoreCase = true)) return false
        } else if (needle.isNotEmpty() && !entry.id.replace(ID_PREFIX, "").contains(needle)) return false
        if (from.isEmpty() && to.isEmpty()) return true
        val date = if (byPostDate) entry.effectiveDate() else
            Instant.ofEpochMilli(entry.viewedAt).atZone(TOKYO).toLocalDate()
                .format(DateTimeFormatter.BASIC_ISO_DATE)
        if (!date.matches(DAY)) return false
        return (from.isEmpty() || date >= from) && (to.isEmpty() || date <= to)
    }
}
