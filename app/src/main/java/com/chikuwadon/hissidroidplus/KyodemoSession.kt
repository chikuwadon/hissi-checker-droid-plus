package com.chikuwadon.hissidroidplus

import org.jsoup.Jsoup
import java.net.URI

/** Validate only URLs issued for the app's own session. Never import or log a share token. */
object KyodemoSession {
    const val HOME = "https://www.kyodemo.net/sdemo/"
    // The saved settings MHT contains textarea#copy-url on /sdemo/c itself.
    const val SETTINGS_PAGE = "https://www.kyodemo.net/sdemo/c"
    const val SHARE_PAGE = "https://www.kyodemo.net/sdemo/c/r"
    private const val SHARE_PREFIX = "https://www.kyodemo.net/sdemo/c/s?s="
    private val tokenPattern = Regex("[A-Za-z0-9_-]{16,128}")

    private fun uri(raw: String): URI? = runCatching {
        URI.create(raw).takeIf {
            it.scheme == "https" && it.host == "www.kyodemo.net" &&
                it.port == -1 && it.rawUserInfo == null
        }
    }.getOrNull()

    @JvmStatic fun validShareUrl(raw: String): Boolean = shareToken(raw).isNotEmpty()

    @JvmStatic fun shareToken(raw: String): String {
        val u = uri(raw) ?: return ""
        if (u.rawPath != "/sdemo/c/s" || u.rawFragment != null || !u.rawQuery.orEmpty().startsWith("s=")) return ""
        return u.rawQuery.orEmpty().removePrefix("s=").takeIf { tokenPattern.matches(it) }.orEmpty()
    }

    @JvmStatic fun validSetupUrl(raw: String): Boolean {
        val u = uri(raw) ?: return false
        if (validShareUrl(raw)) return true
        if (u.rawQuery != null) return false
        return when (u.rawPath) {
            "/sdemo/", "/sdemo" -> u.rawFragment == null
            "/sdemo/c", "/sdemo/c/", "/sdemo/c/r", "/sdemo/c/r/" ->
                u.rawFragment == null || u.rawFragment in setOf("tab", "tab-c-u", "copy")
            else -> false
        }
    }

    @JvmStatic fun isSettingsPage(raw: String): Boolean {
        val u = uri(raw) ?: return false
        return validSetupUrl(raw) && u.rawPath.trimEnd('/') in setOf("/sdemo/c", "/sdemo/c/r")
    }

    /** Redact all query values, fragment values and non-allowlisted paths. */
    @JvmStatic fun routeDiagnostic(raw: String): String {
        val u = uri(raw) ?: return "別オリジンまたは不正なURL"
        val path = when (u.rawPath.trimEnd('/')) {
            "/sdemo" -> "/sdemo/"
            "/sdemo/c" -> "/sdemo/c"
            "/sdemo/c/r" -> "/sdemo/c/r"
            "/sdemo/c/s" -> "/sdemo/c/s"
            "/sdemo/k/e_" -> "/sdemo/k/e_"
            else -> "未許可のパス"
        }
        return path + (if (u.rawQuery != null) " (クエリあり)" else "") +
            (if (u.rawFragment != null) " (フラグメントあり)" else "")
    }

    enum class ApplyCompletion { SAME_URL, RETURNED_TO_SITE, REJECTED }

    /** Completion is not authorization. The requested board and actual search results
     * must still be validated even when the site returns to its home page. */
    @JvmStatic fun applyCompletion(finished: String, own: String): ApplyCompletion {
        if (!validShareUrl(own) || !validSetupUrl(finished)) return ApplyCompletion.REJECTED
        if (validShareUrl(finished)) return if (finished == own) ApplyCompletion.SAME_URL else ApplyCompletion.REJECTED
        return ApplyCompletion.RETURNED_TO_SITE
    }

    @JvmStatic fun shareUrl(token: String): String {
        require(tokenPattern.matches(token))
        return SHARE_PREFIX + token
    }

    /** Structural diagnostics only: no titles, form values, URLs or text. */
    @JvmStatic fun responseShape(html: String): String {
        val doc = Jsoup.parse(html)
        return "HTML=" + html.length + "字 / フォーム=" + doc.select("form").size +
            " / リンク=" + doc.select("a[href]").size +
            " / 自動転送=" + (if (doc.select("meta[http-equiv=refresh]").isNotEmpty()) "あり" else "なし") +
            " / 板一覧要素=" + doc.select("#k .d-buttons").size
    }

    @JvmStatic fun ownShareUrl(html: String): String {
        val fields = Jsoup.parse(html, SETTINGS_PAGE).select("textarea#copy-url")
        if (fields.size != 1) return ""
        val token = shareToken(fields.first()!!.wholeText().trim())
        return if (token.isEmpty()) "" else shareUrl(token)
    }
}
