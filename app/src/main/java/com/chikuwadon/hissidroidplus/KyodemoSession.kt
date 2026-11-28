package com.chikuwadon.hissidroidplus

import org.jsoup.Jsoup
import java.net.URI

/** Validate only URLs issued for the app's own session. Never import or log a share token. */
object KyodemoSession {
    const val HOME = "https://www.kyodemo.net/sdemo/"
    const val SHARE_PAGE = "https://www.kyodemo.net/sdemo/c/r"
    private const val SHARE_PREFIX = "https://www.kyodemo.net/sdemo/c/s?s="
    private val tokenPattern = Regex("[A-Za-z0-9_-]{16,128}")

    private fun uri(raw: String): URI? = runCatching {
        URI.create(raw).takeIf {
            it.scheme == "https" && it.host == "www.kyodemo.net" &&
                it.port == -1 && it.rawUserInfo == null && it.rawFragment == null
        }
    }.getOrNull()

    @JvmStatic fun validShareUrl(raw: String): Boolean = shareToken(raw).isNotEmpty()

    @JvmStatic fun shareToken(raw: String): String {
        val u = uri(raw) ?: return ""
        if (u.rawPath != "/sdemo/c/s" || !u.rawQuery.orEmpty().startsWith("s=")) return ""
        return u.rawQuery.orEmpty().removePrefix("s=").takeIf { tokenPattern.matches(it) }.orEmpty()
    }

    @JvmStatic fun validSetupUrl(raw: String): Boolean {
        val u = uri(raw) ?: return false
        return validShareUrl(raw) || (u.rawQuery == null &&
            u.rawPath in setOf("/sdemo/", "/sdemo", "/sdemo/c/r", "/sdemo/c", "/sdemo/c/"))
    }

    @JvmStatic fun shareUrl(token: String): String {
        require(tokenPattern.matches(token))
        return SHARE_PREFIX + token
    }

    @JvmStatic fun ownShareUrl(html: String): String {
        val fields = Jsoup.parse(html, SHARE_PAGE).select("textarea#copy-url")
        if (fields.size != 1) return ""
        val token = shareToken(fields.first()!!.wholeText().trim())
        return if (token.isEmpty()) "" else shareUrl(token)
    }
}
