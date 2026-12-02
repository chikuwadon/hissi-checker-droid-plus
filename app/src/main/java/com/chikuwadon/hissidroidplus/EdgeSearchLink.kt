package com.chikuwadon.hissidroidplus

import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/** Real Edge site search and explicit thread-to-checker conversion, never fabricated keys. */
object EdgeSearchLink {
    private fun enc(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name()).replace("+", "%20")

    @JvmStatic
    fun searchUrlAnyDate(board: String?, id: String?): String {
        if (board == null || !board.matches(Regex("[A-Za-z0-9_]{1,60}"))) {
            throw IllegalArgumentException("Invalid board")
        }
        if (id == null || !id.matches(Regex("[A-Za-z0-9+./_-]{1,64}"))) {
            throw IllegalArgumentException("Invalid ID")
        }
        return "https://www.kyodemo.net/sdemo/b/e_e_" + board +
            "/?bs=hi&kt=k_&k=" + enc(id)
    }

    @JvmStatic
    fun searchUrl(board: String, date: String, id: String): String {
        CheckerQuery.validateDate(date)
        val day = date.substring(0, 4) + "-" + date.substring(4, 6) + "-" + date.substring(6)
        return searchUrlAnyDate(board, id) + "&fr=" + day + "&to=" + day
    }

    @JvmStatic
    fun checkerFromThread(board: String, date: String, id: String, clicked: String): String {
        val target = EdgeThreadLink.parse(clicked) ?: return ""
        if (target.board != board) return ""
        return try {
            CheckerQuery.validateDate(date)
            if (!id.matches(Regex("[A-Za-z0-9+./_-]{1,64}"))) return ""
            "https://www.kyodemo.net/sdemo/b/e_e_" + board +
                "/?hi=" + enc(id) + "&key=" + target.key + "&date=" + date
        } catch (_: IllegalArgumentException) {
            ""
        }
    }
}
