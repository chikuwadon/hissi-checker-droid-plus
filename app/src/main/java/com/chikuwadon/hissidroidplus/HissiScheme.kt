package com.chikuwadon.hissidroidplus

import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.Locale

/**
 * Input from ChMate's custom URL: hissi:{host}/{board}/{id}.
 * An optional ?date=YYYYMMDD chooses a specific day; otherwise the caller
 * searches the recent seven days on 5ch or any date on Edge.
 * The origin is determined ONLY from the host, never the board name.
 */
class HissiScheme private constructor(
    @JvmField val site: CheckerQuery.Site,
    @JvmField val board: String,
    @JvmField val id: String,
    @JvmField val date: String
) {
    companion object {
        @JvmStatic
        fun parse(value: String?): HissiScheme {
            require(value == null || value.length <= 8192) { "hissiリンクが長すぎます" }
            val uri = try {
                URI.create(value ?: throw IllegalArgumentException("リンクがありません"))
            } catch (e: IllegalArgumentException) {
                throw IllegalArgumentException("hissiリンクが不正です", e)
            }
            if (!uri.scheme.equals("hissi", ignoreCase = true) || !uri.isOpaque ||
                uri.rawFragment != null || uri.rawUserInfo != null) {
                throw IllegalArgumentException("hissiリンクの形式が不正です")
            }
            val raw = uri.rawSchemeSpecificPart ?: ""
            val first = raw.indexOf('/')
            val second = if (first < 0) -1 else raw.indexOf('/', first + 1)
            if (first <= 0 || second <= first + 1 || second == raw.lastIndex) {
                throw IllegalArgumentException("ホスト・板・IDを指定してください")
            }
            val host = raw.substring(0, first).lowercase(Locale.ROOT)
            var code = raw.substring(first + 1, second)
            var idStart = second + 1
            if (host == "jbbs.shitaraba.net" || host == "jbbs.livedoor.jp") {
                // ChMate supplies category/number as the board. Only consume
                // that extra delimiter for Shitaraba; IDs may contain '/'.
                code = URLDecoder.decode(code, StandardCharsets.UTF_8.name()).replace('/', '_')
                if (code.matches(Regex("[A-Za-z0-9]+"))) {
                    val end = raw.indexOf('/', idStart)
                    require(end > idStart) { "したらばの板番号を指定してください" }
                    val number = raw.substring(idStart, end)
                    require(number.matches(Regex("[0-9]+"))) { "したらばの板番号が不正です" }
                    code += "_" + number
                    idStart = end + 1
                }
            }
            val mapped = KyodemoId.readerBoard(host, code)
            val board = mapped ?: code
            val idAndQuery = raw.substring(idStart)
            val marker = idAndQuery.indexOf('?')
            val encodedId = if (marker < 0) idAndQuery else idAndQuery.substring(0, marker)
            val query = if (marker < 0) "" else idAndQuery.substring(marker + 1)
            val date = if (query.isEmpty()) "" else {
                if (!query.matches(Regex("date=[0-9]{8}"))) {
                    throw IllegalArgumentException("日付パラメータが不正です")
                }
                query.substring("date=".length)
            }
            if (date.isNotEmpty()) CheckerQuery.validateDate(date)
            // URLDecoder treats '+' as a space; preserve literal ID '+' characters.
            val id = try {
                URLDecoder.decode(encodedId.replace("+", "%2B"), StandardCharsets.UTF_8.name())
            } catch (e: IllegalArgumentException) {
                throw IllegalArgumentException("IDのエンコードが不正です", e)
            }
            // Do not let the legacy search normalizer trim away encoded controls.
            if (id.any { it.isISOControl() }) {
                throw IllegalArgumentException("IDに制御文字を含めることはできません")
            }
            val site = when {
                mapped != null -> CheckerQuery.Site.EDGE
                host == "bbs.eddibb.cc" || host == "eddibb.cc" ||
                    host == "kyodemo.net" || host == "www.kyodemo.net" ->
                    CheckerQuery.Site.EDGE
                host == "5ch.net" || host.endsWith(".5ch.net") ||
                    host == "5ch.io" || host.endsWith(".5ch.io") ||
                    host == "2ch.net" || host.endsWith(".2ch.net") ||
                    host == "bbspink.com" || host.endsWith(".bbspink.com") ->
                    CheckerQuery.Site.HISSI
                else -> throw IllegalArgumentException("未対応の掲示板ホストです")
            }
            // Validate before any network or Activity routing occurs.
            val validated = if (site == CheckerQuery.Site.EDGE) {
                CheckerQuery.edgeSearch(board, if (date.isEmpty()) "20260101" else date, id)
            } else {
                CheckerQuery.hissi(board, if (date.isEmpty()) "20260101" else date, id)
            }
            return HissiScheme(site, validated.board, validated.id, date)
        }
    }
}
