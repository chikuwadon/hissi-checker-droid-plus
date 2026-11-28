package com.chikuwadon.hissidroidplus

import android.webkit.CookieManager
import org.jsoup.Jsoup
import java.io.IOException
import java.net.URI
import java.nio.charset.Charset

/** Initialize only the app's own session, via the site's documented share-URL page.
 * Never import a user/browser URL, retain the share token or log its value. */
object KyodemoSession {
    private const val HOME = "https://www.kyodemo.net/sdemo/"
    private const val SHARE_PAGE = "https://www.kyodemo.net/sdemo/c/r"
    private val charset = Charset.forName("windows-31j")

    private fun uri(raw: String): URI? = runCatching {
        URI.create(raw).takeIf {
            it.scheme == "https" && it.host == "www.kyodemo.net" &&
                it.port == -1 && it.rawUserInfo == null && it.rawFragment == null
        }
    }.getOrNull()

    @JvmStatic fun validShareUrl(raw: String): Boolean {
        val u = uri(raw) ?: return false
        return u.rawPath == "/sdemo/c/s" &&
            u.rawQuery.orEmpty().matches(Regex("s=[A-Za-z0-9_-]{16,128}"))
    }

    @JvmStatic fun validSetupUrl(raw: String): Boolean {
        val u = uri(raw) ?: return false
        return validShareUrl(raw) || (u.rawQuery == null &&
            u.rawPath in setOf("/sdemo/", "/sdemo", "/sdemo/c/r", "/sdemo/c"))
    }

    /** Exact textarea observed in the supplied MHT; ignore all other links and forms. */
    @JvmStatic fun ownShareUrl(html: String): String {
        val fields = Jsoup.parse(html, SHARE_PAGE).select("textarea#copy-url")
        if (fields.size != 1) return ""
        return fields.first()!!.wholeText().trim().takeIf(::validShareUrl).orEmpty()
    }

    @JvmStatic @Synchronized @Throws(IOException::class)
    fun initialize(browserUa: String) {
        // Both reads and the self-share navigation use the same app-private cookie jar.
        // Do not fabricate a token or use any value copied from another browser.
        try {
            HttpTransport.enableWebViewCookies()
            HttpTransport.getForKyodemoSession(HOME, charset, browserUa)
            val page = HttpTransport.getForKyodemoSession(SHARE_PAGE, charset, browserUa)
            val own = ownShareUrl(page)
            if (own.isEmpty()) throw IOException("Kyodemo / 自分のセッション用URLを確認できませんでした")
            HttpTransport.getForKyodemoSession(own, charset, browserUa)
            CookieManager.getInstance().flush()
        } catch (_: RuntimeException) {
            // Exception text can contain the share URL; do not expose it.
            throw IOException("Kyodemo / セッション初期化に失敗しました")
        }
    }
}
