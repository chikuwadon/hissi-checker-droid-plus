package com.chikuwadon.hissidroidplus

import java.io.IOException
import java.net.URI

class KyodemoArchiveFormatException(message: String, cause: Throwable) : IOException(message, cause)
class KyodemoBoardUnavailableException(val boardCode: String) : IOException("Kyodemoの対象板を利用できません")

/** URL comparison retained from the former automatic browser fallback. */
internal object KyodemoArchiveBrowserFallback {

    private val pathPattern = Regex("^(/sdemo/b/[A-Za-z0-9_]{1,60})(?:/([0-9]+))?/?$")
    private fun boardRoot(uri: URI): String =
        pathPattern.matchEntire(uri.rawPath.orEmpty())?.groupValues?.get(1)?.plus("/").orEmpty()
    private fun pageNumber(uri: URI): Int {
        val m = pathPattern.matchEntire(uri.rawPath.orEmpty()) ?: return -1
        val raw = m.groupValues[2]
        if (raw.isEmpty()) return 1
        val offset = raw.toLongOrNull() ?: return -1
        if (offset < 1 || (offset - 1) % 50 != 0L) return -1
        return ((offset - 1) / 50 + 1).takeIf { it <= ArchiveRepository.MAX_PAGE }?.toInt() ?: -1
    }
    private fun fields(uri: URI): Map<String, String> = runCatching {
        uri.rawQuery.orEmpty().split('&').filter { '=' in it }.associate {
            it.substringBefore('=') to ArchiveExternalSearch.decodeKyodemoField(it.substringAfter('='))
        }
    }.getOrDefault(emptyMap())
    @JvmStatic fun isMenuRoute(raw: String?, menu: String): Boolean = runCatching {
        val uri = URI.create(raw.orEmpty())
        val target = URI.create(menu)
        ExternalUrlPolicy.isCheckerWebOrigin(raw) && uri.rawQuery == null && uri.rawFragment == null &&
            (uri.rawPath.trimEnd('/') == "/sdemo" ||
                uri.rawPath.trimEnd('/') == target.rawPath.trimEnd('/'))
    }.getOrDefault(false)
    @JvmStatic fun allowed(raw: String?, requested: String): Boolean = runCatching {
        val uri = URI.create(raw.orEmpty())
        val expected = URI.create(requested)
        ExternalUrlPolicy.isCheckerWebOrigin(raw) && uri.rawFragment == null &&
            boardRoot(uri).isNotEmpty() && boardRoot(uri) == boardRoot(expected) &&
            pageNumber(uri) > 0 && (pageNumber(uri) == pageNumber(expected) || pageNumber(uri) == 1)
    }.getOrDefault(false)
    @JvmStatic fun matchesSearch(raw: String?, requested: String): Boolean = runCatching {
        if (!allowed(raw, requested)) return false
        val uri = URI.create(raw.orEmpty())
        val expected = URI.create(requested)
        val actual = fields(uri)
        val wanted = fields(expected)
        pageNumber(uri) == pageNumber(expected) && !wanted["k"].isNullOrEmpty() &&
            wanted.all { (key, value) -> actual[key].orEmpty() == value } &&
            actual.none { (key, value) -> key in setOf("bs","kt","fr","to","j","r","o1","o2","o3") &&
                key !in wanted && value.isNotEmpty() && !(key == "j" && value == "1") }
    }.getOrDefault(false)

}
