package com.chikuwadon.hissidroidplus

import java.net.URI

/** Keep legacy Edge board names in storage. Other services use their menu codes.
 * 5_ is a local namespace only, as Kyodemo uses bare 5ch board paths. */
object KyodemoId {
    const val DEFAULT_BOARD = "liveedge"
    private val five = Regex("[A-Za-z0-9]{1,58}")
    private val thread = Regex("^/sdemo/r/([A-Za-z0-9_]{1,60})/([0-9]{1,20})(?:/([0-9]{1,6}))?/?$")

    fun fiveBoard(code: String): String? = if (five.matches(code)) "5_" + code else null

    fun fromPath(code: String): String = when {
        code.startsWith("e_e_") && code.length > 4 -> code.drop(4)
        KyodemoOtherBoards.validBoard(code) -> code
        five.matches(code) -> "5_" + code
        else -> throw IllegalArgumentException("未対応の板です")
    }.also { require(path(it) == code) { "板コードが不正です" } }

    fun path(board: String): String = when {
        board.startsWith("5_") && five.matches(board.drop(2)) -> board.drop(2)
        KyodemoOtherBoards.validBoard(board) -> board
        else -> "e_e_" + board
    }

    fun legacy(board: String) = path(board).startsWith("e_e_")
    fun label(board: String) = if (board == "edge") "エッジ2" else KyodemoOtherBoards.serviceFor(board)?.label
        ?: if (board.startsWith("5_")) "5ch (Kyodemo)" else "エッヂ"

    /** Map only known reader origins. Never use the supplied host as a network target. */
    fun readerBoard(host: String, code: String): String? {
        val prefix = when (host) {
            "machi.to", "www.machi.to" -> "m_"
            "bbs.punipuni.eu" -> "e_p_"
            "bbs.jpnkn.com" -> "e_j_"
            "kenmo.org" -> "e_o_"
            "ex14.vip2ch.com" -> "v_"
            "yaruozatsudan.com" -> "e_y_"
            "jbbs.shitaraba.net", "jbbs.livedoor.jp" -> {
                require(code.matches(Regex("[A-Za-z0-9]+_[0-9]+"))) { "したらばの板コードを指定してください" }
                "s_"
            }
            "kyodemo.net", "www.kyodemo.net" -> return if (code.startsWith("e_e_")) fromPath(code) else null
            else -> if (host.matches(Regex("[a-z0-9-]+[.]open2ch[.]net"))) "o_" else return null
        }
        require(code.matches(Regex("[A-Za-z0-9_]+")) && KyodemoOtherBoards.validBoard(prefix + code)) {
            "板コードが不正です"
        }
        return prefix + code
    }

    fun search(board: String, id: String, date: String?): CheckerQuery {
        require(fromPath(path(board)) == board) { "板コードが不正です" }
        require(id.matches(Regex("[A-Za-z0-9+./_-]{1,64}"))) { "IDが不正です" }
        val range = if (date == null) "" else {
            CheckerQuery.validateDate(date)
            val day = java.time.LocalDate.parse(date, java.time.format.DateTimeFormatter.BASIC_ISO_DATE)
            "&fr=$day&to=$day"
        }
        return CheckerQuery.parseUrl("https://www.kyodemo.net/sdemo/b/" + path(board) +
            "/?bs=hi&k=" + java.net.URLEncoder.encode(id, "UTF-8") + range)
    }

    internal fun target(url: String, board: String): EdgeThreadLink.Target? {
        if (legacy(board)) return EdgeThreadLink.parse(url)?.takeIf { it.board == board }
        if (url.length > 8192) return null
        val u = runCatching { URI.create(url) }.getOrNull() ?: return null
        if (u.scheme != "https" || u.host !in setOf("www.kyodemo.net", "kyodemo.net") ||
            u.port != -1 || u.rawUserInfo != null) return null
        val m = thread.matchEntire(u.rawPath ?: return null) ?: return null
        if (m.groupValues[1] != path(board)) return null
        return EdgeThreadLink.Target(board, m.groupValues[2], m.groups[3]?.value)
    }
}
