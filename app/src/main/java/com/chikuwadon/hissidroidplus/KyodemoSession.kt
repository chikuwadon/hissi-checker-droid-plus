package com.chikuwadon.hissidroidplus

import java.net.URI

/** User-supplied share URL is accepted only after explicit confirmation in Settings. */
object KyodemoSession {
    const val HOME = "https://www.kyodemo.net/sdemo/"
    const val SETTINGS_PAGE = "https://www.kyodemo.net/sdemo/c"
    const val MENU = "https://www.kyodemo.net/sdemo/k/e_"
    private const val SHARE_PREFIX = "https://www.kyodemo.net/sdemo/c/s?s="
    private val tokenPattern = Regex("[A-Za-z0-9_-]{16,128}")

    @JvmStatic fun shareToken(raw: String): String {
        if (raw.length > 256 || raw.any { it.isISOControl() }) return ""
        val u = runCatching { URI.create(raw) }.getOrNull() ?: return ""
        if (u.scheme != "https" || u.host != "www.kyodemo.net" || u.port != -1 ||
            u.rawUserInfo != null || u.rawFragment != null || u.rawPath != "/sdemo/c/s") return ""
        val query = u.rawQuery.orEmpty()
        if (!query.startsWith("s=")) return ""
        return query.removePrefix("s=").takeIf { tokenPattern.matches(it) }.orEmpty()
    }
    @JvmStatic fun validShareUrl(raw: String): Boolean = shareToken(raw).isNotEmpty()
    @JvmStatic fun shareUrl(token: String): String {
        require(tokenPattern.matches(token))
        return SHARE_PREFIX + token
    }
    @JvmStatic fun allowedLanding(raw: String): Boolean {
        val u = runCatching { URI.create(raw) }.getOrNull() ?: return false
        return ExternalUrlPolicy.isCheckerWebOrigin(raw) && u.rawQuery == null &&
            u.rawPath.trimEnd('/') in setOf("/sdemo", "/sdemo/c", "/sdemo/c/r", "/sdemo/k/e_") &&
            (u.rawFragment == null || u.rawFragment in setOf("tab", "tab-c-u", "copy"))
    }
    @JvmStatic fun isHome(raw: String): Boolean = allowedLanding(raw) &&
        URI.create(raw).let { it.rawPath.trimEnd('/') == "/sdemo" && it.rawFragment == null }

    @JvmStatic fun isMenu(raw: String): Boolean = allowedLanding(raw) &&
        URI.create(raw).let { it.rawPath.trimEnd('/') == "/sdemo/k/e_" && it.rawFragment == null }

    @JvmStatic fun isMenuOrHome(raw: String): Boolean = isMenu(raw) || isHome(raw)

    /** One retry only for a valid share that reached a same-origin menu without boards. */
    @JvmStatic fun shouldRetryLink(attempt: Int, count: Int, retryable: Boolean): Boolean =
        attempt == 1 && count == 0 && retryable

    @JvmStatic fun restrictedBoard(code: String): Boolean =
        listOf("e_j_", "e_o_", "e_p_").any { code.startsWith(it) && code.length > it.length }

    @JvmStatic fun unavailableMessage(linked: Boolean): String = if (linked)
        "この掲示板は現在利用できません。Kyodemoの利用状態を確認するか、設定の「Kyodemo連携」から再連携してください。"
    else "この掲示板は現在のKyodemoの利用状態では検索できません。設定の「Kyodemo連携」を行うことで利用できる場合があります。"
}
