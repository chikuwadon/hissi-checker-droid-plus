package com.chikuwadon.hissidroidplus

import java.text.Normalizer
import java.util.Locale

/** Local search across the same official/cached board catalogue as category selection. */
object BoardPickerSearch {
    data class Entry(val code: String, val name: String, val category: String) {
        internal val key = normalize(name + " " + code + " " + category)
    }

    private val whitespace = Regex("\\s+")

    private fun normalize(value: String): String =
        Normalizer.normalize(value, Normalizer.Form.NFKC).lowercase(Locale.ROOT)

    @JvmStatic
    fun index(groups: List<BoardMenu.Category>): List<Entry> {
        val seen = HashSet<String>()
        val entries = ArrayList<Entry>()
        for (group in groups) for (board in group.boards) {
            if (seen.add(board.code)) entries.add(Entry(board.code, board.name, group.name))
        }
        return entries
    }

    @JvmStatic
    fun filter(index: List<Entry>, query: String): List<Entry> {
        val terms = normalize(query).trim().split(whitespace).filter { it.isNotEmpty() }
        if (terms.isEmpty()) return index
        return index.filter { entry -> terms.all { entry.key.contains(it) } }
    }
}

object ImeInsets {
    /** Insets overlap at the bottom edge; adding them would count navigation twice. */
    @JvmStatic fun bottom(systemBars: Int, ime: Int): Int = maxOf(systemBars, ime)
}
